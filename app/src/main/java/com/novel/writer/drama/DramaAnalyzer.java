package com.novel.writer.drama;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 人物 / 地点 / 场景 / 对白抽取（移植自文剧工坊 Analyzer） */
final class DramaAnalyzer {

    private static final Set<String> PRONOUNS = new HashSet<>(Arrays.asList(
            "他", "她", "我", "你", "它", "他们", "她们", "我们", "你们", "对方",
            "那人", "此人", "众人", "有人", "旁人", "别人", "自己", "大家", "两人", "二人"));

    private static final List<String> TITLES = Arrays.asList(
            "师父", "师兄", "师姐", "师弟", "师妹", "师尊", "公子", "小姐", "先生",
            "夫人", "老爷", "少爷", "姑娘", "大人", "前辈", "掌柜", "老板", "母亲",
            "父亲", "爷爷", "奶奶", "少年", "少女", "老者", "女子", "男子");

    private static final String VERBS = "(?:说道|说着|说到|说|问道|问|答道|答|喊道|喊|叫道|叫|吼道|吼|叹道|叹|"
            + "嘟囔|喃喃|开口|应道|回应|道)";
    private static final String MOD = "(?:(?:冷冷|淡淡|缓缓|轻轻|低声|轻声|沉声|大声|高声|柔声|冷笑|苦笑|笑着|沉默|顿了顿)[地]?)?";

    private static final String HAN = "[\\u4e00-\\u9fa5]";

    private static final Pattern SPEAKER_BEFORE = Pattern.compile(
            "(?<![，。！？：；、\\s\\n“”\"])(" + HAN + "{2,3})" + MOD + VERBS + "[：:]?\\s*[“\"]");

    private static final Pattern SPEAKER_AFTER = Pattern.compile(
            "[”\"]\\s*[，,。！？…]?\\s*(" + HAN + "{2,3})" + VERBS);

    private static final Pattern NAME_CONTEXT = Pattern.compile(
            "(?=(" + HAN + "{2,3})(?=[，。！？：；、\\s\\n“”\"]|"
                    + "(?:说|道|问|答|喊|叫|叹|推|抬|皱|愣|沉|笑|站|走|看|转身|点头|摇头|低声|轻声|缓缓|淡淡|沉默|开口)))");

    private static final Pattern QUOTES = Pattern.compile("[“\"]([^”\"]{1,200})[”\"]");
    private static final Pattern ATTR_BEFORE = Pattern.compile("(" + HAN + "{2,3})" + MOD + VERBS + "[：:]?\\s*$");
    private static final Pattern ATTR_AFTER = Pattern.compile("^\\s*[，,。！？…]?\\s*(" + HAN + "{2,3})" + VERBS);

    /** 这些字结尾的基本是物件、方位或时间，不像人名 */
    private static final String BAD_NAME_END = "昏晨夜晓暮午晚灯酒肉饭菜汤面茶药信剑刀伞琴棋书画门窗道街路桥山殿城楼阁院屋房栈店"
            + "石阶上下里外前后中间旁步烦辣放声语气时候";

    private static final String FORBIDDEN = "的了着过不没很太都也就还又才把被给让和与及或但而且所之其说问道答喊叫叹笑愣抬皱站走推看转点摇低轻声然忽很最更";

    private static final Set<String> BLACKLIST = new HashSet<>(Arrays.asList(
            "轻声", "低声", "沉声", "大声", "高声", "柔声", "冷笑", "苦笑", "沉默", "忽然", "突然",
            "此时", "这时", "片刻", "半晌", "终于", "然后", "接着", "于是", "可是", "但是",
            "然而", "因此", "只是", "还是", "已经", "没有", "不是", "就是", "这样", "那样",
            "一句", "声音", "语气", "表情", "眼神", "目光", "一切", "所有", "两人", "二人",
            "众人", "有人", "那人", "此人", "旁人", "别人", "很久", "久久",
            "时候", "时间", "地方", "东西", "事情", "感觉", "心里", "手里", "眼里", "身上", "脸上",
            "影子", "身下", "身后", "身前", "身边", "眼前", "门外", "屋里", "桌上", "地上"));

    private static final String PLACES = "客栈|酒楼|茶馆|书院|寺庙|道观|宫殿|山庄|山谷|洞窟|"
            + "码头|车站|机场|广场|医院|教室|办公室|宿舍|公寓|大厅|庭院|花园|酒馆|别墅|仓库|教堂|书房|"
            + "渡口|集市|夜市|府邸|宅院|茅屋|天台";

    private static final List<String> PLACE_NOUNS = Arrays.asList(
            "客栈", "酒楼", "茶馆", "书院", "寺庙", "道观", "宫殿", "山庄", "山谷", "洞窟",
            "码头", "车站", "机场", "广场", "医院", "教室", "办公室", "宿舍", "公寓", "房间",
            "走廊", "大厅", "庭院", "花园", "街道", "巷子", "城门", "城墙", "山顶", "山脚",
            "河边", "湖边", "森林", "树林", "楼阁", "酒馆", "别墅", "仓库", "教堂", "书房",
            "厅堂", "桥头", "渡口", "集市", "夜市", "府邸", "宅院", "茅屋", "小屋", "院落",
            "后院", "前厅", "阁楼", "天台", "暗巷", "长街", "街市", "大殿", "偏殿", "石阶", "院子", "屋内",
            "河岸", "海边", "山门", "楼下", "楼上",
            "官道", "大道", "山路", "小道", "驿道", "江边", "船头", "门口", "街口", "城门口", "石桥", "廊下");

    private static final String SURNAME = "赵钱孙李周吴郑王冯陈褚卫蒋沈韩杨朱秦尤许何吕施张孔曹严华金魏陶姜戚谢邹喻柏水窦章云苏潘葛奚范彭郎鲁韦昌马苗凤花方俞任袁柳酆鲍史唐费廉岑薛雷贺倪汤滕殷罗毕郝邬安常乐于时傅皮卞齐康伍余元卜顾孟平黄和穆萧尹姚邵湛汪祁毛禹狄米贝明臧计伏成戴谈宋茅庞熊纪舒屈项祝董梁杜阮蓝闵席季麻强贾路娄危江童颜郭梅盛林刁钟徐邱骆高夏蔡田樊胡凌霍虞万支柯昝管卢莫经房裘缪干解应宗丁宣贲邓郁单杭洪包诸左石崔吉钮龚程嵇邢滑裴陆荣翁荀羊於惠甄曲家封芮羿储靳汲邴糜松井段富巫乌焦巴弓牧隗山谷车侯宓蓬全郗班仰秋仲伊宫宁仇栾暴甘钭厉戎祖武符刘景詹束龙叶幸司韶郜黎蓟薄印宿白怀蒲邰从鄂索咸籍赖卓蔺屠蒙池乔阴胥能苍双闻莘党翟谭贡劳逄姬申扶堵冉宰郦雍却璩桑桂濮牛寿通边扈燕冀郏浦尚农温别庄晏柴瞿阎充慕连茹习宦艾鱼容向古易慎戈廖庾终暨居衡步都耿满弘匡国文寇广禄阙东欧殳沃利蔚越夔隆师巩厍聂晁勾敖融冷訾辛阚那简饶空曾毋沙乜养鞠须丰巢关蒯相查后荆红游竺权逯盖益桓公";

    private static final Pattern PLACE_WITH_PREFIX = Pattern.compile(
            "[\\u4e00-\\u9fa5]{0,4}(?:" + PLACES + ")");

    private static final Pattern PLACE_AFTER_VERB = Pattern.compile(
            "(?:在|到|进了|进|回到|回|去|来到|走进|走入|离开|站在|坐在|穿过|经过|抵达|位于|从|"
                    + "出了|出|赶到|赶往|赶|奔|上山|下山|走入)"
                    + "\\s*(?:了|着)?\\s*([\\u4e00-\\u9fa5]{1,4}(?:城|村|镇|街|巷|楼|阁|院|府|宅|屋|殿|宫|桥|湖|江|海|岛|山|林))");

    private static final List<String> TIMES = Arrays.asList(
            "清晨", "早晨", "黎明", "上午", "中午", "午后", "下午", "傍晚", "黄昏", "入夜",
            "深夜", "半夜", "凌晨", "第二天", "次日", "翌日", "三日后", "三天后", "数日后",
            "片刻后", "许久", "后来", "此时", "这时", "雨夜", "雪夜", "月夜");

    /** 真正能当“时间”用的词；上面 TIMES 里的「后来/此时」只用于切场，不做时间标注 */
    private static final List<String> TIME_HINTS = Arrays.asList(
            "清晨", "早晨", "黎明", "上午", "中午", "午后", "下午", "傍晚", "黄昏", "入夜",
            "深夜", "半夜", "凌晨", "雨夜", "雪夜", "月夜");

    private static final String[][] EMOTIONS = new String[][]{
            {"冷厉", "冷|怒|恨|讥|讽|沉声|凌厉"},
            {"温软", "笑|柔|温|轻声|轻轻|低笑"},
            {"悲伤", "哭|泪|颤|哽|低泣|红着眼"},
            {"惊惶", "惊|慌|骇|愣|怔|心跳|急促"},
            {"坚决", "咬牙|攥|握紧|决然|一字一句"}
    };

    // ================= 主流程 =================

    static DramaModel.Analysis analyze(String text) {
        DramaModel.Analysis a = new DramaModel.Analysis();
        a.chapters = TextEngine.split(text);
        a.locations = extractLocations(text);
        a.characters = extractCharacters(text, a.locations);
        List<String> names = new ArrayList<>();
        for (DramaModel.Character c : a.characters) names.add(c.name);
        a.scenes = buildScenes(a.chapters, names, a.locations);
        return a;
    }

    // ================= 人物 =================

    static List<DramaModel.Character> extractCharacters(String text, List<String> places) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, Integer> speech = new LinkedHashMap<>();
        String narration = text.replaceAll("[“”\"][^“”\"]{0,200}[“”\"]", "");

        Matcher mc = NAME_CONTEXT.matcher(narration);
        while (mc.find()) {
            String token = mc.group(1);
            if (!token.isEmpty() && SURNAME.indexOf(token.charAt(0)) >= 0) bump(counts, token, 1);
        }
        Matcher sb = SPEAKER_BEFORE.matcher(text);
        while (sb.find()) {
            bump(counts, sb.group(1), 4);
            bump(speech, sb.group(1), 1);
        }
        Matcher sa = SPEAKER_AFTER.matcher(text);
        while (sa.find()) {
            bump(counts, sa.group(1), 4);
            bump(speech, sa.group(1), 1);
        }

        List<Map.Entry<String, Integer>> ranked = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            String name = e.getKey();
            if (e.getValue() < 4 || name.isEmpty() || SURNAME.indexOf(name.charAt(0)) < 0) continue;
            if (isPlaceWord(name, places)) continue;
            // 只在叙述里被提到的词（黄昏、牛肉、石阶上）不算人，得真的开过口或反复当主语
            Integer sp = speech.get(name);
            if ((sp == null || sp == 0) && e.getValue() < 30) continue;
            ranked.add(e);
        }
        ranked.sort((x, y) -> y.getValue() - x.getValue());

        List<DramaModel.Character> out = new ArrayList<>();
        for (int i = 0; i < ranked.size() && i < 20; i++) {
            out.add(new DramaModel.Character(ranked.get(i).getKey(), ranked.get(i).getValue()));
        }
        if (!out.isEmpty()) return out;

        Map<String, Integer> fallback = new LinkedHashMap<>();
        Matcher fb1 = SPEAKER_BEFORE.matcher(text);
        while (fb1.find()) {
            String n = cleanName(fb1.group(1));
            if (n != null && !isPlaceWord(n, places)) bump(fallback, n, 1);
        }
        Matcher fb2 = SPEAKER_AFTER.matcher(text);
        while (fb2.find()) {
            String n = cleanName(fb2.group(1));
            if (n != null && !isPlaceWord(n, places)) bump(fallback, n, 1);
        }
        List<Map.Entry<String, Integer>> fs = new ArrayList<>(fallback.entrySet());
        fs.sort((x, y) -> y.getValue() - x.getValue());
        for (int i = 0; i < fs.size() && i < 10; i++) {
            out.add(new DramaModel.Character(fs.get(i).getKey(), fs.get(i).getValue()));
        }
        return out;
    }

    /** 地名、时间词、“石阶上”这类方位短语，都不是人名 */
    private static boolean isPlaceWord(String name, List<String> places) {
        if (places != null) {
            for (String p : places) {
                if (p.equals(name) || p.contains(name) || name.contains(p)) return true;
            }
        }
        char end = name.charAt(name.length() - 1);
        return BAD_NAME_END.indexOf(end) >= 0;
    }

    private static void bump(Map<String, Integer> map, String raw, int weight) {
        String name = cleanName(raw);
        if (name == null) return;
        Integer old = map.get(name);
        map.put(name, old == null ? weight : old + weight);
    }

    private static String cleanName(String raw) {
        if (raw == null) return null;
        String name = raw.trim();
        if (name.length() < 2 || name.length() > 3) return null;
        if (PRONOUNS.contains(name) || BLACKLIST.contains(name)) return null;
        if (TITLES.contains(name)) return null;
        for (String t : TITLES) if (name.endsWith(t)) return null;
        for (int i = 0; i < name.length(); i++) if (FORBIDDEN.indexOf(name.charAt(i)) >= 0) return null;
        if (name.startsWith("这") || name.startsWith("那") || name.startsWith("哪")) return null;
        if (name.endsWith("们")) return null;
        return name;
    }

    // ================= 地点 =================

    static List<String> extractLocations(String text) {
        Map<String, Integer> freq = new LinkedHashMap<>();
        for (String noun : PLACE_NOUNS) {
            int idx = text.indexOf(noun);
            while (idx >= 0) {
                Integer old = freq.get(noun);
                freq.put(noun, old == null ? 1 : old + 1);
                idx = text.indexOf(noun, idx + noun.length());
            }
        }
        Matcher p1 = PLACE_WITH_PREFIX.matcher(text);
        while (p1.find()) {
            String v = p1.group();
            if (v.length() >= 2) {
                Integer old = freq.get(v);
                freq.put(v, old == null ? 1 : old + 1);
            }
        }
        Matcher p2 = PLACE_AFTER_VERB.matcher(text);
        while (p2.find()) {
            String v = p2.group(1);
            if (v.length() >= 2) {
                Integer old = freq.get(v);
                freq.put(v, old == null ? 1 : old + 1);
            }
        }

        List<Map.Entry<String, Integer>> sorted = new ArrayList<>();
        for (Map.Entry<String, Integer> e : freq.entrySet()) if (e.getValue() >= 2) sorted.add(e);
        sorted.sort((x, y) -> y.getValue() - x.getValue());

        List<String> kept = new ArrayList<>();
        for (Map.Entry<String, Integer> e : sorted) {
            boolean skip = false;
            for (String k : kept) {
                Integer kf = freq.get(k);
                if (k.contains(e.getKey()) && kf != null && kf >= e.getValue()) { skip = true; break; }
            }
            if (!skip) kept.add(e.getKey());
            if (kept.size() >= 20) break;
        }
        return kept;
    }

    // ================= 场景 =================

    private static List<DramaModel.Scene> buildScenes(List<DramaModel.Chapter> chapters,
                                                     List<String> characterNames, List<String> locations) {
        List<DramaModel.Scene> scenes = new ArrayList<>();
        int global = 0;
        String lastTime = "日间";

        for (DramaModel.Chapter ch : chapters) {
            List<String> paras = new ArrayList<>();
            for (String p : ch.text.split("\\n+")) {
                String t = p.trim();
                if (!t.isEmpty() && t.length() > 1) paras.add(t);
            }
            if (paras.isEmpty()) continue;

            List<List<String>> groups = new ArrayList<>();
            List<String> current = new ArrayList<>();
            int charCount = 0;
            int openQuotes = 0;
            for (String p : paras) {
                boolean startsNewTime = false;
                for (String t : TIMES) {
                    if (p.startsWith(t) || p.substring(0, Math.min(6, p.length())).contains(t)) {
                        startsNewTime = true;
                        break;
                    }
                }
                boolean longEnough = charCount > 1200 || current.size() >= 11;
                // 一句话说到一半（引号没闭合）不切场，否则成片就断在半句上
                boolean midLine = openQuotes > 0;
                if (!current.isEmpty() && !midLine && (longEnough || (startsNewTime && current.size() >= 3))) {
                    groups.add(current);
                    current = new ArrayList<>();
                    charCount = 0;
                    openQuotes = 0;
                }
                current.add(p);
                charCount += p.length();
                openQuotes += count(p, '“') - count(p, '”');
                if (openQuotes < 0) openQuotes = 0;
            }
            if (!current.isEmpty()) groups.add(current);

            // 章尾只剩一两行时并回上一场，别单独成一场空镜
            if (groups.size() >= 2) {
                List<String> last = groups.get(groups.size() - 1);
                int len = 0;
                for (String x : last) len += x.length();
                if (len < 170) {
                    groups.get(groups.size() - 2).addAll(last);
                    groups.remove(groups.size() - 1);
                }
            }

            for (List<String> group : groups) {
                StringBuilder jb = new StringBuilder();
                for (String g : group) jb.append(g).append("\n");
                String joined = jb.toString();

                String location = pickPlace(joined, locations);
                if (location == null) {
                    Matcher pm = PLACE_AFTER_VERB.matcher(joined);
                    if (pm.find()) location = pm.group(1);
                    if (location == null) {
                        String s = TextEngine.stripTitle(ch.title);
                        // 章节名像地点才拿来当地点，否则不要硬凑（“夜话”不是地方）
                        location = s.matches(".*(客栈|酒楼|茶馆|书院|寺|观|宫|山庄|山谷|洞|屋|房|室|院|巷|街|楼|厅|堂|城|山|河|湖|船|门口|树下|廊).*")
                                ? s : "未标注地点";
                    }
                }

                boolean explicitTime = false;
                String timeHint = lastTime;
                for (String t : TIME_HINTS) {
                    if (joined.contains(t)) { timeHint = t; explicitTime = true; break; }
                }
                if (!explicitTime) {
                    if (joined.contains("深夜") || joined.contains("入夜") || joined.contains("夜里")
                            || joined.contains("月色") || joined.contains("月光")) {
                        timeHint = "夜";
                    } else {
                        timeHint = lastTime;   // 没写时间就沿上一场，不要每场都重置成日间
                    }
                }
                lastTime = timeHint;

                boolean dayJump = containsAny(joined, "次日", "第二天", "翌日", "隔天",
                        "三日后", "三天后", "数日后", "几天后", "半月后", "半年后", "一年后", "多年后");

                List<String> chars = new ArrayList<>();
                for (String name : characterNames) {
                    if (joined.contains(name) && chars.size() < 6) chars.add(name);
                }
                chars.sort((x, y) -> joined.indexOf(x) - joined.indexOf(y));

                DramaModel.Scene sc = new DramaModel.Scene();
                global++;
                sc.index = global;
                sc.chapterIndex = ch.index;
                sc.location = location;
                sc.timeHint = timeHint;
                sc.explicitTime = explicitTime;
                sc.dayJump = dayJump;
                sc.title = chars.isEmpty() ? location : location + "·" + chars.get(0);
                sc.characters = chars;
                sc.paragraphs = group;
                sc.dialogues = extractDialogues(group, characterNames);
                scenes.add(sc);
            }
        }
        linkSequence(scenes);
        return scenes;
    }

    /** 给每一场标上「怎么从上一场过来的」，这是成片不出现断片的地基 */
    private static void linkSequence(List<DramaModel.Scene> scenes) {
        DramaModel.Scene prev = null;
        for (DramaModel.Scene s : scenes) {
            if (prev == null) {
                s.bridge = "开场";
                s.timeSlot = 0;
            } else {
                boolean same = samePlace(prev.location, s.location);
                boolean timeJump = s.dayJump || (s.explicitTime && !s.timeHint.equals(prev.timeHint));
                if (same && !timeJump) s.bridge = "承接";
                else if (same) s.bridge = "时间";
                else if (!timeJump) s.bridge = "空间";
                else s.bridge = "时空";
                s.timeSlot = prev.timeSlot + (timeJump || s.dayJump ? 1 : 0);
                s.prevTail = tailOf(prev);
            }
            prev = s;
        }
    }

    private static String tailOf(DramaModel.Scene s) {
        String tail = "";
        if (!s.paragraphs.isEmpty()) {
            String p = s.paragraphs.get(s.paragraphs.size() - 1).trim();
            tail = p.length() <= 56 ? p : p.substring(p.length() - 56);
        }
        if (!s.dialogues.isEmpty()) {
            DramaModel.Dialogue d = s.dialogues.get(s.dialogues.size() - 1);
            tail = tail + " 「" + (d.line.length() > 30 ? d.line.substring(0, 30) : d.line) + "」";
        }
        return tail.length() > 110 ? tail.substring(0, 110) : tail;
    }

    private static boolean samePlace(String a, String b) {
        if (a == null || b == null) return false;
        String x = a.replace("未标注地点", "").trim();
        String y = b.replace("未标注地点", "").trim();
        if (x.isEmpty() || y.isEmpty()) return false;
        return x.equals(y) || x.contains(y) || y.contains(x);
    }

    private static int occurrences(String s, String key) {
        int n = 0, i = 0;
        while (true) {
            int k = s.indexOf(key, i);
            if (k < 0) break;
            n++;
            i = k + key.length();
        }
        return n;
    }

    /**
     * 这一场到底在哪：全书地点和常见场所词一起比，谁先被“真正提到”就算谁。
     * “远处的山门”“对面城门”这种只是望见的，不算。
     */
    private static String pickPlace(String text, List<String> known) {
        String best = null;
        int bestAt = Integer.MAX_VALUE;
        for (String l : known) {
            int at = firstRealIndex(text, l);
            if (at >= 0 && (at < bestAt || (at == bestAt && best != null && l.length() > best.length()))) {
                bestAt = at;
                best = l;
            }
        }
        for (String pn : PLACE_NOUNS) {
            int at = firstRealIndex(text, pn);
            if (at >= 0 && (at < bestAt || (at == bestAt && best != null && pn.length() > best.length()))) {
                bestAt = at;
                best = pn;
            }
        }
        return best;
    }

    /** 第一次“真的在这”的出现位置，跳过“远处的山门”这种远景指代 */
    private static int firstRealIndex(String s, String key) {
        int from = 0;
        while (true) {
            int idx = s.indexOf(key, from);
            if (idx < 0) return -1;
            String pre = s.substring(Math.max(0, idx - 14), idx);
            if (!containsAny(pre, "远处", "对面", "尽头", "天边", "雾里", "那头", "望着", "望向",
                    "看向", "只见", "朝着")) {
                return idx;
            }
            from = idx + key.length();
        }
    }

    private static boolean containsAny(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    private static List<DramaModel.Dialogue> extractDialogues(List<String> paragraphs, List<String> characters) {
        List<DramaModel.Dialogue> out = new ArrayList<>();
        for (String p : paragraphs) {
            Matcher q = QUOTES.matcher(p);
            while (q.find()) {
                String line = q.group(1).trim();
                if (line.isEmpty()) continue;
                String before = p.substring(0, q.start());
                String after = p.substring(q.end());

                String speaker = null;
                Matcher mb = ATTR_BEFORE.matcher(before);
                if (mb.find()) speaker = mb.group(1);
                if (speaker == null) {
                    Matcher ma = ATTR_AFTER.matcher(after);
                    if (ma.find()) speaker = ma.group(1);
                }
                if (speaker == null) {
                    String tail = before.length() > 20 ? before.substring(before.length() - 20) : before;
                    for (String c : characters) if (tail.contains(c)) { speaker = c; break; }
                }
                if (speaker == null) {
                    String head = after.length() > 20 ? after.substring(0, 20) : after;
                    for (String c : characters) if (head.contains(c)) { speaker = c; break; }
                }
                if (speaker == null || !characters.contains(speaker)) speaker = "旁白";

                String context = before.length() > 24 ? before.substring(before.length() - 24) : before;
                String emotion = "平静";
                for (String[] rule : EMOTIONS) {
                    for (String kw : rule[1].split("\\|")) {
                        if (context.contains(kw)) { emotion = rule[0]; break; }
                    }
                    if (!"平静".equals(emotion)) break;
                }
                out.add(new DramaModel.Dialogue(speaker, line, emotion));
                if (out.size() >= 40) return out;
            }
        }
        return out;
    }

    static String summary(String text, int max) {
        String cleaned = text.replaceAll("\\s+", " ").trim();
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max) + "…";
    }

    private DramaAnalyzer() {}
}