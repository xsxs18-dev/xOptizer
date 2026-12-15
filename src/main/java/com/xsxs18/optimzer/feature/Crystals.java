package com.xsxs18.optimzer.feature;

import com.xsxs18.optimzer.Opt;
import com.xsxs18.optimzer.mixin.ClientLevelAccessor;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * End crystals.
 * <p>
 * A crystal you hit stays in your world until the server's removal reaches you, so on ping you cannot put the next one
 * down in the same spot yet. Here a crystal your hit will break is hidden right away: it is not drawn and it no longer
 * blocks the next crystal. It is only hidden, not removed. If the server did not break it (it already handled your next
 * block click and the crystal is still there, or it took too long) it simply shows up again.
 * <p>
 * The hidden crystal still catches your crosshair, the way the server still has it, so clicking that spot again does
 * not start mining the obsidian. Two clicks look past it: hitting a crystal behind it, and placing a crystal on the
 * obsidian under it.
 */
public final class Crystals {
    private record Hidden(EndCrystal crystal, int sequence, int since) {
    }

    private static final Int2ObjectMap<Hidden> HIDDEN = new Int2ObjectOpenHashMap<>();
    private static int ticks;

    private static HitResult crosshair;
    private static HitResult swappedAttack;
    private static BlockHitResult crystalBase;

    private Crystals() {
    }

    public static void tick() {
        ticks++;
        if (!HIDDEN.isEmpty()) {
            int limit = hideTicks();
            HIDDEN.values().removeIf(h -> h.crystal.isRemoved() || ticks - h.since > limit);
        }
    }

    public static void reset() {
        HIDDEN.clear();
        crosshair = null;
        swappedAttack = null;
        crystalBase = null;
    }

    public static boolean isHidden(Entity entity) {
        if (HIDDEN.isEmpty() || !(entity instanceof EndCrystal)) {
            return false;
        }
        Hidden hidden = HIDDEN.get(entity.getId());
        return hidden != null && hidden.crystal == entity && ticks - hidden.since <= hideTicks();
    }

    /** Right after our attack packet for this entity went out. */
    public static void attacked(Minecraft mc, Entity target) {
        if (!(target instanceof EndCrystal crystal) || crystal.isRemoved() || !Opt.on(Opt.CRYSTALS)) {
            return;
        }
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        // The server ignores hits on entities outside the world border.
        if (!level.getWorldBorder().isWithinBounds(crystal.blockPosition()) || !hitBreaksCrystal(player)) {
            return;
        }
        if (HIDDEN.containsKey(crystal.getId())) {
            return;
        }
        int sequence = ((ClientLevelAccessor) level).xso$predictions().currentSequence();
        HIDDEN.put(crystal.getId(), new Hidden(crystal, sequence, ticks));
    }

    /**
     * The server has handled our block clicks up to this sequence number. Our attack went out before the next one, so
     * a hidden crystal that is still here by now was not broken and comes back.
     */
    public static void acknowledged(int sequence) {
        if (!HIDDEN.isEmpty()) {
            HIDDEN.values().removeIf(h -> h.sequence < sequence);
        }
    }

    /** Entities standing in the way of a new crystal, without the hidden ones. */
    public static List<Entity> withoutHidden(List<Entity> entities) {
        if (HIDDEN.isEmpty()) {
            return entities;
        }
        List<Entity> shown = null;
        for (int i = 0; i < entities.size(); i++) {
            Entity entity = entities.get(i);
            if (isHidden(entity)) {
                if (shown == null) {
                    shown = new ArrayList<>(entities.subList(0, i));
                }
            } else if (shown != null) {
                shown.add(entity);
            }
        }
        return shown == null ? entities : shown;
    }

    // ---------------------------------------------------------------- clicks that look past a hidden crystal

    public static void beforeAttack(Minecraft mc) {
        if (!(mc.hitResult instanceof EntityHitResult aimed) || !isHidden(aimed.getEntity())) {
            return;
        }
        if (pickPastHidden(mc) instanceof EntityHitResult next && next.getEntity() instanceof EndCrystal) {
            crosshair = mc.hitResult;
            swappedAttack = next;
            mc.hitResult = next;
        }
    }

    public static void afterAttack(Minecraft mc) {
        if (swappedAttack != null && mc.hitResult == swappedAttack) {
            mc.hitResult = crosshair;
        }
        swappedAttack = null;
        crosshair = null;
    }

    public static void beforeUse(Minecraft mc) {
        crystalBase = null;
        LocalPlayer player = mc.player;
        if (!(mc.hitResult instanceof EntityHitResult aimed) || !isHidden(aimed.getEntity())) {
            return;
        }
        if (!isCrystal(player.getMainHandItem()) && !isCrystal(player.getOffhandItem())) {
            return;
        }
        if (pickPastHidden(mc) instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK && holdsCrystal(mc.level, block.getBlockPos())) {
            crosshair = mc.hitResult;
            crystalBase = block;
        }
    }

    /** Each hand is tried in turn; only the one holding crystals sees the obsidian behind the hidden crystal. */
    public static void handTried(Minecraft mc, ItemStack held) {
        if (crystalBase != null) {
            mc.hitResult = isCrystal(held) ? crystalBase : crosshair;
        }
    }

    public static void afterUse(Minecraft mc) {
        if (crystalBase != null) {
            mc.hitResult = crosshair;
        }
        crystalBase = null;
        crosshair = null;
    }

    private static boolean isCrystal(ItemStack stack) {
        return stack.is(Items.END_CRYSTAL);
    }

    private static boolean holdsCrystal(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) && level.isEmptyBlock(pos.above());
    }

    /** What the crosshair would be on if the hidden crystals were already gone. */
    private static HitResult pickPastHidden(Minecraft mc) {
        Entity camera = mc.getCameraEntity();
        LocalPlayer player = mc.player;
        if (camera == null || player == null || player.isSpectator()) {
            return null;
        }
        double blockRange = player.blockInteractionRange();
        double entityRange = player.entityInteractionRange();
        double range = Math.max(blockRange, entityRange);
        Vec3 eye = camera.getEyePosition(1.0F);
        Vec3 look = camera.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));

        BlockHitResult block = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, camera));
        double blockDistSq = block.getType() == HitResult.Type.MISS ? range * range : eye.distanceToSqr(block.getLocation());
        AABB area = camera.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(camera, eye, end, area,
                e -> !e.isSpectator() && e.isPickable() && !isHidden(e), blockDistSq);
        if (entity != null && eye.distanceToSqr(entity.getLocation()) <= entityRange * entityRange) {
            return entity;
        }
        if (block.getType() != HitResult.Type.MISS && blockDistSq <= blockRange * blockRange) {
            return block;
        }
        return null;
    }

    // ---------------------------------------------------------------- does the hit do any damage

    /** Crystals break from any damage above zero. Weakness can take all of it away. */
    private static boolean hitBreaksCrystal(LocalPlayer player) {
        double damage = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        double[] fromItem = {0.0};
        player.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                fromItem[0] += modifier.amount();
            }
        });
        damage += fromItem[0];
        MobEffectInstance strength = player.getEffect(MobEffects.STRENGTH);
        // Strength that runs out before the hit reaches the server does not count.
        if (strength != null && (strength.isInfiniteDuration() || strength.getDuration() > Opt.ping() / 50 + 10)) {
            damage += 3.0 * (strength.getAmplifier() + 1);
        }
        MobEffectInstance weakness = player.getEffect(MobEffects.WEAKNESS);
        if (weakness != null) {
            damage -= 4.0 * (weakness.getAmplifier() + 1);
        }
        return damage > 0.0;
    }

    /** Long enough for the server's answer, short enough that a crystal it kept is back quickly. */
    private static int hideTicks() {
        return Math.clamp(Opt.ping() / 25 + 10, 20, 60);
    }
}
