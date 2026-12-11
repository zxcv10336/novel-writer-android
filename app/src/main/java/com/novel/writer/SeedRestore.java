package com.novel.writer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 「装完即用」两条路：
 * 1 APK 里带种子（assets/seed/backup.zip）——安装包本身就把数据带来了，首次启动导入后自动重启；
 * 2 安装包没带数据，但「下载/小说写作助手备份」里有备份——首次启动提示一键恢复。
 * 两条都只在数据为空或首次启动时触发，不会覆盖正在使用的数据。
 */
public class SeedRestore {

    private static final String PREF = "seed_restore";
    private static final String K_SEED_DONE = "seed_done";
    private static final String K_OFFER_DONE = "offer_done";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    // ================= 1. APK 自带数据 =================

    /** 安装包里有没有随包数据（assets/seed/backup.zip） */
    public static boolean hasSeed(Context c) {
        try {
            String[] fs = c.getAssets().list("seed");
            if (fs == null) return false;
            for (String n : fs) if (n.endsWith(".zip")) return true;
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static String seedName(Context c) {
        try {
            String[] fs = c.getAssets().list("seed");
            if (fs != null) for (String n : fs) if (n.endsWith(".zip")) return n;
        } catch (Exception ignore) {
        }
        return "";
    }

    /** 种子是否还没导入过（换了一个新的随包数据会重新导入） */
    public static boolean seedPending(Context c) {
        if (!hasSeed(c)) return false;
        String name = seedName(c);
        long size = 0;
        try {
            InputStream in = c.getAssets().open("seed/" + name);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) size += n;
            in.close();
        } catch (Exception ignore) {
        }
        String done = prefs(c).getString(K_SEED_DONE, "");
        return !(name + "_" + size).equals(done);
    }

    /**
     * 导入随包数据。next 在「没有种子」「导入失败」时执行，让软件照常启动；
     * 导入成功后直接重启进程，不再回到 next。
     */
    public static void applySeedIfNeeded(final Activity act, final Runnable next) {
        if (!seedPending(act)) {
            next.run();
            return;
        }
        final String name = seedName(act);
        final TextView tip = new TextView(act);
        tip.setText("正在导入安装包内自带的数据…\n\n首次启动会做一次整体导入，完成后自动重启。");
        tip.setTextSize(Theme.fs(13));
        tip.setTextColor(Theme.text());
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(48, 48, 48, 48);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Theme.bg());
        box.addView(tip, new ViewGroup.LayoutParams(-1, -2));
        act.setContentView(box);

        new Thread(() -> {
            Backup.Info info;
            try {
                InputStream in = act.getAssets().open("seed/" + name);
                info = Backup.restoreFromStream(act, in, s -> act.runOnUiThread(() -> tip.setText(s + "\n\n导入中，请勿退出…")));
            } catch (Exception e) {
                info = new Backup.Info();
                info.error = e.getMessage();
            }
            final Backup.Info fi = info;
            act.runOnUiThread(() -> {
                if (!fi.ok) {
                    AppLog.log(act, AppLog.SYS, "随包数据导入失败：" + fi.error);
                    Toast.makeText(act, "随包数据导入失败：" + fi.error + "，按空数据启动", Toast.LENGTH_LONG).show();
                    next.run();
                    return;
                }
                long size = 0;
                try {
                    InputStream in = act.getAssets().open("seed/" + name);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) size += n;
                    in.close();
                } catch (Exception ignore) {
                }
                prefs(act).edit().putString(K_SEED_DONE, name + "_" + size).apply();
                AppLog.log(act, AppLog.SYS, "随包数据导入完成：v" + fi.version + " · "
                        + fi.novels + " 本 / " + fi.chars + " 字 · " + fi.skills + " 个 Skill");
                Backup.restart(act);
            });
        }, "seed-restore").start();
    }

    // ================= 2. 下载目录里的备份 =================

    /** 首次启动、书架为空时，若「下载」里有备份就提示一键恢复 */
    public static void offerDownloadBackup(final Activity act, int bookCount) {
        if (prefs(act).getBoolean(K_OFFER_DONE, false)) return;
        if (bookCount > 0) return;
        final List<Object[]> list = Backup.findBackups(act);
        if (list.isEmpty()) return;
        Object[] b = list.get(0);
        String name = String.valueOf(b[0]);
        long size = (Long) b[2];
        long time = (Long) b[3];
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(time));
        String sizeStr = String.format(Locale.CHINA, "%.1f MB", size / 1048576.0);
        prefs(act).edit().putBoolean(K_OFFER_DONE, true).apply();
        new AlertDialog.Builder(act)
                .setTitle("发现之前的备份")
                .setMessage("检测到备份：" + name + "\n" + when + " · " + sizeStr
                        + "\n\n现在书架是空的，要不要把这份备份恢复进来？恢复后会自动重启，进度就接上了。")
                .setPositiveButton("一键恢复", (d, w) -> restoreFrom(act, (Uri) b[1]))
                .setNegativeButton("先不用", null)
                .show();
    }

    /** 手动从某个备份文件/流恢复（带进度与重启） */
    public static void restoreFrom(final Activity act, final Uri uri) {
        final AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("正在恢复")
                .setMessage("准备中…")
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(() -> {
            Backup.Info info = Backup.restore(act, uri, s -> act.runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.setMessage(s);
            }));
            act.runOnUiThread(() -> {
                if (dlg.isShowing()) dlg.dismiss();
                if (!info.ok) {
                    new AlertDialog.Builder(act)
                            .setTitle("恢复失败")
                            .setMessage(info.error)
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }
                AppLog.log(act, AppLog.SYS, "从备份恢复完成：v" + info.version);
                new AlertDialog.Builder(act)
                        .setTitle("恢复完成")
                        .setMessage("已恢复 " + info.novels + " 本作品 / " + info.chars + " 字 · "
                                + info.skills + " 个 Skill。\n\n需要重启一次让设置生效。")
                        .setPositiveButton("立即重启", (d, w) -> Backup.restart(act))
                        .setNegativeButton("稍后", (d, w) -> act.finishAffinity())
                        .setCancelable(false)
                        .show();
            });
        }, "restore").start();
    }

    /** 列出可用备份（给设置页用） */
    public static void showBackupList(final Activity act) {
        final List<Object[]> list = Backup.findBackups(act);
        if (list.isEmpty()) {
            Toast.makeText(act, "「下载」里没有找到备份", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Object[] b = list.get(i);
            String when = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                    .format(new Date((Long) b[3]));
            items[i] = b[0] + "\n" + when + " · " + String.format(Locale.CHINA, "%.1f MB", (Long) b[2] / 1048576.0);
        }
        new AlertDialog.Builder(act)
                .setTitle("下载里的备份")
                .setItems(items, (d, which) -> {
                    Object[] b = list.get(which);
                    new AlertDialog.Builder(act)
                            .setTitle("恢复这份备份？")
                            .setMessage("会用 " + b[0] + " 覆盖当前全部数据，确定继续？")
                            .setPositiveButton("恢复", (d2, w2) -> restoreFrom(act, (Uri) b[1]))
                            .setNegativeButton("取消", null)
                            .show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** 清掉「已提示」标记，方便测试 */
    public static void resetFlags(Context c) {
        prefs(c).edit().remove(K_SEED_DONE).remove(K_OFFER_DONE).apply();
    }
}