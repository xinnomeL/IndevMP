package coop.mixin;

import coop.Session;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_24384787", remap = false)
abstract class RendererHooks {
    @Inject(method = "m_55621942(Lnet/minecraft/unmapped/C_24654288;ILnet/minecraft/unmapped/C_88708284;)V",
            at = @At("HEAD"), require = 0)
    private void coopEarlyCaptureBreaking(@Coerce Object hit, int pass, @Coerce Object held, CallbackInfo info) {
        Session.captureBreaking(this, hit);
    }

    @Inject(method = "m_55621942(Lnet/minecraft/unmapped/C_40996800;Lnet/minecraft/unmapped/C_24654288;ILnet/minecraft/unmapped/C_88708284;F)V", at = @At("HEAD"), require = 0)
    private void coopCaptureBreaking(@Coerce Object player, @Coerce Object hit, int pass,
            @Coerce Object held, float delta, CallbackInfo info) {
        Session.captureBreaking(this, hit);
    }

    @Inject(method = "m_75596854", at = @At("RETURN"))
    private void coopRender(@Coerce Object camera, @Coerce Object frustum, float delta, CallbackInfo info) {
        Session.render(camera, delta);
        Session.renderBreaking(this, delta);
    }
}
