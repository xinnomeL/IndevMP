package coop.mixin;

import coop.ChatOverlay;
import coop.ConnectMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_85740840", remap = false)
abstract class ScreenHooks {
    @Inject(method = "m_29116903(CI)V", at = @At("HEAD"), cancellable = true)
    private void coopChatKey(char character, int key, CallbackInfo info) {
        if ((key == 1 && ConnectMenu.confirmationBack(this)) || ChatOverlay.key(this, character, key) || ConnectMenu.key(this, character, key)) info.cancel();
    }

    @Inject(method = "m_41805697()V", at = @At("RETURN"))
    private void coopConfirmationInit(CallbackInfo info) {
        ConnectMenu.initConfirmation(this);
    }

    @Inject(method = "m_30778170", at = @At("HEAD"), cancellable = true)
    private void coopConfirmationClick(@Coerce Object button, CallbackInfo info) {
        if (ConnectMenu.confirmationClick(this, button)) info.cancel();
    }

    @Inject(method = {"m_93956703(IIF)V", "m_93956703(II)V"}, at = @At("RETURN"))
    private void coopConfirmationRender(CallbackInfo info) {
        ConnectMenu.drawDeathConfirmation(this);
    }

    @Inject(method = {"m_93956703(IIF)V", "m_93956703(II)V"}, at = @At("HEAD"))
    private void coopConfirmationBackground(CallbackInfo info) {
        ConnectMenu.drawConfirmationBackground(this);
    }
}
