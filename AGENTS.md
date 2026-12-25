# AGENTS.md

本项目（`MyFaith/blbl`）的版本发布与说明文档规范。

## 1. 发布分支与版本号

- 默认与发布分支：`next`（所有发版均基于 `next` 分支）。
- 正式发版使用 GitHub Release 自动触发构建（`.github/workflows/android-release.yml`）：
  - 发布绑定 tag 的 Release（例如 `v0.3`、`v0.3.1`）后会自动触发 `release: types: [published]`。
  - 工作流自动去掉 tag 开头的 `v`/`V` 作为 `versionName`，`versionCode` 使用 GitHub Actions 自增的 `${{ github.run_number }}`。
  - 构建完成后自动将唯一安装包上传到对应 Release：`blbl-android-<版本号>-release.apk`（不上传 `latest` 副本与 `mapping.txt`）。
- 若遇 `release` 事件未派发，可手动补发：
  ```bash
  gh workflow run android-release.yml --ref next -f version_name=<版本号>
  ```

## 2. 发版时必须同步更新的文档

### `CHANGELOG.md`（发版说明 / 更新内容）
- 在文件顶部新增 `## <版本号>` 章节（标题格式必须匹配更新检查解析规则，如 `## 0.3`）。
- 面向最终用户使用简洁、通俗的中文，按模块归类（如 `### 界面与交互`、`### 功能优化`、`### 问题修复`），使用 `- ` 列表项。
- 客户端更新弹窗内置轻量 Markdown 渲染，支持标题、`- `/`* ` 列表、行内代码 `` `code` `` 与粗体 `**bold**`；避免使用表格、图片或复杂嵌套语法。

### `README.md`
- 保持顶部说明本项目基于 `cat3399/blbl` 优化维护，保留更新日志（`./CHANGELOG.md`）与最新 Release 下载链接。
- 每次发版如有新增优化或重要改动，同步更新顶部「主要优化」条目及对应的 `CHANGELOG.md#<锚点>` 跳转链接（例如 `0.3` 对应 `./CHANGELOG.md#03`）。
- **禁止在 `README.md` 中写入**：签名 Secrets / Key 名称、GitHub Actions 配置说明、临时更新直链说明等非面向用户的内容。

## 3. 发版执行步骤

```bash
# 1. 提交 CHANGELOG.md（及有更新的 README.md）并推送到 next
git add CHANGELOG.md README.md
git commit -m "docs: add v<版本号> changelog"
git push origin next

# 2. 创建并推送版本标签
git tag -a v<版本号> -m "v<版本号>"
git push origin v<版本号>

# 3. 发布 GitHub Release（notes 与 CHANGELOG.md 对应章节保持一致）
gh release create v<版本号> --repo MyFaith/blbl --target next --title "v<版本号>" --notes "<对应更新内容>"
```

## 4. UI 视觉与菜单 / Tab 交互规范

### 通用三态规范（全应用 Tab、菜单、卡片、按钮、图标均须遵守）
1. **聚焦 / 激活且有焦点**：纯白或偏白实心底（`#FFFFFF` / `#F2F2F7`）+ 深黑色文字与图标（`#111113`），副文字深灰（`#484850`）。全屏只保留当前唯一纯白焦点，一眼锁定。
2. **激活但焦点不在**：柔和灰色底（`#33FFFFFF` / `#38FFFFFF`，叠在视频画面上的胶囊用高不透明度亮灰 `#EB484852` 防止透底）+ 纯白文字与图标（`#FFFFFF` / `#F5F5F7`）。
3. **未选中状态**：透明或深炭灰底（`#26262A` / `#16FFFFFF`）+ 浅灰文字与图标（`#A1A1A6` / `#B4B4BC`）。
- 禁止在代码中用静态 `setCardBackgroundColor`、`setTextColor` 或 `ColorStateList.valueOf(...)` 覆盖聚焦反色逻辑；`MaterialCardView` 统一设置 `app:rippleColor="@android:color/transparent"` 避免默认灰蒙层。

### 圆角、排版与动效规范
- **统一圆角矩形**：一级菜单、顶栏图标按钮、二级菜单滑块、设置项、卡片与按钮统一采用圆角矩形（`11dp`～`12dp`，二级菜单外框底座 `14dp`），不使用全圆胶囊（`999dp`）。
- **动态页左侧关注栏**：左右铺满、上下零间距整行排布（子项无外边距、无独立圆角，由外层卡片圆角自然裁剪），不显示左侧竖线指示条。
- **设置项聚焦放大**：设置页左右栏与播放页设置面板在聚焦时轻微平滑放大整行（`@animator/blbl_setting_focus_scale`），类似 Apple TV。

### Tab 与侧边菜单切换规范
- 设置项 **「标签页随焦点切换」**（`tabSwitchFollowsFocus`，默认开启）必须统一同时控制：**顶部一级菜单、各页面二级 Tab（含搜索结果页）、设置页左侧分类栏、动态页左侧关注列表**。
- 开启时移动焦点即自动切换（无需按确认键），关闭时按确认键后再切换；更新选中态时采用局部刷新（payload），避免丢失焦点。
