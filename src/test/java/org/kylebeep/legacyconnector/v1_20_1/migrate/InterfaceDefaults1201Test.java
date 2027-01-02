package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.Type;

/** The answers are those of the old interfaces' bytecode; every {@code @default} row names a helper of its descriptor. */
class InterfaceDefaults1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theAnswersOfTheOldDefaults() {
        assertTrue(InterfaceDefaults1201.isShearable(null, null, null, null));
        assertTrue(InterfaceDefaults1201.isShearableOld(null, null, null, null));
        assertTrue(InterfaceDefaults1201.onSheared(null, null, null, null, null, 0).isEmpty());
        var filled = InterfaceDefaults1201.onShearedOld(null, null, null, null, 0);
        filled.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        assertEquals(1, filled.size());
        assertEquals("item.armor.equip_generic", InterfaceDefaults1201.equipSound(null).getLocation().getPath());
        var suck = InterfaceDefaults1201.suckShape(null).bounds();
        assertEquals(new net.minecraft.world.phys.AABB(0, 11 / 16.0, 0, 1, 2, 1), suck);
        assertSame(HopperShapes1201.suck(), InterfaceDefaults1201.suckShape(null));
    }

    private static <T> T answering(Class<T> type, java.util.Map<String, java.util.function.Function<Object[], Object>> answers) {
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
            var answer = answers.get(method.getName());
            if (answer == null) throw new AssertionError("asked " + method);
            return answer.apply(args);
        }));
    }

    /** A mod's own level whose overrides call the defaults: the overrides themselves are not asked again. */
    @Test
    void theDefaultsOfALevelAskNoOverride() throws Exception {
        var biome = net.minecraft.core.Holder.direct(org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.biome.Biome.class));
        var pos = new net.minecraft.core.BlockPos(5, 6, 7);
        var states = java.util.Map.of(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var level = answering(net.minecraft.world.level.LevelReader.class, java.util.Map.of(
                "getBiomeManager", args -> new net.minecraft.world.level.biome.BiomeManager((x, y, z) -> biome, 0L),
                "getChunk", args -> null,
                "getUncachedNoiseBiome", args -> biome,
                "getBlockState", args -> states.getOrDefault(args[0], net.minecraft.world.level.block.Blocks.CAVE_AIR.defaultBlockState())));
        assertSame(biome, InterfaceDefaults1201.biome(level, pos));
        assertSame(biome.value(), InterfaceDefaults1201.biomeOf(level, pos));
        assertSame(biome.value(), org.kylebeep.legacyconnector.v1_17_1.migrate.Levels1171.noiseBiomeByDefault(level, 1, 2, 3));
        assertEquals(false, org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.isEmptyBlockByDefault(level, pos));
        assertTrue(org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.isEmptyBlockByDefault(level, pos.above()));
    }

    @Test
    void theDefaultsOfAModel() {
        var unbaked = answering(net.minecraft.client.resources.model.UnbakedModel.class, java.util.Map.of());
        assertSame(unbaked, InterfaceDefaultsClient1201.sameModel(unbaked, com.google.common.collect.ImmutableMap.of("a", "b")));
        var quads = new java.util.ArrayList<net.minecraft.client.renderer.block.model.BakedQuad>();
        var baked = answering(net.minecraft.client.resources.model.BakedModel.class, java.util.Map.of(
                "getQuads", args -> args.length == 3 ? quads : null,
                "getRenderTypes", args -> Arrays.asList((Object) null)));
        assertSame(quads, InterfaceDefaultsClient1201.quads(baked, null, null, new java.util.Random(), null));
        var layers = org.kylebeep.legacyconnector.v1_16_5.client.BlockRender1165.baseGetLayerModels(baked, null, true);
        assertEquals(1, layers.size());
        assertSame(baked, layers.get(0).getFirst());
    }

    /** Forge's defaults: with a render type the answer without one, and that is the model's flag. */
    @Test
    void ambientOcclusionGoesDownForgesChain() {
        var flag = new Shaded(true);
        assertTrue(AmbientOcclusionClient1201.byDefault(flag, null));
        assertTrue(AmbientOcclusionClient1201.byDefault(flag, null, null));
        var own = new ShadedByState(true);
        assertTrue(AmbientOcclusionClient1201.byDefault(own, null));
        assertEquals(false, AmbientOcclusionClient1201.byDefault(own, null, null));
        assertEquals(1, own.asked);
    }

    public static class Shaded implements net.minecraft.client.resources.model.BakedModel {
        private final boolean flag;

        Shaded(boolean flag) {
            this.flag = flag;
        }

        @Override
        public java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.core.Direction side, net.minecraft.util.RandomSource random) {
            return java.util.List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return flag;
        }

        @Override
        public boolean isGui3d() {
            return false;
        }

        @Override
        public boolean usesBlockLight() {
            return false;
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() {
            return null;
        }

        @Override
        public net.minecraft.client.renderer.block.model.ItemOverrides getOverrides() {
            return null;
        }
    }

    /** As a 1.20.1 mod's model that answers for a state. */
    public static class ShadedByState extends Shaded {
        int asked;

        ShadedByState(boolean flag) {
            super(flag);
        }

        public boolean useAmbientOcclusion(net.minecraft.world.level.block.state.BlockState state) {
            asked++;
            return !AmbientOcclusionClient1201.byDefault(this, state);
        }
    }

    @Test
    void everyRowNamesAHelper() throws Exception {
        int rows = 0;
        for (String version : new String[] {"1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.20.1"}) {
            for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/" + version + "/mc-calls.tsv"))) {
                String[] f = line.split("\t", -1);
                if (line.startsWith("#") || f.length < 6 || !f[2].endsWith("@default")) continue;
                rows++;
                assertTrue(Arrays.stream(Class.forName(f[3].replace('/', '.'), false, getClass().getClassLoader()).getDeclaredMethods())
                        .anyMatch(m -> m.getName().equals(f[4]) && Type.getMethodDescriptor(m).equals(f[5])), line);
            }
        }
        assertEquals(21, rows);
    }
}
