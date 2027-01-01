package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code EntityRenderer.lightmapColors}, read the way mods read it (by reflection, by its SRG name), holds the game's light colours in both old versions. */
class LightmapColoursTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T> T empty(Class<T> type) throws ReflectiveOperationException {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) f.get(null)).allocateInstance(type));
    }

    /** Red tells the block light, green the sky light; blue is its own. The game's image is ABGR. */
    private static void lightmap(int blue) {
        LightmapColours.updated((block, sky) -> 0xFF000000 | blue << 16 | sky << 8 | block);
    }

    private static void holdsTheLightmap(int[] colours) {
        assertEquals(256, colours.length);
        lightmap(0x40);
        assertEquals(0xFF000040, colours[0]);
        assertEquals(0xFF030540, colours[5 * 16 + 3], "sky 5, block 3");
        assertEquals(0xFF0F0F40, colours[255]);
        lightmap(0x80);
        assertEquals(0xFF030580, colours[5 * 16 + 3], "the same array, a tick later");
    }

    @Test
    void in1710() throws ReflectiveOperationException {
        var type = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class;
        var renderer = empty(type);
        int[] colours = legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "lightmapColors", "field_78504_Q", "U");
        holdsTheLightmap(colours);
        assertSame(colours, legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "field_78504_Q"));
    }

    @Test
    void in1122() throws ReflectiveOperationException {
        var type = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.class;
        var renderer = empty(type);
        int[] colours = legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "lightmapColors", "field_78504_Q");
        holdsTheLightmap(colours);
    }

    /** Both games made the array the data of their lightmap texture, so either way in shows the same colours. */
    @Test
    void theTextureHoldsTheSameArray() throws ReflectiveOperationException {
        var old = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class;
        var inOld = empty(old);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture oldTexture =
                legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.getPrivateValue(old, inOld, "field_78513_d", "lightmapTexture");
        holdsTheLightmap(oldTexture.getTextureData());
        assertSame(oldTexture.getTextureData(), legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.getPrivateValue(old, inOld, "field_78504_Q"));
        var type = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.class;
        var renderer = empty(type);
        legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture texture =
                legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "field_78513_d", "lightmapTexture");
        holdsTheLightmap(texture.getTextureData());
        assertSame(texture.getTextureData(), legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "field_78504_Q"));
    }

    @Test
    void anotherArrayTakesItsPlace() throws ReflectiveOperationException {
        var type = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class;
        var renderer = empty(type);
        int[] own = new int[256];
        legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.setPrivateValue(type, renderer, own, "field_78504_Q");
        lightmap(0x20);
        assertEquals(0xFF0F0F20, own[255]);
    }

    /** The lightmap of a game: red tells the block light, green the sky light. */
    private static final class Game implements LightmapColours.Source, AutoCloseable {
        final com.mojang.blaze3d.platform.NativeImage image = new com.mojang.blaze3d.platform.NativeImage(16, 16, false);
        final java.util.function.Supplier<LightmapColours.Source> before = LightmapColours.source;
        int uploads;

        Game() {
            for (int i = 0; i < 256; i++) image.setPixelRGBA(i & 15, i >> 4, 0xFF400000 | (i >> 4) << 8 | i & 15);
            LightmapColours.source = () -> this;
        }

        @Override
        public com.mojang.blaze3d.platform.NativeImage legacyconnector$lightPixels() {
            return image;
        }

        @Override
        public int legacyconnector$lightTextureId() {
            return 77;
        }

        @Override
        public net.minecraft.resources.ResourceLocation legacyconnector$lightTextureName() {
            return net.minecraft.resources.ResourceLocation.withDefaultNamespace("dynamic/light_map_3");
        }

        @Override
        public void legacyconnector$uploadLight() {
            uploads++;
        }

        @Override
        public void close() {
            LightmapColours.source = before;
            image.close();
        }
    }

    /** A mod binds the texture's id for its own drawing: it is the game's lightmap, not a picture nobody ever filled (all black, without light). */
    @Test
    void theTextureIsTheGames() throws ReflectiveOperationException {
        try (Game game = new Game()) {
            var old = legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class;
            var inOld = empty(old);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.DynamicTexture oldTexture =
                    legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.getPrivateValue(old, inOld, "field_78513_d");
            assertEquals(77, oldTexture.getGlTextureId());
            assertEquals(0xFF030540, oldTexture.getTextureData()[5 * 16 + 3], "the colours of now, before the next lightmap");
            legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation oldName =
                    legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper.getPrivateValue(old, inOld, "field_110922_T");
            assertEquals("minecraft:dynamic/light_map_3", oldName.toString());
            oldTexture.getTextureData()[2 * 16 + 1] = 0xFF112233;
            oldTexture.updateDynamicTexture();
            assertEquals(0xFF332211, game.image.getPixelRGBA(1, 2), "block 1, sky 2: what the mod wrote, in the game's order of colours");
            assertEquals(0xFF400503, game.image.getPixelRGBA(3, 5), "the others stay");
            assertEquals(1, game.uploads);
            oldTexture.deleteGlTexture();
            assertEquals(77, oldTexture.getGlTextureId(), "the game's own is not freed");

            var type = legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer.class;
            var renderer = empty(type);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.DynamicTexture texture =
                    legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "field_78513_d");
            assertEquals(77, texture.getGlTextureId());
            legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name =
                    legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(type, renderer, "field_110922_T");
            assertEquals("minecraft:dynamic/light_map_3", name.toString());
            texture.getTextureData()[15 * 16] = 0xFF445566;
            texture.updateDynamicTexture();
            assertEquals(0xFF665544, game.image.getPixelRGBA(0, 15));
            assertEquals(2, game.uploads);
        }
    }
}
