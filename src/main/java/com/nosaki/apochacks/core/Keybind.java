package com.nosaki.apochacks.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;

/**
 * Represents a bindable keyboard key or mouse button (including Mouse4/Mouse5).
 * Avoids Numpad defaults for 75% keyboards while still allowing users to bind anything manually.
 */
public final class Keybind {
    public static final int UNBOUND_CODE = -1;

    public enum Type {
        NONE,
        KEYBOARD,
        MOUSE
    }

    private Type type;
    private int code;

    public Keybind(Type type, int code) {
        this.type = type == null ? Type.NONE : type;
        this.code = this.type == Type.NONE ? UNBOUND_CODE : code;
    }

    public static Keybind unbound() {
        return new Keybind(Type.NONE, UNBOUND_CODE);
    }

    public static Keybind key(int glfwKey) {
        if (glfwKey == GLFW.GLFW_KEY_UNKNOWN || glfwKey < 0) {
            return unbound();
        }
        return new Keybind(Type.KEYBOARD, glfwKey);
    }

    public static Keybind mouse(int glfwMouseButton) {
        if (glfwMouseButton < 0) {
            return unbound();
        }
        return new Keybind(Type.MOUSE, glfwMouseButton);
    }

    public Type getType() {
        return type;
    }

    public int getCode() {
        return code;
    }

    public boolean isBound() {
        return type != Type.NONE && code >= 0;
    }

    public void set(Type type, int code) {
        this.type = type == null ? Type.NONE : type;
        this.code = this.type == Type.NONE ? UNBOUND_CODE : code;
    }

    public void set(Keybind other) {
        if (other == null) {
            unbind();
        } else {
            this.type = other.type;
            this.code = other.code;
        }
    }

    public void unbind() {
        this.type = Type.NONE;
        this.code = UNBOUND_CODE;
    }

    public boolean matchesKey(int glfwKey) {
        return type == Type.KEYBOARD && code == glfwKey;
    }

    public boolean matchesMouse(int glfwButton) {
        return type == Type.MOUSE && code == glfwButton;
    }

    public boolean isSameBind(Keybind other) {
        if (other == null || !this.isBound() || !other.isBound()) {
            return false;
        }
        return this.type == other.type && this.code == other.code;
    }

    public boolean isPhysicallyDown() {
        if (!isBound()) {
            return false;
        }
        long window = Minecraft.getInstance().getWindow().getWindow();
        if (type == Type.KEYBOARD) {
            return InputConstants.isKeyDown(window, code);
        }
        return GLFW.glfwGetMouseButton(window, code) == GLFW.GLFW_PRESS;
    }

    public String serialize() {
        return switch (type) {
            case KEYBOARD -> "key:" + code;
            case MOUSE -> "mouse:" + code;
            case NONE -> "none";
        };
    }

    public static Keybind deserialize(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("none") || raw.equalsIgnoreCase("unbound")) {
            return unbound();
        }
        try {
            if (raw.startsWith("key:")) {
                return key(Integer.parseInt(raw.substring(4)));
            }
            if (raw.startsWith("mouse:")) {
                return mouse(Integer.parseInt(raw.substring(6)));
            }
            // Legacy integer fallback (keyboard key)
            return key(Integer.parseInt(raw));
        } catch (NumberFormatException ignored) {
            return unbound();
        }
    }

    public String getDisplayName() {
        if (!isBound()) {
            return "NONE";
        }
        if (type == Type.MOUSE) {
            return switch (code) {
                case GLFW.GLFW_MOUSE_BUTTON_LEFT -> "LMB";
                case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> "RMB";
                case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> "MMB";
                case GLFW.GLFW_MOUSE_BUTTON_4 -> "M4";
                case GLFW.GLFW_MOUSE_BUTTON_5 -> "M5";
                case GLFW.GLFW_MOUSE_BUTTON_6 -> "M6";
                case GLFW.GLFW_MOUSE_BUTTON_7 -> "M7";
                case GLFW.GLFW_MOUSE_BUTTON_8 -> "M8";
                default -> "M" + (code + 1);
            };
        }
        return switch (code) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RShift";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LShift";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCtrl";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCtrl";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RAlt";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LAlt";
            case GLFW.GLFW_KEY_SPACE -> "Space";
            case GLFW.GLFW_KEY_TAB -> "Tab";
            case GLFW.GLFW_KEY_CAPS_LOCK -> "Caps";
            case GLFW.GLFW_KEY_ENTER -> "Enter";
            case GLFW.GLFW_KEY_BACKSPACE -> "Bksp";
            case GLFW.GLFW_KEY_DELETE -> "Del";
            case GLFW.GLFW_KEY_INSERT -> "Ins";
            case GLFW.GLFW_KEY_HOME -> "Home";
            case GLFW.GLFW_KEY_END -> "End";
            case GLFW.GLFW_KEY_PAGE_UP -> "PgUp";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PgDn";
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> "`";
            case GLFW.GLFW_KEY_ESCAPE -> "Esc";
            case GLFW.GLFW_KEY_UP -> "Up";
            case GLFW.GLFW_KEY_DOWN -> "Down";
            case GLFW.GLFW_KEY_LEFT -> "Left";
            case GLFW.GLFW_KEY_RIGHT -> "Right";
            case GLFW.GLFW_KEY_F1 -> "F1";
            case GLFW.GLFW_KEY_F2 -> "F2";
            case GLFW.GLFW_KEY_F3 -> "F3";
            case GLFW.GLFW_KEY_F4 -> "F4";
            case GLFW.GLFW_KEY_F5 -> "F5";
            case GLFW.GLFW_KEY_F6 -> "F6";
            case GLFW.GLFW_KEY_F7 -> "F7";
            case GLFW.GLFW_KEY_F8 -> "F8";
            case GLFW.GLFW_KEY_F9 -> "F9";
            case GLFW.GLFW_KEY_F10 -> "F10";
            case GLFW.GLFW_KEY_F11 -> "F11";
            case GLFW.GLFW_KEY_F12 -> "F12";
            default -> {
                String name = GLFW.glfwGetKeyName(code, 0);
                if (name != null && !name.isEmpty()) {
                    yield name.toUpperCase();
                }
                yield InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString().toUpperCase();
            }
        };
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Keybind keybind)) return false;
        return code == keybind.code && type == keybind.type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, code);
    }

    @Override
    public String toString() {
        return getDisplayName();
    }
}
