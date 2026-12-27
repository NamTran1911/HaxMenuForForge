package com.nosaki.apochacks.modules.render;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.ConfigManager;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.ModuleManager;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.gui.GuiDrawUtil;
import com.nosaki.apochacks.gui.GuiTheme;
import com.nosaki.apochacks.modules.combat.HostileKillAura;
import com.nosaki.apochacks.render.RenderBatch2D;
import com.nosaki.apochacks.util.AnimUtil;
import com.nosaki.apochacks.util.EntityClassifier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Monochrome Nosa Panel Target HUD with animated target transitions and health bars.
 */
public class TargetHud extends Module {
    public final BoolSetting colorHealthBar = addSetting(new BoolSetting(
            "Color HP Bar", "Use green/yellow/red HP bar instead of crisp monochrome white", false
    ));

    private static final long TARGET_GRACE_MS = 120L;
    private static final float OPEN_SPEED = 32.0f;

    private final AnimUtil.FrameClock frameClock = new AnimUtil.FrameClock();
    private final StringBuilder statsBuilder = new StringBuilder(64);
    private int cachedEntityId = -1;
    private int animatedEntityId = -1;
    private int textEntityId = -1;
    private int cachedHpInt = Integer.MIN_VALUE;
    private int cachedMaxHpInt = Integer.MIN_VALUE;
    private int cachedDistanceInt = Integer.MIN_VALUE;
    private int cachedArmor = Integer.MIN_VALUE;
    private Component cachedName;
    private Component cachedNamespace;
    private Component cachedStats;
    private long lastSeenMs;
    private float openAnim;
    private float hpAnim = 1.0f;
    private float ghostHpAnim = 1.0f;

    public TargetHud() {
        super("TargetHud", "Sleek monochrome card with animated target and health bars", Category.RENDER);
    }

    @Override
    public boolean isShowInArrayList() {
        return false;
    }

    @Override
    protected void onDisable() {
        clearAnimationState();
    }

    @Override
    public void onLevelReset() {
        clearAnimationState();
    }

    private void clearAnimationState() {
        cachedEntityId = -1;
        animatedEntityId = -1;
        clearTextCache();
        lastSeenMs = 0L;
        openAnim = 0.0f;
        hpAnim = 1.0f;
        ghostHpAnim = 1.0f;
        frameClock.reset();
    }

    private void clearTextCache() {
        textEntityId = -1;
        cachedHpInt = Integer.MIN_VALUE;
        cachedMaxHpInt = Integer.MIN_VALUE;
        cachedDistanceInt = Integer.MIN_VALUE;
        cachedArmor = Integer.MIN_VALUE;
        cachedName = null;
        cachedNamespace = null;
        cachedStats = null;
        statsBuilder.setLength(0);
    }

    @Override
    public void onRenderHUD(GuiGraphics g, float partialTick, int screenW, int screenH) {
        if (!inGame()) {
            return;
        }

        float dt = frameClock.tick();
        long nowMs = System.currentTimeMillis();
        LivingEntity target = resolveTarget(nowMs);
        boolean targetRecent = cachedEntityId != -1 && nowMs - lastSeenMs <= TARGET_GRACE_MS;
        openAnim = AnimUtil.clamp01(AnimUtil.expLerp(openAnim, targetRecent ? 1.0f : 0.0f, OPEN_SPEED, dt));
        if (openAnim < 0.01f) {
            cachedEntityId = -1;
            animatedEntityId = -1;
            clearTextCache();
            hpAnim = 1.0f;
            ghostHpAnim = 1.0f;
            return;
        }
        if (target == null) {
            return;
        }

        float hp = Math.max(0.0f, target.getHealth());
        float maxHp = Math.max(1.0f, target.getMaxHealth());
        float hpRatio = AnimUtil.clamp01(hp / maxHp);
        if (target.getId() != animatedEntityId) {
            animatedEntityId = target.getId();
            hpAnim = hpRatio;
            ghostHpAnim = hpRatio;
        } else {
            hpAnim = AnimUtil.expLerp(hpAnim, hpRatio, 28.0f, dt);
            ghostHpAnim = AnimUtil.expLerp(ghostHpAnim, hpRatio, 6.5f, dt);
        }

        float distance = MC.player.distanceTo(target);
        int hpInt = Math.round(hp);
        int maxHpInt = Math.round(maxHp);
        int distanceInt = Math.round(distance);
        int armor = target.getArmorValue();
        updateTextCache(target, hpInt, maxHpInt, distanceInt, armor);

        ConfigManager.HudAnchor anchor = ConfigManager.getInstance().getHudAnchor("targethud");
        Font font = MC.font;
        int nameW = font.width(cachedName);
        int nsW = font.width(cachedNamespace);
        int statsW = font.width(cachedStats);
        int w = Math.max(158, Math.max(nameW + nsW + 34, statsW + 20));
        int h = 40;
        int x = Math.max(4, Math.min(screenW - w - 4, Math.round(anchor.relX * screenW) - w / 2));
        int y = Math.max(4, Math.min(screenH - h - 4, Math.round(anchor.relY * screenH))) + Math.round((1.0f - openAnim) * 6.0f);

        float visualAnim = AnimUtil.easeOutCubic(openAnim);
        float scale = 0.96f + 0.04f * visualAnim;
        float centerX = x + w * 0.5f;
        float centerY = y + h * 0.5f;
        float alpha = openAnim;
        g.pose().pushPose();
        g.pose().translate(centerX, centerY, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.pose().translate(-centerX, -centerY, 0.0f);

        GuiDrawUtil.drawRoundedCard(g, x, y, w, h, GuiTheme.RADIUS_HUD,
                GuiTheme.withAlpha(GuiTheme.HUD_TARGET_BG, alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER, alpha));

        drawCachedText(g, font, cachedName, x + 9, y + 6,
                GuiTheme.withAlpha(GuiTheme.TEXT_PRIMARY, alpha));
        int badgeW = nsW + 8;
        int bx = x + w - badgeW - 8;
        GuiDrawUtil.drawRoundedCard(g, bx, y + 5, badgeW, 11, 3.0f,
                GuiTheme.withAlpha(GuiTheme.CARD_BG, alpha),
                GuiTheme.withAlpha(GuiTheme.BORDER, alpha));
        drawCachedText(g, font, cachedNamespace, bx + 4, y + 6.5f,
                GuiTheme.withAlpha(GuiTheme.TEXT_MUTED, alpha));

        float barX = x + 9;
        float barY = y + 20;
        float barW = w - 18;
        float barH = 4.0f;
        GuiDrawUtil.fillRoundedRect(g, barX, barY, barW, barH, 2.0f,
                GuiTheme.withAlpha(GuiTheme.SLIDER_TRACK, alpha));
        if (ghostHpAnim > 0.005f) {
            GuiDrawUtil.fillRoundedRect(g, barX, barY, Math.max(barH, barW * ghostHpAnim), barH, 2.0f,
                    GuiTheme.withAlpha(GuiTheme.HUD_GHOST_BAR, alpha));
        }
        int fillCol = colorHealthBar.get() ? RenderBatch2D.healthColor(hpAnim) : GuiTheme.TEXT_PRIMARY;
        if (hpAnim > 0.005f) {
            GuiDrawUtil.fillRoundedRect(g, barX, barY, Math.max(barH, barW * hpAnim), barH, 2.0f,
                    GuiTheme.withAlpha(fillCol, alpha));
        }
        drawCachedText(g, font, cachedStats, x + 9, y + 28,
                GuiTheme.withAlpha(GuiTheme.TEXT_SECONDARY, alpha));
        g.pose().popPose();
    }

    private void updateTextCache(LivingEntity target, int hp, int maxHp, int distance, int armor) {
        int entityId = target.getId();
        if (entityId != textEntityId) {
            textEntityId = entityId;
            cachedName = GuiDrawUtil.styled(target.getName().getString(), true);
            cachedNamespace = GuiDrawUtil.styled(
                    EntityClassifier.getInstance().getEntityNamespace(target), false
            );
        }
        if (cachedStats != null && hp == cachedHpInt && maxHp == cachedMaxHpInt
                && distance == cachedDistanceInt && armor == cachedArmor) {
            return;
        }

        statsBuilder.setLength(0);
        statsBuilder.append(hp).append(" / ").append(maxHp).append(" HP");
        if (armor > 0) {
            statsBuilder.append("  ·  A").append(armor);
        }
        statsBuilder.append("  ·  ").append(distance).append("m");
        cachedStats = GuiDrawUtil.styled(statsBuilder.toString(), false);
        cachedHpInt = hp;
        cachedMaxHpInt = maxHp;
        cachedDistanceInt = distance;
        cachedArmor = armor;
    }

    private static void drawCachedText(GuiGraphics graphics, Font font, Component text,
                                       float x, float y, int color) {
        if (((color >>> 24) & 0xFF) < 4) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0f);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private LivingEntity resolveTarget(long nowMs) {
        HostileKillAura aura = ModuleManager.getInstance().getModule(HostileKillAura.class);
        if (aura != null && aura.isEnabled()) {
            LivingEntity target = aura.getCurrentTarget();
            if (isValidTarget(target)) {
                rememberTarget(target, nowMs);
                return target;
            }
        }
        if (MC.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living
                && EntityClassifier.getInstance().isHostile(living) && isValidTarget(living)) {
            rememberTarget(living, nowMs);
            return living;
        }
        if (cachedEntityId < 0 || MC.level == null) {
            return null;
        }
        Entity cached = MC.level.getEntity(cachedEntityId);
        return cached instanceof LivingEntity living && isValidTarget(living) ? living : null;
    }

    private void rememberTarget(LivingEntity target, long nowMs) {
        cachedEntityId = target.getId();
        lastSeenMs = nowMs;
    }

    private static boolean isValidTarget(LivingEntity target) {
        return target != null && target.isAlive() && !target.isRemoved();
    }
}
