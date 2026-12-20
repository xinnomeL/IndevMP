package coop.mixin;

import coop.Session;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.unmapped.C_64041439", remap = false)
abstract class WorldHooks {
    @Inject(method = "m_77531466()V", at = @At("HEAD"), cancellable = true)
    private void coopWorldTick(CallbackInfo info) {
        if (Session.isGuestWorld(this)) {
            info.cancel();
        }
    }

    @Inject(method = "m_09670988", at = @At("HEAD"), cancellable = true)
    private void coopPreventDuplicateEntities(@Coerce Object entity, CallbackInfo info) {
        if (Session.isLocalOnlyEntity(this, entity)) {
            info.cancel();
        }
    }

    @Redirect(method = "m_41448427(IIII)Z", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_64041439;m_09487374(IIII)Z"))
    private boolean coopNativeEdit(@Coerce Object world, int x, int y, int z, int block) {
        return Session.changeBlock(world, x, y, z, block);
    }
}
