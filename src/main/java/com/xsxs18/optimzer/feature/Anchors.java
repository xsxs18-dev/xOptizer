package com.xsxs18.optimzer.feature;

import com.xsxs18.optimzer.Opt;
import com.xsxs18.optimzer.mixin.ClientLevelAccessor;
import com.xsxs18.optimzer.sync.Echoes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Respawn anchors.
 * <p>
 * When you blow up an anchor, the server removes it one round trip later, and until then the anchor is still in your
 * world: you cannot put a new block in its spot yet. Here the anchor is swapped for a stand-in right when you click:
 * nothing is drawn there, but the spot still takes your crosshair like a full block, and any block you place on it
 * takes its place, the way you replace grass. That keeps air placing working: you click the same spot and the new
 * anchor goes exactly where the old one was, which is also what the server does once the old one is gone.
 * <p>
 * The swap is part of the same block prediction vanilla uses for placing blocks, so if the server did not blow the
 * anchor up, the anchor simply comes back when the server answers.
 */
public final class Anchors {
    private static final BlockState STAND_IN = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 0);
    private static final long KEEP_MS = 4000;
    private static final Map<Long, Long> STAND_INS = new ConcurrentHashMap<>();

    private Anchors() {
    }

    /** End of RespawnAnchorBlock.useWithoutItem on our side, inside the click we are sending. */
    public static void used(BlockState state, Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel client) || !Opt.on(Opt.ANCHORS)) {
            return;
        }
        if (!state.is(Blocks.RESPAWN_ANCHOR) || state.getValue(RespawnAnchorBlock.CHARGE) == 0) {
            return;
        }
        if (!((ClientLevelAccessor) client).xso$predictions().isPredicting()) {
            return;
        }
        // Where anchors work (the Nether by default) clicking sets your spawn instead of blowing up.
        if (client.environmentAttributes().getValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, pos)) {
            return;
        }
        if (client.getBlockState(pos) != state) {
            return;
        }
        client.setBlock(pos, STAND_IN, Block.UPDATE_ALL_IMMEDIATE);
        STAND_INS.put(pos.asLong(), Opt.now());
    }

    /** Glowstone went into an anchor on our side: the charge sound plays now instead of a round trip later. */
    public static void charged(Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel client) || !Opt.on(Opt.ANCHORS)) {
            return;
        }
        if (!((ClientLevelAccessor) client).xso$predictions().isPredicting()) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(pos);
        client.playLocalSound(center.x, center.y, center.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 1.0F, false);
        Echoes.expectSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, center, 1.0);
    }

    /** The stand-in takes clicks like a full block. */
    public static boolean isStandIn(BlockGetter level, BlockPos pos) {
        return !STAND_INS.isEmpty() && level == Minecraft.getInstance().level && STAND_INS.containsKey(pos.asLong());
    }

    public static void tick(ClientLevel level) {
        if (STAND_INS.isEmpty()) {
            return;
        }
        long now = Opt.now();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        STAND_INS.entrySet().removeIf(e -> now - e.getValue() > KEEP_MS || !level.getBlockState(pos.set(e.getKey())).is(Blocks.LIGHT));
    }

    public static void reset() {
        STAND_INS.clear();
    }
}
