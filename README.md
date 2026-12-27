# 叶读单词

[下载 Android 6.0+ 测试版](apk/LeafWords.apk?raw=true)

24 个日常词条，支持美式英语系统 TTS（需安装英文语音包）、音标和双语例句。点星号加入生词本。查看释义后选「再练习」或「已掌握」，优先显示尚未掌握的词。自定义词条自动加入队列，改名单词会清除该词的收藏和掌握状态。数据仅保存在本机，卸载会清空记录。

使用 JDK 17、Android SDK 35、Gradle 8.9 执行 `gradle :app:assembleDebug`。每次推送或手动运行 Android APK 工作流后，在 Actions 的 Artifacts 下载 LeafWords 并解压。仓库内 APK 是手动打包的初版快照。各次测试构建的签名可能不同，签名冲突时需要卸载旧版。
