package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ColorSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.render.ProjectionUtil;
import com.nosaki.apochacks.render.RenderBatch2D;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Trajectories extends Module {
    public final NumberSetting maxSteps = addSetting(new NumberSetting(
            "Max Steps", "Maximum simulated projectile path steps", 100.0, 40.0, 160.0, 1.0, ""
    ));
    public final NumberSetting thickness = addSetting(new NumberSetting(
            "Thickness", "Trajectory line thickness", 1.8, 1.0, 3.0, 0.1, "px"
    ));
    public final BoolSetting showImpactBox = addSetting(new BoolSetting(
            "Show Impact Box", "Mark the predicted block impact", true
    ));
    public final ColorSetting color = addSetting(new ColorSetting(
            "Color", "Trajectory line and impact color", 0xFFFAFAFA
    ));

    private final double[] pointX = new double[161];
    private final double[] pointY = new double[161];
    private final double[] pointZ = new double[161];
    private final BlockPos.MutableBlockPos fluidPos = new BlockPos.MutableBlockPos();
    private final ProjectionUtil.ClippedSegment clippedSegment = new ProjectionUtil.ClippedSegment();
    private final ProjectionUtil.ScreenPoint impactPoint = new ProjectionUtil.ScreenPoint();
    private int pointCount;
    private boolean hasImpact;
    private double impactX;
    private double impactY;
    private double impactZ;
    private double projectileSpeed;
    private double projectileGravity;
    private double waterDrag;

    public Trajectories() {
        super("Trajectories", "Projects throwable and ranged projectile paths", Category.RENDER);
    }

    @Override
    public void onRenderESP(RenderBatch2D batch, float partialTick, int screenW, int screenH) {
        if (!inGame() || !ProjectionUtil.isValid()) {
            return;
        }

        LocalPlayer player = MC.player;
        ItemStack stack = player.getMainHandItem();
        if (!configureProjectile(stack, player)) {
            stack = player.getOffhandItem();
            if (!configureProjectile(stack, player)) {
                return;
            }
        }

        simulatePath(player, maxSteps.getInt());
        int argb = color.get();
        float lineThickness = RenderBatch2D.logicalThickness(thickness.getFloat());
        for (int i = 1; i < pointCount; i++) {
            if (ProjectionUtil.projectClippedLine(
                    pointX[i - 1], pointY[i - 1], pointZ[i - 1],
                    pointX[i], pointY[i], pointZ[i],
                    screenW, screenH, clippedSegment)) {
                batch.line(clippedSegment.x0, clippedSegment.y0, clippedSegment.x1, clippedSegment.y1,
                        lineThickness, argb);
            }
        }

        if (hasImpact && showImpactBox.get()
                && ProjectionUtil.projectPoint(impactX, impactY, impactZ,
                screenW, screenH, impactPoint)
                && impactPoint.x >= 0.0f && impactPoint.x <= screenW
                && impactPoint.y >= 0.0f && impactPoint.y <= screenH) {
            batch.rectOutline(impactPoint.x - 3.0f, impactPoint.y - 3.0f, 6.0f, 6.0f,
                    Math.max(1.0f, lineThickness), argb);
        }
    }

    private boolean configureProjectile(ItemStack stack, LocalPlayer player) {
        if (stack.isEmpty()) {
            return false;
        }

        Item item = stack.getItem();
        if (item instanceof BowItem) {
            if (!player.isUsingItem() || player.getUseItem().getItem() != item) {
                return false;
            }
            float t = Math.max(0.0f, Math.min(1.0f,
                    (stack.getUseDuration() - player.getUseItemRemainingTicks()) / 20.0f));
            float power = Math.min(1.0f, (t * t + t * 2.0f) / 3.0f);
            projectileSpeed = 3.0 * power;
            projectileGravity = 0.05;
            waterDrag = 0.6;
        } else if (item instanceof CrossbowItem && CrossbowItem.isCharged(stack)) {
            projectileSpeed = 3.15;
            projectileGravity = 0.05;
            waterDrag = 0.6;
        } else if (item instanceof TridentItem) {
            projectileSpeed = 2.5;
            projectileGravity = 0.05;
            waterDrag = 0.6;
        } else if (item instanceof EnderpearlItem || item instanceof SnowballItem || item instanceof EggItem) {
            projectileSpeed = 1.5;
            projectileGravity = 0.03;
            waterDrag = 0.8;
        } else if (item instanceof ThrowablePotionItem) {
            projectileSpeed = 0.5;
            projectileGravity = 0.05;
            waterDrag = 0.8;
        } else {
            return false;
        }
        return projectileSpeed > 0.0;
    }

    private void simulatePath(LocalPlayer player, int steps) {
        pointCount = 1;
        hasImpact = false;

        double x = player.getX();
        double y = player.getEyeY() - 0.1;
        double z = player.getZ();
        double yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double pitch = player.getXRot() * Mth.DEG_TO_RAD;
        double pitchCos = Math.cos(pitch);
        double velocityX = -Math.sin(yaw) * pitchCos * projectileSpeed;
        double velocityY = -Math.sin(pitch) * projectileSpeed;
        double velocityZ = Math.cos(yaw) * pitchCos * projectileSpeed;
        pointX[0] = x;
        pointY[0] = y;
        pointZ[0] = z;

        for (int i = 0; i < steps; i++) {
            double nextX = x + velocityX;
            double nextY = y + velocityY;
            double nextZ = z + velocityZ;
            fluidPos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
            double drag = MC.level.getFluidState(fluidPos).getType() == Fluids.WATER
                    ? waterDrag : 0.99;
            BlockHitResult hit = MC.level.clip(new ClipContext(
                    new Vec3(x, y, z), new Vec3(nextX, nextY, nextZ),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
            ));
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3 location = hit.getLocation();
                x = location.x;
                y = location.y;
                z = location.z;
                hasImpact = true;
                impactX = x;
                impactY = y;
                impactZ = z;
                appendPoint(x, y, z);
                break;
            }

            x = nextX;
            y = nextY;
            z = nextZ;
            appendPoint(x, y, z);
            velocityX *= drag;
            velocityY = velocityY * drag - projectileGravity;
            velocityZ *= drag;
        }
    }

    private void appendPoint(double x, double y, double z) {
        pointX[pointCount] = x;
        pointY[pointCount] = y;
        pointZ[pointCount] = z;
        pointCount++;
    }
}
