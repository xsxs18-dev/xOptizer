package com.xsxs18.xoptizer.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** The crosshair target the way vanilla picks it, with some things left out on request. */
final class Picking {
    private Picking() {
    }

    /**
     * @param skipEntity entities the ray goes through
     * @param throughGhosts whether ghost anchors let the ray through
     */
    static HitResult pick(Minecraft mc, Predicate<Entity> skipEntity, boolean throughGhosts) {
        Entity camera = mc.getCameraEntity();
        LocalPlayer player = mc.player;
        if (camera == null || player == null || mc.level == null || player.isSpectator()) {
            return null;
        }
        double blockRange = player.blockInteractionRange();
        double entityRange = player.entityInteractionRange();
        double range = Math.max(blockRange, entityRange);
        Vec3 eye = camera.getEyePosition(1.0F);
        Vec3 look = camera.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));

        BlockHitResult block;
        GhostAnchorBlock.seeThrough = throughGhosts;
        try {
            block = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, camera));
        } finally {
            GhostAnchorBlock.seeThrough = false;
        }
        double blockDistSq = block.getType() == HitResult.Type.MISS ? range * range : eye.distanceToSqr(block.getLocation());
        AABB area = camera.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(camera, eye, end, area,
                e -> !e.isSpectator() && e.isPickable() && !skipEntity.test(e), blockDistSq);
        if (entity != null && eye.distanceToSqr(entity.getLocation()) <= entityRange * entityRange) {
            return entity;
        }
        if (block.getType() != HitResult.Type.MISS && blockDistSq <= blockRange * blockRange) {
            return block;
        }
        return null;
    }
}
