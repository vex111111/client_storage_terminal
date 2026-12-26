package cn.autoforged.client_storage_terminal_1797671065.client.mixin;

import cn.autoforged.client_storage_terminal_1797671065.client.ContainerTerminal;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void cst$handleOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (ContainerTerminal.handleOpenScreen(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"), cancellable = true)
    private void cst$handleContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (ContainerTerminal.handleContainerContent(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"), cancellable = true)
    private void cst$handleContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (ContainerTerminal.handleContainerSetSlot(packet)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleContainerClose", at = @At("HEAD"), cancellable = true)
    private void cst$handleContainerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        if (ContainerTerminal.handleContainerClose(packet)) {
            ci.cancel();
        }
    }
}
