package com.nosaki.apochacks.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/**
 * Stores an ARGB color integer (alpha in bits 24..31).
 */
public class ColorSetting extends Setting<Integer> {
    public ColorSetting(String name, String description, int defaultArgb) {
        super(name, description, defaultArgb);
    }

    public int get() {
        return value;
    }

    public int getRgb() {
        return value & 0x00FFFFFF;
    }

    public int getAlpha() {
        return (value >>> 24) & 0xFF;
    }

    public int withAlpha(int alpha) {
        return ((alpha & 0xFF) << 24) | (value & 0x00FFFFFF);
    }

    public String toHexRgb() {
        return String.format(Locale.ROOT, "#%06X", getRgb());
    }

    public boolean setFromHex(String hex) {
        if (hex == null) {
            return false;
        }
        String clean = hex.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        }
        if (clean.length() == 6) {
            try {
                int rgb = Integer.parseInt(clean, 16);
                setValue((getAlpha() << 24) | (rgb & 0xFFFFFF));
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        } else if (clean.length() == 8) {
            try {
                long argb = Long.parseLong(clean, 16);
                setValue((int) argb);
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        return false;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(String.format(Locale.ROOT, "#%08X", value));
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return;
        }
        if (element.getAsJsonPrimitive().isNumber()) {
            setValue(element.getAsInt());
        } else {
            setFromHex(element.getAsString());
        }
    }
}
