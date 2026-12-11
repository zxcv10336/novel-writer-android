package com.novel.writer.drama;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 文剧工坊本地存储：书架 / 存档 / 配图 / 增强剧本缓存 */
final class DramaStore {

    private final Context ctx;

    DramaStore(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    // ================= 书架 =================

    private File libraryFile() {
        return new File(ctx.getFilesDir(), "drama/library.json");
    }

    List<DramaModel.Book> load() {
        List<DramaModel.Book> out = new ArrayList<>();
        File f = libraryFile();
        if (!f.exists()) return out;
        try {
            String text = readText(f);
            JSONArray arr = new JSONArray(text);
            for (int i = 0; i < arr.length(); i++) {
                DramaModel.Book b = DramaModel.Book.fromJson(arr.getJSONObject(i));
                if (b.id != null && !b.id.isEmpty()) out.add(b);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void save(List<DramaModel.Book> books) {
        JSONArray arr = new JSONArray();
        for (DramaModel.Book b : books) arr.put(b.toJson());
        File f = libraryFile();
        File p = f.getParentFile();
        if (p != null && !p.exists()) p.mkdirs();
        writeText(f, arr.toString());
    }

    DramaModel.Book add(String raw, String title, String author) {
        String normalized = TextEngine.normalize(raw);
        DramaModel.Book b = new DramaModel.Book();
        b.id = UUID.randomUUID().toString();
        b.title = title == null || title.trim().isEmpty() ? "未命名小说" : title.trim();
        b.author = author == null || author.trim().isEmpty() ? "未知作者" : author.trim();
        b.content = normalized;
        b.importedAt = System.currentTimeMillis();
        b.chapterCount = TextEngine.split(normalized).size();
        b.charCount = normalized.length();
        List<DramaModel.Book> list = load();
        list.add(0, b);
        save(list);
        return b;
    }

    void delete(String id) {
        List<DramaModel.Book> list = load();
        List<DramaModel.Book> keep = new ArrayList<>();
        for (DramaModel.Book b : list) if (!b.id.equals(id)) keep.add(b);
        save(keep);
        clearSaves(id);
        clearArts(id);
        clearGame(id);
    }

    DramaModel.Book find(String id) {
        for (DramaModel.Book b : load()) if (b.id.equals(id)) return b;
        return null;
    }

    /** 首次进入且书架为空时放一本示例，直接能点开看效果 */
    void installSampleIfEmpty() {
        if (!load().isEmpty()) return;
        try {
            InputStream in = ctx.getAssets().open("drama_sample.txt");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            add(TextEngine.decode(bo.toByteArray()), "雨夜客栈", "示例作品");
        } catch (Exception ignored) {
        }
    }

    // ================= 互动剧存档 =================

    private SharedPreferences saves() {
        return ctx.getSharedPreferences("drama_saves", Context.MODE_PRIVATE);
    }

    void putSave(String bookId, String nodeId, int steps, Map<String, Integer> stats) {
        JSONObject o = new JSONObject();
        try {
            o.put("node", nodeId);
            o.put("steps", steps);
            JSONObject st = new JSONObject();
            for (Map.Entry<String, Integer> e : stats.entrySet()) st.put(e.getKey(), e.getValue());
            o.put("stats", st);
        } catch (Exception ignored) {
        }
        saves().edit().putString(bookId, o.toString()).apply();
    }

    String[] getSave(String bookId) {
        String raw = saves().getString(bookId, null);
        if (raw == null) return null;
        try {
            JSONObject o = new JSONObject(raw);
            return new String[]{o.optString("node", ""), o.optString("steps", "0"), o.optString("stats", "{}")};
        } catch (Exception e) {
            return null;
        }
    }

    Map<String, Integer> statsOf(String json) {
        Map<String, Integer> m = new LinkedHashMap<>();
        try {
            JSONObject o = new JSONObject(json);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                m.put(k, o.optInt(k, 0));
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    void clearSaves(String bookId) {
        saves().edit().remove(bookId).apply();
    }

    // ================= 配图 =================

    private File artDir(String bookId) {
        File d = new File(ctx.getFilesDir(), "drama/arts/" + bookId);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    File artFile(String bookId, String nodeId) {
        String safe = nodeId.replaceAll("[^a-zA-Z0-9_-]", "_");
        File f = new File(artDir(bookId), safe + ".png");
        return f.exists() && f.length() > 1024 ? f : null;
    }

    void saveArt(String bookId, String nodeId, byte[] png) {
        try {
            String safe = nodeId.replaceAll("[^a-zA-Z0-9_-]", "_");
            FileOutputStream fos = new FileOutputStream(new File(artDir(bookId), safe + ".png"));
            fos.write(png);
            fos.close();
        } catch (Exception ignored) {
        }
    }

    void clearArts(String bookId) {
        File d = new File(ctx.getFilesDir(), "drama/arts/" + bookId);
        if (d.exists()) {
            File[] fs = d.listFiles();
            if (fs != null) for (File f : fs) f.delete();
        }
    }

    // ================= 增强剧本缓存 =================

    private File gameFile(String bookId) {
        return new File(ctx.getFilesDir(), "drama/games/" + bookId + ".json");
    }

    void saveGame(String bookId, String json, int version) {
        try {
            JSONObject o = new JSONObject();
            o.put("v", version);
            o.put("script", json);
            File f = gameFile(bookId);
            File p = f.getParentFile();
            if (p != null && !p.exists()) p.mkdirs();
            writeText(f, o.toString());
        } catch (Exception ignored) {
        }
    }

    String loadGame(String bookId, int version) {
        File f = gameFile(bookId);
        if (!f.exists()) return null;
        try {
            JSONObject o = new JSONObject(readText(f));
            if (o.optInt("v", -1) != version) return null;
            return o.optString("script", null);
        } catch (Exception e) {
            return null;
        }
    }

    void clearGame(String bookId) {
        File f = gameFile(bookId);
        if (f.exists()) f.delete();
    }

    /** 导出目录：应用外部 files 下的「文剧导出」，无需权限 */
    File exportDir() {
        File d = new File(ctx.getExternalFilesDir(null), "文剧导出");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ================= 工具 =================

    static String readText(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    static void writeText(File f, String text) {
        try {
            FileOutputStream out = new FileOutputStream(f);
            out.write(text.getBytes("UTF-8"));
            out.close();
        } catch (Exception ignored) {
        }
    }
}