package com.xsxs18.xoptizer.feature;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.XOptizer;
import com.xsxs18.xoptizer.mixin.ClientLevelAccessor;
import com.xsxs18.xoptizer.sync.Echoes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Respawn anchors, the way Hero's Anchor Optimizer does it.
 * <p>
 * When you blow up an anchor, the server removes it one round trip later, and until then the anchor is still in your
 * world: you cannot put a new block in its spot yet. Here the anchor turns into a see-through ghost anchor the moment
 * you click, with the explosion's bang and flash. The ghost takes your crosshair like a full block, and any block you
 * place on it takes its place the way you replace grass. That keeps air placing working: click the same spot and the
 * new anchor goes exactly where the old one was, which is also what the server does once the old one is gone.
 * <p>
 * The swap is part of the same block prediction vanilla uses for placing blocks, so if the server did not blow the
 * anchor up, the anchor simply comes back when the server answers. The ghost has no collision, cannot be mined, and a
 * left click on it hits whatever is behind it.
 */
public final class Anchors {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(XOptizer.ID, "ghost_anchor");
    private static final long KEEP_MS = 5000;
    private static final Map<Long, Long> GHOSTS = new ConcurrentHashMap<>();

    private static Block ghost;
    private static HitResult crosshair;
    private static HitResult swappedAttack;
    /** Read by the in-game test. */
    public static int explosionsShownEarly;

    private Anchors() {
    }

    /** Client start-up, while registries are still open. The block only ever exists on your side. */
    public static void register() {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, ID);
        ghost = Registry.register(BuiltInRegistries.BLOCK, key, new GhostAnchorBlock(BlockBehaviour.Properties.of()
                .setId(key)
                .mapColor(MapColor.COLOR_PURPLE)
                .noCollision()
                .noOcclusion()
                .replaceable()
                .strength(-1.0F, 3600000.0F)
                .noLootTable()
                .isValidSpawn((state, level, pos, type) -> false)));
        //? if <26.1 {
        /*net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap.putBlock(ghost, net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT);
        *///?}
    }

    public static Block ghost() {
        return ghost;
    }

    /** End of RespawnAnchorBlock.useWithoutItem on our side, inside the click we are sending. */
    public static void used(BlockState state, Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel client) || !Opt.on(Opt.ANCHORS)) {
            return;
        }
        if (!state.is(Blocks.RESPAWN_ANCHOR) || state.getValue(RespawnAnchorBlock.CHARGE) == 0) {
            return;
        }
        if (!((ClientLevelAccessor) client).xop$predictions().isPredicting()) {
            return;
        }
        // Where anchors work (the Nether by default) clicking sets your spawn instead of blowing up.
        if (client.environmentAttributes().getValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, pos)) {
            return;
        }
        if (client.getBlockState(pos) != state) {
            return;
        }
        client.setBlock(pos, ghost.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE);
        GHOSTS.put(pos.asLong(), Opt.now());
        showExplosion(client, Vec3.atCenterOf(pos));
    }

    /** Glowstone went into an anchor on our side: the charge sound plays now instead of a round trip later. */
    public static void charged(Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel client) || !Opt.on(Opt.ANCHORS)) {
            return;
        }
        if (!((ClientLevelAccessor) client).xop$predictions().isPredicting()) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(pos);
        client.playLocalSound(center.x, center.y, center.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 1.0F, false);
        Echoes.expectSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, center, 1.0);
    }

    /** The bang and flash of an anchor explosion, the same way the server's explosion shows them. */
    private static void showExplosion(ClientLevel level, Vec3 center) {
        RandomSource random = level.getRandom();
        SoundEvent sound = SoundEvents.GENERIC_EXPLODE.value();
        float pitch = (1.0F + (random.nextFloat() - random.nextFloat()) * 0.2F) * 0.7F;
        level.playLocalSound(center.x, center.y, center.z, sound, SoundSource.BLOCKS, 4.0F, pitch, false);
        level.addParticle(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1.0, 0.0, 0.0);
        Echoes.expectExplosion(center);
        explosionsShownEarly++;
    }

    /**
     * The server's explosion for one we already showed: its bang and flash are left out, everything else it carries
     * (block debris, and the push on older versions) still happens.
     */
    public static void serverExplosionWithoutEffects(ClientboundExplodePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        mc.level.trackExplosionEffects(packet.center(), packet.radius(), packet.blockCount(), packet.blockParticles());
        //? if <26.4 {
        /*packet.playerKnockback().ifPresent(mc.player::addDeltaMovement);
        *///?}
    }

    public static boolean isGhost(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        return !GHOSTS.isEmpty() && mc.level != null && mc.level.getBlockState(pos).is(ghost);
    }

    /** A left click on a ghost anchor hits whatever is behind it instead. */
    public static void beforeAttack(Minecraft mc) {
        if (GHOSTS.isEmpty() || !(mc.hitResult instanceof BlockHitResult aimed) || !isGhost(aimed.getBlockPos())) {
            return;
        }
        HitResult behind = Picking.pick(mc, Crystals::isHidden, true);
        if (behind instanceof EntityHitResult entity) {
            crosshair = mc.hitResult;
            swappedAttack = entity;
            mc.hitResult = entity;
        }
    }

    public static void afterAttack(Minecraft mc) {
        if (swappedAttack != null && mc.hitResult == swappedAttack) {
            mc.hitResult = crosshair;
        }
        swappedAttack = null;
        crosshair = null;
    }

    public static void tick(ClientLevel level) {
        if (GHOSTS.isEmpty()) {
            return;
        }
        long now = Opt.now();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        GHOSTS.entrySet().removeIf(e -> {
            pos.set(e.getKey());
            if (!level.getBlockState(pos).is(ghost)) {
                return true;
            }
            // The server's answer normally replaces the ghost within a round trip. One that is still here this long
            // later stands where the server has nothing anymore.
            if (now - e.getValue() > KEEP_MS && !((ClientLevelAccessor) level).xop$predictions().isPredicting()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE);
                return true;
            }
            return false;
        });
    }

    public static void reset() {
        GHOSTS.clear();
        crosshair = null;
        swappedAttack = null;
    }
}
