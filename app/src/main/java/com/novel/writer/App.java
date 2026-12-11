package com.novel.writer;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/**
 * 全局 Application：只做一件事——统计软件前台使用时长，供成长体系换算经验。
 * 通过 Activity 生命周期回调累计，页面切来切去不会重复计时。
 */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            private long resumedAt = 0L;

            @Override
            public void onActivityResumed(Activity activity) {
                if (resumedAt == 0L) resumedAt = System.currentTimeMillis();
            }

            @Override
            public void onActivityPaused(Activity activity) {
                if (resumedAt == 0L) return;
                long delta = System.currentTimeMillis() - resumedAt;
                resumedAt = 0L;
                int seconds = (int) (delta / 1000L);
                if (seconds > 0) Growth.addSeconds(activity.getApplicationContext(), seconds);
            }

            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }
}
