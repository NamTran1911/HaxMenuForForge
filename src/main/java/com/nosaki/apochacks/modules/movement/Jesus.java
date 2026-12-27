package com.nosaki.apochacks.modules.movement;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

public class Jesus extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Water surface behavior", "Solid", "Bounce", "Solid"
    ));
    public final BoolSetting allowLava = addSetting(new BoolSetting(
            "Allow Lava", "Also walk on lava", false
    ));

    private final BlockPos.MutableBlockPos fluidPos = new BlockPos.MutableBlockPos();

    public Jesus() {
        super("Jesus", "Walks on water surface (hold Shift to dive)", Category.MOVEMENT);
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.player.isShiftKeyDown() || MC.player.getAbilities().flying
                || MC.player.isFallFlying()) {
            return;
        }

        int x = Mth.floor(MC.player.getX());
        int y = Mth.floor(MC.player.getY());
        int z = Mth.floor(MC.player.getZ());
        fluidPos.set(x, y, z);
        boolean inFluid = isAllowedFluid(MC.level.getFluidState(fluidPos));

        fluidPos.set(x, Mth.floor(MC.player.getY() - 0.05), z);
        boolean fluidBelow = isAllowedFluid(MC.level.getFluidState(fluidPos));

        if (inFluid) {
            fluidPos.set(x, Mth.floor(MC.player.getEyeY()), z);
            boolean submerged = isAllowedFluid(MC.level.getFluidState(fluidPos));
            Vec3 velocity = MC.player.getDeltaMovement();
            MC.player.setDeltaMovement(velocity.x, submerged ? 0.15 : 0.11, velocity.z);
        } else if (fluidBelow && MC.player.getDeltaMovement().y <= 0.0) {
            Vec3 velocity = MC.player.getDeltaMovement();
            double vertical = mode.is("Bounce") ? 0.08 : Math.max(velocity.y, 0.0);
            MC.player.setDeltaMovement(velocity.x, vertical, velocity.z);
        }
    }

    private boolean isAllowedFluid(FluidState state) {
        return state.getType() == Fluids.WATER
                || (allowLava.get() && state.getType() == Fluids.LAVA);
    }
}
