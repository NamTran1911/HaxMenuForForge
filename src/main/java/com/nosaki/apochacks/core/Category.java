package com.nosaki.apochacks.core;

public enum Category {
    COMBAT("Combat", 0.04f, 0.14f),
    MOVEMENT("Movement", 0.23f, 0.14f),
    RENDER("Render", 0.42f, 0.14f),
    WORLD("World", 0.61f, 0.14f),
    MISC("Misc", 0.80f, 0.14f);

    private final String displayName;
    private final float defaultRelX;
    private final float defaultRelY;

    Category(String displayName, float defaultRelX, float defaultRelY) {
        this.displayName = displayName;
        this.defaultRelX = defaultRelX;
        this.defaultRelY = defaultRelY;
    }

    public String getDisplayName() {
        return displayName;
    }

    public float getDefaultRelX() {
        return defaultRelX;
    }

    public float getDefaultRelY() {
        return defaultRelY;
    }
}
