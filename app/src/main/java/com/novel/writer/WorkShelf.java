package com.novel.writer;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;

/**
 * 作品书架：把「分段改写」的成品入册成作品、导出作品（含简介与封面）。
 * 与 Growth / AccountActivity 共用 AppState.Book，不新增数据结构。
 */
public class WorkShelf {

    /** 分段改写成品 → 新建一部作品（source=rewrite，便于在我的作品里区分来源） */
    public static AppState.Book createFromRewrite(Context c, String title, String intro, String text) {
        AppState st = AppState.get();
        AppState.Book b = new AppState.Book("book_" + System.currentTimeMillis());
        b.customTitle = title == null ? "" : title.trim();
        b.intro = intro == null ? "" : intro.trim();
        b.source = "rewrite";
        b.mode = "fast";
        b.stage = 7;
        b.chapterCount = 1;
        AppState.TextChapter ch = new AppState.TextChapter("第一章");
        ch.sentences = text == null ? "" : text;
        b.textChapters = new AppState.TextChapter[]{ch};
        b.updatedAt = System.currentTimeMillis();
        b.analysis = "";

        AppState.Book[] nb = new AppState.Book[st.books == null ? 1 : st.books.length + 1];
        if (st.books != null) System.arraycopy(st.books, 0, nb, 0, st.books.length);
        nb[nb.length - 1] = b;
        st.books = nb;
        st.currentBook = nb.length - 1;
        st.save(c);
        AppLog.log(c, AppLog.SAVE, "分段改写成品已入册为作品：" + b.displayTitle()
                + "（" + text.length() + " 字）");
        return b;
    }

    /** 追加入已有改写作品：本章作为下一章挂到那本书上 */
    public static AppState.Book appendToRewriteBook(Context c, String bookId, String chapterTitle,
                                                    String text, String introIfEmpty) {
        AppState st = AppState.get();
        AppState.Book target = null;
        if (st.books != null) {
            for (AppState.Book b : st.books) {
                if (b != null && b.id.equals(bookId)) { target = b; break; }
            }
        }
        if (target == null) return null;

        int n = target.textChapters == null ? 0 : target.textChapters.length;
        AppState.TextChapter ch = new AppState.TextChapter(
                chapterTitle == null || chapterTitle.trim().isEmpty() ? ("第" + (n + 1) + "章") : chapterTitle.trim());
        ch.sentences = text == null ? "" : text;
        AppState.TextChapter[] arr = new AppState.TextChapter[n + 1];
        if (target.textChapters != null) System.arraycopy(target.textChapters, 0, arr, 0, n);
        arr[n] = ch;
        target.textChapters = arr;
        target.chapterCount = Math.max(target.chapterCount, arr.length);
        if (target.intro == null || target.intro.trim().isEmpty()) target.intro = introIfEmpty == null ? "" : introIfEmpty;
        target.updatedAt = System.currentTimeMillis();
        st.save(c);
        AppLog.log(c, AppLog.SAVE, "改写成品的第 " + arr.length + " 章已追加到作品：" + target.displayTitle());
        return target;
    }

    /** 取所有「改写来源」的作品，供追加时选择 */
    public static AppState.Book[] rewriteBooks() {
        AppState st = AppState.get();
        java.util.ArrayList<AppState.Book> list = new java.util.ArrayList<>();
        if (st.books != null) {
            for (AppState.Book b : st.books) {
                if (b != null && "rewrite".equals(b.source)) list.add(b);
            }
        }
        return list.toArray(new AppState.Book[0]);
    }

    /** 导出目录：应用专属 Documents/我的作品/ */
    public static File exportRoot(Context c) {
        File base = null;
        try {
            base = c.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        } catch (Exception ignore) {}
        if (base == null) base = new File(c.getFilesDir(), "docs");
        File dir = new File(base, "我的作品");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static String safeName(String s) {
        if (s == null || s.trim().isEmpty()) return "未命名作品";
        String t = s.trim().replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", "_");
        if (t.length() > 40) t = t.substring(0, 40);
        return t;
    }

    /** 总字数（含所有章节） */
    public static long totalChars(AppState.Book b) {
        long n = 0;
        if (b == null || b.textChapters == null) return 0;
        for (AppState.TextChapter c : b.textChapters) {
            if (c == null || c.sentences == null) continue;
            for (int i = 0; i < c.sentences.length(); i++) {
                if (!Character.isWhitespace(c.sentences.charAt(i))) n++;
            }
        }
        return n;
    }

    /**
     * 导出整部作品：目录 /我的作品/《书名》/ 下写 书名.txt（书名+作者+流派+简介+全部章节）、简介.txt，
     * 有封面则复制成 封面.jpg。返回该目录；失败抛异常由调用方提示。
     */
    public static File export(Context c, AppState.Book b) throws Exception {
        String title = b.displayTitle();
        File dir = new File(exportRoot(c), safeName(title));
        if (!dir.exists()) dir.mkdirs();

        String author = "";
        try {
            AccountManager.Account acc = AccountManager.getCurrentAccount(c);
            if (acc != null) author = acc.nickname == null || acc.nickname.isEmpty() ? acc.username : acc.nickname;
        } catch (Exception ignore) {}

        StringBuilder sb = new StringBuilder();
        sb.append("《").append(title).append("》\n");
        if (!author.isEmpty()) sb.append("作者：").append(author).append("\n");
        String genre = b.genreDisplay();
        if (genre != null && !genre.trim().isEmpty()) sb.append("流派：").append(genre).append("\n");
        sb.append("字数：").append(totalChars(b)).append(" 字\n");
        sb.append("章节：").append(b.textChapters == null ? 0 : b.textChapters.length).append(" 章\n");
        sb.append("\n【简介】\n");
        sb.append(b.intro == null || b.intro.trim().isEmpty() ? "（暂无简介）" : b.intro.trim()).append("\n");
        sb.append("\n========================================================\n\n");
        if (b.textChapters != null) {
            for (int i = 0; i < b.textChapters.length; i++) {
                AppState.TextChapter ch = b.textChapters[i];
                if (ch == null) continue;
                sb.append(ch.title == null || ch.title.isEmpty() ? ("第" + (i + 1) + "章") : ch.title)
                        .append("\n\n");
                sb.append(ch.sentences == null ? "" : ch.sentences).append("\n\n");
            }
        }

        File txt = new File(dir, safeName(title) + ".txt");
        OutputStreamWriter w = new OutputStreamWriter(new FileOutputStream(txt), "UTF-8");
        w.write(sb.toString());
        w.close();

        File introFile = new File(dir, "简介.txt");
        OutputStreamWriter w2 = new OutputStreamWriter(new FileOutputStream(introFile), "UTF-8");
        w2.write("《" + title + "》\n\n" + (b.intro == null ? "" : b.intro));
        w2.close();

        // 封面：原样复制一份到导出目录
        if (b.coverPath != null && !b.coverPath.isEmpty()) {
            File src = new File(b.coverPath);
            if (src.exists()) {
                java.io.FileInputStream in = new java.io.FileInputStream(src);
                File dst = new File(dir, "封面.jpg");
                FileOutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                in.close();
                out.close();
            }
        }

        AppLog.log(c, AppLog.SAVE, "导出作品《" + title + "》→ " + dir.getAbsolutePath()
                + "（封面：" + (b.coverPath != null && new File(b.coverPath).exists() ? "有" : "无") + "）");
        return dir;
    }
}
