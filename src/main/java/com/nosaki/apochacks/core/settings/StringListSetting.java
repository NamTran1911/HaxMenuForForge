package com.nosaki.apochacks.core.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Editable ordered set of lowercase string tokens (e.g., mod namespaces or entity/block IDs).
 */
public class StringListSetting extends Setting<List<String>> {
    private final Set<String> items = new LinkedHashSet<>();

    public StringListSetting(String name, String description, Collection<String> defaults) {
        super(name, description, normalize(defaults));
        items.addAll(this.value);
    }

    private static List<String> normalize(Collection<String> raw) {
        if (raw == null) {
            return List.of();
        }
        Set<String> set = new LinkedHashSet<>();
        for (String s : raw) {
            if (s != null) {
                String clean = s.trim().toLowerCase(Locale.ROOT);
                if (!clean.isEmpty()) {
                    set.add(clean);
                }
            }
        }
        return new ArrayList<>(set);
    }

    @Override
    public List<String> getValue() {
        return Collections.unmodifiableList(value);
    }

    public boolean contains(String token) {
        if (token == null) {
            return false;
        }
        return items.contains(token.trim().toLowerCase(Locale.ROOT));
    }

    public boolean add(String token) {
        if (token == null) {
            return false;
        }
        String clean = token.trim().toLowerCase(Locale.ROOT);
        if (clean.isEmpty() || !items.add(clean)) {
            return false;
        }
        this.value = new ArrayList<>(items);
        notifyDirty();
        return true;
    }

    public boolean remove(String token) {
        if (token == null) {
            return false;
        }
        String clean = token.trim().toLowerCase(Locale.ROOT);
        if (!items.remove(clean)) {
            return false;
        }
        this.value = new ArrayList<>(items);
        notifyDirty();
        return true;
    }

    public void setFromCsv(String csv) {
        items.clear();
        if (csv != null && !csv.isBlank()) {
            for (String part : csv.split("[,\\n;]")) {
                String clean = part.trim().toLowerCase(Locale.ROOT);
                if (!clean.isEmpty()) {
                    items.add(clean);
                }
            }
        }
        this.value = new ArrayList<>(items);
        notifyDirty();
    }

    public String toCsv() {
        return String.join(", ", items);
    }

    @Override
    protected List<String> coerce(List<String> raw) {
        List<String> norm = normalize(raw);
        items.clear();
        items.addAll(norm);
        return norm;
    }

    @Override
    public void setValue(List<String> newValue) {
        if (newValue == null) {
            return;
        }
        List<String> norm = normalize(newValue);
        items.clear();
        items.addAll(norm);
        this.value = norm;
        notifyDirty();
    }

    @Override
    public JsonElement toJson() {
        JsonArray arr = new JsonArray();
        for (String item : items) {
            arr.add(item);
        }
        return arr;
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return;
        }
        List<String> parsed = new ArrayList<>();
        for (JsonElement el : element.getAsJsonArray()) {
            if (el.isJsonPrimitive()) {
                parsed.add(el.getAsString());
            }
        }
        setValue(parsed);
    }
}
