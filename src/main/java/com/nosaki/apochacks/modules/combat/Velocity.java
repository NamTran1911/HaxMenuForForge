package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;

public class Velocity extends Module {
    public final NumberSetting horizontal = addSetting(new NumberSetting(
            "Horizontal", "Percent of horizontal knockback to keep", 0.0, 0.0, 100.0, 1.0, "%"
    ));
    public final NumberSetting vertical = addSetting(new NumberSetting(
            "Vertical", "Percent of vertical knockback to keep", 0.0, 0.0, 100.0, 1.0, "%"
    ));
    public final BoolSetting explosions = addSetting(new BoolSetting(
            "Explosions", "Apply knockback scaling to explosions", true
    ));

    public Velocity() {
        super("Velocity", "Scales incoming knockback", Category.COMBAT);
    }
}
