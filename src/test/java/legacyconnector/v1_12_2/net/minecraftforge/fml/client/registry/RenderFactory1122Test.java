package legacyconnector.v1_12_2.net.minecraftforge.fml.client.registry;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;

/** A registered {@code IRenderFactory} makes the entity's renderer from the render manager. */
class RenderFactory1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private abstract static class Ghost extends Entity {
        Ghost(World world) {
            super(world);
        }
    }

    private static final class GhostRender extends Render<Ghost> {
        final RenderManager given;

        GhostRender(RenderManager manager) {
            super(manager);
            given = manager;
        }

        @Override public ResourceLocation getEntityTexture(Ghost entity) {
            return null;
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void theFactorysRendererIsPutIntoTheMap() throws Exception {
        var manager = Allocated.of(RenderManager.class);
        IRenderFactory<Ghost> factory = GhostRender::new;
        RenderingRegistry.registerEntityRenderingHandler(Ghost.class, factory);
        try {
            Map<Class<? extends Entity>, Render<? extends Entity>> renderers = new HashMap<>();
            RenderingRegistry.loadEntityRenderers(manager, renderers);
            var made = assertInstanceOf(GhostRender.class, renderers.get(Ghost.class));
            assertSame(manager, made.given);
        } finally {
            var field = ClientRegistrations1122.class.getDeclaredField("ENTITY_RENDERERS");
            field.setAccessible(true);
            ((Map<Class<?>, Object>) field.get(null)).remove(Ghost.class);
        }
    }
}
