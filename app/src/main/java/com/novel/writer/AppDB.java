package com.novel.writer;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * 本地数据库（SQLite）：
 * 1. novels   —— 用户上传/导入的小说库（供 AI 拆书参考）
 * 2. chats    —— AI 对话记录
 */
public class AppDB extends SQLiteOpenHelper {

    private static final String DB_NAME = "novel_writer.db";
    private static final int DB_VER = 1;

    public static class Novel {
        public long id;
        public String title = "";
        public String author = "";
        public String content = "";
        public int chars;
        public String summary = "";
        public String breakdown = "";   // 拆书分析
        public long createdAt;
    }

    private static AppDB instance;
    public static AppDB get(Context ctx) {
        if (instance == null) instance = new AppDB(ctx.getApplicationContext());
        return instance;
    }

    /** 恢复备份前先关掉并清空单例，否则旧连接会继续指向被替换掉的文件 */
    public static void closeAndReset(Context ctx) {
        try {
            if (instance != null) instance.close();
        } catch (Exception ignore) {
        }
        instance = null;
    }

    public AppDB(Context ctx) {
        super(ctx, DB_NAME, null, DB_VER);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS novels ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "title TEXT, author TEXT, content TEXT, chars INTEGER,"
                + "summary TEXT, breakdown TEXT, created_at INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS chats ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "role TEXT, content TEXT, created_at INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("DROP TABLE IF EXISTS novels");
        db.execSQL("DROP TABLE IF EXISTS chats");
        onCreate(db);
    }

    // ---------- 小说库 ----------
    public long addNovel(String title, String author, String content) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        v.put("author", author);
        v.put("content", content);
        v.put("chars", content == null ? 0 : content.length());
        v.put("summary", "");
        v.put("breakdown", "");
        v.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("novels", null, v);
    }

    public List<Novel> getNovels() {
        List<Novel> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,author,chars,summary,breakdown,created_at FROM novels ORDER BY created_at DESC", null);
        while (c.moveToNext()) {
            Novel n = new Novel();
            n.id = c.getLong(0);
            n.title = c.getString(1);
            n.author = c.getString(2);
            n.chars = c.getInt(3);
            n.summary = c.getString(4);
            n.breakdown = c.getString(5);
            n.createdAt = c.getLong(6);
            list.add(n);
        }
        c.close();
        return list;
    }

    public Novel getNovel(long id) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,author,content,chars,summary,breakdown,created_at FROM novels WHERE id=?", new String[]{String.valueOf(id)});
        Novel n = null;
        if (c.moveToFirst()) {
            n = new Novel();
            n.id = c.getLong(0);
            n.title = c.getString(1);
            n.author = c.getString(2);
            n.content = c.getString(3);
            n.chars = c.getInt(4);
            n.summary = c.getString(5);
            n.breakdown = c.getString(6);
            n.createdAt = c.getLong(7);
        }
        c.close();
        return n;
    }

    public void updateNovel(long id, String summary, String breakdown) {
        ContentValues v = new ContentValues();
        v.put("summary", summary);
        v.put("breakdown", breakdown);
        getWritableDatabase().update("novels", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteNovel(long id) {
        getWritableDatabase().delete("novels", "id=?", new String[]{String.valueOf(id)});
    }

    // ---------- 对话记录 ----------
    public long addChat(String role, String content) {
        ContentValues v = new ContentValues();
        v.put("role", role);
        v.put("content", content);
        v.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("chats", null, v);
    }

    public List<AppState.ChatMsg> getChats() {
        List<AppState.ChatMsg> list = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT role,content,created_at FROM chats ORDER BY id ASC", null);
        while (c.moveToNext()) {
            AppState.ChatMsg m = new AppState.ChatMsg(c.getString(0), c.getString(1));
            m.time = c.getLong(2);
            list.add(m);
        }
        c.close();
        return list;
    }

    public void clearChats() {
        getWritableDatabase().delete("chats", null, null);
    }
}
