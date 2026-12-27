package com.nosaki.apochacks.core;

import com.nosaki.apochacks.ApocHacks;
import com.nosaki.apochacks.modules.combat.AutoArmor;
import com.nosaki.apochacks.modules.combat.AutoTotem;
import com.nosaki.apochacks.modules.combat.AutoWeapon;
import com.nosaki.apochacks.modules.combat.CritAssist;
import com.nosaki.apochacks.modules.combat.HostileKillAura;
import com.nosaki.apochacks.modules.combat.Surround;
import com.nosaki.apochacks.modules.combat.TriggerBot;
import com.nosaki.apochacks.modules.combat.Velocity;
import com.nosaki.apochacks.modules.misc.AutoEat;
import com.nosaki.apochacks.modules.misc.AutoReplenish;
import com.nosaki.apochacks.modules.misc.ChestStealer;
import com.nosaki.apochacks.modules.misc.FastPlace;
import com.nosaki.apochacks.modules.misc.HudOverlay;
import com.nosaki.apochacks.modules.misc.PanicModule;
import com.nosaki.apochacks.modules.misc.QuickWhitelist;
import com.nosaki.apochacks.modules.misc.Timer;
import com.nosaki.apochacks.modules.movement.AutoClutch;
import com.nosaki.apochacks.modules.movement.Blink;
import com.nosaki.apochacks.modules.movement.Jesus;
import com.nosaki.apochacks.modules.movement.NoFall;
import com.nosaki.apochacks.modules.movement.NoSlow;
import com.nosaki.apochacks.modules.movement.SafeWalk;
import com.nosaki.apochacks.modules.movement.ScaffoldBridge;
import com.nosaki.apochacks.modules.movement.Spider;
import com.nosaki.apochacks.modules.movement.Sprint;
import com.nosaki.apochacks.modules.movement.StepAssist;
import com.nosaki.apochacks.modules.render.ContainerSpawnerESP;
import com.nosaki.apochacks.modules.render.FreeLook;
import com.nosaki.apochacks.modules.render.Fullbright;
import com.nosaki.apochacks.modules.render.HostileESP;
import com.nosaki.apochacks.modules.render.ItemESP;
import com.nosaki.apochacks.modules.render.NoBlinds;
import com.nosaki.apochacks.modules.render.OreESP;
import com.nosaki.apochacks.modules.render.TargetHud;
import com.nosaki.apochacks.modules.render.Tracers;
import com.nosaki.apochacks.modules.render.Trajectories;
import com.nosaki.apochacks.modules.world.AutoLight;
import com.nosaki.apochacks.modules.world.AutoTool;
import com.nosaki.apochacks.render.RenderBatch2D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ModuleManager {
    private static final ModuleManager INSTANCE = new ModuleManager();

    public static final Keybind DEFAULT_GUI_KEY = Keybind.key(GLFW.GLFW_KEY_RIGHT_SHIFT);
    public static final Keybind DEFAULT_SOFT_HIDE_KEY = Keybind.key(GLFW.GLFW_KEY_F8);
    public static final Keybind DEFAULT_PANIC_KEY = Keybind.key(GLFW.GLFW_KEY_F10);

    private final Map<String, Module> byName = new LinkedHashMap<>();
    private final Map<Class<?>, Module> byType = new IdentityHashMap<>();
    private final List<Module> allModules = new ArrayList<>();
    private final Map<Category, List<Module>> byCategory = new EnumMap<>(Category.class);

    private final Keybind guiKeyBind = Keybind.key(GLFW.GLFW_KEY_RIGHT_SHIFT);
    private final Keybind softHideKeyBind = Keybind.key(GLFW.GLFW_KEY_F8);

    private boolean softHidden = false;
    private boolean initialized = false;
    private String lastToast = "";
    private long lastToastUntilMs = 0L;

    private ModuleManager() {
        for (Category cat : Category.values()) {
            byCategory.put(cat, new ArrayList<>());
        }
    }

    public static ModuleManager getInstance() {
        return INSTANCE;
    }

    public void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        // Combat
        register(new HostileKillAura());
        register(new AutoArmor());
        register(new AutoTotem());
        register(new Surround());
        register(new AutoWeapon());
        register(new CritAssist());
        register(new TriggerBot());
        register(new Velocity());

        // Movement
        register(new Sprint());
        register(new NoSlow());
        register(new NoFall());
        register(new ScaffoldBridge());
        register(new SafeWalk());
        register(new StepAssist());
        register(new Spider());
        register(new Jesus());
        register(new Blink());
        register(new AutoClutch());

        // Render
        register(new OreESP());
        register(new HostileESP());
        register(new ContainerSpawnerESP());
        register(new FreeLook());
        register(new NoBlinds());
        register(new Fullbright());
        register(new TargetHud());
        register(new Tracers());
        register(new ItemESP());
        register(new Trajectories());

        // World
        register(new AutoLight());
        register(new AutoTool());

        // Misc
        register(new AutoEat());
        register(new AutoReplenish());
        register(new ChestStealer());
        register(new QuickWhitelist());
        register(new FastPlace());
        register(new Timer());
        register(new HudOverlay());
        PanicModule panic = new PanicModule();
        panic.getKeyBind().set(DEFAULT_PANIC_KEY);
        register(panic);

        ApocHacks.LOGGER.info("Registered {} ApocHacks modules.", allModules.size());
    }

    private void register(Module module) {
        String key = module.getName().toLowerCase(Locale.ROOT);
        byName.put(key, module);
        byType.put(module.getClass(), module);
        allModules.add(module);
        byCategory.get(module.getCategory()).add(module);
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(allModules);
    }

    public List<Module> getModules(Category category) {
        return Collections.unmodifiableList(byCategory.getOrDefault(category, List.of()));
    }

    public Module getModuleByName(String name) {
        if (name == null) {
            return null;
        }
        return byName.get(name.toLowerCase(Locale.ROOT));
    }

    public <T extends Module> T getModule(Class<T> type) {
        Module module = byType.get(type);
        return module == null ? null : type.cast(module);
    }

    public boolean isEnabled(Class<? extends Module> type) {
        Module m = getModule(type);
        return m != null && m.isEnabled();
    }

    public Keybind getGuiKeyBind() {
        return guiKeyBind;
    }

    public Keybind getSoftHideKeyBind() {
        return softHideKeyBind;
    }

    public boolean isSoftHidden() {
        return softHidden;
    }

    public void setSoftHidden(boolean softHidden) {
        this.softHidden = softHidden;
        showToast(softHidden ? "Overlays Hidden (F8)" : "Overlays Visible");
    }

    public void toggleSoftHidden() {
        setSoftHidden(!softHidden);
    }

    public void showToast(String message) {
        this.lastToast = message == null ? "" : message;
        this.lastToastUntilMs = System.currentTimeMillis() + 2000L;
    }

    public String getActiveToast() {
        if (lastToast.isEmpty() || System.currentTimeMillis() > lastToastUntilMs) {
            return "";
        }
        return lastToast;
    }

    public float getToastAlpha() {
        long remaining = lastToastUntilMs - System.currentTimeMillis();
        if (remaining <= 0L) {
            return 0.0f;
        }
        return Math.min(1.0f, remaining / 400.0f);
    }

    /**
     * Full Panic (F10): immediately disables every module, releases mod-owned inputs,
     * restores gamma/fog/night-vision, and hides overlays.
     */
    public void fullPanic() {
        for (Module module : allModules) {
            try {
                module.onPanic();
            } catch (Throwable t) {
                ApocHacks.LOGGER.error("Panic cleanup failed for {}: {}", module.getName(), t.toString());
            }
        }
        softHidden = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof com.nosaki.apochacks.gui.ClickGuiScreen
                || mc.screen instanceof com.nosaki.apochacks.gui.HudEditorScreen) {
            mc.setScreen(null);
        }
        ConfigManager.getInstance().flushImmediate();
        showToast("PANIC: All Modules Disabled");
    }

    public void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        for (Module module : allModules) {
            if (module.isEnabled()) {
                try {
                    module.onClientTick();
                } catch (Throwable t) {
                    ApocHacks.LOGGER.error("Tick error in module {}: {}", module.getName(), t.toString());
                }
            }
        }
    }

    public void onLevelReset() {
        for (Module module : allModules) {
            try {
                module.onLevelReset();
            } catch (Throwable t) {
                ApocHacks.LOGGER.error("Level reset error in module {}: {}", module.getName(), t.toString());
            }
        }
    }

    public void dispatchESP(RenderBatch2D batch, float partialTick, int screenWidth, int screenHeight) {
        if (softHidden) {
            return;
        }
        for (Module module : allModules) {
            if (module.isEnabled()) {
                module.onRenderESP(batch, partialTick, screenWidth, screenHeight);
            }
        }
    }

    public void dispatchESPLabels(GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (softHidden) {
            return;
        }
        for (Module module : allModules) {
            if (module.isEnabled()) {
                module.onRenderESPLabels(graphics, partialTick, screenWidth, screenHeight);
            }
        }
    }

    public void dispatchHUD(GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        if (softHidden) {
            return;
        }
        for (Module module : allModules) {
            if (module.isEnabled()) {
                module.onRenderHUD(graphics, partialTick, screenWidth, screenHeight);
            }
        }
    }

    public boolean handleKeyPress(int glfwKey) {
        if (glfwKey == GLFW.GLFW_KEY_UNKNOWN) {
            return false;
        }
        if (guiKeyBind.matchesKey(glfwKey)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null) {
                mc.setScreen(new com.nosaki.apochacks.gui.ClickGuiScreen());
                return true;
            }
            return false;
        }
        if (softHideKeyBind.matchesKey(glfwKey)) {
            toggleSoftHidden();
            return true;
        }
        boolean handled = false;
        for (Module module : allModules) {
            if (module.getKeyBind().matchesKey(glfwKey)) {
                module.onBindPressed();
                handled = true;
            }
        }
        return handled;
    }

    public boolean handleMousePress(int glfwButton) {
        if (glfwButton < 0) {
            return false;
        }
        // Avoid triggering gameplay bindings on LMB/RMB unless explicitly bound? Only ignore if GUI open.
        if (guiKeyBind.matchesMouse(glfwButton)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null) {
                mc.setScreen(new com.nosaki.apochacks.gui.ClickGuiScreen());
                return true;
            }
            return false;
        }
        if (softHideKeyBind.matchesMouse(glfwButton)) {
            toggleSoftHidden();
            return true;
        }
        boolean handled = false;
        for (Module module : allModules) {
            if (module.getKeyBind().matchesMouse(glfwButton)) {
                module.onBindPressed();
                handled = true;
            }
        }
        return handled;
    }

    /**
     * Returns names of all other modules or system hotkeys sharing the same bound key/button.
     */
    public List<String> getKeybindConflicts(Module target) {
        Keybind bind = target.getKeyBind();
        if (!bind.isBound()) {
            return List.of();
        }
        List<String> conflicts = new ArrayList<>();
        if (bind.isSameBind(guiKeyBind)) {
            conflicts.add("ClickGUI");
        }
        if (bind.isSameBind(softHideKeyBind)) {
            conflicts.add("Soft Hide");
        }
        for (Module other : allModules) {
            if (other != target && bind.isSameBind(other.getKeyBind())) {
                conflicts.add(other.getName());
            }
        }
        return conflicts;
    }
}
