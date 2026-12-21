# AGENTS.md

本项目（`MyFaith/blbl`）的版本发布与说明文档规范。

## 1. 发布分支与版本号

- 默认与发布分支：`next`（所有发版均基于 `next` 分支）。
- 正式发版使用 GitHub Release 自动触发构建（`.github/workflows/android-release.yml`）：
  - 发布绑定 tag 的 Release（例如 `v0.3`、`v0.3.1`）后会自动触发 `release: types: [published]`。
  - 工作流自动去掉 tag 开头的 `v`/`V` 作为 `versionName`，`versionCode` 使用 GitHub Actions 自增的 `${{ github.run_number }}`。
  - 构建完成后自动将以下资产上传到对应 Release：`blbl-android-<版本号>-release.apk`、`blbl-latest-release.apk`、`blbl-<版本号>-mapping.txt`。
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
