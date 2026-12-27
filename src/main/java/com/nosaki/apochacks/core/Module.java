package com.nosaki.apochacks.core;

import com.nosaki.apochacks.core.settings.Setting;
import com.nosaki.apochacks.render.RenderBatch2D;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Module {
    private final String name;
    private final String description;
    private final Category category;
    private final List<Setting<?>> settings = new ArrayList<>();
    private final Keybind keyBind = Keybind.unbound();
    private boolean enabled;
    private boolean holdOnly;
    private float toggleAnim;

    protected static final Minecraft MC = Minecraft.getInstance();

    protected Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    protected <T extends Setting<?>> T addSetting(T setting) {
        setting.setDirtyCallback(() -> {
            ConfigManager cfg = ConfigManager.getInstance();
            if (cfg != null) {
                cfg.markDirty();
            }
        });
        settings.add(setting);
        return setting;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(settings);
    }

    public Keybind getKeyBind() {
        return keyBind;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isHoldOnly() {
        return holdOnly;
    }

    protected void setHoldOnly(boolean holdOnly) {
        this.holdOnly = holdOnly;
    }

    public boolean isShowInArrayList() {
        return true;
    }

    public String getHudSuffix() {
        return "";
    }

    public float getToggleAnim() {
        return toggleAnim;
    }

    public void stepAnimation(float dt) {
        float target = enabled ? 1.0f : 0.0f;
        float speed = Math.min(1.0f, dt * 14.0f);
        toggleAnim += (target - toggleAnim) * speed;
        if (Math.abs(target - toggleAnim) < 0.005f) {
            toggleAnim = target;
        }
    }

    public void setEnabled(boolean enable) {
        setEnabled(enable, true);
    }

    public void setEnabled(boolean enable, boolean saveConfig) {
        if (this.enabled == enable) {
            return;
        }
        this.enabled = enable;
        try {
            if (enable) {
                onEnable();
            } else {
                onDisable();
            }
        } catch (Throwable t) {
            com.nosaki.apochacks.ApocHacks.LOGGER.error("Error toggling module {}: {}", name, t.toString());
        }
        if (saveConfig) {
            ConfigManager cfg = ConfigManager.getInstance();
            if (cfg != null) {
                cfg.markDirty();
            }
        }
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    /** Called when a key/mouse bind is pressed while no GUI screen is open. */
    public void onBindPressed() {
        toggle();
    }

    /** Called when enabling the module. */
    protected void onEnable() {
    }

    /** Called when disabling the module or during Full Panic. */
    protected void onDisable() {
    }

    /** Guaranteed input/state cleanup hook invoked during Full Panic even if module reports disabled. */
    public void onPanic() {
        if (enabled) {
            setEnabled(false, false);
        } else {
            onDisable();
        }
    }

    /** Client tick update (runs only when enabled and player/level are non-null). */
    public void onClientTick() {
    }

    /** World-to-2D overlay render pass inside apochacks:esp_layer (batched via RenderBatch2D). */
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenWidth, int screenHeight) {
    }

    /** Text labels / icons pass after the 2D geometry batch flushes in apochacks:esp_layer. */
    public void onRenderESPLabels(net.minecraft.client.gui.GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
    }

    /** HUD pass inside apochacks:hud_layer. */
    public void onRenderHUD(net.minecraft.client.gui.GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
    }

    /** Called when player disconnects or swaps dimensions/levels. */
    public void onLevelReset() {
    }

    public boolean hasActiveState() {
        return enabled;
    }

    protected boolean inGame() {
        return MC.player != null && MC.level != null;
    }
}
