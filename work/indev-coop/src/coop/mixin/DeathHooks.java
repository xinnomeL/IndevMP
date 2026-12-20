package coop.mixin;

import coop.ConnectMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_72377497", remap = false)
abstract class DeathHooks {
    @Inject(method = "m_41805697()V", at = @At("HEAD"), cancellable = true)
    private void coopEarlyDeathMenu(CallbackInfo info) {
        if (ConnectMenu.initEarlyDeath(this)) info.cancel();
    }

    @Inject(method = "m_41805697()V", at = @At("RETURN"))
    private void coopDeathMenu(CallbackInfo info) {
        ConnectMenu.initDeath(this);
    }

    @Inject(method = "m_30778170", at = @At("HEAD"), cancellable = true)
    private void coopDeathClick(@Coerce Object button, CallbackInfo info) {
        if (ConnectMenu.clickDeath(this, button)) info.cancel();
    }

}
