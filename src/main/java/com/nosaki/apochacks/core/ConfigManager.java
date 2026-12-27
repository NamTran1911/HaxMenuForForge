package com.nosaki.apochacks.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nosaki.apochacks.ApocHacks;
import com.nosaki.apochacks.core.settings.Setting;
import com.nosaki.apochacks.modules.render.OreESP;
import com.nosaki.apochacks.util.OreColorMap;
import com.nosaki.apochacks.util.OreScanner;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Atomic JSON configuration manager with 500ms debounce, mandatory flush hooks,
 * corrupt-file .bak recovery, and multi-profile support.
 */
public final class ConfigManager {
    public static final int CONFIG_VERSION = 2;
    public static final List<String> PROFILES = List.of("default", "legit", "showcase", "chaos");
    private static final long DEBOUNCE_MS = 500L;

    private static final ConfigManager INSTANCE = new ConfigManager();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path configDir;
    private String activeProfile = "default";
    private boolean dirty = false;
    private long dirtySinceMs = 0L;
    private boolean loading = false;
    private boolean shutdownHookRegistered = false;

    // UI layout state (percentage coordinates for resize & GUI scale resilience)
    private int accentColor = 0xFFFAFAFA;
    private boolean pauseOnGui = false;
    private Category lastCategory = Category.COMBAT;
    private final Map<Category, PanelState> panelStates = new EnumMap<>(Category.class);
    private final Map<String, HudAnchor> hudAnchors = new LinkedHashMap<>();

    public static final class PanelState {
        public float relX;
        public float relY;
        public boolean expanded;

        public PanelState(float relX, float relY, boolean expanded) {
            this.relX = relX;
            this.relY = relY;
            this.expanded = expanded;
        }
    }

    public static final class HudAnchor {
        public float relX;
        public float relY;

        public HudAnchor(float relX, float relY) {
            this.relX = relX;
            this.relY = relY;
        }
    }

    private ConfigManager() {
        this.configDir = FMLPaths.CONFIGDIR.get().resolve(ApocHacks.MOD_ID);
        resetLayoutDefaults();
    }

    public static ConfigManager getInstance() {
        return INSTANCE;
    }

    private void resetLayoutDefaults() {
        panelStates.clear();
        for (Category cat : Category.values()) {
            panelStates.put(cat, new PanelState(cat.getDefaultRelX(), cat.getDefaultRelY(), true));
        }
        hudAnchors.clear();
        hudAnchors.put("watermark", new HudAnchor(0.01f, 0.015f));
        hudAnchors.put("arraylist", new HudAnchor(0.99f, 0.015f));
        hudAnchors.put("horde", new HudAnchor(0.50f, 0.02f));
        hudAnchors.put("targethud", new HudAnchor(0.50f, 0.62f));
    }

    public void init() {
        try {
            Files.createDirectories(configDir);
        } catch (IOException e) {
            ApocHacks.LOGGER.error("Failed to create config directory {}: {}", configDir, e.toString());
        }
        loadMeta();
        loadProfile(activeProfile);
        if (!shutdownHookRegistered) {
            shutdownHookRegistered = true;
            Runtime.getRuntime().addShutdownHook(new Thread(this::flushImmediate, "ApocHacks-ConfigFlush"));
        }
    }

    public String getActiveProfile() {
        return activeProfile;
    }

    public boolean isLoading() {
        return loading;
    }

    public int getAccentColor() {
        return accentColor;
    }

    public void setAccentColor(int accentColor) {
        int opaque = 0xFF000000 | (accentColor & 0x00FFFFFF);
        if (this.accentColor != opaque) {
            this.accentColor = opaque;
            markDirty();
        }
    }

    public boolean isPauseOnGui() {
        return pauseOnGui;
    }

    public void setPauseOnGui(boolean pauseOnGui) {
        if (this.pauseOnGui != pauseOnGui) {
            this.pauseOnGui = pauseOnGui;
            markDirty();
        }
    }

    public Category getLastCategory() {
        return lastCategory == null ? Category.COMBAT : lastCategory;
    }

    public void setLastCategory(Category lastCategory) {
        if (lastCategory != null && this.lastCategory != lastCategory) {
            this.lastCategory = lastCategory;
            markDirty();
        }
    }

    public PanelState getPanelState(Category category) {
        return panelStates.computeIfAbsent(category, c -> new PanelState(c.getDefaultRelX(), c.getDefaultRelY(), true));
    }

    public HudAnchor getHudAnchor(String key) {
        return hudAnchors.computeIfAbsent(key, k -> new HudAnchor(0.02f, 0.02f));
    }

    public void setHudAnchor(String key, float relX, float relY) {
        HudAnchor anchor = getHudAnchor(key);
        anchor.relX = clamp01(relX);
        anchor.relY = clamp01(relY);
        markDirty();
    }

    public void markDirty() {
        if (loading) {
            return;
        }
        if (!dirty) {
            dirty = true;
            dirtySinceMs = System.currentTimeMillis();
        }
    }

    public void tick() {
        if (dirty && (System.currentTimeMillis() - dirtySinceMs) >= DEBOUNCE_MS) {
            flushImmediate();
        }
    }

    public synchronized void flushImmediate() {
        if (!dirty && Files.exists(profilePath(activeProfile))) {
            return;
        }
        dirty = false;
        saveProfile(activeProfile);
        saveMeta();
    }

    public synchronized void switchProfile(String profileName) {
        String normalized = normalizeProfile(profileName);
        if (normalized.equals(activeProfile)) {
            return;
        }
        // Flush current profile cleanly before switching
        saveProfile(activeProfile);
        dirty = false;
        activeProfile = normalized;
        saveMeta();
        if (!Files.exists(profilePath(activeProfile))) {
            applyPresetValues(activeProfile);
            saveProfile(activeProfile);
        } else {
            loadProfile(activeProfile);
        }
        ModuleManager.getInstance().showToast("Profile: " + activeProfile.toUpperCase(Locale.ROOT));
    }

    public synchronized void saveProfile(String profileName) {
        String normalized = normalizeProfile(profileName);
        JsonObject root = new JsonObject();
        root.addProperty("configVersion", CONFIG_VERSION);
        root.addProperty("profile", normalized);
        root.addProperty("accentColor", String.format(Locale.ROOT, "#%08X", accentColor));
        root.addProperty("pauseOnGui", pauseOnGui);
        root.addProperty("lastCategory", getLastCategory().name());

        JsonObject sysKeys = new JsonObject();
        sysKeys.addProperty("gui", ModuleManager.getInstance().getGuiKeyBind().serialize());
        sysKeys.addProperty("softHide", ModuleManager.getInstance().getSoftHideKeyBind().serialize());
        root.add("systemKeys", sysKeys);

        JsonObject panels = new JsonObject();
        for (Map.Entry<Category, PanelState> entry : panelStates.entrySet()) {
            JsonObject p = new JsonObject();
            p.addProperty("x", entry.getValue().relX);
            p.addProperty("y", entry.getValue().relY);
            p.addProperty("expanded", entry.getValue().expanded);
            panels.add(entry.getKey().name(), p);
        }
        root.add("panels", panels);

        JsonObject huds = new JsonObject();
        for (Map.Entry<String, HudAnchor> entry : hudAnchors.entrySet()) {
            JsonObject h = new JsonObject();
            h.addProperty("x", entry.getValue().relX);
            h.addProperty("y", entry.getValue().relY);
            huds.add(entry.getKey(), h);
        }
        root.add("hudAnchors", huds);

        JsonObject oreOverrides = new JsonObject();
        for (Map.Entry<String, Integer> entry : OreColorMap.getInstance().getColorOverrides().entrySet()) {
            oreOverrides.addProperty(entry.getKey(), String.format(Locale.ROOT, "#%06X", entry.getValue() & 0xFFFFFF));
        }
        root.add("oreColorOverrides", oreOverrides);

        JsonObject modulesJson = new JsonObject();
        for (Module module : ModuleManager.getInstance().getModules()) {
            JsonObject mObj = new JsonObject();
            mObj.addProperty("enabled", module.isEnabled());
            mObj.addProperty("key", module.getKeyBind().serialize());
            JsonObject settingsObj = new JsonObject();
            for (Setting<?> setting : module.getSettings()) {
                settingsObj.add(setting.getName(), setting.toJson());
            }
            mObj.add("settings", settingsObj);
            modulesJson.add(module.getName(), mObj);
        }
        root.add("modules", modulesJson);

        Path target = profilePath(normalized);
        writeAtomically(target, GSON.toJson(root));
    }

    public synchronized void loadProfile(String profileName) {
        String normalized = normalizeProfile(profileName);
        Path target = profilePath(normalized);
        Path backup = backupPath(target);
        if (!Files.exists(target)) {
            if (Files.exists(backup)) {
                ApocHacks.LOGGER.warn("Primary config missing, restoring from backup {}", backup);
                try {
                    Files.copy(backup, target, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    ApocHacks.LOGGER.error("Failed to copy backup config: {}", e.toString());
                }
            } else {
                applyPresetValues(normalized);
                saveProfile(normalized);
                return;
            }
        }

        JsonObject root = tryParseJson(target);
        if (root == null) {
            ApocHacks.LOGGER.error("Corrupt JSON in {}; attempting .bak recovery.", target);
            try {
                Path corruptCopy = target.resolveSibling(target.getFileName() + ".corrupt." + System.currentTimeMillis());
                Files.move(target, corruptCopy, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
            root = tryParseJson(backup);
            if (root == null) {
                ApocHacks.LOGGER.warn("Backup unavailable or corrupt; regenerating defaults for profile {}", normalized);
                applyPresetValues(normalized);
                saveProfile(normalized);
                return;
            }
        }

        OreColorMap oreColorMap = OreColorMap.getInstance();
        oreColorMap.beginBatch();
        loading = true;
        try {
            int version = root.has("configVersion") ? root.get("configVersion").getAsInt() : 1;
            if (version < CONFIG_VERSION) {
                ApocHacks.LOGGER.info("Migrating ApocHacks config {} from v{} to v{}", normalized, version, CONFIG_VERSION);
            }

            if (root.has("accentColor")) {
                accentColor = 0xFF000000 | (parseColor(root.get("accentColor").getAsString(), 0xFF38BDF8) & 0xFFFFFF);
            }
            if (root.has("pauseOnGui")) {
                pauseOnGui = root.get("pauseOnGui").getAsBoolean();
            }
            if (root.has("lastCategory")) {
                try {
                    lastCategory = Category.valueOf(root.get("lastCategory").getAsString().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                    lastCategory = Category.COMBAT;
                }
            }

            if (root.has("systemKeys") && root.get("systemKeys").isJsonObject()) {
                JsonObject sk = root.getAsJsonObject("systemKeys");
                if (sk.has("gui")) {
                    Keybind parsed = Keybind.deserialize(sk.get("gui").getAsString());
                    if (parsed.isBound()) {
                        ModuleManager.getInstance().getGuiKeyBind().set(parsed);
                    }
                }
                if (sk.has("softHide")) {
                    Keybind parsed = Keybind.deserialize(sk.get("softHide").getAsString());
                    if (parsed.isBound()) {
                        ModuleManager.getInstance().getSoftHideKeyBind().set(parsed);
                    }
                }
            }

            resetLayoutDefaults();
            if (root.has("panels") && root.get("panels").isJsonObject()) {
                JsonObject panels = root.getAsJsonObject("panels");
                for (Category cat : Category.values()) {
                    if (panels.has(cat.name()) && panels.get(cat.name()).isJsonObject()) {
                        JsonObject p = panels.getAsJsonObject(cat.name());
                        PanelState st = getPanelState(cat);
                        if (p.has("x")) st.relX = clamp01(p.get("x").getAsFloat());
                        if (p.has("y")) st.relY = clamp01(p.get("y").getAsFloat());
                        if (p.has("expanded")) st.expanded = p.get("expanded").getAsBoolean();
                    }
                }
            }

            if (root.has("hudAnchors") && root.get("hudAnchors").isJsonObject()) {
                JsonObject huds = root.getAsJsonObject("hudAnchors");
                for (Map.Entry<String, JsonElement> entry : huds.entrySet()) {
                    if (entry.getValue().isJsonObject()) {
                        JsonObject h = entry.getValue().getAsJsonObject();
                        float x = h.has("x") ? clamp01(h.get("x").getAsFloat()) : 0.02f;
                        float y = h.has("y") ? clamp01(h.get("y").getAsFloat()) : 0.02f;
                        hudAnchors.put(entry.getKey(), new HudAnchor(x, y));
                    }
                }
            }

            if (root.has("oreColorOverrides") && root.get("oreColorOverrides").isJsonObject()) {
                Map<String, Integer> overrides = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("oreColorOverrides").entrySet()) {
                    if (entry.getValue().isJsonPrimitive()) {
                        overrides.put(entry.getKey(), parseColor(entry.getValue().getAsString(), 0xFFFFFF) & 0xFFFFFF);
                    }
                }
                OreColorMap.getInstance().loadOverrides(overrides);
            }

            if (root.has("modules") && root.get("modules").isJsonObject()) {
                JsonObject modulesJson = root.getAsJsonObject("modules");
                for (Module module : ModuleManager.getInstance().getModules()) {
                    if (!modulesJson.has(module.getName())) {
                        continue;
                    }
                    JsonObject mObj = modulesJson.getAsJsonObject(module.getName());
                    if (mObj.has("key")) {
                        module.getKeyBind().set(Keybind.deserialize(mObj.get("key").getAsString()));
                    }
                    if (mObj.has("settings") && mObj.get("settings").isJsonObject()) {
                        JsonObject sObj = mObj.getAsJsonObject("settings");
                        for (Setting<?> setting : module.getSettings()) {
                            if (sObj.has(setting.getName())) {
                                try {
                                    setting.fromJson(sObj.get(setting.getName()));
                                } catch (Exception ex) {
                                    ApocHacks.LOGGER.warn("Invalid setting {}.{} in profile {}", module.getName(), setting.getName(), normalized);
                                }
                            }
                        }
                    }
                    if (mObj.has("enabled") && !(module instanceof com.nosaki.apochacks.modules.misc.PanicModule)) {
                        module.setEnabled(mObj.get("enabled").getAsBoolean(), false);
                    }
                }
            }
        } finally {
            loading = false;
            oreColorMap.endBatch();
        }
        rescanOresAfterConfigLoad();
    }

    private void applyPresetValues(String profile) {
        OreColorMap oreColorMap = OreColorMap.getInstance();
        oreColorMap.beginBatch();
        loading = true;
        try {
            for (Module module : ModuleManager.getInstance().getModules()) {
                module.setEnabled(false, false);
                for (Setting<?> s : module.getSettings()) {
                    s.reset();
                }
            }
            Module hud = ModuleManager.getInstance().getModuleByName("HudOverlay");
            if (hud != null) hud.setEnabled(true, false);
            Module noBlinds = ModuleManager.getInstance().getModuleByName("NoBlinds");
            if (noBlinds != null) noBlinds.setEnabled(true, false);

            switch (profile) {
                case "legit" -> {
                    setBool("HudOverlay", "Show ArrayList", false);
                    setNumber("HostileKillAura", "Range", 3.0);
                    setMode("ScaffoldBridge", "Mode", "Legit");
                }
                case "showcase" -> {
                    enable("HostileESP");
                    enable("OreESP");
                    enable("TargetHud");
                    enable("Fullbright");
                    setNumber("HostileKillAura", "Range", 4.5);
                }
                case "chaos" -> {
                    enable("HostileESP");
                    enable("ContainerSpawnerESP");
                    enable("TargetHud");
                    enable("Fullbright");
                    enable("StepAssist");
                    enable("CritAssist");
                    setNumber("HostileKillAura", "Range", 5.5);
                    setMode("HostileKillAura", "Mode", "SweepCycle");
                    setMode("ScaffoldBridge", "Mode", "Blatant");
                }
                default -> {
                    enable("TargetHud");
                    enable("Fullbright");
                }
            }
        } finally {
            loading = false;
            oreColorMap.endBatch();
        }
        rescanOresAfterConfigLoad();
    }

    private void rescanOresAfterConfigLoad() {
        if (ModuleManager.getInstance().isEnabled(OreESP.class)) {
            OreScanner.getInstance().rescanLoadedChunks();
        }
    }

    private void enable(String moduleName) {
        Module m = ModuleManager.getInstance().getModuleByName(moduleName);
        if (m != null) {
            m.setEnabled(true, false);
        }
    }

    private void setBool(String moduleName, String settingName, boolean val) {
        Module m = ModuleManager.getInstance().getModuleByName(moduleName);
        if (m == null) return;
        for (Setting<?> s : m.getSettings()) {
            if (s.getName().equalsIgnoreCase(settingName) && s instanceof com.nosaki.apochacks.core.settings.BoolSetting b) {
                b.setValue(val);
            }
        }
    }

    private void setNumber(String moduleName, String settingName, double val) {
        Module m = ModuleManager.getInstance().getModuleByName(moduleName);
        if (m == null) return;
        for (Setting<?> s : m.getSettings()) {
            if (s.getName().equalsIgnoreCase(settingName) && s instanceof com.nosaki.apochacks.core.settings.NumberSetting n) {
                n.setValue(val);
            }
        }
    }

    private void setMode(String moduleName, String settingName, String val) {
        Module m = ModuleManager.getInstance().getModuleByName(moduleName);
        if (m == null) return;
        for (Setting<?> s : m.getSettings()) {
            if (s.getName().equalsIgnoreCase(settingName) && s instanceof com.nosaki.apochacks.core.settings.ModeSetting ms) {
                ms.setValue(val);
            }
        }
    }

    private void loadMeta() {
        Path metaPath = configDir.resolve("meta.json");
        JsonObject obj = tryParseJson(metaPath);
        if (obj != null && obj.has("activeProfile")) {
            activeProfile = normalizeProfile(obj.get("activeProfile").getAsString());
        }
    }

    private void saveMeta() {
        JsonObject obj = new JsonObject();
        obj.addProperty("activeProfile", activeProfile);
        obj.addProperty("configVersion", CONFIG_VERSION);
        writeAtomically(configDir.resolve("meta.json"), GSON.toJson(obj));
    }

    private void writeAtomically(Path target, String content) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, content, StandardCharsets.UTF_8);

            // Preserve previous good file as .bak before replacing
            if (Files.exists(target)) {
                try {
                    Files.copy(target, backupPath(target), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                }
            }

            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            ApocHacks.LOGGER.error("Failed to atomically write config {}: {}", target, e.toString());
        }
    }

    private JsonObject tryParseJson(Path path) {
        if (!Files.exists(path)) {
            return null;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement el = JsonParser.parseString(raw);
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private Path profilePath(String profile) {
        return configDir.resolve(profile + ".json");
    }

    private Path backupPath(Path target) {
        return target.resolveSibling(target.getFileName() + ".bak");
    }

    private static String normalizeProfile(String name) {
        if (name == null || name.isBlank()) {
            return "default";
        }
        String clean = name.trim().toLowerCase(Locale.ROOT);
        return PROFILES.contains(clean) ? clean : "default";
    }

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    private static int parseColor(String hex, int fallback) {
        if (hex == null) return fallback;
        String clean = hex.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        try {
            if (clean.length() == 6) {
                return 0xFF000000 | Integer.parseInt(clean, 16);
            } else if (clean.length() == 8) {
                return (int) Long.parseLong(clean, 16);
            }
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }
}
