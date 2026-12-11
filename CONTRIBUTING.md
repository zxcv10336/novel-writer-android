# 参与贡献

感谢愿意花时间。这个项目是按「一个人天天用来写书」的标准做的，所以改动会按下面的偏好衡量。

## 提交之前

1. 用 Android Studio 或命令行跑通构建：
   ```bash
   ./gradlew assembleDebug
   ```
2. 改动涉及生成逻辑（`app/src/main/java/com/novel/writer/drama/`、`Generator.java`、`ChapterSplitter.java`）时，说明你是怎么验证的：用了什么文本、期望输出、实际输出。
3. 界面改动请附一张截图，并说明在深色/浅色两种主题下都看过。

## 代码约定

- 纯 Java + 原生 View，不引入 Compose、RecyclerView 以外的大型依赖，不引入需要联网的 SDK。
- 所有文案用中文，按钮统一走 `Theme.btnAccent` / `Theme.btnGhost`，卡片用 `Theme.card` 系列，不要自己写一套颜色。
- 新增页面继承 `Activity`，外壳用 `Theme.shell` 包一层，状态栏用 `Theme.applyStatusBar`。
- 不把任何密钥、令牌、个人邮箱、私有接口地址写进源码；需要配置的东西走 `keystore.properties` 或设置页。
- 新增文件请带一两句注释说明「这里在做什么」，不用写废话注释。

## 不要提的东西

- 采集用户数据、埋点、崩溃上报后台上传。
- 改变「数据只存在本机」这一点的任何设计。
- 为某个平台做定向导流或广告。

## 报问题

提 Issue 时说清：机型、Android 版本、软件版本、复现步骤、期望结果、实际结果；涉及 AI 的，附上报错文案（不要贴 Key）。
