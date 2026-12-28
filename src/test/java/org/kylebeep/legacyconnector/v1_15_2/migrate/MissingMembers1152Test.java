package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_14_4.client.model.Models1144;
import org.kylebeep.legacyconnector.v1_16_5.client.OutlineTexturing1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.TexEnv1165;

/** The helpers of the members the link check of 2026-12-23 found missing answer as the originals did. */
class MissingMembers1152Test {
    /** Forge 28's {@code ModelLoaderRegistry2.resolveTexture} for the names that need no model. */
    @Test
    void aTextureIsNamedByIdOrByTheFileItIsIn() {
        assertEquals("forge:white", Models1144.resolveTexture((String) null, null).toString());
        assertEquals("mod:block/thing", Models1144.resolveTexture("mod:block/thing", null).toString());
        assertEquals("mod:block/thing", Models1144.resolveTexture("C:\\work\\assets\\mod\\textures\\block\\thing.png", null).toString());
        assertEquals("mod:block/thing", Models1144.resolveTexture("/work/assets/mod/textures/block/thing.png", null).toString());
        assertEquals("minecraft:block/thing", Models1144.resolveTexture("block/thing.png", null).toString());
    }

    private static final class Entry extends LegacyTagEntry1152 {
        private final Object value;

        Entry(Object value) {
            this.value = value;
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void build(Collection out) {
            out.add(value);
        }

        @Override
        @SuppressWarnings("rawtypes")
        public void serializeTo(JsonArray array, Function idOf) {
        }
    }

    @Test
    void aTagHoldsWhatItsEntriesAdd() {
        List<Entry> entries = List.of(new Entry("b"), new Entry("a"), new Entry("b"));
        LegacyTag1152<String> tag = new LegacyTag1152<>(Identifier.parse("mod:tag"), entries, true);
        assertEquals(List.of("b", "a"), tag.getValues());
        assertTrue(tag.contains("a"));
        assertFalse(tag.contains("c"));
        assertEquals(entries, tag.getSource());
        assertEquals(List.of(), new LegacyTag1152<String>(Identifier.parse("mod:tag")).getValues());
    }

    /** {@code setupOutline}: the colour is the vertex's (GL_REPLACE of GL_PREVIOUS); {@code teardownOutline}: the texture times the vertex colour. */
    @Test
    void theOutlineTexturingSetsTheTextureEnvironment() {
        OutlineTexturing1165.outlineTexturing().setupRenderState();
        assertEquals(34160, TexEnv1165.get(8960, 8704));
        assertEquals(7681, TexEnv1165.get(8960, 34161));
        assertEquals(34168, TexEnv1165.get(8960, 34176));
        assertEquals(768, TexEnv1165.get(8960, 34192));
        OutlineTexturing1165.outlineTexturing().clearRenderState();
        assertEquals(8448, TexEnv1165.get(8960, 8704));
        assertEquals(8448, TexEnv1165.get(8960, 34161));
        assertEquals(5890, TexEnv1165.get(8960, 34176));
        assertEquals(34168, TexEnv1165.get(8960, 34177));
        assertEquals(34166, TexEnv1165.get(8960, 34178));
        assertEquals(770, TexEnv1165.get(8960, 34194));
    }

    /** 1.14's {@code Tag.TagEntry.canBuild}: false while the lookup has no such tag; the tag once found is kept. */
    @Test
    void aTagReferenceKeepsTheTagItFound() {
        var entry = new org.kylebeep.legacyconnector.v1_18_2.migrate.TagEntries1182.TagRefEntry(Identifier.parse("mod:tag"));
        List<Object> asked = new java.util.ArrayList<>();
        assertFalse(entry.canBuild(id -> {
            asked.add(id);
            return null;
        }));
        assertTrue(entry.canBuild(id -> "found " + id));
        assertTrue(entry.canBuild(id -> {
            throw new AssertionError("asked again");
        }));
        assertEquals(List.of(Identifier.parse("mod:tag")), asked);
    }

    private abstract static class Base extends LegacyDimension1152 {
        Base() {
            super(null, (LegacyDimensionType1152) null);
        }

        @Override
        public float getStarBrightness(float partialTicks) {
            return 1.0F;
        }
    }

    private abstract static class Islands extends Base {
        @Override
        public double getClearColorScale() {
            return 1.0D;
        }
    }

    private abstract static class Planet extends Base {
        @Override
        public net.minecraft.world.phys.Vec3 getSkyColor(net.minecraft.core.BlockPos pos, float partialTicks) {
            return net.minecraft.world.phys.Vec3.ZERO;
        }
    }

    /** Which of Forge 28's sky methods a dimension overrides, inherited ones included. */
    @Test
    void aDimensionsOwnSkyMethods() {
        assertEquals(java.util.Set.of("getStarBrightness", "getSkyColor"), org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144.overridden(Planet.class));
        assertEquals(java.util.Set.of(), org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144.overridden(LegacyDimension1152.View.class));
        assertEquals(java.util.Set.of("getStarBrightness", "getClearColorScale"), org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144.overridden(Islands.class));
    }

    /** The game's registries: the layers read biome numbers from them. */
    @org.junit.jupiter.api.BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static int[] hashes(long seed, LegacyLevelType1152 type) {
        var layers = org.kylebeep.legacyconnector.v1_16_5.newbiome.layer.Layers.getDefaultLayers(seed, type,
                new org.kylebeep.legacyconnector.v1_15_2.world.LegacyOverworldSettings1152());
        int[] out = new int[layers.length];
        for (int l = 0; l < out.length; l++) {
            int h = 1;
            for (int x = -200; x < 200; x++) for (int z = -200; z < 200; z++) h = 31 * h + layers[l].area.get(x * 3, z * 3);
            out[l] = h;
        }
        return out;
    }

    /** {@code Layers.getDefaultLayers}: the numbers are hashes of 400 x 400 pixels read from 1.14.4's own class, run with the same seeds and types. */
    @Test
    void theBiomeLayersAreThoseOf1144() {
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {210219104, -1524628784, 210219104}, hashes(42L, LegacyLevelType1152.NORMAL));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {851764993, -951124476, 851764993}, hashes(-7L, LegacyLevelType1152.NORMAL));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {-575417061, 2000556843, -575417061}, hashes(42L, LegacyLevelType1152.LARGE_BIOMES));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1935789727, 1489523683, 1935789727}, hashes(-7L, LegacyLevelType1152.LARGE_BIOMES));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {-520003143, 1139846636, -520003143}, hashes(-7L, LegacyLevelType1152.NORMAL_1_1));
    }

    /** {@code Tag.getSource()} of a tag read from files: a TagEntry for each tag named there, a ValuesEntry of one value for each item; else one of all values. */
    @Test
    void aLoadedTagsSourceIsItsEntries() {
        var key = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, Identifier.parse("mod:ores"));
        var tag = org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171.of(key);
        java.util.function.Function<net.minecraft.tags.TagEntry, net.minecraft.tags.TagLoader.EntryWithSource> of = e -> new net.minecraft.tags.TagLoader.EntryWithSource(e, "pack");
        TagSources1152.loaded("tags/item", java.util.Map.of(key.location(), List.of(
                of.apply(net.minecraft.tags.TagEntry.tag(Identifier.parse("mod:ores/tin"))),
                of.apply(net.minecraft.tags.TagEntry.element(Identifier.parse("minecraft:diamond_ore"))),
                of.apply(net.minecraft.tags.TagEntry.element(Identifier.parse("minecraft:diamond_ore"))),
                of.apply(net.minecraft.tags.TagEntry.optionalElement(Identifier.parse("absent:ore"))))));
        List<net.minecraft.tags.TagEntry> source = TagSources1152.read(key, tag);
        assertEquals(2, source.size(), source.toString());
        assertEquals("mod:ores/tin", ((org.kylebeep.legacyconnector.v1_18_2.migrate.TagEntries1182.TagRefEntry) source.get(0)).id.toString());
        assertEquals(java.util.Set.of(net.minecraft.world.item.Items.DIAMOND_ORE), ((LegacyTagValues1152) source.get(1)).getValues());

        Collection<?> unnamed = TagSources1152.of(org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171.fromSet(java.util.Set.of("a")));
        assertEquals(List.of("a"), ((LegacyTagValues1152) unnamed.iterator().next()).getValues());
        assertEquals(1, unnamed.size());
    }
}
