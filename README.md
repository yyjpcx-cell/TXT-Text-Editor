# TXT 文本编辑器

轻量级 Android TXT 文本编辑器，支持 UTF-8 中文文本。

## 功能
- 新建、打开、编辑、保存 TXT 文件
- 另存为（Android 系统文件选择器）
- 文本查找
- 显示字符数与行数
- 编辑未保存提醒
- 自动恢复上次未保存的编辑内容（应用本地草稿）

## 构建 APK
仓库的 GitHub Actions 会在推送代码后自动构建 Debug APK。

也可以在 Actions 页面下载 `TXT-Text-Editor-debug` 工件。

## 技术
- Java / Android SDK
- 最低 Android 6.0（API 23）
- 使用 Storage Access Framework 访问文件，不申请存储权限
