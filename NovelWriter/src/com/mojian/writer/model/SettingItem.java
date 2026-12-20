package com.mojian.writer.model;

/** A character, location, worldbuilding note or material stored inside a book. */
public class SettingItem {
    public static final int CATEGORY_CHARACTER = 0;
    public static final int CATEGORY_LOCATION = 1;
    public static final int CATEGORY_WORLD = 2;
    public static final int CATEGORY_MATERIAL = 3;
    public static final String[] CATEGORY_LABELS = {"人物", "地点", "世界观", "素材"};

    public String id;
    public String name;
    public String description;
    public int category;
    public long createdAt;
    public long updatedAt;

    public SettingItem() {
    }

    public SettingItem(String id, String name, String description, int category,
                       long createdAt, long updatedAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String displayName() {
        if (name == null || name.trim().isEmpty()) return "未命名设定";
        return name.trim();
    }

    public static int clampCategory(int category) {
        return Math.max(CATEGORY_CHARACTER, Math.min(CATEGORY_MATERIAL, category));
    }

    public static String categoryLabel(int category) {
        return CATEGORY_LABELS[clampCategory(category)];
    }
}
