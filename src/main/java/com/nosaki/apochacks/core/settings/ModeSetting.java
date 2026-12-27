package com.nosaki.apochacks.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Arrays;
import java.util.List;

public class ModeSetting extends Setting<String> {
    private final List<String> modes;

    public ModeSetting(String name, String description, String defaultMode, String... modes) {
        super(name, description, defaultMode);
        this.modes = List.copyOf(Arrays.asList(modes));
        if (!this.modes.contains(defaultMode) && !this.modes.isEmpty()) {
            this.value = this.modes.get(0);
        }
    }

    public List<String> getModes() {
        return modes;
    }

    public String get() {
        return value;
    }

    public boolean is(String mode) {
        return value.equalsIgnoreCase(mode);
    }

    public void cycle(int direction) {
        if (modes.isEmpty()) {
            return;
        }
        int idx = modes.indexOf(value);
        if (idx < 0) {
            idx = 0;
        }
        int next = Math.floorMod(idx + direction, modes.size());
        setValue(modes.get(next));
    }

    @Override
    protected String coerce(String raw) {
        for (String mode : modes) {
            if (mode.equalsIgnoreCase(raw)) {
                return mode;
            }
        }
        return value;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(value);
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) {
            setValue(element.getAsString());
        }
    }
}
