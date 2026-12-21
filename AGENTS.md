# AGENTS.md

本项目（`MyFaith/blbl`）的协作与发版规范。所有开发、文档维护与版本发布均应遵循以下约定。

## 1. 仓库与分支

- **默认分支 / 开发分支**：`next`（所有日常开发与提交均在 `next` 分支进行）。
- **应用包名**：`applicationId = "blbl.myfaith"`（保留内部源码 `namespace = "blbl.cat3399"` 不动）。
- **默认兜底版本**：`app/build.gradle.kts` 中 `versionName` 默认 `"0.1"`，`versionCode` 默认 `1`；正式发版由 GitHub Actions 动态传入 `-PversionName` 与 `-PversionCode`。

## 2. 独立性与远程地址规范

严禁重新引入原作者（`cat3399`）可控的任何远程地址、社区入口或服务：

- **更新检查源**（`ApkUpdater.kt`）：
  - 更新日志：`https://raw.githubusercontent.com/MyFaith/blbl/next/CHANGELOG.md`
  - Release 下载：`https://github.com/MyFaith/blbl/releases/download/v<版本号>/blbl-android-<版本号>-<debug|release>.apk`
  - Latest 兜底：`https://github.com/MyFaith/blbl/releases/latest/download/blbl-latest-<debug|release>.apk`
- **IjkPlayer 动态内核插件**（`IjkPlayerPlugin.kt` & `.github/workflows/ijkplayer-kernel.yml`）：
  - 全部 4 个架构（`arm64-v8a` / `armeabi-v7a` / `x86_64` / `x86`）自托管于仓库 `plugins/ijkplayer/<abi>/libijkplayer.zip`
  - 下载基址：`https://raw.githubusercontent.com/MyFaith/blbl/next/plugins/ijkplayer`
- **日志上报**（`LogUploadClient.kt`）：保持关闭状态，提示用户使用本地导出日志功能。
- **空降助手（SponsorBlock）**（`AppPrefs.kt`）：
  - 主节点：`https://bsb.prts.cc`
  - 备用节点：`https://bsb.mugendaimewtype.com`
  - 默认开启自动跳过（`playerAutoSkipSegmentsEnabled` 默认 `true`）。
- **QQ 交流群**：已移除，不得加回原作者群号。

## 3. UI 设计与性能规范

- **整体风格**：极简 Apple TV（tvOS）暗色影院风格（纯黑背景 `#000000`、柔和层级 `#141416`、柔白主字 `#F5F5F7`、冷灰次字 `#8E8E93`）。
- **焦点与选中反馈**：
  - **禁止使用白色或蓝色描边圈**（所有按钮、菜单、Tab、卡片统一通过**颜色深浅 / 明暗色阶**区分聚焦与选中态）。
  - **视频与内容卡片**：聚焦时允许使用轻盈的微放大动画（`blbl_card_focus_scale.xml`，`1.06x` GPU transform）+ 柔和底色提亮。
  - **菜单 / Tab / 按钮**：保持无缩放动画（`blbl_focus_scale.xml`），仅切换背景色阶。
- **性能红线**：不使用实时高斯模糊（`RenderEffect` / `BlurMaskFilter`）或重阴影；优先使用纯 XML `<shape>`、色阶差与简洁层级。
- **主题规范**：编译前会自动执行 `:app:checkThemeTokens`，布局 XML 中必须使用 `?attr/...` 主题属性，禁止直接写死受禁的固定色值。

## 4. 发版流程与自动化

发版工作流定义在 `.github/workflows/android-release.yml`：

- **自动触发**：在 GitHub 发布 Release（绑定 tag，如 `v0.3`、`v0.3.1`）后自动触发 `release: types: [published]`。
- **版本号解析**：自动从 tag 名称去掉开头的 `v`/`V` 作为 `VERSION_NAME`，`versionCode` 使用 `${{ github.run_number }}`。
- **上传资产**：构建完成后自动上传至对应 Release（含 `blbl-android-<版本号>-release.apk`、`blbl-latest-release.apk`、`blbl-<版本号>-mapping.txt`）。
- **签名配置**：仓库 Secrets 中已配置 `RELEASE_KEYSTORE_BASE64`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD`，切勿在代码或文档中泄露明文凭据。
- **备选触发**：若遇到 `release` 事件未派发的情况，可通过 `workflow_dispatch` 手动触发：
  ```bash
  gh workflow run android-release.yml --ref next -f version_name=<版本号>
  ```

## 5. 发版同步检查清单（每次发版必做）

### A. 更新 `CHANGELOG.md`
- 在文件顶部新增 `## <版本号>` 章节（标题格式必须匹配 `ApkUpdater.kt` 解析规则，例如 `## 0.3`）。
- 使用简洁、面向用户的语言按模块归类（如 `### 界面与交互`、`### 功能与独立性`、`### 问题修复`），使用 `- ` 列表项。
- 客户端更新弹窗（`ApkUpdateFlow.kt`）内置轻量 Markdown 渲染，支持标题、`- `/`* ` 列表、行内代码 `` `code` `` 与粗体 `**bold**`；避免在更新日志中使用表格、图片或复杂嵌套语法。

### B. 同步检查 `README.md`
- 保持顶部说明本项目基于 `cat3399/blbl` 优化维护，保留更新日志（`./CHANGELOG.md`）与最新 Release 下载快捷入口。
- 如有重大功能/体验升级，同步更新顶部「主要优化」条目及对应的 `CHANGELOG.md#<锚点>` 跳转链接（例如 `0.3` 对应 `./CHANGELOG.md#03`）。
- **禁止在 `README.md` 中写入**：签名 Secrets / Key 名称、GitHub Actions 配置说明、临时更新直链说明或无关吐槽。

### C. 提交、打标签并发布 Release
```bash
# 1. 提交 CHANGELOG.md（及如有变更的 README.md）并推送到 next
git add CHANGELOG.md README.md
git commit -m "docs: add v<版本号> changelog"
git push origin next

# 2. 打标签并推送
git tag -a v<版本号> -m "v<版本号>"
git push origin v<版本号>

# 3. 发布 Release（release notes 与 CHANGELOG.md 对应章节保持一致）
gh release create v<版本号> --repo MyFaith/blbl --target next --title "v<版本号>" --notes "<对应更新内容>"
```

## 6. 本地验证常用命令

```bash
# 编译 Debug 包（含 checkThemeTokens 检查）
./gradlew assembleDebug

# 运行单元测试
./gradlew testDebugUnitTest

# 安装并启动到模拟器
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell monkey -p blbl.myfaith -c android.intent.category.LAUNCHER 1
```
