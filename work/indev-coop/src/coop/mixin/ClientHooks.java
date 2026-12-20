package coop.mixin;

import coop.Session;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
abstract class ClientHooks {
    @Coerce
    @Redirect(method = "m_61857590(I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_98888256;m_94551825(Lnet/minecraft/unmapped/C_88708284;Lnet/minecraft/unmapped/C_64041439;Lnet/minecraft/unmapped/C_40996800;)Lnet/minecraft/unmapped/C_88708284;"), require = 0)
    private Object coopHeldItem(@Coerce Object item, @Coerce Object stack, @Coerce Object world,
                                @Coerce Object player) {
        return Session.useHeldItem(item, stack, world, player);
    }
    @Redirect(method = "m_61857590(I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_98888256;m_94551825(Lnet/minecraft/unmapped/C_88708284;Lnet/minecraft/unmapped/C_64041439;Lnet/minecraft/unmapped/C_40996800;)Z"), require = 0)
    private boolean coopEarlyHeldItem(@Coerce Object item, @Coerce Object stack, @Coerce Object world,
                                      @Coerce Object player) {
        return Boolean.TRUE.equals(Session.useHeldItem(item, stack, world, player));
    }

    @Redirect(method = "m_61857590(I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_98888256;m_94551825(Lnet/minecraft/unmapped/C_88708284;Lnet/minecraft/unmapped/C_40996800;)Z"), require = 0)
    private boolean coopIndexedHeldItem(@Coerce Object item, @Coerce Object stack, @Coerce Object player) {
        return Boolean.TRUE.equals(Session.useHeldItem(item, stack, null, player));
    }

    @Redirect(method = "m_61857590(I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_98888256;m_93921076(Lnet/minecraft/unmapped/C_88708284;Lnet/minecraft/unmapped/C_64041439;IIII)Z"), require = 0)
    private boolean coopItemOnBlock(@Coerce Object item, @Coerce Object stack, @Coerce Object world,
                                    int x, int y, int z, int face) {
        return Session.useItemOnBlock(item, stack, world, x, y, z, face);
    }

    @Redirect(method = "m_61857590(I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_98888256;m_93921076(Lnet/minecraft/unmapped/C_88708284;Lnet/minecraft/unmapped/C_64041439;IIII)V"), require = 0)
    private void coopFebruary02ItemOnBlock(@Coerce Object item, @Coerce Object stack, @Coerce Object world,
                                           int x, int y, int z, int face) {
        Session.useItemOnBlock(item, stack, world, x, y, z, face);
    }

    @Redirect(method = "m_75727284(Lnet/minecraft/unmapped/C_64041439;)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_34267874;m_46440196(Lnet/minecraft/unmapped/C_40996800;)V"), require = 0)
    private void coopInitializePlayer(@Coerce Object controller, @Coerce Object player) {
        Session.initializeWorldPlayer(this, controller, player);
    }

    @Inject(method = "m_75727284(Lnet/minecraft/unmapped/C_64041439;)V",
        at = @At(value = "FIELD", target = "Lnet/minecraft/unmapped/C_64041439;f_22626506:I"), cancellable = true, require = 0)
    private void coopSkipLiquidTextureOnUnload(@Coerce Object world, CallbackInfo info) {
        if (world == null) info.cancel();
    }

    @Inject(method = "m_16924879(IIII)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void coopCreateLevel(int size, int shape, int type, int theme, CallbackInfo info) {
        if (Session.createLevel(size, shape, type, theme)) info.cancel();
    }
    @Inject(method = "m_16924879(I)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void coopCreateSizedLevel(int size, CallbackInfo info) {
        if (Session.createLevel(size, 0, 0, 0)) info.cancel();
    }

    @Inject(method = "m_61857590(I)V", at = @At("HEAD"))
    private void coopAttack(int button, CallbackInfo info) {
        Session.attack(this, button);
    }

    @Redirect(method = "run()V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_85740840;m_47190451()Z"), require = 0)
    private boolean coopPause(@Coerce Object screen) {
        return Session.shouldPause(this, screen);
    }

    @Inject(method = "m_67975642()V", at = @At("HEAD"))
    private void coopBeforeTick(CallbackInfo info) {
        Session.beforeTick(this);
    }

    @Inject(method = "m_67975642()V", at = @At("RETURN"))
    private void coopAfterTick(CallbackInfo info) {
        Session.afterTick(this);
    }

    @Redirect(method = "m_67975642()V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_57778754;m_90783905(Lnet/minecraft/unmapped/C_88708284;Z)V"), require = 0)
    private void coopDrop(@Coerce Object player, @Coerce Object stack, boolean random) {
        Session.drop(player, stack, random);
    }

    @Redirect(method = "m_67975642()V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_57778754;m_90783905(I)V"), require = 0)
    private void coopIndexedDrop(@Coerce Object player, int slot) {
        Session.dropIndexed(player, slot);
    }

    @Redirect(method = "m_67975642()V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_57778754;m_90783905(Lnet/minecraft/unmapped/C_88708284;)V"), require = 0)
    private void coopEarlyDrop(@Coerce Object player, @Coerce Object stack) {
        Session.drop(player, stack, false);
    }

    @Redirect(method = "m_61857590(I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/unmapped/C_81592558;m_39069644(Lnet/minecraft/unmapped/C_64041439;IIILnet/minecraft/unmapped/C_40996800;)Z"), require = 0)
    private boolean coopUseBlock(@Coerce Object block, @Coerce Object world, int x, int y, int z,
                                 @Coerce Object player) {
        return Session.useBlock(block, world, x, y, z, player);
    }
}
