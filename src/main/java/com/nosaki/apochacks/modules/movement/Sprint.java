package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import net.minecraft.client.player.LocalPlayer;

public class Sprint extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Legit sprints forward; Omni also sprints while strafing",
            "Legit", "Legit", "Omni"
    ));
    public final BoolSetting pauseInWater = addSetting(new BoolSetting(
            "Pause In Water", "Do not auto-sprint while in water", false
    ));

    public Sprint() {
        super("Sprint", "Automatically sprints when moving", Category.MOVEMENT);
    }

    @Override
    public void onClientTick() {
        if (!inGame()) {
            return;
        }
        LocalPlayer player = MC.player;
        if (player.isShiftKeyDown() || player.horizontalCollision || player.isUsingItem()
                || (!player.getAbilities().instabuild && player.getFoodData().getFoodLevel() <= 6)
                || (pauseInWater.get() && player.isInWater())) {
            return;
        }

        boolean moving = mode.is("Omni")
                ? player.input.forwardImpulse != 0.0f || player.input.leftImpulse != 0.0f
                : player.input.forwardImpulse > 0.0f;
        if (moving) {
            player.setSprinting(true);
        }
    }
}
