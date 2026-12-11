package com.novel.writer;

/**
 * 网文平台投稿规则的离线兜底数据 + 官方来源链接。
 * 页面主体展示本类内置的结构化规则（签约门槛、字数、全勤、分成、注意事项）；
 * 后台抓取官网规则页做实时核对，抓回目录导航或动态空页时自动丢弃、回退内置内容。
 * 内置摘要依据各平台官方帮助中心 / 福利页 2025–2026 现行规则整理，金额与档位会调整，具体以官网当期公示为准。
 */
public final class RuleData {

    private RuleData() {}

    /** 一个规则小节：小标题 + 正文 */
    public static class Section {
        public final String title;
        public final String body;
        public Section(String title, String body) { this.title = title; this.body = body; }
    }

    /** 一条官方规则来源：标题 + 网址 */
    public static class Source {
        public final String title;
        public final String url;
        public Source(String title, String url) { this.title = title; this.url = url; }
    }

    /** 一个平台的完整规则数据 */
    public static class Platform {
        public final String emoji;
        public final String name;
        public final String[] tags;
        public final String intro;
        public final String homeUrl;
        public final String fetchUrl;
        public final String[] points;
        public final Section[] sections;
        public final Source[] sources;
        public Platform(String emoji, String name, String[] tags, String intro,
                        String homeUrl, String fetchUrl,
                        String[] points, Section[] sections, Source[] sources) {
            this.emoji = emoji; this.name = name; this.tags = tags; this.intro = intro;
            this.homeUrl = homeUrl; this.fetchUrl = fetchUrl; this.points = points;
            this.sections = sections; this.sources = sources;
        }
        public boolean hasTag(String tag) {
            if (tags == null) return false;
            for (String t : tags) if (t.equals(tag)) return true;
            return false;
        }
    }

    /** 顶部筛选栏可用的分类 */
    public static final String[] FILTERS = {"全部", "免费阅读", "付费订阅", "男频", "女频", "二次元", "短篇"};

    public static Platform[] all() {
        return new Platform[]{ fanqie(), qidian(), jjwxc(), zongheng(), shuqi(),
                faloo(), q17k(), ciweimao(), tadu(), migu(),
                fanqieShort(), qimao(), doubanRead(), zhihuYanxuan(), motie(),
                hongshu(), zhulang(), bkn(), yunqi(), xiangxiang(),
                chuangshi(), changpei(), sfacg(), xirang() };
    }

    private static Platform fanqie() {
        return new Platform(
                "🍅", "番茄小说", new String[]{"免费阅读", "男频", "女频"},
                "字节跳动旗下免费阅读平台，广告与听读分成为主，新人门槛友好，适合首发、冲全勤与读完率奖励。",
                "https://fanqienovel.com/writer/zone/help",
                "https://fanqienovel.com/docs/8231/90695",
                new String[]{
                        "签约：实名认证后正文满 2 万字可首次申请签约；被拒后到 5 万、8 万字各有一次机会，共 3 次；编辑也会后台评估后主动站短邀约，三次评估全败不可再签。",
                        "全勤：独家签约书满 10 万字次月起可领普通全勤；55 分成独家书满 20 万字次月起参与优质全勤。注意：20 万字是优质全勤门槛，不是签约门槛。",
                        "更新：达标全勤需自然月内每日有效更新不低于 4000 字。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "下载「番茄作家助手」App，或登录番茄小说网作家专区，注册账号并完成实名认证后创建作品、连载正文；未签约作品不产生收益，也不会在站内任意位置展示。"),
                        new Section("签约流程与门槛",
                                "作品满 2 万字后编辑在后台评估，内容达标会发送「邀请签约」站短；也可在作家后台或作家助手「作品管理」出现「申请签约」按钮时自主申请。"
                                + "连载模式按 2 万、5 万、8 万字各有一次自主申请机会，每次评估失败需修改作品并达到下一阶段字数后才能开启新机会，三次评估全部失败的作品不再支持签约；评估一般 2 至 5 个工作日，留意站内消息。"
                                + "独家签约享全版权 50% 收益分成；大神签面向业内高人气或有突出历史成绩的作者，可谈千字 30 至 3000 元的保底或买断。"),
                        new Section("普通全勤奖",
                                "独家签约书更新满 10 万字的次月起；作品当月番茄小说 App 内听读分成收益不低于 100 元；满足条件的自然月内每日有效更新字数不低于 4000 字，奖励 600 元/月。"),
                        new Section("优质全勤奖",
                                "55 分成独家签约书更新满 20 万字的次月起；今日头条与番茄当月总广告分成稿费进入男频 Top15 或女频 Top15；每日有效更新不低于 4000 字，奖励当月分成收入的 10%，上限 3000 元/月。普通与优质全勤不可同时领取，按档位较高者发放。"),
                        new Section("其他福利",
                                "星火奖励按 20 万至 140 万字各字数段的读完率分档发放；连载奖励：男频累计 300 万字、女频 200 万字奖 1000 元，男频 500 万字、女频 350 万字奖 2000 元；另有完本奖励、爆款宣发资源与影视、漫画、游戏等版权衍生机会。"),
                        new Section("注意事项",
                                "每本书每月可请假 1 天，须提前与编辑沟通并在后台打卡日历提交请假申请；同一时期每位作家仅一部签约作品享受全勤；作品无故断更超过 15 天，取消全勤、连载、完本、星火等全部福利；禁止抄袭、恶意水文、枪稿续写、旧稿挪用、私自转授权与泄露合同细节。")
                },
                new Source[]{
                        new Source("作者福利介绍（全勤 / 星火 / 连载）", "https://fanqienovel.com/docs/8231/90695"),
                        new Source("从发书到收稿费 · 签约环节", "https://notice.fanqienovel.com/docs/9476/zuopinfazhan"),
                        new Source("作家专区帮助中心", "https://fanqienovel.com/writer/zone/help"),
                        new Source("作家福利总览", "https://fanqienovel.com/welfare")
                });
    }

    private static Platform qidian() {
        return new Platform(
                "📕", "起点中文网（阅文）", new String[]{"付费订阅", "男频"},
                "阅文集团旗下男频头部付费阅读平台，VIP 订阅分成加全勤补贴与作家等级体系，读者付费习惯成熟、竞争较激烈。",
                "https://write.qq.com",
                "https://write.qq.com/about/help_center.html",
                new String[]{
                        "入库：正文首章满 1000 字（男频短篇分类 300 字）进入新书审核，一般 2 个工作日反馈。",
                        "签约：正文满 6000 字进入编辑交叉审读，适合平台即由编辑主动提签；自主申请起点、昆仑满 10 万字，QQ 阅读、红袖、潇湘满 5 万字，自主申请机会仅一次，责编一般 5 个工作日反馈。",
                        "章节规范：单章不能为空、不超过 2 万字，建议控制在 2000 至 6000 字；作品简介 20 至 500 字。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "登录阅文作家专区 write.qq.com，或使用「作家助手」App，创建作品并选择站点与频道，在正文分卷上传章节；新书首章需满 1000 字（男频短篇分类 300 字），未达字数不进入待审列表。"),
                        new Section("签约门槛",
                                "作品正文上传满 6000 字即进入编辑交叉审读，内容适合平台时由编辑主动提签；自主申请签约：起点、昆仑满 10 万字，QQ 阅读、红袖、潇湘满 5 万字后，在作家专区作品管理或作家助手「申请签约」处提交，责编一般 5 个工作日（双休节假日顺延）反馈；自主申请机会仅有一次，需谨慎提交。18 周岁以下签约需监护人同意并提供相关身份材料。"),
                        new Section("收益与福利",
                                "签约后联系编辑入 V，VIP 章节订阅由作者与平台按合同约定比例分成；上架后可享全勤补贴与稿费激励，具体补贴金额以与责编签订的合同为准。平台另有作家积分体系，积分可兑换请假条、晋升作家等级，等级由签约起步逐级升至品牌作家、大神作家、白金作家。"),
                        new Section("注意事项",
                                "单章内容不能为空，单章不超过 2 万字，建议控制在 2000 至 6000 字；作品简介 20 至 500 字；作品须原创、谢绝转载；停止更新超过 60 天将按天扣除作家经验值，抄袭、虚假更新、数据作弊、违约会被扣分直至清零；签约不收取任何费用，签约后若无收益损失由平台承担。")
                },
                new Source[]{
                        new Source("阅文作家专区帮助中心", "https://write.qq.com/about/help_center.html"),
                        new Source("阅文作家专区", "https://write.qq.com"),
                        new Source("起点帮助与客服", "https://www.qidian.com/help/index/6")
                });
    }

    private static Platform jjwxc() {
        return new Platform(
                "🌸", "晋江文学城", new String[]{"付费订阅", "女频"},
                "老牌女频付费平台，言情、纯爱、无CP与衍生同人主阵地，入 V 按章订阅分成，读者黏性与评论区氛围强，审核尺度偏严。",
                "https://author.jjwxc.net",
                "https://help.jjwxc.net/",
                new String[]{
                        "签约：注册成为作者后创建作品连载，编辑会从新晋榜、自然榜与投稿中挑人签约；签约即进入专属作者体系，可按平台要求申请入 V。",
                        "入 V：作品达到平台规定的字数与收藏门槛后即可申请入 V，章节按千字计费，作者与平台按合同约定比例分成。",
                        "审核：涉政、涉黄、涉暴及三观导向问题审核严格，违规会锁章、删章甚至封号，务必先自查内容红线。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在晋江作者专区注册作者账号并完成实名认证，创建作品、填写文案与标签后开始连载；平台以编辑主动发掘为主，也支持站内投稿通道，建议先攒够 3 万字正文与完整文案再联系编辑。"),
                        new Section("签约与入 V",
                                "被编辑签约后进入专属作者体系，作品达到规定字数与收藏门槛即可申请入 V；入 V 后章节按千字计费，读者订阅收益按合同比例分成，另有全勤、完结奖励与实体、影视、广播剧等版权合作机会。具体字数门槛、分成比例与奖励档位以当期作者后台公告为准。"),
                        new Section("内容与审核",
                                "晋江对内容导向审核严格：政治敏感、色情低俗、暴力血腥、诱导未成年人等内容一律禁止，擦边描写也可能被锁章；修改已发布章节需重新过审，锁章期间读者无法订阅，直接影响收益。"),
                        new Section("注意事项",
                                "作品须为本人原创、禁止抄袭与洗稿，一经查实会删文并封号；同一作品不得多平台同时签约；入 V 后断更影响全勤与读者留存，长期断更会被下架推荐位；作者需自行留存原稿与创作记录。")
                },
                new Source[]{
                        new Source("晋江作者专区", "https://author.jjwxc.net"),
                        new Source("晋江帮助中心", "https://help.jjwxc.net/"),
                        new Source("晋江文学城首页", "https://www.jjwxc.net")
                });
    }

    private static Platform zongheng() {
        return new Platform(
                "🗡️", "纵横中文网", new String[]{"付费订阅", "男频"},
                "男频付费平台，玄幻、都市、历史、军事为主，编辑组负责制，签约分分成与买断两类，适合长线与大长篇。",
                "https://author.zongheng.com",
                "https://www.zongheng.com/help/index.html",
                new String[]{
                        "签约：创建作品连载后由对应责编评估，达到平台要求即可提签，分成分签约与买断签约两种。",
                        "分成：签约作品上架后按 VIP 订阅与平台分成，另有全勤、月票榜与完结奖励。",
                        "更新：全勤按自然月日更字数分档，断更会取消当月全勤，具体字数与金额以当期公告为准。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "登录纵横作者专区或使用作家助手创建作品，选择分类与频道后连载；也可通过站内投稿通道提交大纲、前三章与作者简介，等待责编联系。"),
                        new Section("签约模式",
                                "分成签约：作者保留版权，按合同约定的订阅分成比例结算，适合长线运营与后续版权开发；买断签约：按千字价格一次性买断，稿费稳定但不参与后续分成。具体千字价格与分成比例由责编按作品数据与题材评估。"),
                        new Section("福利与榜单",
                                "平台设有全勤奖、月票榜奖励、新书榜曝光与完结奖励；编辑组会针对重点作品给推荐位与运营资源，数据表现好的书可申请晋级与专项扶持。"),
                        new Section("注意事项",
                                "作品须原创、禁止抄袭洗稿与一稿多投；断更、烂尾会影响全勤与推荐；买断作品版权归属以合同为准，签约前务必看清授权范围与年限。")
                },
                new Source[]{
                        new Source("纵横作者专区", "https://author.zongheng.com"),
                        new Source("纵横帮助中心", "https://www.zongheng.com/help/index.html"),
                        new Source("纵横中文网首页", "https://www.zongheng.com")
                });
    }

    private static Platform shuqi() {
        return new Platform(
                "📗", "书旗小说（阿里）", new String[]{"免费阅读", "付费订阅", "男频", "女频"},
                "阿里巴巴旗下数字阅读平台，作者自主签约系统在线完成，提供纯分成与保底分成两种模式，配套筑金计划、逐金计划与多渠道分发。",
                "https://www.shuqi.com",
                "https://www.shuqi.com/render/welfare/pc_fencheng_qianyue",
                new String[]{
                        "签约：注册认证后在线投稿，编辑按作品质量、收益、阅读用户数评估；纯分成签约为独家后按比例分成，达标可被邀请转为保底分成。",
                        "保底：保底分成千字 15 元起，随字数档位递增；具体保底金额、全勤档位以福利中心当期公示为准。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "打开书旗官网进入作家专区，使用手机号注册并登录作者后台，按男女频或轻小说选择创建长篇作品后连载；平台已上线作者自主签约系统，注册、认证、投稿、签约均可在线完成。"),
                        new Section("签约模式",
                                "纯分成签约：作者与书旗签署独家签约合同后，每月按合同约定比例获得作品内外部渠道收益；作品版权售出后，分成作品同样享有出版、影视、有声、短剧、漫画、游戏等版权收益。当分成作品在质量、收益、阅读用户数等指标达标时，编辑会邀请转为保底分成签约。"),
                        new Section("福利体系",
                                "福利中心设纯分成全勤奖、保底全勤奖、优质作品奖、用户评优奖、筑金计划、逐金计划、金榜奖励、品牌运营、续约奖与作品漫改奖金等；特色内容达到约定字数与优质等级可获专项奖金，具体档位、字数与收益门槛以福利中心当期公示为准。"),
                        new Section("内容要求",
                                "作品须为署名作者本人原创，谢绝转载，严禁剽窃、抄袭，文责自负；不得含有反对宪法基本原则、危害国家安全、宣扬暴力色情赌博、侮辱诽谤他人等法律法规禁止的内容。"),
                        new Section("注意事项",
                                "注册作者后 30 天内未上传发表任何作品，或清空、锁定全部章节达 7 天，平台有权清理该作者账号及作品；发表时需按需求选择授权级别，选择前仔细阅读版权条款；作者应自行留存原稿。")
                },
                new Source[]{
                        new Source("PC 站福利中心 · 分成签约", "https://www.shuqi.com/render/welfare/pc_fencheng_qianyue"),
                        new Source("书旗投稿声明", "https://www.shuqi.com/about/tgsm"),
                        new Source("征文投稿引导", "https://www.shuqi.com/zhengwen/guide.html")
                });
    }

    private static Platform faloo() {
        return new Platform(
                "✈️", "飞卢小说网", new String[]{"付费订阅", "男频", "二次元"},
                "以独家签约、上架 VIP 销售与订阅人数奖励为核心，福利按更新字数与日均订阅分档，题材偏快节奏、爽感密集。",
                "https://b.faloo.com",
                "https://b.faloo.com/fuli/quanqinjiang.htm",
                new String[]{
                        "签约：作者后台投稿，与平台独家签约后上架 VIP；买断、非独家签约、授权销售作品均不参与各项奖励。",
                        "未上架全勤：日更 3000 字、月更 9 万字奖 100 元；日更 6000 字、月更 18 万字奖 200 元，新人扶持同期仅一本、最高连续两月。",
                        "已上架新书全勤：日更 6000 字、月更 18 万字、断更不超过 1 天、月稿酬满 200 元，奖励 300 元，每本仅申请一次。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在飞卢作者后台注册投稿，与平台独家签约后上架销售；新福利对象仅限飞卢网独家签约作品，买断、非独家签约、授权销售作品均不参与各项奖励；作品须本人原创，无代写、抄袭、AI 生成、嫁接废稿、重复发布旧稿、一书多签与严重灌水。"),
                        new Section("非 VIP 全勤奖（未上架）",
                                "面向独家签约、未上架作品，自然月内断更不超过 1 天：每日更新 3000 字以上、月更总字数 9 万字以上，奖 100 元/月；每日更新 6000 字以上、月更总字数 18 万字以上，奖 200 元/月。该奖为新人扶持，同期只能领取一本书，最高连续领取两个月。"),
                        new Section("新书全勤奖（已上架）",
                                "面向独家签约且上架作品：每日更新 6000 字以上、月更总字数 18 万字以上、自然月断更不超过 1 天、月稿酬满 200 元，奖励 300 元，每本作品仅能申请一次，不可与 VIP 进阶奖同时申请。"),
                        new Section("VIP 进阶与季度奖励",
                                "VIP 进阶奖按日均订阅人数发放；优质创新奖、季度奖按题材稀缺度与日均订阅人数分档，部分可与其他奖金叠加；最终档位与金额以飞卢官网当期公告为准。"),
                        new Section("注意事项",
                                "各奖励一般在每月 1 至 12 日申请，审核通过后随作品稿费一起发放；福利政策若有阶段性调整，以飞卢官网当期公告为准。")
                },
                new Source[]{
                        new Source("作家福利计划（作者后台）", "https://b.faloo.com/Author/2/10.html"),
                        new Source("非 VIP 全勤奖", "https://b.faloo.com/fuli/quanqinjiang.htm"),
                        new Source("额外收益说明", "https://b.faloo.com/fuli/ewaijiangli.htm")
                });
    }

    private static Platform q17k() {
        return new Platform(
                "🖋️", "17K 小说网", new String[]{"付费订阅", "男频", "女频"},
                "中文在线旗下老牌付费站点，玄幻、都市、历史与女频言情并重，签约后可申请上架，配套全勤、完本与编辑推荐机制。",
                "https://author.17k.com",
                "https://www.17k.com/help/",
                new String[]{
                        "签约：创建作品连载后由对应责编跟进，达到平台要求即可签约，分分成与买断两类。",
                        "上架：签约作品达到约定字数后申请上架，VIP 章节订阅按合同比例分成。",
                        "全勤：按自然月每日有效更新字数分档发放，断更、请假超标会取消当月全勤。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "登录 17K 作者专区或使用作家助手创建作品，选择分类后连载；也可通过站内投稿通道提交书名、简介、大纲与前三章，等待责编评估联系。"),
                        new Section("签约与上架",
                                "签约由责编按作品题材、字数、数据综合评估：分成签约保留版权按订阅分成，买断签约按千字一次性结算；签约后达到约定字数可申请上架 VIP 章节，上架才产生订阅收益。"),
                        new Section("福利与推荐",
                                "平台提供全勤奖、完本奖、新书榜与分类推荐位，数据表现好的作品可申请重点运营扶持；征文活动期间另有专项奖金与编辑一对一指导。"),
                        new Section("注意事项",
                                "作品须原创、禁止抄袭与一稿多投；上架后长期断更会取消全勤并影响推荐；签约前确认授权范围、分成比例与解约条件。")
                },
                new Source[]{
                        new Source("17K 作者专区", "https://author.17k.com"),
                        new Source("17K 帮助中心", "https://www.17k.com/help/"),
                        new Source("17K 小说网首页", "https://www.17k.com")
                });
    }

    private static Platform ciweimao() {
        return new Platform(
                "🐱", "刺猬猫", new String[]{"二次元", "付费订阅", "男频", "女频"},
                "二次元与轻小说向的付费阅读平台，同人、变身、综漫、游戏异界为主，读者打赏与订阅并行，新人上手门槛较低。",
                "https://author.ciweimao.com",
                "https://www.ciweimao.com/help",
                new String[]{
                        "签约：连载到平台要求字数后由编辑评估签约，二次元题材与同人向内容接受度高。",
                        "收益：VIP 订阅分成 + 读者打赏 + 月票/刀片等应援收益，签约后可在作者后台查看明细。",
                        "更新：全勤按自然月日更与月更总字数分档，断更影响全勤与推荐位。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "登录刺猬猫作者专区创建作品，填写书名、简介、标签后连载；同人向作品需注意原作授权边界，平台对未授权商用同人有明确限制。"),
                        new Section("签约与收益",
                                "达到平台要求的连载字数后由责编评估签约，签约作品可上架 VIP 章节获得订阅分成；另有读者打赏、月票与征文奖励，具体分成比例与结算周期以作者后台公示为准。"),
                        new Section("内容要求",
                                "二次元、同人、轻小说题材友好，但禁止搬运原作全文、未授权商用改编与涉政涉黄内容；同人作品建议在简介标注原作与二创声明。"),
                        new Section("注意事项",
                                "同人题材存在原作授权风险，签约前与责编确认可写范围；断更与烂尾影响全勤与推荐；稿费结算以平台当期规则为准。")
                },
                new Source[]{
                        new Source("刺猬猫作者专区", "https://author.ciweimao.com"),
                        new Source("刺猬猫帮助中心", "https://www.ciweimao.com/help"),
                        new Source("刺猬猫首页", "https://www.ciweimao.com")
                });
    }

    private static Platform tadu() {
        return new Platform(
                "📱", "塔读文学", new String[]{"免费阅读", "男频", "女频"},
                "免费阅读为主的移动端平台，广告分成与签约保底并存，节奏快、爽点密集的都市与玄幻题材较吃香，新人扶持力度较大。",
                "https://author.tadu.com",
                "https://www.tadu.com/help",
                new String[]{
                        "签约：连载到平台要求字数后申请签约，免费阅读模式下按广告分成结算，优质作品可谈保底。",
                        "全勤：按自然月日更与月更总字数分档，断更取消当月全勤并影响推荐。",
                        "节奏：平台读者偏好快节奏强爽点，前三章需尽快抛出冲突与钩子。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "登录塔读作者专区或使用作家助手创建作品，填写分类与标签后连载；也可通过站内投稿通道提交简介、大纲与前三章。"),
                        new Section("签约与结算",
                                "免费阅读模式以广告曝光与阅读时长为分成基础，签约作品按合同比例结算；数据达标的作品可被编辑邀请转保底或参与重点扶持计划。"),
                        new Section("内容与节奏",
                                "平台读者以移动端碎片阅读为主，开篇需要强钩子，单章建议 2000 字上下、每章至少一个情绪爆点；拖沓铺垫与慢热开局容易被划走。"),
                        new Section("注意事项",
                                "作品须原创、禁止抄袭与洗稿；断更超过约定天数取消全勤；免费模式下收益依赖曝光量，建议配合平台活动冲榜。")
                },
                new Source[]{
                        new Source("塔读作者专区", "https://author.tadu.com"),
                        new Source("塔读帮助中心", "https://www.tadu.com/help"),
                        new Source("塔读文学首页", "https://www.tadu.com")
                });
    }

    private static Platform migu() {
        return new Platform(
                "📡", "咪咕阅读（中国移动）", new String[]{"免费阅读", "付费订阅", "男频", "女频"},
                "中国移动旗下阅读平台，男频都市玄幻与女频言情并重，运营商渠道分发广，签约分分成与保底，配套全勤与征文活动。",
                "https://author.cmread.com",
                "https://www.cmread.com/help",
                new String[]{
                        "签约：创建作品连载后由责编评估，签约分分成与保底两类，运营商渠道带来额外曝光。",
                        "收益：VIP 订阅分成与免费频道的广告/流量分成并行，具体比例按合同约定。",
                        "全勤：按自然月每日有效更新字数分档发放，断更影响全勤与推荐。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "登录咪咕阅读作者专区创建作品，填写分类与标签后连载；也可通过征文活动与站内投稿通道提交大纲与样章。"),
                        new Section("签约与分成",
                                "签约由责编按题材与数据评估：分成签约保留版权按订阅与广告分成，保底签约按千字结算；运营商渠道与咪咕矩阵内多端分发可带来额外曝光。"),
                        new Section("福利与活动",
                                "平台设有全勤奖、完本奖、征文大赛奖金与重点作品运营资源；参与征文需注意截稿时间与题材限定。"),
                        new Section("注意事项",
                                "作品须原创且未在其他平台签约；断更、烂尾影响全勤与推荐；签约前确认分成比例、结算周期与授权范围。")
                },
                new Source[]{
                        new Source("咪咕阅读作者专区", "https://author.cmread.com"),
                        new Source("咪咕帮助中心", "https://www.cmread.com/help"),
                        new Source("咪咕阅读首页", "https://www.cmread.com")
                });
    }
    private static Platform fanqieShort() {
        return new Platform(
                "📱", "番茄短故事", new String[]{"短篇","免费阅读"},
                "番茄小说旗下短篇频道，主打数千到数万字的短故事，按篇/按阅读结算，适合快节奏强冲突写法。",
                "https://fanqienovel.com/",
                "https://fanqienovel.com/welfare",
                new String[]{
                        "投稿：番茄作家助手内选择「短故事」创建作品，写完直接发布，编辑会从数据表现好的作品里挑人签约。",
                        "篇幅：单篇多在 3000 至 3 万字之间，开头三章必须给冲突，节奏比长篇更紧。",
                        "收益：签约后按阅读与广告分成结算，另有短篇专项激励，档位以当期活动页为准。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在番茄作家助手或网页版作家专区创建短故事作品，填标题、简介、分类后直接发布；平台按阅读数据做推荐，表现好的作品会收到签约邀请，也可以主动申请。"),
                        new Section("签约与收益",
                                "签约后按阅读量与广告分成结算，另有短篇专项计划、爆款激励等活动；具体单价、结算周期与激励档位随活动调整，以作家后台当期公告为准。"),
                        new Section("注意事项",
                                "短篇更看重开篇钩子与前三千字的完成度，注水会被限流；同一故事不要拆成多篇重复发布，标题与封面要与内容一致，避免审核不过。")
                },
                new Source[]{
                        new Source("番茄小说网", "https://fanqienovel.com/"),
                        new Source("番茄作家专区", "https://fanqienovel.com/writer/zone/help")
                });
    }

    private static Platform qimao() {
        return new Platform(
                "🐱", "七猫中文网", new String[]{"免费阅读","男频","女频"},
                "免费阅读平台，广告分成模式，新人签约门槛相对友好，男频都市、女频言情为主。",
                "https://www.qimao.com/",
                "https://author.qimao.com/",
                new String[]{
                        "签约：作者后台注册实名后创建作品，连载到平台规定字数可申请签约，编辑也会主动站短。",
                        "收益：以广告分成与全勤为主，签约作品按合同比例结算。",
                        "更新：签约后需保持稳定日更，断更影响全勤与推荐位。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在七猫作者专区注册并完成实名认证，创建作品、选好分类与标签后开始连载；达到规定字数可在后台申请签约，编辑也会从新书榜与后台数据里主动捞人。"),
                        new Section("签约与收益",
                                "签约以广告分成为主，配合全勤与各类榜单奖励；分成比例、全勤门槛与奖励档位会调整，以作者后台当期公告为准。"),
                        new Section("注意事项",
                                "免费平台对完读率与追读敏感，开篇拖沓容易被算法判死；断更超过约定天数会掉推荐，长期断更影响全勤结算。")
                },
                new Source[]{
                        new Source("七猫中文网", "https://www.qimao.com/"),
                        new Source("七猫作者专区", "https://author.qimao.com/")
                });
    }

    private static Platform doubanRead() {
        return new Platform(
                "🟢", "豆瓣阅读", new String[]{"付费订阅","女频","短篇"},
                "偏文学与类型短篇的付费平台，编辑推荐制，适合中短篇、出版向与影视改编潜力作品。",
                "https://read.douban.com/",
                "https://read.douban.com/",
                new String[]{
                        "投稿：注册作者后创建作品投稿，编辑审读通过后签约上架，也可以参加平台征文。",
                        "篇幅：以中短篇与系列短篇为主，单篇几万字最受欢迎。",
                        "收益：按读者付费订阅分成，另有征文奖金与影视推介机会。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在豆瓣阅读作者中心注册，创建作品并提交投稿；平台以编辑审读为主，通过后签约上架，也会定期举办主题征文，获奖作品直接进入推荐位。"),
                        new Section("签约与收益",
                                "作品上架后按读者付费阅读分成，编辑会推送影视、出版合作；分成比例与结算周期以签约合同为准。"),
                        new Section("注意事项",
                                "豆瓣阅读看重文本质量与题材新意，套路化爽文不易过审；投稿前准备好完整大纲与前三章，避免中途弃坑影响作者信用。")
                },
                new Source[]{
                        new Source("豆瓣阅读", "https://read.douban.com/"),
                        new Source("豆瓣阅读帮助", "https://read.douban.com/help")
                });
    }

    private static Platform zhihuYanxuan() {
        return new Platform(
                "🔵", "知乎盐选", new String[]{"付费订阅","短篇"},
                "知乎盐选专栏与盐言故事，短篇为主，按篇结算，强反转、强情绪的真实感故事更吃香。",
                "https://www.zhihu.com/",
                "https://www.zhihu.com/creator",
                new String[]{
                        "投稿：在知乎创作中心发布故事或在盐选作者平台投稿，编辑选中后签约。",
                        "篇幅：单篇 5000 至 3 万字为主，开头一段就要抓人。",
                        "收益：按篇買断或按阅读分成，爆款有额外激励。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "通过知乎创作中心发布故事内容，或进入盐选作者平台直接投稿；编辑审读通过后联系签约，也可以参加官方训练营与征文。"),
                        new Section("签约与收益",
                                "常见为按篇结算或按阅读分成，爆款另有激励；具体单价与结算方式以编辑沟通和合同为准。"),
                        new Section("注意事项",
                                "盐选偏好第一人称、强钩子、真实细节的故事，纯设定流不易过；标题与开头决定推荐量，切勿标题党过度。")
                },
                new Source[]{
                        new Source("知乎", "https://www.zhihu.com/"),
                        new Source("知乎创作中心", "https://www.zhihu.com/creator")
                });
    }

    private static Platform motie() {
        return new Platform(
                "🐲", "磨铁中文网", new String[]{"付费订阅","男频"},
                "老牌付费阅读平台，男频历史、都市、悬疑为主，也做出版与影视衍生。",
                "https://www.motie.com/",
                "https://www.motie.com/",
                new String[]{
                        "投稿：作者专区注册后创建作品连载，或提交大纲与前几章走编辑内投。",
                        "签约：分分成与买断两类，编辑评估后给方案。",
                        "收益：订阅分成 + 全勤 + 版权衍生，具体以合同为准。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在磨铁作者专区注册并创建作品，稳定连载等待编辑关注；也可以整理书名、简介、大纲与前三章，通过内投邮箱或站内通道提交。"),
                        new Section("签约与收益",
                                "签约分分成与买断，分成按订阅与渠道收益结算，买断按字数一次性支付；全勤与完本奖按当期政策执行。"),
                        new Section("注意事项",
                                "磨铁偏重历史、都市、悬疑等传统男频题材，设定要有辨识度；买断合同注意版权范围与期限，签约前把条款看清楚。")
                },
                new Source[]{
                        new Source("磨铁中文网", "https://www.motie.com/"),
                        new Source("磨铁作者专区", "https://www.motie.com/author")
                });
    }

    private static Platform hongshu() {
        return new Platform(
                "📖", "掌阅·红薯中文网", new String[]{"付费订阅","女频"},
                "掌阅体系女频平台，言情、古言、现言为主，付费订阅加全勤，也做有声与出版。",
                "https://www.hongshu.com/",
                "https://www.hongshu.com/",
                new String[]{
                        "投稿：红薯作者专区注册创建作品，连载或内投大纲。",
                        "签约：编辑审核后签分成合同，达标可申请保底。",
                        "收益：订阅分成 + 全勤 + 完本奖，另有有声版权。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在红薯中文网作者专区注册，创建作品并稳定更新；也可以把简介、大纲、前三章通过内投通道提交给编辑。"),
                        new Section("签约与收益",
                                "以分成签约为基础，成绩达标可谈保底；收入来自订阅分成、全勤、完本奖与有声、出版等版权合作。"),
                        new Section("注意事项",
                                "女频对人物关系与情绪浓度要求高，前三章必须立住主角与冲突；断更影响全勤与推荐，开新书前先与编辑沟通档期。")
                },
                new Source[]{
                        new Source("红薯中文网", "https://www.hongshu.com/"),
                        new Source("掌阅", "https://www.zhangyue.com/")
                });
    }

    private static Platform zhulang() {
        return new Platform(
                "🌊", "逐浪小说网", new String[]{"付费订阅","男频"},
                "老牌男频付费站，玄幻、都市、历史为主，签约门槛相对宽松，适合练手与长线连载。",
                "https://www.zhulang.com/",
                "https://www.zhulang.com/",
                new String[]{
                        "投稿：作者后台注册创建作品，连载到规定字数申请签约。",
                        "签约：分成与买断均可谈，编辑评估后定方案。",
                        "收益：订阅分成 + 全勤，另有渠道分成。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在逐浪作者后台注册并创建作品，按分类连载；达到规定字数可在后台提交签约申请，也可以内投大纲与前几章。"),
                        new Section("签约与收益",
                                "签约以分成为主，成绩好可谈买断或保底；收入包括本站订阅、渠道分成与全勤奖励。"),
                        new Section("注意事项",
                                "逐浪读者偏传统爽文口味，节奏要快；签约后按合同更新，长期断更会被下架推荐。")
                },
                new Source[]{
                        new Source("逐浪小说网", "https://www.zhulang.com/"),
                        new Source("逐浪作者专区", "https://author.zhulang.com/")
                });
    }

    private static Platform bkn() {
        return new Platform(
                "🎈", "不可能的世界", new String[]{"二次元","男频"},
                "8KANA 旗下轻小说与二次元向平台，脑洞、异能、日常系作品集中，社区氛围强。",
                "https://www.8kana.com/",
                "https://www.8kana.com/",
                new String[]{
                        "投稿：注册作者后创建作品发布，编辑从新书与征文里挑人。",
                        "风格：轻小说笔法、设定新颖、角色鲜明更受欢迎。",
                        "收益：分成 + 全勤 + 征文奖金，IP 改编机会较多。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在不可能的世界注册作者账号，创建作品并按分类发布；平台常年办征文，参赛是拿到签约与推荐位的捷径。"),
                        new Section("签约与收益",
                                "以分成签约为主，配合全勤、征文奖金；优质作品有漫画、动画、有声等改编合作。"),
                        new Section("注意事项",
                                "二次元向更看重人设与脑洞，文风可以轻但不能散；同人衍生需注意版权，未经授权的同人不宜直接商用。")
                },
                new Source[]{
                        new Source("不可能的世界", "https://www.8kana.com/"),
                        new Source("8KANA", "https://www.8kana.com/")
                });
    }

    private static Platform yunqi() {
        return new Platform(
                "☁️", "云起书院", new String[]{"女频","付费订阅"},
                "阅文旗下女频平台，言情、古言、现言、穿越为主，纳入阅文统一作者体系与推荐资源。",
                "https://yunqi.qq.com/",
                "https://write.qq.com/about/help_center.html",
                new String[]{
                        "投稿：用 QQ 或阅文账号登录作家专区创建作品，选择云起频道连载。",
                        "签约：编辑审读后提签，签约即进入阅文作者体系。",
                        "收益：订阅分成 + 全勤 + 各类榜单奖励，版权由阅文统一运营。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "用阅文通行证登录作家专区，创建作品时选择云起书院频道，填写简介与标签后开始连载；编辑会从新书榜与后台数据里挑人提签。"),
                        new Section("签约与收益",
                                "签约后作品进入阅文体系，收入包括订阅分成、全勤、榜单奖励与版权衍生；分成比例与奖励档位以作家专区公告为准。"),
                        new Section("注意事项",
                                "阅文系合同版权范围较广，签约前看清授权期限与衍生条款；女频开头要快速建立情感线，断更会直接影响推荐。")
                },
                new Source[]{
                        new Source("云起书院", "https://yunqi.qq.com/"),
                        new Source("阅文作家专区", "https://write.qq.com/")
                });
    }

    private static Platform xiangxiang() {
        return new Platform(
                "🏮", "潇湘书院", new String[]{"女频","付费订阅"},
                "阅文旗下老牌女频站，古言、宅斗、宫斗见长，读者付费习惯成熟。",
                "https://www.xxsy.net/",
                "https://write.qq.com/about/help_center.html",
                new String[]{
                        "投稿：阅文账号登录作家专区，选择潇湘频道创建作品。",
                        "签约：编辑提签后进入阅文体系，按合同分成。",
                        "收益：订阅分成 + 全勤 + 完本奖，古言改编机会较多。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "用阅文通行证登录作家专区，创建作品时选择潇湘书院频道，完善简介、标签与封面后连载，等待编辑提签或主动申请。"),
                        new Section("签约与收益",
                                "签约后按阅文统一政策结算，收入含订阅分成、全勤、完本奖与版权合作；具体比例以合同为准。"),
                        new Section("注意事项",
                                "潇湘读者偏爱强情节古言与宅斗，人物关系要清晰；历史细节别硬伤，审核对价值观导向要求较严。")
                },
                new Source[]{
                        new Source("潇湘书院", "https://www.xxsy.net/"),
                        new Source("阅文作家专区", "https://write.qq.com/")
                });
    }

    private static Platform chuangshi() {
        return new Platform(
                "⚡", "创世中文网", new String[]{"男频","付费订阅"},
                "阅文旗下男频站，玄幻、都市、游戏、科幻为主，与起点共享部分推荐与渠道资源。",
                "https://chuangshi.qq.com/",
                "https://write.qq.com/about/help_center.html",
                new String[]{
                        "投稿：阅文账号登录作家专区，选择创世频道创建作品连载。",
                        "签约：编辑提签，或满规定字数自主申请。",
                        "收益：订阅分成 + 全勤 + 榜单奖励，渠道分发广。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "用阅文通行证登录作家专区创建作品，频道选择创世中文网；稳定更新后编辑会主动提签，也可以在达标字数后自主申请。"),
                        new Section("签约与收益",
                                "签约进入阅文体系，收入来自本站订阅、渠道分发、全勤与榜单奖励；分成与奖励以作家专区公告为准。"),
                        new Section("注意事项",
                                "男频开局要给金手指与目标，三章内建立期待；阅文系对更新时间与断更有考核，长期断更会掉推荐位。")
                },
                new Source[]{
                        new Source("创世中文网", "https://chuangshi.qq.com/"),
                        new Source("阅文作家专区", "https://write.qq.com/")
                });
    }

    private static Platform changpei() {
        return new Platform(
                "🕊️", "长佩文学", new String[]{"女频","短篇"},
                "主打女性向情感与纯爱题材，中短篇见长，编辑推荐制，社区氛围温和。",
                "https://www.gongzicp.com/",
                "https://www.gongzicp.com/",
                new String[]{
                        "投稿：注册作者后创建作品发布，编辑从榜单与投稿中挑选签约。",
                        "篇幅：中短篇与系列文为主，完结作品更受推荐。",
                        "收益：付费阅读分成 + 打赏 + 出版与广播剧合作。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在长佩注册作者账号，创建作品并按分类发布；平台以编辑发掘为主，也可以整理大纲与样章通过站内通道投稿。"),
                        new Section("签约与收益",
                                "签约后按付费阅读分成，另有读者打赏与广播剧、出版等版权合作；具体比例以合同为准。"),
                        new Section("注意事项",
                                "题材与情感描写需守住审核红线，擦边内容会被锁章；完结率影响推荐权重，挖坑不填会掉作者信用。")
                },
                new Source[]{
                        new Source("长佩文学", "https://www.gongzicp.com/"),
                        new Source("长佩帮助", "https://www.gongzicp.com/")
                });
    }

    private static Platform sfacg() {
        return new Platform(
                "🍍", "菠萝包轻小说", new String[]{"二次元","男频"},
                "SF 轻小说旗下平台，二次元轻小说、系统流、日常系为主，读者年轻、互动强。",
                "https://www.sfacg.com/",
                "https://www.sfacg.com/",
                new String[]{
                        "投稿：注册作者后创建作品发布，参加征文更容易被编辑看到。",
                        "风格：轻小说笔法、强人设、脑洞设定，标题要抓眼。",
                        "收益：分成 + 全勤 + 征文奖金，漫画改编机会较多。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在菠萝包轻小说注册作者账号，创建作品并按分类连载；平台征文频繁，参赛是拿签约与推荐位的主要途径。"),
                        new Section("签约与收益",
                                "以分成签约为基础，配合全勤与征文奖金；热门作品有漫画、有声改编。"),
                        new Section("注意事项",
                                "二次元读者对设定自洽与人设一致要求高，玩梗要克制；同人与二创需确认授权范围，避免侵权。")
                },
                new Source[]{
                        new Source("菠萝包轻小说", "https://www.sfacg.com/"),
                        new Source("SF 轻小说", "https://www.sfacg.com/")
                });
    }

    private static Platform xirang() {
        return new Platform(
                "🌱", "息壤中文网", new String[]{"男频","付费订阅"},
                "新锐付费阅读平台，男频玄幻、都市、科幻为主，作者分成比例相对友好。",
                "https://www.xrzww.com/",
                "https://www.xrzww.com/",
                new String[]{
                        "投稿：作者后台注册创建作品，连载或内投大纲。",
                        "签约：编辑审核后签分成合同，达标可谈保底。",
                        "收益：订阅分成 + 全勤 + 完本奖，渠道逐步扩张。"
                },
                new Section[]{
                        new Section("投稿方式",
                                "在息壤中文网作者后台注册并创建作品，按分类稳定连载；也可以把简介、大纲与前三章内投给编辑。"),
                        new Section("签约与收益",
                                "签约以分成为主，成绩达标可谈保底；收入来自订阅分成、全勤与完本奖。"),
                        new Section("注意事项",
                                "新平台流量仍在爬坡，签约前先看结算周期与渠道覆盖；保持稳定更新是拿到推荐位的前提。")
                },
                new Source[]{
                        new Source("息壤中文网", "https://www.xrzww.com/"),
                        new Source("息壤作者专区", "https://www.xrzww.com/")
                });
    }

}
