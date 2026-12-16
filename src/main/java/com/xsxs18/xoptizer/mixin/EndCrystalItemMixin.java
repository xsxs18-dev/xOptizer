package com.xsxs18.xoptizer.mixin;

import com.xsxs18.xoptizer.Opt;
import com.xsxs18.xoptizer.feature.Crystals;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.EndCrystalItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(EndCrystalItem.class)
public abstract class EndCrystalItemMixin {
    // The entities in the way of a new crystal. A hidden crystal is already gone as far as we know.
    @ModifyVariable(method = "useOn", at = @At("STORE"), ordinal = 0)
    private List<Entity> xop$inTheWay(List<Entity> entities) {
        return Opt.on(Opt.CRYSTALS) ? Crystals.withoutHidden(entities) : entities;
    }
}
