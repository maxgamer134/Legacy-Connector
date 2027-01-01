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
}
