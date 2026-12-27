package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.world.phys.Vec3;

public class Spider extends Module {
    public final NumberSetting speed = addSetting(new NumberSetting(
            "Speed", "Vertical climbing speed", 0.24, 0.12, 0.45, 0.01, ""
    ));
    public final BoolSetting requireForward = addSetting(new BoolSetting(
            "Require Forward", "Only climb while moving forward", true
    ));

    public Spider() {
        super("Spider", "Climbs walls when colliding horizontally", Category.MOVEMENT);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.player.onClimbable() || MC.player.isInWater()
                || MC.player.isInLava() || MC.player.isFallFlying()
                || MC.player.getAbilities().flying) {
            return;
        }

        if (!MC.player.horizontalCollision
                || (requireForward.get() && MC.player.input.forwardImpulse <= 0.0f)) {
            return;
        }

        Vec3 velocity = MC.player.getDeltaMovement();
        MC.player.setDeltaMovement(velocity.x, Math.max(velocity.y, speed.get()), velocity.z);
    }
}
