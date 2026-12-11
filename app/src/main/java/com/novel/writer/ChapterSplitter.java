package com.novel.writer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 离线分章引擎（本地规则 + 启发式，不联网、不消耗 AI Key）。
 *
 * 职责：
 * 1. 读入整本小说纯文本（自动识别 UTF-8 / GB18030 编码）；
 * 2. 识别「第X章 / 第X回 / 第X节 / 楔子 / 序章 / 番外 / Chapter N / 卷」等章节标题，切成章；
 * 3. 没有章节标题时，按段落边界自动均分（默认约 2200 字一段），保证一章一章能读；
 * 4. 每章内部再切成一句一句，供分段改写逐句处理。
 */
public class ChapterSplitter {

    /** 一章：所属书、标题、句子区间 [start, end)、字数 */
    public static class Chapter {
        public String book = "";
        public String title = "";
        public int start = 0;
        public int end = 0;
        public int chars = 0;

        public Chapter() {}

        public Chapter(String book, String title, int start, int end, int chars) {
            this.book = book; this.title = title; this.start = start; this.end = end; this.chars = chars;
        }

        public int count() { return Math.max(0, end - start); }
    }

    /** 分章结果：全书句子 + 章节表 + 给人看的识别说明 */
    public static class Result {
        public List<String> sentences = new ArrayList<>();
        public List<Chapter> chapters = new ArrayList<>();
        public String note = "";
        public String book = "";
        /** 识别到的章节标题行数（0 表示原文没有章节标题） */
        public int headings = 0;
    }

    /** 自动识别章节标题 */
    public static final int MODE_AUTO = 0;
    /** 忽略标题，按字数均分 */
    public static final int MODE_BY_CHARS = 1;

    public static final int DEFAULT_CHUNK = 2200;

    private static final Pattern P_CHAPTER = Pattern.compile(
            "^第\\s*[0-9０-９一二三四五六七八九十百千万零〇两]{1,10}\\s*[章回节篇](.*)$");
    private static final Pattern P_VOLUME = Pattern.compile(
            "^第\\s*[0-9０-９一二三四五六七八九十百千万零〇两]{1,10}\\s*卷(.*)$");
    private static final Pattern P_SPECIAL = Pattern.compile(
            "^(楔子|序章|序言|引子|前言|后记|尾声|终章|大结局|番外)[\\s\\S]{0,40}$");
    private static final Pattern P_EN = Pattern.compile(
            "^(chapter|CHAPTER|Chapter)\\s*[0-9]{1,4}[\\s\\S]{0,40}$");
    private static final Pattern P_NUM = Pattern.compile("^[0-9]{1,3}\\s*[、.．:：]\\s*\\S[\\s\\S]{0,30}$");
    private static final Pattern P_END_PUNCT = Pattern.compile(".*[。！？；，,！”』」]$");

    // ===== 编码读取 =====

    /** 读整个流并按 UTF-8 / GB18030 自动判定解码 */
    public static String readText(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return decode(bos.toByteArray());
    }

    public static String decode(byte[] raw) {
        if (raw == null || raw.length == 0) return "";
        int start = 0;
        // 去掉 UTF-8 BOM
        if (raw.length >= 3 && (raw[0] & 0xFF) == 0xEF && (raw[1] & 0xFF) == 0xBB && (raw[2] & 0xFF) == 0xBF) start = 3;
        String utf8 = strictDecode(raw, start, "UTF-8");
        if (utf8 != null) return normalize(utf8);
        String gb = strictDecode(raw, start, "GB18030");
        if (gb != null) return normalize(gb);
        return normalize(new String(raw, start, raw.length - start, Charset.forName("UTF-8")));
    }

    private static String strictDecode(byte[] raw, int start, String charset) {
        try {
            return Charset.forName(charset).newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(raw, start, raw.length - start)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /** 统一换行、全角空格、去掉零宽字符 */
    public static String normalize(String s) {
        if (s == null) return "";
        String t = s.replace("\r\n", "\n").replace("\r", "\n");
        t = t.replace('\u3000', ' ').replace("\uFEFF", "");
        t = t.replaceAll("[\\u200B-\\u200D\\u2060]", "");
        t = t.replaceAll("\n{3,}", "\n\n");
        return t.trim();
    }

    // ===== 切句 =====

    private static boolean isTerminator(char c) {
        return c == '。' || c == '！' || c == '？' || c == '；' || c == '…' || c == '!' || c == '?';
    }

    private static boolean isClosingQuote(char c) {
        return c == '”' || c == '』' || c == '」' || c == '）' || c == ')' || c == '"' || c == '’';
    }

    /** 一段文字切成句子：终结符（。！？；…）后断开，后引号/后括号跟着上一句走 */
    public static List<String> sentences(String paragraph) {
        List<String> out = new ArrayList<>();
        if (paragraph == null || paragraph.trim().isEmpty()) return out;
        StringBuilder cur = new StringBuilder();
        String p = paragraph.trim();
        char[] cs = p.toCharArray();
        for (int i = 0; i < cs.length; i++) {
            char c = cs[i];
            cur.append(c);
            boolean end = isTerminator(c);
            if (!end && c == '.') {
                // 英文句点：只有后面是空格或结尾才当断句，避免切开 3.5 之类
                end = (i + 1 >= cs.length) || cs[i + 1] == ' ' || cs[i + 1] == '\n' || cs[i + 1] == '”';
            }
            if (end) {
                while (i + 1 < cs.length) {
                    char nx = cs[i + 1];
                    if (isTerminator(nx) || nx == '…' || isClosingQuote(nx)) {
                        cur.append(cs[++i]);
                    } else break;
                }
                String s = cur.toString().trim();
                if (!s.isEmpty()) out.add(s);
                cur.setLength(0);
            }
        }
        String tail = cur.toString().trim();
        if (!tail.isEmpty()) out.add(tail);
        return out;
    }

    /** 整段文本切句（保留段落边界，空行分段） */
    public static List<String> sentencesOfText(String text) {
        List<String> out = new ArrayList<>();
        String[] blocks = normalize(text).split("\n+");
        for (String b : blocks) out.addAll(sentences(b));
        return out;
    }

    // ===== 分章 =====

    /** 去掉行首的「正文」「【正文】」等版式前缀 */
    static String stripLead(String raw) {
        String t = raw == null ? "" : raw.trim();
        t = t.replaceAll("^[【\\[（(]\\s*正文\\s*[】\\]）)]\\s*", "");
        t = t.replaceAll("^正文[\\s:：·]+", "");
        return t.trim();
    }

    /** 是不是「第X卷」这种卷名（卷名不单独成章，只做后续章题前缀） */
    static boolean isVolume(String rawLine) {
        return P_VOLUME.matcher(stripLead(rawLine)).matches();
    }

    /** 判断一行是不是章节标题 */
    static boolean isHeading(String rawLine) {
        String line = stripLead(rawLine);
        if (line.isEmpty() || line.length() > 40) return false;
        if (P_END_PUNCT.matcher(line).matches()) return false; // 以句读结尾的多半是正文
        if (P_CHAPTER.matcher(line).matches()) return true;
        if (P_VOLUME.matcher(line).matches()) return true;
        if (P_SPECIAL.matcher(line).matches()) return true;
        if (P_EN.matcher(line).matches()) return true;
        // 「1、标题」这种，要求很短且没有句读，降低误判
        if (line.length() <= 20 && !line.contains("。") && !line.contains("，") && !line.contains("？")
                && !line.contains("！") && P_NUM.matcher(line).matches()) return true;
        return false;
    }

    public static Result split(String text, String bookName) {
        return split(text, bookName, MODE_AUTO, DEFAULT_CHUNK);
    }

    /**
     * @param mode       MODE_AUTO 优先按章节标题；MODE_BY_CHARS 强制按字数均分
     * @param chunkChars 均分时每段的目标字数
     */
    public static Result split(String text, String bookName, int mode, int chunkChars) {
        Result r = new Result();
        r.book = bookName == null ? "" : bookName;
        if (chunkChars < 500) chunkChars = 500;
        String t = normalize(text);
        if (t.isEmpty()) { r.note = "正文为空"; return r; }

        if (mode == MODE_AUTO) {
            splitByHeadings(t, r);
            // 至少识别出一个有内容的章，就按标题分（粘贴单章时也能保留章名）
            if (r.chapters.size() >= 2
                    || (r.headings >= 1 && r.chapters.size() == 1
                    && r.chapters.get(0).chars >= 300 && r.sentences.size() >= 8)) {
                r.note = "按章节标题识别出 " + r.chapters.size() + " 章";
                return r;
            }
        }
        // 没有章节标题（或用户强制按字数）：按字数在段落边界均分
        Result byChars = splitByChars(t, r.book, chunkChars);
        byChars.book = r.book;
        byChars.note = (mode == MODE_AUTO)
                ? "未识别到章节标题，已按约 " + chunkChars + " 字自动分 " + byChars.chapters.size() + " 段"
                : "已按约 " + chunkChars + " 字强制分成 " + byChars.chapters.size() + " 段";
        return byChars;
    }

    private static void splitByHeadings(String text, Result r) {
        String[] lines = text.split("\n", -1);
        String curTitle = null;
        String volPrefix = "";
        List<String> paras = new ArrayList<>();
        StringBuilder para = new StringBuilder();
        int startIdx = 0;

        for (String line : lines) {
            String lineTrim = line.trim();
            if (lineTrim.isEmpty()) {
                flushPara(paras, para);
                continue;
            }
            String norm = stripLead(lineTrim);
            if (isVolume(norm)) {
                // 卷名不单独成章：收掉前面内容，之后每章标题带上「第X卷」
                flushPara(paras, para);
                if (curTitle != null) {
                    addChapter(r, curTitle, startIdx, paras);
                    paras.clear();
                    startIdx = r.sentences.size();
                    curTitle = null;
                } else if (hasAnySentence(paras)) {
                    addChapter(r, "开篇", startIdx, paras);
                    paras.clear();
                    startIdx = r.sentences.size();
                }
                volPrefix = norm + " ";
                continue;
            }
            if (isHeading(norm)) {
                r.headings++;
                flushPara(paras, para);
                if (curTitle != null) addChapter(r, curTitle, startIdx, paras);
                else if (hasAnySentence(paras)) addChapter(r, "开篇", startIdx, paras);
                paras.clear();
                startIdx = r.sentences.size();
                curTitle = volPrefix + norm;
            } else {
                para.append(lineTrim);
            }
        }
        flushPara(paras, para);
        if (curTitle != null) addChapter(r, curTitle, startIdx, paras);
        else if (hasAnySentence(paras)) addChapter(r, "全文", startIdx, paras);
    }

    private static void flushPara(List<String> paras, StringBuilder para) {
        if (para.length() > 0) {
            paras.add(para.toString());
            para.setLength(0);
        }
    }

    private static boolean hasAnySentence(List<String> paras) {
        for (String p : paras) if (!p.trim().isEmpty()) return true;
        return false;
    }

    private static void addChapter(Result r, String title, int startIdx, List<String> paras) {
        int before = r.sentences.size();
        int chars = 0;
        for (String p : paras) {
            List<String> ss = sentences(p);
            for (String s : ss) {
                r.sentences.add(s);
                chars += s.length();
            }
        }
        if (r.sentences.size() == before) return; // 空章不建
        r.chapters.add(new Chapter(r.book, cleanTitle(title), startIdx, r.sentences.size(), chars));
    }

    private static Result splitByChars(String text, String book, int chunkChars) {
        Result r = new Result();
        r.book = book == null ? "" : book;
        List<String> all = sentencesOfText(text);
        if (all.isEmpty()) { r.note = "正文为空"; return r; }
        int i = 0, part = 1;
        while (i < all.size()) {
            int startIdx = r.sentences.size();
            int chars = 0;
            while (i < all.size() && (chars < chunkChars || chars == 0)) {
                String s = all.get(i++);
                r.sentences.add(s);
                chars += s.length();
            }
            String title = "第 " + part + " 段（约 " + chars + " 字）";
            r.chapters.add(new Chapter(r.book, title, startIdx, r.sentences.size(), chars));
            part++;
        }
        return r;
    }

    /** 把过长的章（默认 >9000 字）再拆成上/中/下，避免一章几万字 */
    public static void splitLongChapters(Result r, int maxChars) {
        if (r == null || r.chapters.isEmpty()) return;
        if (maxChars < 1000) maxChars = 1000;
        List<Chapter> out = new ArrayList<>();
        for (Chapter ch : r.chapters) {
            if (ch.chars <= maxChars) { out.add(ch); continue; }
            int parts = (int) Math.ceil(ch.chars / (double) maxChars);
            int per = (int) Math.ceil(ch.count() / (double) parts);
            for (int k = 0; k < parts; k++) {
                int s = ch.start + k * per;
                int e = Math.min(ch.end, s + per);
                if (s >= e) break;
                int chars = 0;
                for (int i = s; i < e; i++) chars += r.sentences.get(i).length();
                String suffix;
                if (parts == 2) suffix = k == 0 ? "（上）" : "（下）";
                else if (parts == 3) suffix = k == 0 ? "（上）" : (k == 1 ? "（中）" : "（下）");
                else suffix = "（" + (k + 1) + "/" + parts + "）";
                out.add(new Chapter(ch.book, ch.title + suffix, s, e, chars));
            }
        }
        r.chapters = out;
    }

    private static String cleanTitle(String t) {
        String s = t == null ? "" : t.trim();
        s = s.replaceAll("^正文[\\s:：]*", "");
        s = s.replaceAll("[\\s　]+", " ");
        if (s.length() > 40) s = s.substring(0, 40);
        return s;
    }

    /** 合并多本书的分章结果（句子下标整体后移） */
    public static Result merge(List<Result> parts) {
        Result all = new Result();
        int base = 0;
        for (Result p : parts) {
            if (p == null || p.sentences.isEmpty()) continue;
            all.sentences.addAll(p.sentences);
            for (Chapter c : p.chapters) {
                all.chapters.add(new Chapter(c.book, c.title, c.start + base, c.end + base, c.chars));
            }
            base = all.sentences.size();
        }
        all.note = "共 " + parts.size() + " 份文稿，" + all.chapters.size() + " 章，" + all.sentences.size() + " 句";
        return all;
    }
}