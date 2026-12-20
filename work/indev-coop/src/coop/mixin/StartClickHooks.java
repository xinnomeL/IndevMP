package coop.mixin;

import coop.ConnectMenu;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
abstract class StartClickHooks {
    @Unique private boolean indevmp$started;

    @Redirect(method = "m_67975642()V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/Minecraft;m_57091929()V"))
    private void indevmp$startClick(@Coerce Object client) {
        if (!indevmp$started && Mouse.getEventButton() == 1) {
            ConnectMenu.openFromStart(client);
            return;
        }
        indevmp$started = true;
        ConnectMenu.grabMouse(client);
    }
}
