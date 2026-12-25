package blbl.cat3399.feature.cast

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.feature.live.LivePlayerActivity
import blbl.cat3399.feature.player.PlayerActivity
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import org.json.JSONObject

interface BiliCastPlayerDelegate {
    fun onCastPause()
    fun onCastResume()
    fun onCastSeekSeconds(seconds: Long)
    fun onCastSwitchDanmaku(open: Boolean)
    fun onCastStop()
}

/**
 * Local UPnP/SSDP + Bilibili NirvanaControl (NVA/1.0) receiver.
 * Advertises "blbl 小电视" on the LAN so the official Bilibili mobile app
 * can cast videos, bangumi, and live streams directly into blbl with danmaku.
 */
object BiliCastServer {
    private const val TAG = "BiliCast"

    enum class PlayStatus(val code: Int) {
        LOADING(3),
        PLAYING(4),
        PAUSED(5),
        END(6),
        STOP(7),
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessions = CopyOnWriteArraySet<NvaSession>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var running = false

    @Volatile
    private var httpPort = BiliCastProtocol.DEFAULT_HTTP_PORT

    @Volatile
    private var activeDelegate: BiliCastPlayerDelegate? = null

    private var serverSocket: ServerSocket? = null
    private var multicastSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var workerPool: ExecutorService? = null
    private var notifyScheduler: ScheduledExecutorService? = null

    val isRunning: Boolean
        get() = running

    fun registerPlayerDelegate(delegate: BiliCastPlayerDelegate) {
        activeDelegate = delegate
    }

    fun unregisterPlayerDelegate(delegate: BiliCastPlayerDelegate) {
        if (activeDelegate === delegate) {
            activeDelegate = null
        }
    }

    fun sendPlayState(status: PlayStatus) {
        if (!running || sessions.isEmpty()) return
        val json = JSONObject().put("playState", status.code)
        sessions.forEach { it.sendCommand("OnPlayState", json) }
    }

    fun sendProgress(durationSec: Long, positionSec: Long) {
        if (!running || sessions.isEmpty()) return
        val json =
            JSONObject()
                .put("duration", durationSec.coerceAtLeast(0L))
                .put("position", positionSec.coerceAtLeast(0L))
        sessions.forEach { it.sendCommand("OnProgress", json) }
    }

    @Synchronized
    fun startIfEnabled(context: Context) {
        appContext = context.applicationContext
        if (!BiliClient.prefs.dlnaCastEnabled) {
            stop()
            return
        }
        if (running) return

        val ctx = context.applicationContext
        val pool = Executors.newCachedThreadPool()
        val scheduler = Executors.newSingleThreadScheduledExecutor()
        workerPool = pool
        notifyScheduler = scheduler

        // Acquire Wi-Fi multicast lock so Android TV / boxes deliver SSDP M-SEARCH packets.
        runCatching {
            val wm = ctx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock =
                wm?.createMulticastLock("blbl_cast_ssdp")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
        }.onFailure { AppLog.w(TAG, "acquire MulticastLock failed", it) }

        val tcp =
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(BiliCastProtocol.DEFAULT_HTTP_PORT))
                }
            }.getOrElse {
                runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(0))
                    }
                }.getOrNull()
            }

        if (tcp == null) {
            AppLog.w(TAG, "failed to bind TCP port")
            stop()
            return
        }
        serverSocket = tcp
        httpPort = tcp.localPort

        val udp =
            runCatching {
                MulticastSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(BiliCastProtocol.SSDP_PORT))
                    val group = InetAddress.getByName(BiliCastProtocol.SSDP_HOST)
                    runCatching { joinGroup(group) }
                }
            }.onFailure { AppLog.w(TAG, "failed to bind SSDP multicast socket", it) }.getOrNull()
        multicastSocket = udp

        running = true
        AppLog.i(TAG, "started httpPort=$httpPort ssdp=${udp != null} ip=${resolveLocalIpv4()}")

        // Accept TCP HTTP / NVA connections
        pool.execute {
            while (running) {
                val client = runCatching { tcp.accept() }.getOrNull() ?: break
                pool.execute { handleTcpClient(client) }
            }
        }

        // Listen for SSDP M-SEARCH
        if (udp != null) {
            pool.execute {
                val buf = ByteArray(4096)
                while (running) {
                    val packet = DatagramPacket(buf, buf.size)
                    val ok = runCatching { udp.receive(packet); true }.getOrDefault(false)
                    if (!ok) break
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    if (text.contains("ssdp:discover", ignoreCase = true)) {
                        for (resp in buildSsdpResponses()) {
                            val respBytes = resp.toByteArray(Charsets.UTF_8)
                            val reply = DatagramPacket(respBytes, respBytes.size, packet.address, packet.port)
                            runCatching { udp.send(reply) }
                        }
                    }
                }
            }

            // Periodically send SSDP NOTIFY alive
            scheduler.scheduleAtFixedRate(
                {
                    if (!running) return@scheduleAtFixedRate
                    val group = runCatching { InetAddress.getByName(BiliCastProtocol.SSDP_HOST) }.getOrNull() ?: return@scheduleAtFixedRate
                    for (notify in buildSsdpNotifies()) {
                        val bytes = notify.toByteArray(Charsets.UTF_8)
                        runCatching {
                            udp.send(DatagramPacket(bytes, bytes.size, group, BiliCastProtocol.SSDP_PORT))
                        }
                    }
                },
                0L,
                2L,
                TimeUnit.SECONDS,
            )
        }
    }

    @Synchronized
    fun stop() {
        if (!running && serverSocket == null && multicastSocket == null) return
        running = false
        sessions.forEach { it.close() }
        sessions.clear()
        runCatching { notifyScheduler?.shutdownNow() }
        notifyScheduler = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { multicastSocket?.close() }
        multicastSocket = null
        runCatching { workerPool?.shutdownNow() }
        workerPool = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
        AppLog.i(TAG, "stopped")
    }

    private fun handleTcpClient(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            val bufferedIn = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            val headerBlock = readHttpHeaderBlock(bufferedIn) ?: return
            val lines = headerBlock.split("\r\n")
            val requestLine = lines.firstOrNull()?.trim().orEmpty()
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.US)
            val path = parts[1].substringBefore("?")

            val headers = HashMap<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val k = line.substring(0, colon).trim().lowercase(Locale.US)
                    val v = line.substring(colon + 1).trim()
                    headers[k] = v
                }
            }

            // NVA/1.0 long-lived projection session
            if (method == "SETUP" && path == "/projection") {
                val sessionId = headers["session"].orEmpty()
                if (sessionId.isBlank()) {
                    writeHttpResponse(output, 400, "Bad Request", "text/plain", "Missing Session")
                    return
                }
                val uuid = BiliClient.prefs.dlnaCastUuid
                val upgradeResp =
                    buildString {
                        append("NVA/1.0 200 OK\r\n")
                        append("Session: ").append(sessionId).append("\r\n")
                        append("NvaVersion: 1\r\n")
                        append("Connection: Keep-Alive\r\n")
                        append("UUID: ").append(uuid).append("\r\n")
                        append("User-Agent: ").append(BiliCastProtocol.MOCK_SERVER_NAME).append("\r\n")
                        append("\r\n")
                    }
                output.write(upgradeResp.toByteArray(Charsets.UTF_8))
                output.flush()

                val session =
                    NvaSession(
                        input = DataInputStream(bufferedIn),
                        output = output,
                        closeFn = { runCatching { socket.close() } },
                    )
                sessions.add(session)
                AppLog.i(TAG, "NVA session connected from ${socket.inetAddress?.hostAddress}")
                try {
                    while (running) {
                        val frame = session.readFrame()
                        if (frame.paramCount == 0) continue
                        if (frame.isCommand) {
                            handleNvaFrame(frame, session)
                        }
                    }
                } catch (_: Throwable) {
                    // Client disconnected
                } finally {
                    sessions.remove(session)
                    AppLog.i(TAG, "NVA session disconnected")
                }
                return
            }

            // Read optional HTTP request body
            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 256 * 1024) ?: 0
            val bodyBytes =
                if (contentLength > 0) {
                    val arr = ByteArray(contentLength)
                    DataInputStream(bufferedIn).readFully(arr)
                    arr
                } else {
                    ByteArray(0)
                }

            when (path) {
                "/description.xml" -> {
                    val xml = BiliCastProtocol.buildDescriptionXml(BiliClient.prefs.dlnaCastUuid)
                    writeHttpResponse(output, 200, "OK", "text/xml; charset=utf-8", xml)
                }

                "/dlna/NirvanaControl.xml" -> {
                    writeHttpResponse(output, 200, "OK", "text/xml; charset=utf-8", BiliCastProtocol.nirvanaControlXml)
                }

                "/dlna/AVTransport.xml" -> {
                    writeHttpResponse(output, 200, "OK", "text/xml; charset=utf-8", BiliCastProtocol.avTransportScpdXml)
                }

                "/AVTransport/action", "/NirvanaControl/action" -> {
                    val bodyStr = String(bodyBytes, Charsets.UTF_8)
                    writeHttpResponse(output, 200, "OK", "text/xml; charset=utf-8", bodyStr)
                }

                else -> {
                    writeHttpResponse(output, 404, "Not Found", "text/plain", "Not Found")
                }
            }
        } catch (t: Throwable) {
            AppLog.d(TAG, "TCP client error: ${t.message}")
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun handleNvaFrame(frame: NvaFrame, session: NvaSession) {
        AppLog.i(TAG, "NVA action=${frame.action}")
        when (frame.action) {
            "GetVolume" -> {
                val vol = currentMediaVolumePercent()
                session.sendReply(JSONObject().put("volume", vol))
            }

            "Play" -> {
                session.sendEmpty()
                val json = runCatching { JSONObject(frame.body) }.getOrNull() ?: return
                dispatchPlayContent(json)
            }

            "PlayUrl" -> {
                session.sendEmpty()
                val json = runCatching { JSONObject(frame.body) }.getOrNull() ?: return
                val urlStr = json.optString("url", "")
                val extStr = runCatching { Uri.parse(urlStr).getQueryParameter("nva_ext") }.getOrNull()
                if (!extStr.isNullOrBlank()) {
                    val content = runCatching { JSONObject(extStr).optJSONObject("content") }.getOrNull()
                    if (content != null) {
                        dispatchPlayContent(content)
                    }
                }
            }

            "Pause" -> {
                session.sendEmpty()
                mainHandler.post { activeDelegate?.onCastPause() }
            }

            "Resume" -> {
                session.sendEmpty()
                mainHandler.post { activeDelegate?.onCastResume() }
            }

            "Seek" -> {
                session.sendEmpty()
                val seekTs = runCatching { JSONObject(frame.body).optDouble("seekTs", -1.0) }.getOrDefault(-1.0)
                if (seekTs >= 0.0) {
                    mainHandler.post { activeDelegate?.onCastSeekSeconds(seekTs.toLong()) }
                }
            }

            "SwitchDanmaku" -> {
                session.sendEmpty()
                val open = runCatching { JSONObject(frame.body).optBoolean("open", true) }.getOrDefault(true)
                mainHandler.post { activeDelegate?.onCastSwitchDanmaku(open) }
            }

            "Stop" -> {
                session.sendEmpty()
                mainHandler.post { activeDelegate?.onCastStop() }
            }

            else -> {
                session.sendEmpty()
            }
        }
    }

    private fun dispatchPlayContent(json: JSONObject) {
        val ctx = appContext ?: return
        val roomId = json.optString("roomId", "").toLongOrNull() ?: json.optLong("roomId", 0L)
        if (roomId > 0L) {
            mainHandler.post {
                val intent =
                    Intent(ctx, LivePlayerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        putExtra(LivePlayerActivity.EXTRA_ROOM_ID, roomId)
                    }
                ctx.startActivity(intent)
            }
            return
        }

        val aid = json.optLong("aid", 0L).takeIf { it > 0L } ?: json.optString("aid", "").toLongOrNull() ?: 0L
        val cid = json.optLong("cid", 0L).takeIf { it > 0L } ?: json.optString("cid", "").toLongOrNull() ?: 0L
        val epId = json.optLong("epid", 0L).takeIf { it > 0L }
            ?: json.optLong("epId", 0L).takeIf { it > 0L }
            ?: json.optString("epid", "").toLongOrNull()
            ?: 0L
        val seasonId = json.optLong("seasonId", 0L).takeIf { it > 0L } ?: 0L
        val bvidRaw = json.optString("bvid", "").trim()
        val bvid = bvidRaw.ifBlank { if (aid > 0L) BiliCastProtocol.avToBv(aid) else "" }
        val seekSec = json.optDouble("seekTs", 0.0).takeIf { it > 0.0 } ?: 0.0

        if (bvid.isBlank() && aid <= 0L && epId <= 0L) {
            AppLog.w(TAG, "Play payload missing media id: $json")
            return
        }

        AppLog.i(TAG, "launching PlayerActivity bvid=$bvid aid=$aid cid=$cid epId=$epId")
        mainHandler.post {
            val intent =
                Intent(ctx, PlayerActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    if (bvid.isNotBlank()) putExtra(PlayerActivity.EXTRA_BVID, bvid)
                    if (aid > 0L) putExtra(PlayerActivity.EXTRA_AID, aid)
                    if (cid > 0L) putExtra(PlayerActivity.EXTRA_CID, cid)
                    if (epId > 0L) putExtra(PlayerActivity.EXTRA_EP_ID, epId)
                    if (seasonId > 0L) putExtra(PlayerActivity.EXTRA_SEASON_ID, seasonId)
                    if (seekSec > 0.0) putExtra(PlayerActivity.EXTRA_START_POSITION_MS, (seekSec * 1000.0).toLong())
                }
            ctx.startActivity(intent)
        }
    }

    private fun currentMediaVolumePercent(): Int {
        val ctx = appContext ?: return 50
        return runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 50
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            ((cur * 100) / max).coerceIn(0, 100)
        }.getOrDefault(50)
    }

    private fun writeHttpResponse(
        output: java.io.OutputStream,
        status: Int,
        reason: String,
        contentType: String,
        body: String,
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header =
            buildString {
                append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
                append("Content-Type: ").append(contentType).append("\r\n")
                append("Content-Length: ").append(bodyBytes.size).append("\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(bodyBytes)
        output.flush()
    }

    private fun buildSsdpResponses(): List<String> {
        val ip = resolveLocalIpv4() ?: return emptyList()
        val uuid = BiliClient.prefs.dlnaCastUuid
        val date = ssdpDateString()
        val targets =
            listOf(
                "upnp:rootdevice",
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "urn:app-bilibili-com:service:NirvanaControl:3",
            )
        return targets.map { st ->
            "HTTP/1.1 200 OK\r\n" +
                "LOCATION: http://$ip:$httpPort/description.xml\r\n" +
                "CACHE-CONTROL: max-age=30\r\n" +
                "SERVER: ${BiliCastProtocol.MOCK_SERVER_NAME}\r\n" +
                "EXT:\r\n" +
                "BOOTID.UPNP.ORG: 1669443520\r\n" +
                "CONFIGID.UPNP.ORG: 10177363\r\n" +
                "USN: uuid:$uuid::$st\r\n" +
                "ST: $st\r\n" +
                "DATE: $date\r\n" +
                "\r\n"
        }
    }

    private fun buildSsdpNotifies(): List<String> {
        val ip = resolveLocalIpv4() ?: return emptyList()
        val uuid = BiliClient.prefs.dlnaCastUuid
        val targets =
            listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "urn:app-bilibili-com:service:NirvanaControl:3",
            )
        return targets.map { nt ->
            "NOTIFY * HTTP/1.1\r\n" +
                "Host: ${BiliCastProtocol.SSDP_HOST}:${BiliCastProtocol.SSDP_PORT}\r\n" +
                "Location: http://$ip:$httpPort/description.xml\r\n" +
                "Cache-Control: max-age=30\r\n" +
                "Server: ${BiliCastProtocol.MOCK_SERVER_NAME}\r\n" +
                "NTS: ssdp:alive\r\n" +
                "USN: uuid:$uuid::$nt\r\n" +
                "NT: $nt\r\n" +
                "\r\n"
        }
    }

    private fun ssdpDateString(): String {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("GMT")
        return fmt.format(Date())
    }

    internal fun resolveLocalIpv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            var fallback: String? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (iface.name.startsWith("wlan") || iface.name.startsWith("eth")) {
                            return ip
                        }
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback
        }.getOrNull()
    }
}
