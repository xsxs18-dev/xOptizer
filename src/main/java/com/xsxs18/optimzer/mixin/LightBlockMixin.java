package com.xsxs18.optimzer.mixin;

import com.xsxs18.optimzer.feature.Anchors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The stand-in for a blown up anchor is a light block. Light blocks are already replaceable and have no collision;
 * here the stand-in also takes the crosshair like a full block and lets a click through to the block you hold.
 */
@Mixin(LightBlock.class)
public abstract class LightBlockMixin {
    @Inject(method = "getShape", at = @At("HEAD"), cancellable = true)
    private void xso$standInShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (Anchors.isStandIn(level, pos)) {
            cir.setReturnValue(Shapes.block());
        }
    }

    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void xso$standInClick(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (level.isClientSide() && Anchors.isStandIn(level, pos)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}
