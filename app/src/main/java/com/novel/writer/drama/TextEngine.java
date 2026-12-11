package com.novel.writer.drama;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 编码识别 + 章节切分（移植自文剧工坊 TextEngine / ChapterSplitter） */
final class TextEngine {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Charset GBK = Charset.forName("GBK");
    private static final String NUM = "0-9一二三四五六七八九十百千零〇两";

    private static final Pattern CHAPTER = Pattern.compile(
            "^[ \\t　]*((?:第[" + NUM + "\\\\d]{1,8}[章回节卷篇幕][^\\n]{0,28})"
                    + "|(?:楔子|序章|序言|尾声|后记|终章|番外[^\\n]{0,20})"
                    + "|(?:Chapter[ \\t]+\\d+[^\\n]{0,40}))[ \\t　]*$",
            Pattern.MULTILINE);

    static String decode(byte[] bytes) {
        byte[] raw = stripBom(bytes);
        String strict = null;
        try {
            strict = UTF8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(raw)).toString();
        } catch (Exception ignored) {
        }
        if (strict != null && strict.indexOf('\uFFFD') < 0) return normalize(strict);

        String asUtf8 = new String(raw, UTF8);
        String asGbk;
        try {
            asGbk = new String(raw, GBK);
        } catch (Exception e) {
            asGbk = asUtf8;
        }
        return normalize(score(asGbk) > score(asUtf8) ? asGbk : asUtf8);
    }

    private static byte[] stripBom(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xff) == 0xEF && (b[1] & 0xff) == 0xBB && (b[2] & 0xff) == 0xBF) {
            byte[] out = new byte[b.length - 3];
            System.arraycopy(b, 3, out, 0, out.length);
            return out;
        }
        return b;
    }

    private static int score(String s) {
        int v = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\uFFFD') v -= 30;
            else if (c >= 0x4E00 && c <= 0x9FFF) v += 3;
            else if ("，。！？、；：“”‘’（）《》…—".indexOf(c) >= 0) v += 2;
            else if (c == '\n' || c == '\r' || c == ' ') v += 1;
            else if (c < 32) v -= 10;
        }
        return v;
    }

    static String normalize(String in) {
        if (in == null) return "";
        String s = in.replace("\r\n", "\n").replace('\r', '\n').replace("\uFEFF", "");
        s = s.replaceAll("[ \\t\u00A0]+\\n", "\n");
        s = s.replaceAll("\\n{3,}", "\n\n");
        return s.trim();
    }

    static List<DramaModel.Chapter> split(String text) {
        List<DramaModel.Chapter> out = new ArrayList<>();
        String clean = normalize(text);
        if (clean.isEmpty()) return out;

        List<int[]> spans = new ArrayList<>();   // {start, end} 标题所在区间
        List<String> titles = new ArrayList<>();
        Matcher m = CHAPTER.matcher(clean);
        while (m.find()) {
            spans.add(new int[]{m.start(), m.end()});
            titles.add(m.group().trim().replaceAll("[ \\t　]+", " "));
        }

        if (spans.size() >= 2) {
            List<DramaModel.Chapter> list = new ArrayList<>();
            String preface = clean.substring(0, spans.get(0)[0]).trim();
            if (preface.length() >= 200) list.add(new DramaModel.Chapter(0, "序言", preface));
            for (int i = 0; i < spans.size(); i++) {
                int start = spans.get(i)[1];
                int end = i + 1 < spans.size() ? spans.get(i + 1)[0] : clean.length();
                String body = clean.substring(start, end).trim();
                String title = titles.get(i);
                if (title.isEmpty()) title = "第" + (i + 1) + "节";
                list.add(new DramaModel.Chapter(list.size(), title, body));
            }
            if (!list.isEmpty()) return list;
        }

        String[] paras = clean.split("\\n+");
        List<String> ps = new ArrayList<>();
        for (String p : paras) {
            String t = p.trim();
            if (!t.isEmpty()) ps.add(t);
        }
        if (ps.size() <= 1) {
            if (clean.length() <= 2000) {
                out.add(new DramaModel.Chapter(0, "全文", clean));
                return out;
            }
            int start = 0;
            while (start < clean.length()) {
                int end = Math.min(start + 1500, clean.length());
                int cut = end;
                if (end < clean.length()) {
                    String window = clean.substring(start, end);
                    int lastStop = -1;
                    for (int i = window.length() - 1; i >= 0; i--) {
                        char c = window.charAt(i);
                        if (c == '。' || c == '！' || c == '？' || c == '\n') { lastStop = i; break; }
                    }
                    if (lastStop > 600) cut = start + lastStop + 1;
                }
                String body = clean.substring(start, cut).trim();
                if (!body.isEmpty()) out.add(new DramaModel.Chapter(out.size(), "第" + (out.size() + 1) + "节", body));
                start = cut;
            }
            if (out.isEmpty()) out.add(new DramaModel.Chapter(0, "全文", clean));
            return out;
        }

        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String p : ps) {
            sb.append(p).append("\n\n");
            count += p.length();
            if (count >= 1800) {
                out.add(new DramaModel.Chapter(out.size(), "第" + (out.size() + 1) + "节", sb.toString().trim()));
                sb.setLength(0);
                count = 0;
            }
        }
        if (sb.length() > 0) out.add(new DramaModel.Chapter(out.size(), "第" + (out.size() + 1) + "节", sb.toString().trim()));
        return out;
    }

    static String stripTitle(String title) {
        if (title == null) return "";
        return title.replaceAll("^第[" + NUM + "]+[章回节卷篇幕]", "").trim();
    }

    private TextEngine() {}
}