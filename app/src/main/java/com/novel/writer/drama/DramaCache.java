package com.novel.writer.drama;

/**
 * 解析结果的内存缓存：从「解析」页进「分镜」页时不用再跑一遍规则引擎。
 * 只留最近三本，页面跳转之外不占内存。
 */
final class DramaCache {

    private static final String[] IDS = new String[3];
    private static final DramaModel.Analysis[] VALS = new DramaModel.Analysis[3];
    private static int head;

    static synchronized void put(String bookId, DramaModel.Analysis a) {
        if (bookId == null || a == null) return;
        IDS[head] = bookId;
        VALS[head] = a;
        head = (head + 1) % IDS.length;
    }

    static synchronized DramaModel.Analysis get(String bookId) {
        if (bookId == null) return null;
        for (int i = 0; i < IDS.length; i++) {
            if (bookId.equals(IDS[i])) return VALS[i];
        }
        return null;
    }

    private DramaCache() {}
}
