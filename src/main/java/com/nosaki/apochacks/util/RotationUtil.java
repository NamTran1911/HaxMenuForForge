package com.nosaki.apochacks.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

public final class RotationUtil {
    private RotationUtil() {
    }

    public record Angle(float yaw, float pitch) {
    }

    public static Angle calcAngle(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double distXZ = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, distXZ));
        return new Angle(Mth.wrapDegrees(yaw), Mth.clamp(pitch, -90.0f, 90.0f));
    }

    public static float wrapAngleDiff(float current, float target) {
        return Mth.wrapDegrees(target - current);
    }

    public static Angle smoothStep(float currentYaw, float currentPitch, float targetYaw, float targetPitch,
                                   float maxStepYaw, float maxStepPitch, float jitterDeg) {
        float dy = wrapAngleDiff(currentYaw, targetYaw);
        float dp = targetPitch - currentPitch;

        float stepYaw = Mth.clamp(dy, -maxStepYaw, maxStepYaw);
        float stepPitch = Mth.clamp(dp, -maxStepPitch, maxStepPitch);

        float jitterY = 0.0f;
        float jitterP = 0.0f;
        if (jitterDeg > 0.0f && (Math.abs(dy) > 0.4f || Math.abs(dp) > 0.4f)) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            jitterY = (float) ((rng.nextDouble() - 0.5) * 2.0 * jitterDeg);
            jitterP = (float) ((rng.nextDouble() - 0.5) * 2.0 * jitterDeg * 0.6);
        }

        return new Angle(
                currentYaw + stepYaw + jitterY,
                Mth.clamp(currentPitch + stepPitch + jitterP, -90.0f, 90.0f)
        );
    }

    public static boolean isWithinTolerance(float currentYaw, float currentPitch,
                                            float targetYaw, float targetPitch, float toleranceDeg) {
        float dy = Math.abs(wrapAngleDiff(currentYaw, targetYaw));
        float dp = Math.abs(targetPitch - currentPitch);
        return dy <= toleranceDeg && dp <= toleranceDeg;
    }

    /**
     * Returns the nearest point on the target AABB to the given eye position.
     * Used for exact Forge reach distance checks.
     */
    public static Vec3 nearestPointOnBox(Vec3 eye, AABB box) {
        double cx = Mth.clamp(eye.x, box.minX, box.maxX);
        double cy = Mth.clamp(eye.y, box.minY, box.maxY);
        double cz = Mth.clamp(eye.z, box.minZ, box.maxZ);
        return new Vec3(cx, cy, cz);
    }

    public static double distanceToBox(Vec3 eye, AABB box) {
        return eye.distanceTo(nearestPointOnBox(eye, box));
    }

    public static Vec3 getAimPoint(Entity target) {
        AABB box = target.getBoundingBox();
        return new Vec3(
                (box.minX + box.maxX) * 0.5,
                box.minY + (box.maxY - box.minY) * 0.72,
                (box.minZ + box.maxZ) * 0.5
        );
    }

    public static boolean hasLineOfSight(LocalPlayer player, Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 aim = getAimPoint(target);
        BlockHitResult hit = mc.level.clip(new ClipContext(
                eye, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player
        ));
        return hit.getType() == HitResult.Type.MISS;
    }
}
