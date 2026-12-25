package blbl.cat3399.feature.cast

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONObject

/**
 * Bilibili "哔哩必连" (NVA/1.0) protocol framing, UPnP XML templates, and AV->BV converter.
 */
internal object BiliCastProtocol {
    const val SSDP_HOST = "239.255.255.250"
    const val SSDP_PORT = 1900
    const val DEFAULT_HTTP_PORT = 9958
    const val FRIENDLY_NAME = "blbl 小电视"
    const val MOCK_SERVER_NAME = "Linux/3.0.0, UPnP/1.0, Platinum/1.0.5.13"

    fun buildDescriptionXml(uuid: String): String =
        """
        <root xmlns:dlna="urn:schemas-dlna-org:device-1-0" xmlns="urn:schemas-upnp-org:device-1-0">
        <specVersion>
          <major>1</major>
          <minor>0</minor>
        </specVersion>
        <device>
          <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
          <UDN>uuid:$uuid</UDN>
          <friendlyName>$FRIENDLY_NAME</friendlyName>
          <manufacturer>Bilibili Inc.</manufacturer>
          <manufacturerURL>https://bilibili.com/</manufacturerURL>
          <modelDescription>云视听小电视</modelDescription>
          <modelName>BRAVIA 4K 2015</modelName>
          <modelNumber>1024</modelNumber>
          <modelURL>https://app.bilibili.com/</modelURL>
          <serialNumber>1024</serialNumber>
          <X_brandName>ATV</X_brandName>
          <hostVersion>25</hostVersion>
          <ottVersion>105500</ottVersion>
          <channelName>master</channelName>
          <capability>255</capability>
          <dlna:X_DLNADOC xmlns:dlna="urn:schemas-dlna-org:device-1-0">DMR-1.50</dlna:X_DLNADOC>
          <dlna:X_DLNACAP xmlns:dlna="urn:schemas-dlna-org:device-1-0">playcontainer-1-0</dlna:X_DLNACAP>
          <serviceList>
          <service>
            <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
            <serviceId>urn:upnp-org:serviceId:AVTransport</serviceId>
            <controlURL>AVTransport/action</controlURL>
            <eventSubURL>AVTransport/event</eventSubURL>
            <SCPDURL>dlna/AVTransport.xml</SCPDURL>
          </service>
          <service>
            <serviceType>urn:app-bilibili-com:service:NirvanaControl:3</serviceType>
            <serviceId>urn:app-bilibili-com:serviceId:NirvanaControl</serviceId>
            <controlURL>NirvanaControl/action</controlURL>
            <eventSubURL>NirvanaControl/event</eventSubURL>
            <SCPDURL>dlna/NirvanaControl.xml</SCPDURL>
          </service>
          </serviceList>
        </device>
        </root>
        """.trimIndent()

    val nirvanaControlXml: String =
        """
        <actionList>
        <action>
        <name>GetAppInfo</name>
        <argumentList></argumentList>
        </action>
        </actionList>
        """.trimIndent()

    val avTransportScpdXml: String =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <scpd xmlns="urn:schemas-upnp-org:service-1-0">
          <specVersion>
            <major>1</major>
            <minor>0</minor>
          </specVersion>
          <actionList>
            <action>
              <name>SetAVTransportURI</name>
              <argumentList>
                <argument>
                  <name>InstanceID</name>
                  <direction>in</direction>
                  <relatedStateVariable>A_ARG_TYPE_InstanceID</relatedStateVariable>
                </argument>
                <argument>
                  <name>CurrentURI</name>
                  <direction>in</direction>
                  <relatedStateVariable>AVTransportURI</relatedStateVariable>
                </argument>
                <argument>
                  <name>CurrentURIMetaData</name>
                  <direction>in</direction>
                  <relatedStateVariable>AVTransportURIMetaData</relatedStateVariable>
                </argument>
              </argumentList>
            </action>
            <action>
              <name>Play</name>
              <argumentList>
                <argument>
                  <name>InstanceID</name>
                  <direction>in</direction>
                  <relatedStateVariable>A_ARG_TYPE_InstanceID</relatedStateVariable>
                </argument>
                <argument>
                  <name>Speed</name>
                  <direction>in</direction>
                  <relatedStateVariable>TransportPlaySpeed</relatedStateVariable>
                </argument>
              </argumentList>
            </action>
            <action>
              <name>Pause</name>
              <argumentList>
                <argument>
                  <name>InstanceID</name>
                  <direction>in</direction>
                  <relatedStateVariable>A_ARG_TYPE_InstanceID</relatedStateVariable>
                </argument>
              </argumentList>
            </action>
            <action>
              <name>Stop</name>
              <argumentList>
                <argument>
                  <name>InstanceID</name>
                  <direction>in</direction>
                  <relatedStateVariable>A_ARG_TYPE_InstanceID</relatedStateVariable>
                </argument>
              </argumentList>
            </action>
          </actionList>
          <serviceStateTable>
            <stateVariable sendEvents="no">
              <name>A_ARG_TYPE_InstanceID</name>
              <dataType>ui4</dataType>
            </stateVariable>
            <stateVariable sendEvents="no">
              <name>AVTransportURI</name>
              <dataType>string</dataType>
            </stateVariable>
            <stateVariable sendEvents="no">
              <name>AVTransportURIMetaData</name>
              <dataType>string</dataType>
            </stateVariable>
            <stateVariable sendEvents="no">
              <name>TransportPlaySpeed</name>
              <dataType>string</dataType>
            </stateVariable>
          </serviceStateTable>
        </scpd>
        """.trimIndent()

    // Bilibili official AV -> BV conversion algorithm.
    private const val BV_XOR = 23442827791579L
    private const val BV_MASK = 2251799813685247L
    private const val BV_MAX_AID = 1L shl 51
    private const val BV_ALPHABET = "FcwAPNKTMug3GV5Lj7EJnHpWsx4tb8haYeviqBz6rkCy12mUSDQX9RdoZf"

    fun avToBv(aid: Long): String {
        if (aid <= 0L) return ""
        val bytes = charArrayOf('B', 'V', '1', '0', '0', '0', '0', '0', '0', '0', '0', '0')
        var bvIndex = bytes.size - 1
        var tmp = (BV_MAX_AID or aid) xor BV_XOR
        while (tmp > 0L && bvIndex >= 3) {
            bytes[bvIndex] = BV_ALPHABET[(tmp % 58L).toInt()]
            tmp /= 58L
            bvIndex--
        }
        fun swap(i: Int, j: Int) {
            val t = bytes[i]
            bytes[i] = bytes[j]
            bytes[j] = t
        }
        swap(3, 9)
        swap(4, 7)
        return String(bytes)
    }
}

internal data class NvaFrame(
    val isCommand: Boolean,
    val paramCount: Int,
    val version: Int,
    val command: String = "",
    val action: String = "",
    val body: String = "",
)

internal class NvaSession(
    private val input: DataInputStream,
    private val output: OutputStream,
    private val closeFn: () -> Unit,
) {
    @Volatile
    private var currentVersion: Int = 1
    private val writeLock = Any()

    fun readFrame(): NvaFrame {
        val fst = input.readUnsignedByte()
        val isCommand = fst == 0xe0
        val paramCount = input.readUnsignedByte()
        val version = input.readInt() // big-endian 4 bytes
        currentVersion = version

        if (paramCount == 0) {
            return NvaFrame(isCommand = isCommand, paramCount = 0, version = version)
        }

        // Skip 0x01 marker byte
        input.readUnsignedByte()
        val cmdLen = input.readUnsignedByte()
        val cmdBytes = ByteArray(cmdLen)
        input.readFully(cmdBytes)
        val command = String(cmdBytes, Charsets.UTF_8)

        if (!isCommand || paramCount == 1) {
            return NvaFrame(isCommand = isCommand, paramCount = paramCount, version = version, command = command)
        }

        val actionLen = input.readUnsignedByte()
        val actionBytes = ByteArray(actionLen)
        input.readFully(actionBytes)
        val action = String(actionBytes, Charsets.UTF_8)

        var body = ""
        if (paramCount >= 3) {
            val bodyLen = input.readInt()
            if (bodyLen < 0 || bodyLen > 1024 * 1024) {
                throw EOFException("Invalid NVA body length: $bodyLen")
            }
            if (bodyLen > 0) {
                val bodyBytes = ByteArray(bodyLen)
                input.readFully(bodyBytes)
                body = String(bodyBytes, Charsets.UTF_8)
            }
        }

        return NvaFrame(
            isCommand = isCommand,
            paramCount = paramCount,
            version = version,
            command = command,
            action = action,
            body = body,
        )
    }

    fun sendEmpty() {
        val buf = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
        synchronized(writeLock) {
            currentVersion += 1
            buf.put(0xc0.toByte())
            buf.put(0x00.toByte())
            buf.putInt(currentVersion)
            runCatching {
                output.write(buf.array())
                output.flush()
            }
        }
    }

    fun sendReply(content: JSONObject) {
        val payload = content.toString().toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(10 + payload.size).order(ByteOrder.BIG_ENDIAN)
        synchronized(writeLock) {
            currentVersion += 1
            buf.put(0xc0.toByte())
            buf.put(0x01.toByte())
            buf.putInt(currentVersion)
            buf.putInt(payload.size)
            buf.put(payload)
            runCatching {
                output.write(buf.array())
                output.flush()
            }
        }
    }

    fun sendCommand(action: String, content: JSONObject) {
        val cmdBytes = "Command".toByteArray(Charsets.US_ASCII)
        val actionBytes = action.toByteArray(Charsets.US_ASCII)
        val payload = content.toString().toByteArray(Charsets.UTF_8)
        val buf = ByteBuffer.allocate(6 + 1 + 1 + cmdBytes.size + 1 + actionBytes.size + 4 + payload.size)
            .order(ByteOrder.BIG_ENDIAN)
        synchronized(writeLock) {
            currentVersion += 1
            buf.put(0xe0.toByte())
            buf.put(0x03.toByte())
            buf.putInt(currentVersion)
            buf.put(0x01.toByte())
            buf.put(cmdBytes.size.toByte())
            buf.put(cmdBytes)
            buf.put(actionBytes.size.toByte())
            buf.put(actionBytes)
            buf.putInt(payload.size)
            buf.put(payload)
            runCatching {
                output.write(buf.array())
                output.flush()
            }
        }
    }

    fun close() {
        runCatching { closeFn() }
    }
}

internal fun readHttpHeaderBlock(input: BufferedInputStream): String? {
    val sb = StringBuilder()
    var prev3 = 0
    var prev2 = 0
    var prev1 = 0
    while (sb.length < 16_384) {
        val b = input.read()
        if (b == -1) return if (sb.isEmpty()) null else sb.toString()
        sb.append(b.toChar())
        if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
            return sb.toString()
        }
        prev3 = prev2
        prev2 = prev1
        prev1 = b
    }
    return sb.toString()
}
