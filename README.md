# 小说写作助手 · Novel Writer

一个纯原生安卓写作工具：从一句想法写到一本完稿，再把这本书变成能拍的分镜表和能玩的互动剧。
数据只存在本机，AI 用你自己申请的接口，不注册、不绑定手机号、不偷偷联网。

> 包名 `com.novel.writer` · 纯 Java + 原生 View · 无第三方 SDK · 无广告 · 无埋点

---

## 它做什么

**写书主线**
一句想法 → AI 给三个方向的创意（核心冲突 / 主角 / 金手指 / 卖点 / 开篇钩子）→ 大纲 → 细纲 → 逐章成书。
成书支持整章生成与逐句确认两种模式；写崩了单章重写，世界观、人物、势力、伏笔、分卷随时回补，后续章节带着设定继续写。

**辅助工具**
- 分段改写：导入整本 TXT（UTF-8 / GBK 自动识别），按句改写并对照原文，进度自动保存
- 公文助手：通知 / 报告 / 请示 / 函 / 总结，自动排版导出，不注入网文规则
- 写作训练：AI 出题 → 你写 → 打分点评 → 同义词与提升建议
- 小说库 / 拆书：整本入库，拆人物、剧情线、爽点节奏，出人物图谱与结构报告
- 投稿规则：内置番茄、起点、书旗、飞卢、七猫、晋江等平台的签约门槛、福利与禁忌

**Skill（可导入的写作规则包）**
zip 整包导入：识别入口 `SKILL.md`，把拆书、红线库这类子模块并进来，`references/`、`scripts/` 全部原样落盘。
内置 Python 3.10 运行时，脚本能真的执行；生成完一章可自动跑质检脚本，不通过就把问题写回下一轮请求。
也支持粘 GitHub 链接抓取，或手写一段自定义规则。

**文剧工坊（`com.novel.writer.drama`）**
- 解析：本地规则引擎，断网可用。切章节、按对白频次抽人物、抽地点、切场景并识别时间与出场人物
- 短剧分镜：每场出大全景 / 人物中景 / 对白近景·特写 / 空镜，含镜号、景别、画面、台词、时长、视频提示词；AI 可按摄影指导口径逐场重写；导出 Markdown / JSON / 纯文本
- 互动剧：前八章折成场景主线 + 交谈 / 细节支线 + 三结局，好感与线索数值、每步自动存档；节点画面用内置程序化插画，或按提示词生图
- 可以从「我的作品」直接导入，不用另存文件

**备份与迁移**
- zip 备份 / 恢复：数据库、全部 SharedPreferences、作品、对话、拆书结果、Skill 连脚本一起打包
- 装完一键恢复
- 自带数据的安装包：把当前数据塞进安装包，用软件专属密钥重签，装到第二台手机打开即接上进度（需要自己配置密钥，见下）

**检查更新**
直接读本仓库的 GitHub Releases，和本机版本按点分段比大小；把版本、体积、发布时间和更新说明摊在弹窗里，可一键下载安装（下载后校验文件是有效 APK、包名是 `com.novel.writer`、大小与发布信息一致，不对就拒装），也可只打开下载页。启动时每天静默查一次，可关，可跳过某个版本；接口限流时自动改走发布页重定向，不依赖令牌。

**全功能自检**
设置页 12 组检查，边跑边出结果：运行环境、数据库完整性、存储读写、网络与证书、AI 真实请求、规则注入、Skill 脚本自动化、书架数据、日志通道、文剧工坊（真跑一遍解析→分镜→互动剧并校验节点）、核心模块加载、更新通道（真请求 GitHub 并核对直链）。

---

## 构建

### 环境

| 项 | 版本 |
| --- | --- |
| JDK | 17 |
| Gradle | 8.7（仓库自带 wrapper） |
| Android Gradle Plugin | 8.6.0 |
| compileSdk / targetSdk | 34 |
| minSdk | 24 |
| Chaquopy（内置 Python） | 17.2.0 |
| 构建机 Python | 3.8+（Chaquopy 只用它生成运行时） |

```bash
git clone https://github.com/zxcv10336/novel-writer-android.git
cd novel-writer-android

# 指定 Android SDK（用 Android Studio 打开可跳过，它会自动生成）
echo "sdk.dir=/你的/Android/sdk" > local.properties

# 可选：指定构建机上的 Python
export BUILD_PYTHON=/usr/bin/python3

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

第一次跑 wrapper 会联网下载 Gradle 8.7；Chaquopy 也会在首次构建时准备内置 Python，需要网络。

只打 `arm64-v8a`（内置 Python 体积考虑）。想加别的架构，改 `app/build.gradle` 里的 `abiFilters`，但 Chaquopy 会显著增大包体。

### 签名（可选）

仓库里没有任何私钥。想用固定签名覆盖升级：

```bash
cp keystore.properties.example keystore.properties
# 填 storeFile / storePassword / keyAlias / keyPassword
```

`keystore.properties` 已在 `.gitignore` 里。不配置时，`debug` 构建用系统默认 debug 签名。

### 专属签名与「自带数据的安装包」

这个功能要求应用内能打开一把**自己的** RSA 密钥，用来重签注入了数据的 APK。做法：

1. 生成密钥：
   ```bash
   keytool -genkeypair -v -keystore novel-writer.jks -alias novelwriter \
     -keyalg RSA -keysize 4096 -validity 10950 \
     -storepass 你的口令 -keypass 你的口令 -dname "CN=Your Name, O=YourOrg, C=CN"
   ```
2. 在 `keystore.properties` 里填 `seedKeyPassword=你的口令`（构建期注入为 `BuildConfig.SEED_KEY_PASS`）。
3. 把 jks 做 Base64 再逐字节异或，落到 `app/src/main/assets/seedkey.dat`：
   ```bash
   python3 tools/make_seedkey.py novel-writer.jks app/src/main/assets/seedkey.dat
   ```
4. 重新构建。

没有 `seedkey.dat` 或没填口令时，该功能会提示「本构建未配置专属签名密钥」，其余功能不受影响。

### 发布包与源码的差别

Releases 里发布的 APK 由作者本地用专属密钥构建，**内含 `assets/seedkey.dat`**，所以装官方包就能直接使用「自带数据的安装包」。源码仓库不包含这个文件，照源码自己构建出来的是无密钥版本，该功能会提示未配置。

需要知道的取舍：密钥放在 APK 里就能被提取，拿到它的人可以伪造出与本软件同签名的安装包。这是「不联网就能自己重签安装包」的代价；只从本仓库下载安装包更稳妥。

> 签名实现是自己写的 APK Signature Scheme v2（`com.novel.writer.sign.ApkSigner`），不依赖 apksigner。
> 换密钥意味着换签名，新旧包不能互相覆盖安装。

---

## 目录结构

```
app/src/main/java/com/novel/writer/
├── MainActivity.java          首页与创作入口
├── SettingsActivity.java      AI 接口、提供商、Skill 管理
├── PrefsActivity.java         软件设置、备份、自检、检查更新、更新日志
├── Generator.java             开题 / 大纲 / 细纲 / 成书 的提示词与解析
├── RewriteActivity.java       分段改写
├── DocActivity.java           公文助手
├── TrainActivity.java         写作训练
├── LibraryActivity.java       小说库
├── AnalysisActivity.java      拆书与人物图谱
├── RulesActivity.java         投稿规则
├── ChatActivity.java          AI 对话
├── SkillLibrary.java          Skill 导入、解析、注入
├── SkillPipeline.java         质检脚本自动运行
├── PythonBridge.java          内置 Python 调用
├── Backup.java                zip 备份 / 恢复
├── SeedApk.java               自带数据的安装包
├── SelfCheck.java             全功能自检
├── UpdateChecker.java         检查更新（GitHub Releases / 下载 / 校验 / 安装）
├── sign/ApkSigner.java        APK Signature Scheme v2 实现
└── drama/                     文剧工坊
    ├── TextEngine.java        编码识别 + 章节切分
    ├── DramaAnalyzer.java     人物 / 地点 / 场景 / 对白抽取
    ├── DramaGen.java          分镜生成与 Markdown 导出
    ├── GameGen.java           互动剧节点图与三结局
    ├── SceneArtView.java      程序化场景插画
    ├── DramaAI.java           润色 / 支线改写 / 文生图
    └── DramaStore.java        书架 / 存档 / 配图 / 剧本缓存
```

---

## 数据与隐私

- 作品、对话、拆书结果存在应用私有目录的 SQLite 与 JSON 中；卸载即删除，没有云端副本。
- 唯一的外发流量是你在设置里配的 AI 接口：请求直接发给你填的地址，不经过任何中转服务器。
- 不采集设备信息，不埋点，不做崩溃上报。
- 日志写在 `Android/data/com.novel.writer/files/logs`，只在本机。

## 已知限制

- 仅 Android，且只打包 `arm64-v8a`。
- 需要自备 AI 接口与 Key；不配也能用本地规则那部分（解析、分镜、互动剧、导出、编辑），但生成类功能不可用。
- 没有云同步与多人协作，迁移靠备份包。
- 内置 Python 不带 pip，第三方库需要随 Skill 一起打包。
- 界面按手机竖屏设计，平板可用但没有专门适配。

## 许可

[MIT](LICENSE)。用、改、商用都可以，保留版权声明即可。

## 版本与下载

每个版本都有独立的 Release 和可安装的 APK，完整阶梯见 [VERSIONS.md](VERSIONS.md)。
最新版：<https://github.com/zxcv10336/novel-writer-android/releases/latest>

仓库里是 v2.22 的源码；v1.97 之前的安装包已不存在，无法补档。

## 反馈

提 Issue：<https://github.com/zxcv10336/novel-writer-android/issues>
说清机型、Android 版本、软件版本、复现步骤；涉及 AI 的附报错文案，不要贴 Key。