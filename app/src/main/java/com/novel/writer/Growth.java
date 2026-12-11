package com.novel.writer;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

/**
 * 创作成长体系：等级 Lv.1 ~ Lv.100（v1.81 起大幅提高难度，并加硬性晋级条件）。
 *
 * 经验：每写 1 个字 = 0.1 经验；每使用 1 分钟 = 2 经验（字数与时长合并累计）。
 * 升级需要同时满足两件事：
 *   ① 经验攒够（needFor 规定的本级门槛）；
 *   ② 硬性晋级条件全部达成 —— 累计完成章节 / 完结整本 / 分段改写句数。
 * 只满足经验、条件不达标时，等级会卡在当前级，不会虚高。
 */
public class Growth {

    private static final String PREF = "growth_stats";
    private static final String KEY_SECONDS = "use_seconds";

    /** 经验换算：1 字 = 0.1 经验（按整十折算，避免浮点误差） */
    private static final int CHARS_PER_EXP = 10;
    /** 1 分钟 = 2 经验，即 1 秒 = 1/30 经验 */
    private static final int SECONDS_PER_EXP = 30;

    public static final int MAX_LEVEL = 100;

    // ---------- 使用时长 ----------
    public static long totalSeconds(Context c) {
        try {
            return pref(c).getLong(KEY_SECONDS, 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    public static void addSeconds(Context c, int seconds) {
        if (seconds <= 0) return;
        try {
            long now = totalSeconds(c) + seconds;
            pref(c).edit().putLong(KEY_SECONDS, now).apply();
        } catch (Exception ignore) {}
    }

    // ---------- 写作字数 ----------
    /** 全部作品正文的有效字数（不含空白），外加分段改写已产出的改写字数 */
    public static long totalChars(Context c) {
        long n = 0;
        try {
            AppState st = AppState.get();
            if (st != null && st.books != null) {
                for (AppState.Book b : st.books) {
                    if (b == null || b.textChapters == null) continue;
                    for (AppState.TextChapter ch : b.textChapters) {
                        if (ch == null || ch.sentences == null) continue;
                        n += countChars(ch.sentences);
                    }
                }
            }
        } catch (Exception ignore) {}
        // 分段改写产物：改写_rewrite.txt 里已有的内容也算写作量
        try {
            File f = new File(rewriteDir(c), "改写_rewrite.txt");
            if (f.exists()) n += countChars(readAll(f));
        } catch (Exception ignore) {}
        return n;
    }

    private static File rewriteDir(Context c) {
        File base = null;
        try {
            base = c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS);
        } catch (Exception ignore) {}
        if (base == null) base = new File(c.getFilesDir(), "docs");
        return base;
    }

    private static String readAll(File f) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        } catch (Exception ignore) {}
        return sb.toString();
    }

    private static long countChars(String s) {
        if (s == null || s.isEmpty()) return 0;
        long n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (!Character.isWhitespace(ch)) n++;
        }
        return n;
    }

    // ---------- 经验与等级 ----------
    /** 累计经验：字数 10 字 = 1 点，时长 30 秒 = 1 点 */
    public static long totalExp(Context c) {
        return totalChars(c) / CHARS_PER_EXP + totalSeconds(c) / SECONDS_PER_EXP;
    }

    /** 从 level 升到 level+1 需要的经验（1~99 有效）；难度逐级抬升 */
    public static long needFor(int level) {
        if (level >= MAX_LEVEL) return 0;
        return 120 + 55L * (level - 1);
    }

    // ---------- 硬性晋级条件 ----------
    /** 累计完成章节数（正文非空的章节） */
    public static int chaptersDone(Context c) {
        int n = 0;
        try {
            AppState st = AppState.get();
            if (st != null && st.books != null) {
                for (AppState.Book b : st.books) {
                    if (b == null || b.textChapters == null) continue;
                    for (AppState.TextChapter ch : b.textChapters) {
                        if (ch == null) continue;
                        if (ch.sentences != null && !ch.sentences.trim().isEmpty()) n++;
                    }
                }
            }
        } catch (Exception ignore) {}
        return n;
    }

    /** 已完结整本（每章正文都写完的书） */
    public static int booksDone(Context c) {
        int n = 0;
        try {
            AppState st = AppState.get();
            if (st != null && st.books != null) {
                for (AppState.Book b : st.books) {
                    if (b == null || b.textChapters == null || b.textChapters.length == 0) continue;
                    boolean all = true;
                    for (AppState.TextChapter ch : b.textChapters) {
                        if (ch == null || ch.sentences == null || ch.sentences.trim().isEmpty()) {
                            all = false;
                            break;
                        }
                    }
                    if (all) n++;
                }
            }
        } catch (Exception ignore) {}
        return n;
    }

    /** 分段改写累计句数：改写_rewrite.txt 里非空的行 */
    public static int rewriteDone(Context c) {
        int n = 0;
        try {
            File f = new File(rewriteDir(c), "改写_rewrite.txt");
            if (!f.exists()) return 0;
            BufferedReader r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.trim().isEmpty()) n++;
            }
            r.close();
        } catch (Exception ignore) {}
        return n;
    }

    /** 目标等级 L 的硬性门槛：完成章节数 */
    public static int gateChapters(int level) {
        if (level <= 2) return 1;
        return Math.max(1, level / 2);
    }

    /** 目标等级 L 的硬性门槛：完结整本数（每 10 级 1 本） */
    public static int gateBooks(int level) {
        return level / 10;
    }

    /** 目标等级 L 的硬性门槛：分段改写句数（每级 +8 句，Lv.10 要 80 句≈4 章） */
    public static int gateRewrite(int level) {
        return level * 8;
    }

    /** 只靠经验能到的等级（不含硬性条件） */
    public static int expLevel(Context c) {
        long exp = totalExp(c);
        long used = 0;
        for (int lv = 1; lv < MAX_LEVEL; lv++) {
            long need = needFor(lv);
            if (exp < used + need) return lv;
            used += need;
        }
        return MAX_LEVEL;
    }

    /** 硬性条件是否满足目标等级 */
    public static boolean gateOk(Context c, int level) {
        if (level <= 1) return true;
        return chaptersDone(c) >= gateChapters(level)
                && booksDone(c) >= gateBooks(level)
                && rewriteDone(c) >= gateRewrite(level);
    }

    /** 最终等级：经验等级被硬性条件向下压制 */
    public static int level(Context c) {
        int lv = expLevel(c);
        while (lv > 1 && !gateOk(c, lv)) lv--;
        return lv;
    }

    /** 当前等级内已获得的经验 */
    public static long expInLevel(Context c) {
        long exp = totalExp(c);
        long used = 0;
        for (int lv = 1; lv < MAX_LEVEL; lv++) {
            long need = needFor(lv);
            if (exp < used + need) return exp - used;
            used += need;
        }
        return 0;
    }

    /** 当前等级到下一级需要的经验；满级返回 0 */
    public static long needThisLevel(Context c) {
        int lv = level(c);
        return needFor(lv);
    }

    /** 进度百分比 0~1；经验够了但硬条件没达成时固定显示 100%（停滞） */
    public static float progress(Context c) {
        int lv = level(c);
        long need = needFor(lv);
        if (need <= 0) return 1f;
        float p = expInLevel(c) / (float) need;
        if (p < 0) p = 0;
        if (p > 1) p = 1;
        return p;
    }

    /** 经验是否已够升下一级（此时若等级不动，说明卡在硬性条件） */
    public static boolean expReadyForNext(Context c) {
        int lv = level(c);
        if (lv >= MAX_LEVEL) return false;
        return expInLevel(c) >= needFor(lv);
    }

    /** 一句话说明还差什么才能升级，用于账号页/首页提示 */
    public static String gateMissText(Context c) {
        int lv = level(c);
        if (lv >= MAX_LEVEL) return "已达最高等级";
        int target = lv + 1;
        StringBuilder sb = new StringBuilder();
        int needCh = gateChapters(target), haveCh = chaptersDone(c);
        int needBk = gateBooks(target), haveBk = booksDone(c);
        int needRw = gateRewrite(target), haveRw = rewriteDone(c);
        if (haveCh < needCh) sb.append("完成章节 ").append(haveCh).append("/").append(needCh);
        if (needBk > 0 && haveBk < needBk) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("完结整本 ").append(haveBk).append("/").append(needBk);
        }
        if (haveRw < needRw) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("分段改写 ").append(haveRw).append("/").append(needRw).append(" 句");
        }
        if (sb.length() == 0) return "条件已达成，攒够经验即可升级";
        return sb.toString();
    }

    /** 等级称号 */
    public static String title(int level) {
        if (level >= 100) return "传说执笔人";
        if (level >= 90) return "文豪";
        if (level >= 80) return "叙事大师";
        if (level >= 70) return "世界构筑者";
        if (level >= 60) return "灵感术士";
        if (level >= 50) return "故事织者";
        if (level >= 40) return "章回匠人";
        if (level >= 30) return "笔耕不辍";
        if (level >= 20) return "文思渐起";
        if (level >= 10) return "落墨学徒";
        return "初执笔";
    }

    /** 已累计使用时长，格式化「X 小时 Y 分」 */
    public static String durationText(Context c) {
        long sec = totalSeconds(c);
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        if (h <= 0) return m + " 分钟";
        return h + " 小时 " + m + " 分";
    }

    /** 字数格式化：1234 / 1.2 万 */
    public static String charsText(Context c) {
        long n = totalChars(c);
        if (n < 10000) return n + " 字";
        return String.format(java.util.Locale.CHINA, "%.1f 万字", n / 10000f);
    }

    private static SharedPreferences pref(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
