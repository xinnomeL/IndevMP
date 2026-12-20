package coop.mixin;

import coop.Session;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_03140863", remap = false)
abstract class NameplateHooks {
    @Unique private float indevmp$frameDelta;

    @Inject(method = "m_66460096(F)V", at = @At("HEAD"))
    private void indevmp$captureDelta(float delta, CallbackInfo info) {
        indevmp$frameDelta = delta;
    }

    @Redirect(method = "m_66460096(F)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glClear(I)V"))
    private void indevmp$namesBeforeHand(int mask) {
        // The world renderer finishes liquids and sky before clearing depth for the hand.
        if (mask == GL11.GL_DEPTH_BUFFER_BIT) Session.renderNames(this, indevmp$frameDelta);
        GL11.glClear(mask);
    }
}
