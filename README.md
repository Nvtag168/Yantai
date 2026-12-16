# 砚台 · 写作

> 先把半句话记下来。

从通知栏打开速记，留住刚想到的一句话。等它长成一篇稿子，再听一遍朗读，找出过长的句子和反复出现的词。

v1.4.9.0 · versionCode 195 · `com.ren.yantai` · Android 8.0 及以上

## 日常使用

- **速记**可在应用内记录，也支持通知、快捷设置磁贴、悬浮球和摇一摇。悬浮入口需要相应权限。
- **素材**管理句子和待读内容，可将选中的句子拼成一组存入速记。
- **打磨**提供朗读、句长分析和重复用词检查。
- **引文**记录引用内容和出处。素材与引文支持按需从微信读书导入划线和笔记。
- **我的**展示写作统计，提供手势、列表、撤销时长等设置。

## 本地数据

速记、句子等内容保存在应用私有目录的 JSON 文件中。微信读书连接信息在本机填写。换签卸载前请另存需要保留的文字，应用内的回收站和文件副本会一并删除。

如果速记提示未保存，请保留当前输入并检查存储空间。已有文件无法正常读取时，应用会停止覆盖该文件。

## 构建与测试

使用 JDK 17、Android SDK 36 和仓库内的 Gradle Wrapper。配置 ANDROID_HOME 或在本机 local.properties 中指定 SDK 路径。

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleRelease
```

Windows 可用 `./gradlew.bat`。Debug 使用开发机调试签名。Release 默认生成未签名 APK。Windows 发布脚本 `./build.ps1` 使用 Build Tools 36.0.0，需配置 ANDROID_HOME 和指向仓库外目录的 ANDROID_SIGNING_DIR。脚本读取 `yantai.p12`（别名 release）和 `yantai.pass`，签名、验签后将 APK 和 SHA-256 校验值写入 release 目录。

本版起使用独立发布签名，无法直接覆盖旧签名版。卸载会清除本地数据。后续更新请使用同一发布签名。

---

灰风停的 Android 工具箱　[白驹](https://github.com/Nvtag168/Baiju) · **砚台** · [攻玉](https://github.com/Nvtag168/Gongyu) · [起居](https://github.com/Nvtag168/Qiju) · [度衡](https://github.com/Nvtag168/Duheng)
