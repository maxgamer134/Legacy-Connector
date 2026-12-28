package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashSet;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.InventoryMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.StitchedAtlases;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;

/** A renderer that reads a sprite when it is made (Primitive Mobs' flame spewer) is made once the atlas is there, however early the map was read. */
class EarlyRendererFactory1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public abstract static class Spewer extends Entity {
        Spewer() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }
    }

    public static class Factory {
        static int asked;
        static boolean sprites;
        static Render<?> made;

        public Render<?> createRenderFor(RenderManager manager) {
            asked++;
            if (!sprites) throw new NullPointerException("no pixels");
            return made;
        }
    }

    public static class Skin extends Render<Spewer> {
        Skin() {
            super(null);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getEntityTexture(Spewer entity) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    @Test
    void aFactoryThatFailedBeforeTheAtlasIsAskedAgain() throws Exception {
        var stitched = StitchedAtlases.class.getDeclaredField("STITCHED");
        stitched.setAccessible(true);
        var atlases = (Map<Identifier, TextureAtlas>) stitched.get(null);
        var renderers = ClientRegistrations1122.class.getDeclaredField("ENTITY_RENDERERS");
        renderers.setAccessible(true);
        var registered = (Map<Class<?>, Object>) renderers.get(null);
        var manager = Allocated.of(RenderManager.class);
        var inner = Class.forName(RenderManager.class.getName() + "$RenderMap").getDeclaredConstructor(RenderManager.class);
        inner.setAccessible(true);
        Allocated.set(manager, RenderManager.class, "entityRenderMap", inner.newInstance(manager));
        Allocated.set(manager, RenderManager.class, "mcc$loaded", new HashSet<>());
        Factory.made = Allocated.of(Skin.class);
        registered.put(Spewer.class, new Factory());
        try {
            assertNull(manager.entityRenderMap.get(Spewer.class));
            assertNull(manager.entityRenderMap.get(Spewer.class));
            assertEquals(1, Factory.asked, "not asked again while nothing has changed");
            Factory.sprites = true;
            atlases.put(InventoryMenu.BLOCK_ATLAS, Allocated.of(TextureAtlas.class));
            assertSame(Factory.made, manager.entityRenderMap.get(Spewer.class));
            assertEquals(2, Factory.asked);
        } finally {
            atlases.remove(InventoryMenu.BLOCK_ATLAS);
            registered.remove(Spewer.class);
        }
    }
}
