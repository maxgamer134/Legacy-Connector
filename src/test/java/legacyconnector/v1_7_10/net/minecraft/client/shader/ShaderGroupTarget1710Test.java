package legacyconnector.v1_7_10.net.minecraft.client.shader;

import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** A group made for a framebuffer of the mod's works on that one, not on the game's picture. */
class ShaderGroupTarget1710Test {
    @Test
    void theFramebufferItWasMadeWith() throws ReflectiveOperationException {
        RenderTarget own = Allocated.of(TextureTarget.class);
        Framebuffer framebuffer = Allocated.of(Framebuffer.class);
        Allocated.set(framebuffer, Framebuffer.class, "mcc$target", own);
        ShaderGroup group = Allocated.of(ShaderGroup.class);
        Allocated.set(group, ShaderGroup.class, "mainFramebuffer", framebuffer);
        var target = ShaderGroup.class.getDeclaredMethod("mcc$target");
        target.setAccessible(true);
        assertSame(own, target.invoke(group));
    }
}
