package coop.mixin;

import coop.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_03140863", remap = false)
abstract class CreativeSceneHooks {
    @Inject(method = "m_66460096(F)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_14999373;m_94129982()V", ordinal = 0))
    private void indevmp$renderPrototypeEntities(float delta, CallbackInfo info) {
        Session.renderCreativeScene(this, delta);
    }
}
