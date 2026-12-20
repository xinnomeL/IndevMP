package coop.mixin;

import coop.EarlySkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_53593123", remap = false)
abstract class EarlySkinHooks {
    @Inject(method = "m_60765443", at = @At("HEAD"), cancellable = true, require = 0)
    private void coopBindAvatarSkin(String resource, CallbackInfo callback) {
        if (EarlySkin.bind(resource)) callback.cancel();
    }
}
