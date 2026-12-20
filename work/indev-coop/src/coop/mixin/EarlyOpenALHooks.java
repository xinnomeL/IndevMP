package coop.mixin;

import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = {
    "paulscode.sound.libraries.LibraryLWJGLOpenAL",
    "paulscode.sound.libraries.ChannelLWJGLOpenAL"
}, remap = false)
abstract class EarlyOpenALHooks {
    @Redirect(method = "*", at = @At(value = "INVOKE", target = "Ljava/nio/ByteBuffer;wrap([B)Ljava/nio/ByteBuffer;"),
        require = 0)
    private ByteBuffer indevmpDirectBuffer(byte[] audio) {
        return indevmpDirectBufferRange(audio, 0, audio.length);
    }

    @Redirect(method = "*", at = @At(value = "INVOKE", target = "Ljava/nio/ByteBuffer;wrap([BII)Ljava/nio/ByteBuffer;"),
        require = 0)
    private ByteBuffer indevmpDirectBufferRange(byte[] audio, int offset, int length) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(length);
        buffer.put(audio, offset, length);
        buffer.flip();
        return buffer;
    }
}
