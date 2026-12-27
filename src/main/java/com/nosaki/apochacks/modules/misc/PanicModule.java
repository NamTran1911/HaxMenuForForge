package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;

/**
 * Full Panic trigger (default F10): immediately disables every module,
 * releases mod-owned inputs, restores gamma/fog, and hides overlays.
 */
public class PanicModule extends Module {
    public PanicModule() {
        super("Panic", "Disables all modules, releases inputs, and restores visuals (F10)", Category.MISC);
        setHoldOnly(true);
    }

    @Override
    public boolean isShowInArrayList() {
        return false;
    }

    @Override
    public void onBindPressed() {
        ModuleManager.getInstance().fullPanic();
    }

    @Override
    protected void onEnable() {
        setEnabled(false, false);
        ModuleManager.getInstance().fullPanic();
    }
}
