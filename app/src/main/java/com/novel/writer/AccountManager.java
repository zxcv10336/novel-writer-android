package com.novel.writer;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * 本地账号管理器：离线账号系统，数据存在本机 SharedPreferences
 * 不同账号数据完全隔离，密码加盐 MD5 加密存储
 */
public class AccountManager {

    private static final String PREFS_NAME = "novel_writer_accounts";
    private static final String KEY_ACCOUNTS = "accounts";
    private static final String KEY_CURRENT = "current_user";

    private static final String SALT = "novel_writer_salt_2024";

    public static class Account {
        public String username;
        public String passwordHash;
        public long createdAt;
        public String nickname = "";      // 昵称（默认和用户名一样）
        public String avatarPath = "";     // 头像本地路径（空=默认头像）
    }

    /** 密码 MD5 加密（加盐） */
    public static String hashPassword(String pwd) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            String raw = SALT + pwd;
            byte[] bytes = md.digest(raw.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString((SALT + pwd).hashCode());
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** 注册新账号 */
    public static boolean register(Context ctx, String username, String password) {
        if (username == null || username.trim().isEmpty()) return false;
        if (password == null || password.trim().isEmpty()) return false;
        username = username.trim();

        List<Account> accounts = loadAccounts(ctx);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(username)) return false; // 用户名已存在
        }

        Account acc = new Account();
        acc.username = username;
        acc.passwordHash = hashPassword(password);
        acc.createdAt = System.currentTimeMillis();
        accounts.add(acc);
        saveAccounts(ctx, accounts);
        return true;
    }

    /** 登录验证 */
    public static boolean login(Context ctx, String username, String password) {
        if (username == null || password == null) return false;
        username = username.trim();
        List<Account> accounts = loadAccounts(ctx);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(username)) {
                return a.passwordHash.equals(hashPassword(password));
            }
        }
        return false;
    }

    /** 获取当前登录用户名 */
    public static String getCurrentUser(Context ctx) {
        return prefs(ctx).getString(KEY_CURRENT, null);
    }

    /** 设置当前登录用户 */
    public static void setCurrentUser(Context ctx, String username) {
        prefs(ctx).edit().putString(KEY_CURRENT, username).apply();
    }

    /** 退出登录 */
    public static void logout(Context ctx) {
        prefs(ctx).edit().remove(KEY_CURRENT).apply();
    }

    /** 修改密码 */
    public static boolean changePassword(Context ctx, String username, String oldPwd, String newPwd) {
        if (!login(ctx, username, oldPwd)) return false;
        List<Account> accounts = loadAccounts(ctx);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(username)) {
                a.passwordHash = hashPassword(newPwd);
                saveAccounts(ctx, accounts);
                return true;
            }
        }
        return false;
    }

    /** 删除账号 */
    public static boolean deleteAccount(Context ctx, String username, String password) {
        if (!login(ctx, username, password)) return false;
        List<Account> accounts = loadAccounts(ctx);
        List<Account> filtered = new ArrayList<>();
        for (Account a : accounts) {
            if (!a.username.equalsIgnoreCase(username)) filtered.add(a);
        }
        saveAccounts(ctx, filtered);
        if (username.equals(getCurrentUser(ctx))) {
            logout(ctx);
        }
        return true;
    }

    /** 获取所有账号 */
    public static List<Account> loadAccounts(Context ctx) {
        List<Account> list = new ArrayList<>();
        String raw = prefs(ctx).getString(KEY_ACCOUNTS, null);
        if (raw == null) return list;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Account a = new Account();
                a.username = o.getString("username");
                a.passwordHash = o.getString("passwordHash");
                a.createdAt = o.optLong("createdAt", 0);
                a.nickname = o.optString("nickname", "");
                a.avatarPath = o.optString("avatarPath", "");
                list.add(a);
            }
        } catch (Exception e) { }
        return list;
    }

    private static void saveAccounts(Context ctx, List<Account> accounts) {
        JSONArray arr = new JSONArray();
        try {
            for (Account a : accounts) {
                JSONObject o = new JSONObject();
                o.put("username", a.username);
                o.put("passwordHash", a.passwordHash);
                o.put("createdAt", a.createdAt);
                o.put("nickname", a.nickname);
                o.put("avatarPath", a.avatarPath);
                arr.put(o);
            }
        } catch (Exception e) { }
        prefs(ctx).edit().putString(KEY_ACCOUNTS, arr.toString()).apply();
    }

    /** 获取当前登录账号的完整信息 */
    public static Account getCurrentAccount(Context ctx) {
        String user = getCurrentUser(ctx);
        if (user == null) return null;
        for (Account a : loadAccounts(ctx)) {
            if (a.username.equalsIgnoreCase(user)) return a;
        }
        return null;
    }

    /** 更新当前账号的昵称 */
    public static boolean updateNickname(Context ctx, String nickname) {
        Account acc = getCurrentAccount(ctx);
        if (acc == null) return false;
        List<Account> accounts = loadAccounts(ctx);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(acc.username)) {
                a.nickname = nickname;
                saveAccounts(ctx, accounts);
                return true;
            }
        }
        return false;
    }

    /** 更新当前账号的头像 */
    public static boolean updateAvatar(Context ctx, String avatarPath) {
        Account acc = getCurrentAccount(ctx);
        if (acc == null) return false;
        List<Account> accounts = loadAccounts(ctx);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(acc.username)) {
                a.avatarPath = avatarPath;
                saveAccounts(ctx, accounts);
                return true;
            }
        }
        return false;
    }

    /** 账号对应的 SharedPreferences 文件名（数据隔离） */
    public static String userPrefsName(String username) {
        return "novel_writer_" + username.hashCode();
    }
}
