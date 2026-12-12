# 版本记录

每一个版本都是一个 GitHub Release，附带可直接安装的 APK。
最新版见 [Releases](https://github.com/zxcv10336/novel-writer-android/releases/latest)。

## 关于早期的版本

v1.97 之前的安装包（v1.0 – v1.96）在这台机器上已经不存在了，无法补档，所以版本阶梯从 v1.97 开始。
v1.67 – v1.96 的更新说明仍保留在软件内「软件设置 → 更新日志」里，可以对照查看当时改了什么。

## 关于签名

- **v1.97 – v2.18**：调试密钥签名，这几版之间可以互相覆盖。
- **v2.19 起**：换成专属密钥（`CN=Novel Writer Personal`），与早期版本签名不同，跨这条线要卸载重装。
- **v2.19 – v2.21** 是重新签过的公开构建：移除了内嵌的专属签名密钥，这几版的「自带数据的安装包」不可用。
- **v2.22 起**，Release 附带的 APK 重新内嵌专属密钥（`assets/seedkey.dat`），「自带数据的安装包」可用；源码仓库始终不包含该文件。

## 版本阶梯

| 版本 | versionCode | 体积 | 说明 | 安装包 |
| --- | --- | --- | --- | --- |
| v2.22 | 123 | 17.22 MB | 含内嵌密钥（自带数据包可用）· 精简更新卡片 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.22) |
| v2.21 | 122 | 17.21 MB | 公开构建（无内嵌密钥）· 新增检查更新 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.21) |
| v2.20 | 121 | 17.20 MB | 公开构建（无内嵌密钥） | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.20) |
| v2.19 | 120 | 17.14 MB | 公开构建（无内嵌密钥） | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.19) |
| v2.18 | 119 | 17.12 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.18) |
| v2.17 | 118 | 17.10 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.17) |
| v2.16 | 117 | 17.10 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.16) |
| v2.15 | 116 | 17.09 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.15) |
| v2.14 | 115 | 17.09 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.14) |
| v2.13 | 114 | 17.07 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.13) |
| v2.12 | 113 | 17.07 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.12) |
| v2.11 | 112 | 14.08 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.11) |
| v2.10 | 111 | 14.06 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.10) |
| v2.09 | 110 | 14.06 MB | 含内置 Python | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.09) |
| v2.08 | 109 | 424 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.08) |
| v2.07 | 108 | 418 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.07) |
| v2.06 | 107 | 413 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.06) |
| v2.05 | 106 | 410 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.05) |
| v2.04 | 105 | 407 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.04) |
| v2.03 | 104 | 405 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.03) |
| v2.02 | 103 | 399 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.02) |
| v2.01 | 102 | 392 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.01) |
| v2.00 | 101 | 391 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v2.00) |
| v1.99 | 100 | 381 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v1.99) |
| v1.98 | 99 | 374 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v1.98) |
| v1.97 | 98 | 355 KB | 早期轻量版 | [下载](https://github.com/zxcv10336/novel-writer-android/releases/tag/v1.97) |
