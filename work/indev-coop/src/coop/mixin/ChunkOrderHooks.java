package coop.mixin;

import coop.ChunkOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.unmapped.C_65241348", remap = false)
abstract class ChunkOrderHooks {
    @Inject(method = "compare(Ljava/lang/Object;Ljava/lang/Object;)I", at = @At("HEAD"), cancellable = true)
    private void compareDistance(Object left, Object right, CallbackInfoReturnable<Integer> result) {
        result.setReturnValue(ChunkOrder.distanceOrder(this, left, right));
    }
}

@Mixin(targets = "net.minecraft.unmapped.C_35928469", remap = false)
abstract class ChunkRebuildOrderHooks {
    @Inject(method = "compare(Ljava/lang/Object;Ljava/lang/Object;)I", at = @At("HEAD"), cancellable = true)
    private void compareRebuildPriority(Object left, Object right, CallbackInfoReturnable<Integer> result) {
        result.setReturnValue(ChunkOrder.rebuildOrder(this, left, right));
    }
}
