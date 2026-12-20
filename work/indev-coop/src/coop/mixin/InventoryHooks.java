package coop.mixin;

import coop.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_87711245", remap = false)
abstract class InventoryHooks {
    @Inject(method = "m_23755539(III)V", at = @At("HEAD"), cancellable = true)
    private void coopInventoryClick(int x, int y, int button, CallbackInfo info) {
        if (Session.inventoryClick(this, x, y, button)) {
            info.cancel();
        }
    }
}
