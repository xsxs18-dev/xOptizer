package com.xsxs18.xoptizer.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.xsxs18.xoptizer.feature.Anchors;
import com.xsxs18.xoptizer.feature.Crossbows;
import com.xsxs18.xoptizer.feature.Food;
import com.xsxs18.xoptizer.feature.Projectiles;
import com.xsxs18.xoptizer.feature.Totems;
import com.xsxs18.xoptizer.sync.Echoes;
import com.xsxs18.xoptizer.sync.UseSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * The server's late copies of things we already did on our side are recognised here and left out. Every hook runs on
 * the client thread, right after vanilla moved the packet there.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    private static final String ON_CLIENT_THREAD = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V";

    @WrapOperation(method = "handleSetEntityData", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/syncher/SynchedEntityData;assignValues(Ljava/util/List;)V"))
    private void xop$useState(SynchedEntityData data, List<SynchedEntityData.DataValue<?>> values, Operation<Void> original) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && data == player.getEntityData()) {
            values = UseSync.filter(player, values);
        }
        original.call(data, values);
    }

    @Inject(method = "handleEntityEvent", at = @At(value = "INVOKE", target = ON_CLIENT_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void xop$entityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        // 9: "you finished using your item"
        if (mc.level == null) {
            return;
        }
        Entity entity = packet.getEntity(mc.level);
        if (packet.getEventId() == 35 && mc.player != null && entity == mc.player) {
            Totems.popped();
        } else if (packet.getEventId() == 9 && mc.player != null && entity == mc.player && !Food.serverFinished()) {
            ci.cancel();
        } else if (entity != null && Projectiles.alreadyShown(entity, packet.getEventId())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleSoundEvent", at = @At(value = "INVOKE", target = ON_CLIENT_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void xop$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
        if (Echoes.takeSound(packet.getSound().value(), packet.getX(), packet.getY(), packet.getZ())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleLevelEvent", at = @At(value = "INVOKE", target = ON_CLIENT_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void xop$levelEvent(ClientboundLevelEventPacket packet, CallbackInfo ci) {
        if (!packet.isGlobalEvent() && Echoes.takeEvent(packet.getType(), packet.getPos())) {
            ci.cancel();
        }
    }

    // An anchor explosion we already showed: its bang and flash are not shown twice.
    @Inject(method = "handleExplosion", at = @At(value = "INVOKE", target = ON_CLIENT_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void xop$explosion(ClientboundExplodePacket packet, CallbackInfo ci) {
        if (Echoes.takeExplosion(packet.center())) {
            Anchors.serverExplosionWithoutEffects(packet);
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE", target = ON_CLIENT_THREAD, shift = At.Shift.AFTER), cancellable = true)
    private void xop$slot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (Crossbows.holdBack(packet.getContainerId(), packet.getSlot(), packet.getItem())) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerContent", at = @At(value = "INVOKE", target = ON_CLIENT_THREAD, shift = At.Shift.AFTER))
    private void xop$contentBefore(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            Crossbows.beforeContent(packet.containerId(), player);
        }
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void xop$contentAfter(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            Crossbows.afterContent(packet.items(), player);
        }
    }

    // The server's copy of a pearl or wind charge we threw stays out of the world while ours flies.
    @WrapOperation(method = "handleAddEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addEntity(Lnet/minecraft/world/entity/Entity;)V"))
    private void xop$added(ClientLevel level, Entity entity, Operation<Void> original, @Local(argsOnly = true) ClientboundAddEntityPacket packet) {
        if (!Projectiles.claim(entity, packet.getData())) {
            original.call(level, entity);
        }
    }
}
