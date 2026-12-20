package coop.mixin;

import coop.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_74425583", remap = false)
abstract class LivingHooks {
    @Inject(method = "m_36201314(I)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void coopServerHealing(int amount, CallbackInfo info) {
        if (Session.hasServerHealth(this)) info.cancel();
    }
}
