package com.nosaki.apochacks.modules.combat;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.ModeSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import com.nosaki.apochacks.core.settings.StringListSetting;
import com.nosaki.apochacks.util.EntityClassifier;
import com.nosaki.apochacks.util.RotationUtil;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Hostile-only KillAura designed for modded zombie apocalypse content.
 * - Eye-to-nearest-AABB-point reach check capped by ForgeMod.ENTITY_REACH and slider
 * - Single + Smart Target Switch (default) or SweepCycle (one attack per ready cooldown tick)
 * - Visual smooth aim or silent Packet aim (applied cleanly in LocalPlayerMixin, zero duplicate packets)
 * - Auto-pauses when using items, blocking, or holding bows/crossbows/tridents/ranged mod items (TacZ)
 */
public class HostileKillAura extends Module {
    public final ModeSetting mode = addSetting(new ModeSetting(
            "Mode", "Single locks smart target; SweepCycle rotates per ready cooldown tick",
            "Single", "Single", "SweepCycle"
    ));
    public final ModeSetting priority = addSetting(new ModeSetting(
            "Priority", "Target ranking criteria",
            "Closest", "Closest", "LowestHP", "HighestThreat"
    ));
    public final ModeSetting aimMode = addSetting(new ModeSetting(
            "Aim Mode", "Visual rotates camera; Packet spoofs outgoing rotation cleanly",
            "Visual", "Visual", "Packet", "None"
    ));
    public final NumberSetting range = addSetting(new NumberSetting(
            "Range", "Max reach distance capped against Forge ENTITY_REACH", 3.0, 2.0, 5.5, 0.1, "m"
    ));
    public final NumberSetting aimSpeed = addSetting(new NumberSetting(
            "Aim Speed", "Max degrees per tick for smooth visual aiming", 28.0, 5.0, 90.0, 1.0, "°"
    ));
    public final NumberSetting aimTolerance = addSetting(new NumberSetting(
            "Aim Tolerance", "Allowed angle error before swinging", 12.0, 2.0, 45.0, 1.0, "°"
    ));
    public final BoolSetting wallCheck = addSetting(new BoolSetting(
            "Wall Check", "Require unobstructed line of sight before attacking", true
    ));
    public final BoolSetting pauseOnUse = addSetting(new BoolSetting(
            "Pause On Use", "Pause while eating, drinking, or blocking with shield", true
    ));
    public final BoolSetting pauseOnRanged = addSetting(new BoolSetting(
            "Pause On Ranged", "Pause while holding bows, tridents, or rangedModBlacklist items", true
    ));
    public final StringListSetting rangedModBlacklist = addSetting(new StringListSetting(
            "Ranged Mods", "Mod namespaces treated as guns/ranged weapons", List.of("tacz")
    ));
    public final BoolSetting respectCooldown = addSetting(new BoolSetting(
            "1.9+ Cooldown", "Wait for attack strength > 0.9 before swinging", true
    ));

    private LivingEntity currentTarget = null;
    private final Set<Integer> recentSweepIds = new HashSet<>();
    private boolean hasPacketRotation = false;
    private float packetYaw = 0.0f;
    private float packetPitch = 0.0f;
    private long lastTargetSeenMs = 0L;

    public HostileKillAura() {
        super("HostileKillAura", "Auto-attacks hostile vanilla & modded mobs with smart cooldown", Category.COMBAT);
    }

    @Override
    public String getHudSuffix() {
        return mode.get();
    }

    public LivingEntity getCurrentTarget() {
        if (currentTarget != null && (!currentTarget.isAlive() || currentTarget.isRemoved())) {
            currentTarget = null;
        }
        return currentTarget;
    }

    public long getLastTargetSeenMs() {
        return lastTargetSeenMs;
    }

    public boolean hasPacketRotation() {
        return isEnabled() && hasPacketRotation;
    }

    public float getPacketYaw() {
        return packetYaw;
    }

    public float getPacketPitch() {
        return packetPitch;
    }

    @Override
    protected void onDisable() {
        currentTarget = null;
        hasPacketRotation = false;
        recentSweepIds.clear();
    }

    @Override
    public void onLevelReset() {
        currentTarget = null;
        hasPacketRotation = false;
        recentSweepIds.clear();
    }

    @Override
    public void onClientTick() {
        hasPacketRotation = false;
        if (!inGame() || MC.gameMode == null || MC.screen != null) {
            currentTarget = null;
            return;
        }

        LocalPlayer player = MC.player;
        if (pauseOnUse.get() && (player.isUsingItem() || player.isBlocking())) {
            currentTarget = null;
            return;
        }
        if (pauseOnRanged.get() && isHoldingRangedWeapon(player.getMainHandItem())) {
            currentTarget = null;
            return;
        }

        double maxReach = computeEffectiveReach(player);
        List<LivingEntity> candidates = findTargets(player, maxReach);
        if (candidates.isEmpty()) {
            currentTarget = null;
            recentSweepIds.clear();
            return;
        }

        LivingEntity chosen = pickTarget(candidates);
        if (chosen == null) {
            currentTarget = null;
            return;
        }
        currentTarget = chosen;
        lastTargetSeenMs = System.currentTimeMillis();

        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 aimPoint = RotationUtil.getAimPoint(chosen);
        RotationUtil.Angle desired = RotationUtil.calcAngle(eye, aimPoint);

        boolean aimReady = true;
        if (aimMode.is("Visual")) {
            RotationUtil.Angle next = RotationUtil.smoothStep(
                    player.getYRot(), player.getXRot(),
                    desired.yaw(), desired.pitch(),
                    aimSpeed.getFloat(), aimSpeed.getFloat() * 0.8f, 0.35f
            );
            player.setYRot(next.yaw());
            player.setXRot(next.pitch());
            aimReady = RotationUtil.isWithinTolerance(
                    player.getYRot(), player.getXRot(),
                    desired.yaw(), desired.pitch(), aimTolerance.getFloat()
            );
        } else if (aimMode.is("Packet")) {
            packetYaw = desired.yaw();
            packetPitch = desired.pitch();
            hasPacketRotation = true;
            aimReady = true;
        }

        if (!aimReady) {
            return;
        }

        // Strict vanilla 1.9+ cooldown check (never fire wasted back-to-back attacks)
        if (respectCooldown.get() && player.getAttackStrengthScale(0.5f) <= 0.9f) {
            return;
        }

        // AutoWeapon hook: switch to best melee weapon before swinging
        AutoWeapon autoWeapon = ModuleManager.getInstance().getModule(AutoWeapon.class);
        if (autoWeapon != null && autoWeapon.isEnabled()) {
            autoWeapon.equipBestMelee(player);
        }

        MC.gameMode.attack(player, chosen);
        player.swing(InteractionHand.MAIN_HAND);

        if (mode.is("SweepCycle")) {
            recentSweepIds.add(chosen.getId());
            if (recentSweepIds.size() >= candidates.size()) {
                recentSweepIds.clear();
            }
        }
    }

    private double computeEffectiveReach(LocalPlayer player) {
        double sliderReach = range.get();
        double forgeReach = 3.0;
        AttributeInstance attr = player.getAttribute(ForgeMod.ENTITY_REACH.get());
        if (attr != null) {
            forgeReach = attr.getValue();
        }
        // Cap the configured reach to the entity reach granted by Forge attributes.
        return Math.min(sliderReach, forgeReach);
    }

    private boolean isHoldingRangedWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item instanceof ProjectileWeaponItem || item instanceof TridentItem) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return rangedModBlacklist.contains(id.getNamespace().toLowerCase(Locale.ROOT));
    }

    private List<LivingEntity> findTargets(LocalPlayer player, double maxReach) {
        Vec3 eye = player.getEyePosition(1.0f);
        EntityClassifier classifier = EntityClassifier.getInstance();
        List<LivingEntity> list = new ArrayList<>();
        for (Entity entity : MC.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == player) {
                continue;
            }
            if (!classifier.isHostile(living)) {
                continue;
            }
            double dist = RotationUtil.distanceToBox(eye, living.getBoundingBox());
            if (dist > maxReach) {
                continue;
            }
            if (wallCheck.get() && !RotationUtil.hasLineOfSight(player, living)) {
                continue;
            }
            list.add(living);
        }

        Comparator<LivingEntity> comp = switch (priority.get()) {
            case "LowestHP" -> Comparator.comparingDouble(LivingEntity::getHealth)
                    .thenComparingDouble(e -> RotationUtil.distanceToBox(eye, e.getBoundingBox()));
            case "HighestThreat" -> Comparator.comparingDouble((LivingEntity e) ->
                    -computeThreatScore(eye, e));
            default -> Comparator.comparingDouble(e -> RotationUtil.distanceToBox(eye, e.getBoundingBox()));
        };
        list.sort(comp);
        return list;
    }

    private LivingEntity pickTarget(List<LivingEntity> candidates) {
        if (mode.is("SweepCycle")) {
            for (LivingEntity e : candidates) {
                if (!recentSweepIds.contains(e.getId())) {
                    return e;
                }
            }
            recentSweepIds.clear();
            return candidates.get(0);
        }

        // Single + Smart Target Switch: prefer a ready-to-hit target whose hurtTime has decayed
        for (LivingEntity e : candidates) {
            if (e.hurtTime <= 2) {
                return e;
            }
        }
        return candidates.get(0);
    }

    private double computeThreatScore(Vec3 eye, LivingEntity e) {
        double dist = Math.max(0.5, RotationUtil.distanceToBox(eye, e.getBoundingBox()));
        double hpFactor = Math.min(4.0, e.getMaxHealth() / 20.0);
        return (hpFactor * 10.0) / dist;
    }
}
