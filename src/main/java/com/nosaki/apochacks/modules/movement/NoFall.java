package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.NumberSetting;

public class NoFall extends Module {
    public final NumberSetting minFallDistance = addSetting(new NumberSetting(
            "Min Fall Distance", "Minimum fall distance before spoofing grounded state",
            2.0, 1.5, 2.8, 0.1, "m"
    ));

    public NoFall() {
        super("NoFall", "Prevents fall damage (disable when using AutoClutch)", Category.MOVEMENT);
    }
}
