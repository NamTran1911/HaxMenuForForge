package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Assists landing critical hits during combat against hostile mobs.
 */
public class CritAssist extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Hop jumps naturally when engaging; Packet sends micro-fall offsets",
            "Hop", "Hop", "Packet"
    ));

    public CritAssist() {
        super("CritAssist", "Helps land critical hits against hostile targets", Category.COMBAT);
    }

    @Override
    public String getHudSuffix() {
        return mode.get();
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.screen != null) {
            return;
        }
        LocalPlayer player = MC.player;
        if (!player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable() || player.isPassenger()) {
            return;
        }

        boolean hasTarget = false;
        HostileKillAura aura = ModuleManager.getInstance().getModule(HostileKillAura.class);
        if (aura != null && aura.isEnabled() && aura.getCurrentTarget() != null) {
            hasTarget = true;
        } else if (MC.hitResult instanceof EntityHitResult ehr && EntityClassifier.getInstance().isHostile(ehr.getEntity())) {
            hasTarget = true;
        }

        if (!hasTarget) {
            return;
        }

        if (mode.is("Hop")) {
            if (player.getAttackStrengthScale(0.5f) > 0.75f) {
                player.jumpFromGround();
            }
        } else if (mode.is("Packet") && player.getAttackStrengthScale(0.5f) > 0.9f && player.connection != null) {
            double x = player.getX();
            double y = player.getY();
            double z = player.getZ();
            player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y + 0.0625, z, false));
            player.connection.send(new ServerboundMovePlayerPacket.Pos(x, y, z, false));
        }
    }
}
