package com.nosaki.apochacks.util;

import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.StringListSetting;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Locale;

/**
 * 4-layer hostile mob classifier covering vanilla and modded zombie/apocalypse creatures:
 * 1) Manual blacklist always wins
 * 2) Manual whitelist IDs & mod namespaces override
 * 3) Ally protection (villagers, golems, tamed animals/horses)
 * 4) NeutralMob modes + Enemy / MobCategory.MONSTER
 */
public final class EntityClassifier {
    private static final EntityClassifier INSTANCE = new EntityClassifier();
    private static final byte UNDECIDED = 0;
    private static final byte HOSTILE = 1;
    private static final byte NON_HOSTILE = 2;
    private static final byte DYNAMIC = 3;

    public enum NeutralMode {
        IGNORE,
        ONLY_IF_ANGRY,
        ATTACK_ALL
    }

    private final Reference2ByteOpenHashMap<EntityType<?>> classificationCache =
            new Reference2ByteOpenHashMap<>();
    private final StringListSetting blacklist = new InvalidatingStringListSetting(
            "Entity Blacklist", "Never target or ESP these entity IDs or mod namespaces", List.of()
    );
    private final StringListSetting whitelist = new InvalidatingStringListSetting(
            "Entity Whitelist", "Always treat these entity IDs or mod namespaces as hostile", List.of()
    );
    private boolean protectAllies = true;
    private NeutralMode neutralMode = NeutralMode.ONLY_IF_ANGRY;

    private EntityClassifier() {
        classificationCache.defaultReturnValue(UNDECIDED);
    }

    public static EntityClassifier getInstance() {
        return INSTANCE;
    }

    public StringListSetting getBlacklist() {
        return blacklist;
    }

    public StringListSetting getWhitelist() {
        return whitelist;
    }

    public boolean isProtectAllies() {
        return protectAllies;
    }

    public void setProtectAllies(boolean protectAllies) {
        if (this.protectAllies != protectAllies) {
            this.protectAllies = protectAllies;
            invalidateCache();
        }
    }

    public NeutralMode getNeutralMode() {
        return neutralMode;
    }

    public void setNeutralMode(NeutralMode neutralMode) {
        NeutralMode nextMode = neutralMode == null ? NeutralMode.ONLY_IF_ANGRY : neutralMode;
        if (this.neutralMode != nextMode) {
            this.neutralMode = nextMode;
            invalidateCache();
        }
    }

    public void setNeutralModeByName(String name) {
        if (name == null) return;
        for (NeutralMode m : NeutralMode.values()) {
            if (m.name().equalsIgnoreCase(name)) {
                setNeutralMode(m);
                return;
            }
        }
    }

    public void invalidateCache() {
        classificationCache.clear();
    }

    public boolean isHostile(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (!living.isAlive() || living.isRemoved()) {
            return false;
        }
        if (living instanceof Player || living instanceof ArmorStand) {
            return false;
        }

        EntityType<?> type = living.getType();
        byte classification = classificationCache.getByte(type);
        if (classification == UNDECIDED) {
            classification = classifyType(type, living);
            classificationCache.put(type, classification);
        }

        if (classification == DYNAMIC) {
            return isDynamicallyHostile(living);
        }
        return classification == HOSTILE;
    }

    private byte classifyType(EntityType<?> type, LivingEntity living) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        String fullId = id.toString();
        String namespace = id.getNamespace();

        if (blacklist.contains(fullId) || blacklist.contains(namespace)) {
            return NON_HOSTILE;
        }
        if (whitelist.contains(fullId) || whitelist.contains(namespace)) {
            return HOSTILE;
        }
        if (protectAllies && isStaticallyProtectedAlly(living)) {
            return NON_HOSTILE;
        }
        if (living instanceof NeutralMob
                || (protectAllies && (living instanceof TamableAnimal || living instanceof AbstractHorse))) {
            return DYNAMIC;
        }
        return isBaseHostile(living) ? HOSTILE : NON_HOSTILE;
    }

    private boolean isDynamicallyHostile(LivingEntity living) {
        if (protectAllies && isProtectedAlly(living)) {
            return false;
        }
        if (living instanceof NeutralMob neutral) {
            return switch (neutralMode) {
                case IGNORE -> false;
                case ONLY_IF_ANGRY -> neutral.isAngry();
                case ATTACK_ALL -> true;
            };
        }
        return isBaseHostile(living);
    }

    private static boolean isBaseHostile(LivingEntity living) {
        return living instanceof Enemy || living.getType().getCategory() == MobCategory.MONSTER;
    }

    private static boolean isStaticallyProtectedAlly(LivingEntity entity) {
        return entity instanceof AbstractVillager || entity instanceof IronGolem || entity instanceof SnowGolem;
    }

    public static boolean isProtectedAlly(LivingEntity entity) {
        if (entity instanceof AbstractVillager || entity instanceof IronGolem || entity instanceof SnowGolem) {
            return true;
        }
        if (entity instanceof TamableAnimal tamable && tamable.isTame()) {
            return true;
        }
        if (entity instanceof AbstractHorse horse && horse.isTamed()) {
            return true;
        }
        return false;
    }

    public String getEntityNamespace(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace();
    }

    /**
     * Toggles the entity's exact registry ID in the hostile whitelist.
     * Returns a short status message for UI toast feedback.
     */
    public String toggleEntityWhitelist(Entity entity) {
        if (entity == null || entity instanceof Player || entity instanceof ArmorStand) {
            return "No valid entity under crosshair";
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        String fullId = id.toString().toLowerCase(Locale.ROOT);
        String msg;
        if (whitelist.contains(fullId)) {
            whitelist.remove(fullId);
            msg = "Removed from whitelist: " + fullId;
        } else {
            blacklist.remove(fullId);
            whitelist.add(fullId);
            msg = "Whitelisted hostile: " + fullId;
        }
        invalidateCache();
        ModuleManager.getInstance().showToast(msg);
        return msg;
    }

    private final class InvalidatingStringListSetting extends StringListSetting {
        private InvalidatingStringListSetting(String name, String description, List<String> defaults) {
            super(name, description, defaults);
        }

        @Override
        protected void notifyDirty() {
            super.notifyDirty();
            invalidateCache();
        }
    }
}
