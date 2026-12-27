package com.nosaki.apochacks.modules.movement;

import com.mojang.blaze3d.platform.InputConstants;
import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.util.BlockUtil;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * Prevents accidentally walking off ledges by cleanly sneaking near block edges
 * with full input-ownership tracking.
 */
public class SafeWalk extends Module {
    public final NumberSetting edgeMargin = addSetting(new NumberSetting(
            "Edge Margin", "Horizontal edge detection distance", 0.16, 0.05, 0.30, 0.01, "m"
    ));

    private boolean ownsShift = false;

    public SafeWalk() {
        super("SafeWalk", "Prevents walking off block edges without stealing Shift", Category.MOVEMENT);
    }

    @Override
    protected void onDisable() {
        releaseOwnedShift();
    }

    @Override
    public void onLevelReset() {
        releaseOwnedShift();
    }

    @Override
    public void onPanic() {
        releaseOwnedShift();
        super.onPanic();
    }

    private void releaseOwnedShift() {
        if (!ownsShift) {
            return;
        }
        ownsShift = false;
        KeyMapping shiftKey = MC.options.keyShift;
        if (!isPhysicalKeyDown(shiftKey)) {
            shiftKey.setDown(false);
        }
    }

    private static boolean isPhysicalKeyDown(KeyMapping mapping) {
        if (mapping == null || mapping.isUnbound()) {
            return false;
        }
        InputConstants.Key key = mapping.getKey();
        long window = MC.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(window, key.getValue());
        }
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }

    @Override
    public void onClientTick() {
        if (!inGame() || MC.screen != null || !MC.player.onGround() || MC.options.keyJump.isDown()) {
            releaseOwnedShift();
            return;
        }
        if (BlockUtil.isNearEdge(MC.level, MC.player, edgeMargin.get())) {
            MC.options.keyShift.setDown(true);
            ownsShift = true;
        } else {
            releaseOwnedShift();
        }
    }
}
