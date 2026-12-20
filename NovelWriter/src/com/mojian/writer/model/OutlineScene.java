package com.mojian.writer.model;

/** A scene / beat card in a book's outline board. */
public class OutlineScene {
    public static final int STATUS_IDEA = 0;
    public static final int STATUS_DRAFTING = 1;
    public static final int STATUS_DONE = 2;
    public static final String[] STATUS_LABELS = {"构思中", "写作中", "已完成"};

    public String id;
    public String title;
    public String summary;
    public String chapterId;
    public int status;
    public long createdAt;
    public long updatedAt;

    public OutlineScene() {
    }

    public OutlineScene(String id, String title, String summary, int status,
                        String chapterId, long createdAt, long updatedAt) {
        this.id = id;
        this.title = title;
        this.summary = summary;
        this.status = status;
        this.chapterId = chapterId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String displayTitle() {
        if (title == null || title.trim().isEmpty()) return "未命名场景";
        return title.trim();
    }

    public static int clampStatus(int status) {
        return Math.max(STATUS_IDEA, Math.min(STATUS_DONE, status));
    }

    public static String statusLabel(int status) {
        return STATUS_LABELS[clampStatus(status)];
    }
}
