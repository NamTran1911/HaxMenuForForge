package com.nosaki.apochacks.core.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

public class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double step;
    private final String suffix;

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double step) {
        this(name, description, defaultValue, min, max, step, "");
    }

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double step, String suffix) {
        super(name, description, defaultValue);
        this.min = min;
        this.max = max;
        this.step = step > 0.0 ? step : 0.01;
        this.suffix = suffix == null ? "" : suffix;
        this.value = coerce(defaultValue);
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public double getStep() {
        return step;
    }

    public String getSuffix() {
        return suffix;
    }

    public double get() {
        return value;
    }

    public float getFloat() {
        return value.floatValue();
    }

    public int getInt() {
        return (int) Math.round(value);
    }

    public double getNormalized() {
        if (max <= min) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, (value - min) / (max - min)));
    }

    public void setNormalized(double ratio) {
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        setValue(min + (max - min) * clamped);
    }

    @Override
    protected Double coerce(Double raw) {
        double clamped = Math.max(min, Math.min(max, raw));
        double snapped = Math.round((clamped - min) / step) * step + min;
        return Math.max(min, Math.min(max, snapped));
    }

    public String formatValue() {
        if (step >= 1.0) {
            return String.format(Locale.ROOT, "%d%s", getInt(), suffix);
        } else if (step >= 0.1) {
            return String.format(Locale.ROOT, "%.1f%s", value, suffix);
        }
        return String.format(Locale.ROOT, "%.2f%s", value, suffix);
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(value);
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive()) {
            try {
                setValue(element.getAsDouble());
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
