package coop.mixin;

import coop.ConnectMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_95462098", remap = false)
abstract class TitleHooks {
    @Inject(method = "m_41805697()V", at = @At("RETURN"))
    private void coopInit(CallbackInfo info) {
        ConnectMenu.init(this);
    }

    @Inject(method = "m_30778170", at = @At("HEAD"), cancellable = true)
    private void coopClick(@Coerce Object button, CallbackInfo info) {
        if (ConnectMenu.click(this, button)) {
            info.cancel();
        }
    }

    @Inject(method = "m_29116903(CI)V", at = @At("HEAD"), cancellable = true)
    private void coopKey(char character, int key, CallbackInfo info) {
        if (ConnectMenu.key(this, character, key)) {
            info.cancel();
        }
    }

    @Inject(method = {"m_93956703(IIF)V", "m_93956703(II)V"}, at = @At("RETURN"))
    private void coopRender(CallbackInfo info) {
        ConnectMenu.render(this);
    }
}
