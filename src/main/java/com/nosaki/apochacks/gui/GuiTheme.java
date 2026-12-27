package com.nosaki.apochacks.gui;

import net.minecraft.resources.ResourceLocation;

/**
 * Centralized monochrome design tokens for Nosa Panel
 * (Linear / Vercel Geist / Raycast / shadcn Zinc aesthetic).
 * Adjust colors, opacities, radii, or window caps here to tune look on video.
 */
public final class GuiTheme {
    private GuiTheme() {
    }

    // ---- Branding ----
    public static final String BRAND_NAME = "Nosa Panel";
    public static final String BRAND_VERSION = "1.0";
    public static final ResourceLocation LOGO_TEXTURE = new ResourceLocation("apochacks", "textures/gui/nosa_logo.png");
    public static final ResourceLocation FONT_REGULAR = new ResourceLocation("apochacks", "ui");
    public static final ResourceLocation FONT_MEDIUM = new ResourceLocation("apochacks", "ui_medium");
    public static final boolean USE_CUSTOM_TTF = true;

    // ---- Surfaces ----
    public static final int BACKDROP_DIM = 0x6B000000;      // #000000 @ 42%
    public static final int WINDOW_BG = 0xEB0A0A0B;         // #0A0A0B @ 92%
    public static final int SIDEBAR_BG = 0xF50E0E10;        // #0E0E10 @ 96%
    public static final int CARD_BG = 0xFF121214;           // #121214 default
    public static final int CARD_HOVER = 0xFF18181B;        // #18181B hover
    public static final int CARD_ACTIVE = 0xFF1F1F23;       // #1F1F23 pressed/active
    public static final int INPUT_BG = 0xFF0E0E10;          // search / inline fields
    public static final int POPUP_BG = 0xF70E0E10;          // popovers / tooltips

    // ---- HUD Surfaces ----
    public static final int HUD_WATERMARK_BG = 0xBF0A0A0B;  // #0A0A0B @ 75%
    public static final int HUD_ARRAYLIST_BG = 0x8C0A0A0B;  // #0A0A0B @ 55%
    public static final int HUD_TARGET_BG = 0xD10A0A0B;     // #0A0A0B @ 82%
    public static final int HUD_GHOST_BAR = 0xFF52525B;     // delayed damage trail

    // ---- Borders & Dividers ----
    public static final int BORDER = 0xFF27272A;            // 1px standard hairline
    public static final int BORDER_HOVER = 0xFF3F3F46;      // hover/active hairline
    public static final int BORDER_FOCUS = 0xFFFAFAFA;      // focused input ring
    public static final int DIVIDER = 0xFF1A1A1E;           // subtle internal divider

    // ---- Text Hierarchy ----
    public static final int TEXT_PRIMARY = 0xFFFAFAFA;      // titles, active labels
    public static final int TEXT_SECONDARY = 0xFFA1A1AA;    // descriptions, values
    public static final int TEXT_MUTED = 0xFF71717A;        // unbound hints, counts, version

    // ---- Monochrome Active Invert ----
    public static final int TOGGLE_ON_TRACK = 0xFFFAFAFA;
    public static final int TOGGLE_ON_KNOB = 0xFF0A0A0B;
    public static final int TOGGLE_OFF_TRACK = 0xFF27272A;
    public static final int TOGGLE_OFF_KNOB = 0xFF71717A;
    public static final int SLIDER_TRACK = 0xFF27272A;
    public static final int SLIDER_FILL = 0xFFFAFAFA;
    public static final int INDICATOR_BAR = 0xFFFAFAFA;

    // ---- Strict Semantic Exceptions Only ----
    public static final int SEMANTIC_WARN = 0xFFF59E0B;     // keybind conflict badge
    public static final int SEMANTIC_WARN_BG = 0x26F59E0B;
    public static final int SEMANTIC_DANGER = 0xFFEF4444;   // panic hover/confirm
    public static final int SEMANTIC_DANGER_BG = 0x26EF4444;

    // ---- Window & Layout Metrics ----
    public static final float WINDOW_WIDTH_RATIO = 0.72f;
    public static final float WINDOW_HEIGHT_RATIO = 0.76f;
    public static final int WINDOW_MAX_WIDTH = 760;
    public static final int WINDOW_MAX_HEIGHT = 490;
    public static final int WINDOW_MIN_WIDTH = 360;
    public static final int WINDOW_MIN_HEIGHT = 280;
    public static final int SIDEBAR_WIDTH = 168;
    public static final int HEADER_HEIGHT = 44;
    public static final int TWO_COL_MIN_CONTENT_WIDTH = 360;

    // ---- Radii ----
    public static final float RADIUS_WINDOW = 10.0f;
    public static final float RADIUS_CARD = 7.0f;
    public static final float RADIUS_CONTROL = 5.0f;
    public static final float RADIUS_HUD = 6.0f;
    public static final float RADIUS_PILL = 999.0f;

    // ---- Animation Speeds (seconds) ----
    public static final float OPEN_DURATION_SEC = 0.14f;
    public static final float OPEN_SLIDE_PX = 6.0f;
    public static final float SMOOTH_RATE_FAST = 16.0f;
    public static final float SMOOTH_RATE_TAB = 18.0f;
    public static final float SCROLL_DAMPING = 14.0f;

    public static int withAlpha(int argb, float alphaMult) {
        int baseA = (argb >>> 24) & 0xFF;
        int a = Math.max(0, Math.min(255, Math.round(baseA * alphaMult)));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public static int lerpColor(int a, int b, float t) {
        float c = Math.max(0.0f, Math.min(1.0f, t));
        int aa = (a >>> 24) & 0xFF;
        int ar = (a >>> 16) & 0xFF;
        int ag = (a >>> 8) & 0xFF;
        int ab = a & 0xFF;

        int ba = (b >>> 24) & 0xFF;
        int br = (b >>> 16) & 0xFF;
        int bg = (b >>> 8) & 0xFF;
        int bb = b & 0xFF;

        return ((Math.round(aa + (ba - aa) * c)) << 24)
                | ((Math.round(ar + (br - ar) * c)) << 16)
                | ((Math.round(ag + (bg - ag) * c)) << 8)
                | (Math.round(ab + (bb - ab) * c));
    }
}
