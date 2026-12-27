package com.nosaki.apochacks.core.settings;

import com.google.gson.JsonElement;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final T defaultValue;
    protected T value;
    private BooleanSupplier visibility = () -> true;
    private Consumer<T> onChanged;
    private Runnable dirtyCallback;

    protected Setting(String name, String description, T defaultValue) {
        this.name = name;
        this.description = description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public T getDefaultValue() {
        return defaultValue;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T newValue) {
        if (newValue == null) {
            return;
        }
        T coerced = coerce(newValue);
        if (!coerced.equals(this.value)) {
            this.value = coerced;
            if (onChanged != null) {
                onChanged.accept(coerced);
            }
            if (dirtyCallback != null) {
                dirtyCallback.run();
            }
        }
    }

    protected T coerce(T value) {
        return value;
    }

    public void reset() {
        setValue(defaultValue);
    }

    public boolean isVisible() {
        return visibility.getAsBoolean();
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S visibleIf(BooleanSupplier condition) {
        this.visibility = condition != null ? condition : () -> true;
        return (S) this;
    }

    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S onChange(Consumer<T> listener) {
        this.onChanged = listener;
        return (S) this;
    }

    public void setDirtyCallback(Runnable dirtyCallback) {
        this.dirtyCallback = dirtyCallback;
    }

    protected void notifyDirty() {
        if (dirtyCallback != null) {
            dirtyCallback.run();
        }
    }

    public abstract JsonElement toJson();

    public abstract void fromJson(JsonElement element);
}
