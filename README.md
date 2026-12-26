# blbl-android

> 本项目基于 [cat3399/blbl](https://github.com/cat3399/blbl) 持续优化与维护，是一个支持触摸、遥控及安卓 5 的第三方哔哩哔哩客户端，适用于平板、TV、车机等设备。
>
> **快捷入口**：[查看完整更新日志与优化内容](./CHANGELOG.md) · [下载最新版本](https://github.com/MyFaith/blbl/releases/latest)

### 主要优化

- 纯净深炭灰背景 + 极简 Apple TV（tvOS）风格圆角矩形主导航与左对齐分段二级菜单，全应用统一三态纯白聚焦反色视觉
- 新增 **稍后再看接力播放**（手机点「稍后再看」，大屏右下角 5 秒卡片提醒立即播放，退出自动清理）、高能进度条、「合集/分P优先」播放模式与「调试模式」性能浮层
- 视频卡片支持常态底色、聚焦提亮放大、焦点封面微推镜与慢速玻璃掠光、长标题停留跑马灯与 UP 主圆形头像
- 深度优化翻页与切页流畅度（关闭整屏滑动动画、图片降采样与并发控制、扩大缓存）
- 统一三点波浪跳动加载动画，播放页提示改为底部居中无描边圆角胶囊
- 新增视频章节（看点）进度条刻度、右下角可点击章节名（快进条同步联动）、UP 主主页与评论区 IP 属地显示，空降跳过支持提前 3 秒倒计时提醒与 5 秒撤销提示
- 自托管全部架构的 IjkPlayer 动态内核插件，独立于原项目服务器
- 更多细节请查看：[CHANGELOG.md（0.3.2 更新记录）](./CHANGELOG.md#032)


## 界面预览

**推荐页**
![推荐页](./example-pic/推荐页.png)

**分类页**
![分类页](./example-pic/分类页.png)

**动态页**
![动态页](./example-pic/动态页.png)

**直播页**
![直播页](./example-pic/直播页.png)

**我的页**
![我的页](./example-pic/我的页.png)

**搜索页**
![搜索页](./example-pic/搜索页.png)

**追番**
![追番](./example-pic/追番.png)

**视频播放页**
![视频播放页](./example-pic/视频播放页.png)

## 功能概览

- 侧边栏导航：搜索 / 推荐 / 分类 / 动态 / 直播 / 我的
- 扫码登录入口
- 视频播放：Media3(ExoPlayer)，支持分辨率/编码/倍速/字幕/弹幕等设置
- 设置页：播放与弹幕偏好等

## 技术栈

- Kotlin + AndroidX + ViewBinding
- Media3(ExoPlayer)/[Ijkplayer](https://github.com/cat3399/ijkplayer)
- OkHttp
- Protobuf-lite
- Material / RecyclerView / ViewPager2

## 构建

环境要求：JDK 17，Android SDK（compileSdk 36）。

调试包：

```
./gradlew assembleDebug
```

发布包（已开启 R8 混淆 + 资源压缩）：

```
./gradlew assembleRelease
```

可选版本参数（本地或 CI）：

```
./gradlew assembleRelease -PversionName=0.1.1 -PversionCode=2
```

## 感谢

- https://github.com/SocialSisterYi/bilibili-API-collect B站API收集整理
- https://github.com/xiaye13579/BBLL 优秀的页面设计和操作逻辑，本项目绝大部分页面和操作逻辑都是抄袭BBLL🥰
- https://github.com/bggRGjQaUbCoE/PiliPlus 部分关键功能参考了Piliplus的逻辑
- https://github.com/debugly/ijkplayer 感谢debugly大佬移植的ijkplayer
- 开源第三方B站客户端
- 群友们的详细测试与反馈

## 免责声明

> 不得利用本项目进行任何非法活动。 不得干扰B站的正常运营。 不得传播恶意软件或病毒。 此外，为降低法律风险

1. 🚫禁止在官方平台（b站）及官方账号区域（如b站微博评论区）宣传本项目
2. 🚫禁止在微信公众号平台宣传本项目
3. 🚫禁止利用本项目牟利，本项目无任何盈利行为，第三方盈利与本项目无关
