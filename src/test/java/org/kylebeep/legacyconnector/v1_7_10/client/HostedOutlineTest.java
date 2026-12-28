package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The outline of a block of the translucent layer leaves the depth alone, or the block's faces drawn after it have gaps along its lines (#667). */
class HostedOutlineTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static boolean writesDepth(RenderType type) throws ReflectiveOperationException {
        var state = RenderType.class.getDeclaredClasses();
        for (Class<?> c : state) {
            if (!c.getSimpleName().equals("CompositeRenderType")) continue;
            var f = c.getDeclaredField("state");
            f.setAccessible(true);
            Object composite = f.get(type);
            var mask = composite.getClass().getDeclaredField("writeMaskState");
            mask.setAccessible(true);
            var depth = RenderStateShard.WriteMaskStateShard.class.getDeclaredField("writeDepth");
            depth.setAccessible(true);
            return depth.getBoolean(mask.get(composite));
        }
        throw new AssertionError("no composite type");
    }

    @Test
    void onlyTheOutlineOfATranslucentBlockKeepsTheDepth() throws ReflectiveOperationException {
        assertFalse(writesDepth(HostedOutline.type(true)));
        assertSame(net.minecraft.client.renderer.rendertype.RenderTypes.lines(), HostedOutline.type(false));
        assertTrue(writesDepth(net.minecraft.client.renderer.rendertype.RenderTypes.lines()));
    }
}
