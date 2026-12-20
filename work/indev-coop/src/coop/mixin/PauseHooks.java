package coop.mixin;

import coop.ConnectMenu;
import coop.ChatOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_55401126", remap = false)
abstract class PauseHooks {
    @Inject(method = "m_41805697()V", at = @At("RETURN"))
    private void coopInit(CallbackInfo info) {
        if (!ChatOverlay.isInput(this)) ConnectMenu.initPause(this);
    }

    @Inject(method = {"m_93956703(IIF)V", "m_93956703(II)V"}, at = @At("HEAD"), cancellable = true)
    private void coopHideMenuForChat(CallbackInfo info) {
        if (ChatOverlay.isInput(this)) info.cancel();
        else ConnectMenu.drawStartBackground(this);
    }

    @Inject(method = {"m_93956703(IIF)V", "m_93956703(II)V"}, at = @At("RETURN"))
    private void coopRenderConnect(CallbackInfo info) {
        if (!ChatOverlay.isInput(this)) ConnectMenu.render(this);
    }

    @Inject(method = "m_30778170", at = @At("HEAD"), cancellable = true)
    private void coopClick(@Coerce Object button, CallbackInfo info) {
        if (ChatOverlay.isInput(this) || ConnectMenu.clickPause(this, button)) {
            info.cancel();
        }
    }
}
