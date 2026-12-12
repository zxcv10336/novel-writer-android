package com.novel.writer;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 新手教程 / 功能索引：首次打开自动展示一次，之后可从「软件设置」随时再进。
 * 结构：三步上手 → 一条完整写作线 → 功能索引（分组逐条）→ Skill 详解（含脚本）
 * → 投稿规则 → 常见问题。全部是当前版本的真实行为，不写没做出来的功能。
 */
public class GuideActivity extends Activity {

    private int CARD;
    private int ACCENT;
    private int TEXT;
    private int SUB;
    private int ON_ACCENT;
    private int LINE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.init(this);
        AppState.load(this);
        applyTheme();
        Theme.applyStatusBar(this);
        AppLog.log(this, AppLog.UI, "打开新手教程 / 功能索引");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0x00000000);
        root.setPadding(0, Theme.statusBarHeight(this), 0, 0);
        setContentView(Theme.shell(this, root));

        root.addView(Theme.pageHeader(this, "使用教程", "从配 Key 到成书，以及 Skill 与自检怎么用", v -> finish()));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(6), dp(16), dp(24));
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ===================== 三步上手 =====================
        box.addView(sectionTitle("三步上手", true));
        addStep(box, "1", "先配 AI，再自检",
                "软件不自带模型，所有写作能力都走你填的第三方接口。进「首页 → AI 设置」，"
                        + "点一家提供商卡片（DeepSeek / 通义 / Kimi / 智谱 / OpenAI 等，共 "
                        + ApiClient.PROVIDERS.length + " 家），填 API Key；模型与地址会自动带入，"
                        + "要改就自己填。填完点这一页的「开始自检」——数据库、网络、AI 真实调用三项全绿，"
                        + "才算配好。没绿之前不要急着写书，否则生成到一半才报错。");
        addStep(box, "2", "开题 → 大纲 → 细纲 → 成书",
                "首页「写书」→ 写一句想法（比如「殡仪馆夜班，死者会说话」）→ AI 给三个创意，选一个 → "
                        + "生成大纲 → 生成细纲 → 逐章成书。每章目标字数默认 1500，在「软件设置 → 章节字数」改。"
                        + "每一步都能改、能重来，不会因为选了就锁死。");
        addStep(box, "3", "装 Skill、定投稿目标",
                "进「AI 设置 → 全局 AI Skill」：内置卡片点一下装上；或者「导入本地 Skill」选 zip 包；"
                        + "也能粘 GitHub 链接。装完对所有页面立即生效。再去「投稿规则」点一个目标平台，"
                        + "它的字数、节奏、禁忌会跟着 Skill 一起进每次请求。");

        // ===================== 一条完整写作线 =====================
        box.addView(sectionTitle("一条完整的写作线", true));
        addPara(box, "很多人卡在「有功能但不知道怎么串」。按下面这条线走一遍，一本书就能出来，"
                + "之后每个环节都可以单独回来改。");

        addFlow(box, "① 定题材", "首页「写书」里选流派（内置 27 个，含「同人衍生流」「综漫同人」），"
                + "或者直接写一句想法让 AI 帮你归类。");
        addFlow(box, "② 出创意", "AI 给三个方向的：核心冲突、主角设定、金手指、卖点、开篇钩子。"
                + "不满意就重出，挑一个最想写的。");
        addFlow(box, "③ 大纲", "粗颗粒的三幕或五幕结构，标出关键转折与高潮位置。"
                + "这一步决定后面会不会写崩，宁可多改几遍。");
        addFlow(box, "④ 细纲", "把大纲拆成一条条事件，每条带「谁、在哪、发生什么、留下什么钩子」。"
                + "深度思考开启时用推理模型写，逻辑更连贯。");
        addFlow(box, "⑤ 成书", "逐章生成。整章生成完会自动跑该 Skill 的质检脚本（gate / check 一类），"
                + "不通过会把问题写进下一轮请求，模型自己改。也可以切成逐句确认，一句一句过。");
        addFlow(box, "⑥ 回改", "「我的作品」里点进任意一本，可以继续写、预览全文、"
                + "单章重写。改完不需要手动保存，退出即落库。");
        addFlow(box, "⑦ 润色与拆分", "整本不满意就进「分段改写」：导入 txt，按句改写，可只改一段，"
                + "进度自动存，下次接着改。");
        addFlow(box, "⑧ 影视化", "写好的书进「文剧工坊」：解析页里点「短剧分镜」出可拍的分镜表，"
                + "点「互动剧」变成一场能点、有画面的故事。导入可以直接从「我的作品」送过去，不用另存 TXT。");

        // ===================== 功能索引 =====================
        box.addView(sectionTitle("功能索引", true));

        box.addView(groupTitle("写作线"));
        addItem(box, "写书", "新建作品 → 开题 → 大纲 → 细纲 → 逐章成书。支持整章生成与逐句确认两种模式，"
                + "生成后自动质检；每章字数目标可调。", "首页 · 创作工具");
        addItem(box, "我的作品", "书架：进度、字数、继续写、预览全文、删除。作品存在本地数据库，不上传任何服务器。",
                "首页 · 创作工具");
        addItem(box, "分段改写", "导入本地小说（TXT，可多选整本，UTF-8 / GBK 自动识别），按句改写并对照原文。"
                + "只改当前这一段也行；进度写到进度目录，换页面不丢。", "首页 · 创作工具");
        addItem(box, "公文助手", "通知、报告、请示、函、总结，可选文种与要素，自动排版，导出 TXT。"
                + "这一路不注入网文平台规则，避免把爽文要求套进公文。", "首页 · 创作工具");
        addItem(box, "写作训练", "AI 出题（可按目标平台出）→ 你写 → 打分点评 → 同义词与提升建议。"
                + "练的是句子和桥段，不是让 AI 替你写。", "首页 · 创作工具");

        box.addView(groupTitle("影视化 · 文剧工坊"));
        addItem(box, "文剧工坊", "书架：导入 TXT（UTF-8/GBK 自动识别）、粘贴一大段正文，或从「我的作品」一键把整本送过来。"
                + "内置示例《雨夜客栈》，装完点开就能看到完整链路。", "首页 · 创作工具 / 文剧工坊");
        addItem(box, "解析", "本地规则引擎，断网也能用：切章节、抽人物（按对白次数排序）、抽地点、"
                + "切场景并识别场景里的时间与出场人物。这部分不花钱，也不上传。", "文剧工坊 → 打开一本书");
        addItem(box, "短剧分镜", "每场固定出大全景、人物中景、对白近景/特写、空镜，镜号、景别、画面、台词、"
                + "时长、视频提示词齐全；「AI 润色画面」按摄影指导口径逐场重写；可导出 Markdown / JSON / 纯文本，"
                + "提示词点一下复制。", "解析页 → 短剧分镜");
        addItem(box, "互动剧", "前八章折成场景主线，配「交谈」「留意细节」支线，末尾三个结局（圆满 / 离别 / 真相）；"
                + "带好感与线索数值、每步自动存档、可从头再来。每个节点都有画面：内置程序化插画，"
                + "填了生图模型就能按提示词出图。", "解析页 → 互动剧");

        box.addView(groupTitle("资料与规则"));
        addItem(box, "小说库 / 拆书", "导入整本小说存本地库；AI 拆人物、剧情线、爽点节奏，出人物图谱与结构报告，"
                + "写作时可以当参考。", "首页 · 创作工具 / 小说库");
        addItem(box, "投稿规则", "内置 " + RuleData.all().length + " 家平台（番茄、起点、书旗、飞卢、七猫、晋江等），"
                + "每家给签约门槛、保底/分成、全勤、福利与禁忌。支持自动更新、AI 更新单家或全部、"
                + "「发现更多平台」联网找新的。选定一个平台后会注入所有 AI 请求。", "首页 · 创作工具");

        box.addView(groupTitle("教练与设置"));
        addItem(box, "AI 对话", "卡文、问设定、聊灵感、让它拆一段文字。顶部有 Skill 快捷条，可以现场装/卸规则，"
                + "对话记录本地保存。", "首页 · 创作工具");
        addItem(box, "AI 设置", "提供商卡片、接口地址、模型、Key、附加请求头、自定义请求体、思考强度；"
                + "下面是「全局 AI Skill」与「Skill 自动化」。这一页还有后台自检（数据库 / 网络 / AI / 小说库）。",
                "首页 · AI 设置");
        addItem(box, "软件设置", "笔名、章节目标字数、写作风格、句长、昼夜模式、主题配色、壁纸、字号、"
                + "操作日志、更新日志、使用教程、「数据备份与恢复」、「版本与更新」与「全功能自检」。", "首页 · 软件设置");
        addItem(box, "全功能自检", "12 组检查：运行环境、数据库读写、存储、网络与 TLS、AI 真实请求、"
                + "规则注入、Skill 自动化、书架数据、日志与反馈、文剧工坊（真跑一遍解析 → 分镜 → 互动剧并校验节点）、"
                + "核心模块加载、更新通道（真请求 GitHub 并核对安装包直链）。出问题直接给原因。",
                "软件设置 → 全功能自检");
        addItem(box, "检查更新", "直接读自己 GitHub 仓库的 Releases，和本机版本比大小。有新版本会显示更新说明、"
                + "体积与发布时间，可一键下载安装；下载完先校验是不是有效 APK、包名对不对，不对就拒绝装。"
                + "启动时每天自动查一次，可在设置里关；也能单独跳过某个版本。",
                "软件设置 → 版本与更新");
        addItem(box, "账号页", "笔名、等级经验、作品数、数据速览、修改密码、切换账号、教程与设置入口。",
                "首页右上角头像");

        // ===================== Skill 详解 =====================
        box.addView(sectionTitle("Skill 详解", true));
        addPara(box, "Skill 就是一段预先写好的写作规矩（例如「不许写不是X而是Y」「每 300 字给一个爽点」）。"
                + "装上之后会被拼到每次 AI 请求的指令最前面，写书、分段改写、公文、训练、拆书、对话全部适用，"
                + "不用一个页面一个页面去开。");

        addFlow(box, "内置 6 个", "直接点卡片安装：去 AI 味、番茄爽点、画面感等，适合先上手。");
        addFlow(box, "导入 zip 包", "「导入本地 Skill」选 zip。整包按入口 SKILL.md 识别："
                + "层级最浅的那个当主技能，更深的 SKILL.md（拆书、红线库）作为子模块并入，"
                + "其余 md/py/json 全部原样落盘到 files/skills/<技能名>/，一个文件都不丢。"
                + "顶层有多个 SKILL.md 才当成合集包拆成多个技能。");
        addFlow(box, "GitHub 导入", "粘仓库链接或 SKILL.md 直链，自动抓取并解析。");
        addFlow(box, "自定义规则", "自己写一段，开关控制是否参与注入。");

        addPara(box, "注入是有预算的：单个技能最多约 1.2 万字，正文过长时保留开头 6000 字 + 后半部分二级标题索引 + 结尾 3000 字，"
                + "所有规则合计上限 1.6 万字。所以别指望塞十个大包还全部生效——常用的开着，其余关掉，"
                + "「全功能自检」第 6 组会告诉你实际注入了多少字、有没有被截断。");

        box.addView(groupTitle("包里的 Python 脚本怎么跑"));
        addPara(box, "技能自带的 .py 由内置 Python 3.10 解释器执行（arm64 设备，无需装任何东西）。"
                + "长按技能 → 文件树 → 带 ▶ 的脚本点一下进运行面板。");
        addFlow(box, "参数自动生成", "面板会读脚本里的 argparse 定义：必填项排最前标红，"
                + "带默认值的显示默认，store_true 做成勾选框，位置参数标成「‹位置参数›」并排在命令最前面。");
        addFlow(box, "命令预览", "填的时候下方实时显示最终命令。缺必填项会写「缺：--root」，"
                + "值填错会标红，跑之前就能看出来，不用先吃一次 usage 报错。");
        addFlow(box, "路径速填", "遇到 --root / --source / --output / --dir / --path 这类参数，"
                + "面板给「拆文库 / 导出目录 / 上次正文 / 样本文本」四个按钮，点一下填真实路径。");
        addFlow(box, "先看 --help", "不确定参数就先点「--help」，输出打在下面的黑色面板里，可复制。");
        addFlow(box, "报错怎么读", "退出码 0 但 stderr 有 usage，通常是参数给错（比如把 --root 填成了值）；"
                + "报 ModuleNotFoundError 是这个脚本要第三方库，手机端没有 pip，只能换纯标准库的版本；"
                + "报 SyntaxError 且提到 类型注解，说明脚本用了比 3.10 更新的语法。");

        box.addView(groupTitle("自动质检：生成完自己查"));
        addPara(box, "「AI 设置 → Skill 自动化」打开后，每次整章生成完成、逐句确认完成、分段改写完成，"
                + "会自动跑名字里带 gate / check / lint / redline / review / validate 的脚本。"
                + "脚本只要一个位置参数又没配过参数时，直接把本轮生成的正文喂进去（比如 gate_check.py）。"
                + "不通过就把结论写进下一轮请求开头，模型看到自己上一轮被挑出的问题再写。"
                + "参数复杂的脚本（要 --root / --source 这种）先在运行面板手工跑一次，参数会被记住。");

        box.addView(groupTitle("技能自检：7 组，一眼看包能不能用"));
        addPara(box, "技能详情里点「自检」：① 运行时与标准库 ② 入口 SKILL.md、子模块、文件清单与参考索引对账 "
                + "③ 每个 .py 能不能读 ④ 依赖扫描（非标准库直接标红）⑤ 每个脚本 --help 试跑 "
                + "⑥ 带位置参数的脚本用样例正文真跑一次 ⑦ 是否启用、注入了多少字、哪几个脚本是自动角色。"
                + "最后给结论行：全部通过 / 可用但有提示 / N 项失败。");

        // ===================== 投稿规则 =====================
        box.addView(sectionTitle("投稿规则怎么用", true));
        addPara(box, "这一页不只是查资料，选中的平台会真的改变 AI 的输出：字数区间、章节节奏、开篇要求、禁忌清单，"
                + "全部随请求下发。所以写番茄和写起点，出来的东西不该一样。");
        addFlow(box, "自动更新", "开关打开后，进入页面会按需刷新；抓回目录导航、动态空页或过短内容会被丢弃，"
                + "回退到内置速查，不会把垃圾当规则。");
        addFlow(box, "AI 更新", "配好 Key 后可以「AI 更新规则」单家或全部，用模型给出当前签约要求，比网页抓取稳。");
        addFlow(box, "发现更多平台", "「发现更多平台 / AI 找更多平台」会去检索不在内置列表里的站，找到后可加进列表。");

        // ===================== 备份与换手机 =====================
        box.addView(sectionTitle("备份与换手机", true));
        addPara(box, "「软件设置 → 数据备份与恢复」把当前所有数据打成一个 zip。"
                + "换手机、重装、清理数据前先备份一次，之后选这个 zip 恢复，进度直接接上。");
        addFlow(box, "备份里有什么", "本地数据库（作品、对话、拆书结果）、全部设置与账号（AI 配置、Key、投稿目标、主题、脚本参数、"
                + "导入的 Skill 与开关）、files/ 下的 Skill 包与素材（头像、壁纸）、外部目录里的拆文库 / 导出 / 文档。");
        addFlow(box, "存到哪", "应用内 backup 目录一份，同时复制到系统「下载/小说写作助手备份」。"
                + "下载目录那份卸载重装也还在，可以直接拷到新手机。");
        addFlow(box, "怎么恢复", "新手机装同一个 APK → 软件设置 → 从备份恢复 → 选 zip → 确认覆盖 → 恢复完点「立即重启」。"
                + "重启是为了让系统重新读一遍设置文件，不重启会看到旧配置。");
        addFlow(box, "会被覆盖什么", "恢复是整体替换：当前作品、对话、设置、Skill 全部换成备份里的。"
                + "所以恢复前，如果当前这台还有想留的东西，先备份一份。");
        addFlow(box, "装完即用①：软件自己生成带数据的安装包", "软件设置 → 生成自带数据的安装包，点一下软件会自己做三件事："
                + "先把当前数据完整备份一份，再把这份备份塞进安装包的 assets/seed/backup.zip，最后用自己的专属密钥重新签名，"
                + "写进「下载」并直接交给系统安装。装到任何手机上，首次启动在登录判断之前就把数据导进去，"
                + "账号、作品、对话、拆书结果、Skill、AI 配置、主题壁纸一起回来，不用选文件、不用重新登录。"
                + "整个过程在手机上完成，不需要电脑。");
        addFlow(box, "装完即用②：下载里有备份", "安装包没带数据也不用手动找文件：新装首次启动、书架为空时，"
                + "软件会去「下载/小说写作助手备份」找最近一份，弹一次「发现之前的备份 · 一键恢复」。"
                + "软件设置里还有「从『下载』里的备份恢复」，可以列最近八份按时间挑。");
        addFlow(box, "专属签名是怎么回事", "APK 必须签名才能装。本软件有一把专属密钥（4096 位 RSA），此后每个版本都用它签，"
                + "软件自己生成的「带数据安装包」也用同一把签，所以装出来的包和正式版本签名一致，能正常覆盖安装、数据不丢。"
                + "密钥内嵌在软件里、只服务本软件自己，不会用于别的东西。");
        addFlow(box, "换了签名要注意什么", "v2.18 及以前用的是构建机的调试签名，与本版本签名不同。"
                + "如果你手机上还装着旧版，直接覆盖会提示「签名不一致 / 应用未安装」——先备份（或生成一次自带数据包），"
                + "卸载旧版，再装新包；新包第一次打开会自动把数据接回来。此后同一把密钥续用，不再有这个问题。");

        // ===================== 常见问题 =====================
        box.addView(sectionTitle("常见问题", true));
        addFaq(box, "生成时提示「未配置第三方 AI」",
                "去 AI 设置填 Key 与地址。软件不做本地兜底，没配就是不能写，这是故意的——避免你以为在写、其实拿到的是模板。");
        addFaq(box, "报 401 / 403",
                "Key 错了或没权限。检查是否复制了多余空格、Key 是否过期、模型名是否这家真有。"
                        + "「全功能自检」第 5 组会直接给出状态码和错误体。");
        addFaq(box, "一直转圈或超时",
                "先看自检第 4 组的 TLS 握手有没有过。过了还超时，多半是模型太慢或地址填错（少 /v1 之类）。"
                        + "把「自定义请求体」清空再试，错误的 JSON 会让服务端直接 400。");
        addFaq(box, "装了 Skill 但感觉没生效",
                "三个地方依次查：卡片开关是否打开；「全功能自检」第 6 组看注入字数是否为 0、有没有「规则总长超限」；"
                        + "技能自检看正文是否被截断。都正常还不像，就把要求写成具体句子（「每段不超过 3 句」），"
                        + "抽象要求模型很容易糊过去。");
        addFaq(box, "脚本报 usage: the following arguments are required",
                "缺必填参数。面板会把缺的项列在命令预览下面；路径类参数直接点「拆文库」这类按钮填。");
        addFaq(box, "脚本报 expected one argument",
                "把参数名当成了值，比如 --root --root。现在面板会拦住这种输入并提示是哪几个参数，填实际路径即可。");
        addFaq(box, "脚本报 ModuleNotFoundError",
                "这个脚本依赖第三方库，手机端没有 pip，跑不了。换成只依赖标准库的版本，或者在电脑上跑完把结果拷回来。");
        addFaq(box, "为什么模拟器 / 旧手机装不上或脚本不能跑",
                "内置 Python 只打了 arm64-v8a，minSdk 24（Android 7.0）。模拟器和其他架构能装但不带解释器，"
                        + "脚本那一步会提示解释器不可用。");
        addFaq(box, "作品会不会丢",
                "全部存在本地数据库（应用私有目录），不上传。换机、清数据前先导出/备份；"
                        + "「分段改写」的进度目录会显示完整路径，可复制。");
        addFaq(box, "字数总是不够",
                "每章目标字数在软件设置里，默认 1500。目标调高后仍短，通常是细纲给的事件太少——"
                        + "回细纲补事件，比让模型「写长点」有效。");
        addFaq(box, "备份里带 API Key 吗",
                "带。它属于 AI 配置的一部分，不带的话换机要重新填。zip 是明文压缩包，别随手发给别人，"
                + "发之前可以在「AI 设置」里清空 Key，恢复后再填。");
        addFaq(box, "恢复后还要重新登录吗",
                "不用。本地账号（含密码哈希）在备份里，恢复后当前账号和作品归属都还在。");
        addFaq(box, "日志在哪",
                "「软件设置 → 操作日志」，分类记录了 UI / AI 请求 / AI 响应 / 错误 / 配置。"
                        + "排错时先看 AI 请求那一栏的完整报文。");

        // ===================== 底部 =====================
        Button go = new Button(this);
        go.setAllCaps(false);
        go.setText("开始使用");
        go.setTextSize(Theme.fs(14));
        go.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        go.setTextColor(0xFFFFFFFF);
        go.setBackground(Theme.grad(this, Theme.R_LG, 0));
        go.setElevation(0);
        go.setStateListAnimator(null);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(Theme.H_BTN));
        glp.topMargin = dp(22);
        box.addView(go, glp);
        go.setOnClickListener(v -> finish());

        TextView again = new TextView(this);
        again.setText("以后可在「软件设置 → 使用教程」随时再看");
        again.setTextSize(Theme.fs(11));
        again.setTextColor(SUB);
        again.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(10);
        box.addView(again, alp);

        Theme.unifyButtons(root);
    }

    /** 一步一条：左侧数字圆点 + 标题 + 说明 */
    private void addStep(LinearLayout box, String no, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.TOP);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(8);
        box.addView(card, clp);

        TextView num = new TextView(this);
        num.setText(no);
        num.setTextSize(Theme.fs(13));
        num.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        num.setTextColor(ON_ACCENT);
        num.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(ACCENT);
        num.setBackground(circle);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(26), dp(26));
        card.addView(num, nlp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colp = new LinearLayout.LayoutParams(0, -2, 1f);
        colp.leftMargin = dp(12);
        card.addView(col, colp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(Theme.fs(13.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(TEXT);
        col.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(Theme.fs(11.5f));
        d.setTextColor(SUB);
        d.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(5);
        col.addView(d, dlp);
    }

    /** 流程一条：小标题 + 说明，左侧一条竖线感的浅卡片 */
    private void addFlow(LinearLayout box, String title, String desc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(11), dp(14), dp(11));
        card.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(6);
        box.addView(card, clp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(Theme.fs(12.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(ACCENT);
        card.addView(t);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(Theme.fs(11.5f));
        d.setTextColor(SUB);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(3);
        card.addView(d, dlp);
    }

    /** 功能条目：名称 + 一句话 + 入口位置 */
    private void addItem(LinearLayout box, String name, String desc, String where) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(8);
        box.addView(card, clp);

        TextView n = new TextView(this);
        n.setText(name);
        n.setTextSize(Theme.fs(13));
        n.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        n.setTextColor(TEXT);
        card.addView(n);

        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(Theme.fs(11.5f));
        d.setTextColor(SUB);
        d.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(4);
        card.addView(d, dlp);

        TextView w = new TextView(this);
        w.setText("入口：" + where);
        w.setTextSize(Theme.fs(10.5f));
        w.setTextColor(ACCENT);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.topMargin = dp(5);
        card.addView(w, wlp);
    }

    /** 纯说明段落 */
    private void addPara(LinearLayout box, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(Theme.fs(11.5f));
        tv.setTextColor(SUB);
        tv.setLineSpacing(dp(4), 1f);
        tv.setPadding(dp(14), dp(12), dp(14), dp(12));
        tv.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        box.addView(tv, lp);
    }

    /** 问答一条 */
    private void addFaq(LinearLayout box, String q, String a) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(rounded(CARD, dp(Theme.R_MD)));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(8);
        box.addView(card, clp);

        TextView qt = new TextView(this);
        qt.setText("Q  " + q);
        qt.setTextSize(Theme.fs(12.5f));
        qt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        qt.setTextColor(TEXT);
        card.addView(qt);

        TextView at = new TextView(this);
        at.setText(a);
        at.setTextSize(Theme.fs(11.5f));
        at.setTextColor(SUB);
        at.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(-1, -2);
        alp2.topMargin = dp(4);
        card.addView(at, alp2);
    }

    private TextView groupTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(Theme.fs(12.5f));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(TEXT);
        t.setAlpha(0.85f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView sectionTitle(String s, boolean major) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(Theme.fs(major ? 16 : 14));
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setTextColor(ACCENT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(20);
        lp.bottomMargin = dp(2);
        t.setLayoutParams(lp);
        return t;
    }

    private void applyTheme() {
        CARD = Theme.card();
        ACCENT = Theme.accent();
        TEXT = Theme.text();
        SUB = Theme.sub();
        ON_ACCENT = Theme.onAccent();
        LINE = Theme.line();
    }

    private GradientDrawable rounded(int fill, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(r);
        return g;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                v * Theme.SPACE, getResources().getDisplayMetrics());
    }
}