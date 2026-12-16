package com.xsxs18.xoptizer.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The see-through anchor that stands in for one you just blew up, until the server confirms it is gone. It exists on
 * your side only. It takes your crosshair like a full block, any block you place on it replaces it, it has no
 * collision and it cannot be mined.
 */
public final class GhostAnchorBlock extends Block {
    /** Set while a click looks for what is behind a ghost anchor. */
    static boolean seeThrough;

    public GhostAnchorBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return seeThrough ? Shapes.empty() : Shapes.block();
    }
}
