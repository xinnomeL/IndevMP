package coop.mixin;

import coop.ChatOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.unmapped.C_97866173", remap = false)
abstract class ChatHooks {
    @Inject(method = {"m_94668477(F)V", "m_94668477()V"}, at = @At("RETURN"))
    private void coopChat(CallbackInfo info) {
        ChatOverlay.render(this);
    }
}
