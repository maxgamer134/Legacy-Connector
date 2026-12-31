package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodState;

/**
 * A coremod that draws its tile entities with the chunk: it collects them while the chunk is compiled, keeps the list at the chunk when the blocks are done and
 * adds their quads to every layer uploaded; on the last started layer it lets the list go, and a mark on the buffer (a field it added, which the buffer's reset
 * takes back) keeps it from adding twice.
 */
class ChunkCompileHooks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static final List<String> SAID = new ArrayList<>();
    static List<?> kept;

    public static class Hooks {
        public static void found(List<TileEntity> list, TileEntity tile) {
            list.add(tile);
        }

        public static void done(RenderChunk chunk, List<TileEntity> list) {
            kept = list;
            SAID.add("done " + list.size());
        }

        public static void upload(BlockRenderLayer layer, BufferBuilder buffer, RenderChunk chunk, CompiledChunk compiled, double distance) {
            if (CoremodState.getInt(buffer, "BufferBuilder.added") == 1) {
                SAID.add(layer.name() + " added before");
                return;
            }
            CoremodState.putInt(buffer, 1, "BufferBuilder.added");
            SAID.add(layer.name() + (kept == null ? " none" : " " + kept.size()) + (compiled.isLayerEmpty(layer) ? " empty" : ""));
            for (int i = 0; kept != null && i < kept.size() * 4; i++) {
                buffer.addVertexData(new int[] {Float.floatToRawIntBits(i % 4 / 2), Float.floatToRawIntBits(0.5F), Float.floatToRawIntBits(i % 2), -1, 0, 0, 0});
            }
            for (BlockRenderLayer l : BlockRenderLayer.values()) if (l.ordinal() > layer.ordinal() && compiled.isLayerStarted(l)) return;
            kept = null;
        }
    }

    private static final Map<CoremodSites.Site, Object[]> BEFORE = new LinkedHashMap<>();
    private List<LegacyModRecord> mods, previous;

    private static Object field(Object of, String name) throws Exception {
        Field f = CoremodSites.Site.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    private static void set(Object of, String name, Object value) throws Exception {
        Field f = CoremodSites.Site.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(of, value);
    }

    /** The place gets this hook, as if the loader had listed it. */
    @SuppressWarnings("unchecked")
    private static void hook(CoremodSites.Site site, String name) throws Exception {
        Method hook = null;
        for (Method m : Hooks.class.getDeclaredMethods()) if (m.getName().equals(name)) hook = m;
        Class<?> listedType = Class.forName(CoremodSites.class.getName() + "$Listed");
        var made = listedType.getDeclaredConstructor(String.class, String.class, String.class, String.class, String.class, String.class);
        made.setAccessible(true);
        Object listed = made.newInstance("test#head", Hooks.class.getName().replace('.', '/'), name, org.objectweb.asm.Type.getMethodDescriptor(hook), "", "");
        Method bind = CoremodSites.class.getDeclaredMethod("bind", listedType, Class[].class, boolean.class, Class.class, String.class);
        bind.setAccessible(true);
        Object bound = bind.invoke(null, listed, field(site, "offered"), false, void.class, null);
        assertNotNull(bound, "the place offers what the hook takes: " + name);
        BEFORE.put(site, new Object[] {field(site, "hooks"), field(site, "any")});
        ((List<Object>) field(site, "listed")).add(listed);
        set(site, "any", true);
        Object hooks = Array.newInstance(bound.getClass(), 1);
        Array.set(hooks, 0, bound);
        set(site, "hooks", hooks);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void hooks() throws Exception {
        Field modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        mods = (List<LegacyModRecord>) modsField.get(null);
        previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        LegacyModRecord rec = new LegacyModRecord("1.12.2", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        mods.clear();
        mods.add(rec);
        SAID.clear();
        kept = null;
        hook(CoremodSitesR8B1122.TILE_FOUND, "found");
        hook(CoremodSitesR8B1122.BLOCKS_DONE, "done");
        hook(CoremodSitesR8B1122.UPLOAD, "upload");
    }

    @AfterEach
    void back() throws Exception {
        CoremodSitesR8B1122.compiling(null);
        for (var e : BEFORE.entrySet()) {
            List<?> listed = (List<?>) field(e.getKey(), "listed");
            listed.remove(listed.size() - 1);
            set(e.getKey(), "hooks", e.getValue()[0]);
            set(e.getKey(), "any", e.getValue()[1]);
        }
        BEFORE.clear();
        mods.clear();
        mods.addAll(previous);
    }

    private static com.mojang.blaze3d.vertex.BufferBuilder mesh() {
        return new com.mojang.blaze3d.vertex.BufferBuilder(new ByteBufferBuilder(4096), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
    }

    private static int vertices(com.mojang.blaze3d.vertex.BufferBuilder mesh) {
        var built = mesh.build();
        if (built == null) return 0;
        try (built) {
            return built.drawState().vertexCount();
        }
    }

    /** One compile of the section at 16, 32, 48 with these layers started by the game (in this order) and these by blocks with a tile entity. */
    private static Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> compile(int tiles, List<RenderType> game, List<BlockRenderLayer> asked) {
        SectionPos pos = SectionPos.of(1, 2, 3);
        var compile = new CoremodSitesR8B1122.Compile(new RenderChunk(null, null, 0), new BlockPos(16, 32, 48));
        CoremodSitesR8B1122.compiling(compile);
        for (int i = 0; i < tiles; i++) CoremodSitesR8B1122.TILE_FOUND.fire(compile.found, new TileEntityChest());
        compile.asked.addAll(asked);
        Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> started = new LinkedHashMap<>();
        for (RenderType type : game) started.put(type, mesh());
        CoremodSitesR8B1122.layersFilled(started, pos, type -> {
            var made = mesh();
            started.put(type, made);
            return made;
        });
        return started;
    }

    @Test
    void theTilesQuadsAreInEveryStartedLayer() {
        for (int round = 0; round < 2; round++) {
            SAID.clear();
            var layers = compile(2, List.of(RenderType.translucent(), RenderType.solid()), List.of(BlockRenderLayer.SOLID, BlockRenderLayer.CUTOUT));
            assertEquals(List.of("done 2", "SOLID 2", "CUTOUT 2 empty", "TRANSLUCENT 2"), SAID, "in the order of 1.12's layers, compile " + round);
            assertEquals(3, layers.size());
            for (var layer : layers.entrySet()) assertEquals(8, vertices(layer.getValue()), layer.getKey() + ", compile " + round);
        }
    }

    @Test
    void aSectionWithoutTilesGetsNone() {
        var layers = compile(0, List.of(RenderType.solid()), List.of());
        assertEquals(List.of("done 0", "SOLID 0"), SAID);
        assertEquals(1, layers.size(), "no layer is started for nothing");
        assertEquals(0, vertices(layers.get(RenderType.solid())));
    }

    /** Sodium's sinks: one object for two layers, set to the layer it was asked for last. */
    private static final class Shared implements com.mojang.blaze3d.vertex.VertexConsumer {
        final Map<RenderType, Integer> vertices = new LinkedHashMap<>();
        RenderType now;

        Shared of(RenderType type) {
            now = type;
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) {
            vertices.merge(now, 1, Integer::sum);
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    @Test
    void aRendererWithSinksGetsTheQuadsPerLayer() {
        var compile = new CoremodSitesR8B1122.Compile(new RenderChunk(null, null, 0), new BlockPos(16, 32, 48));
        CoremodSitesR8B1122.compiling(compile);
        CoremodSitesR8B1122.draws(compile, List.of(RenderType.cutout(), RenderType.solid()));
        CoremodSitesR8B1122.TILE_FOUND.fire(compile.found, new TileEntityChest());
        compile.asked.add(BlockRenderLayer.CUTOUT_MIPPED);
        var sinks = new Shared();
        CoremodSitesR8B1122.sinksFilled(16, 32, 48, sinks::of);
        assertEquals(List.of("done 1", "SOLID 1", "CUTOUT_MIPPED 1 empty", "CUTOUT 1"), SAID);
        assertEquals(Map.of(RenderType.solid(), 4, RenderType.cutoutMipped(), 4, RenderType.cutout(), 4), sinks.vertices);
        assertTrue(compile.view.getCompiledChunk() != null);
    }

    @Test
    void aLayerThatGetsNothingIsNotAskedFor() {
        var compile = new CoremodSitesR8B1122.Compile(new RenderChunk(null, null, 0), new BlockPos(16, 32, 48));
        CoremodSitesR8B1122.compiling(compile);
        CoremodSitesR8B1122.draws(compile, List.of(RenderType.solid()));
        var sinks = new Shared();
        CoremodSitesR8B1122.sinksFilled(16, 32, 48, sinks::of);
        assertEquals(List.of("done 0", "SOLID 0"), SAID);
        assertEquals(null, sinks.now);
    }

    @Test
    void aBlockWithATileStartsTheLayersItRendersIn() {
        var compile = new CoremodSitesR8B1122.Compile(new RenderChunk(null, null, 0), BlockPos.ZERO);
        var chest = legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST.getDefaultState();
        CoremodSitesR8B1122.startsLayersOf(compile, chest);
        assertEquals(java.util.EnumSet.of(chest.getBlock().getRenderLayer()), compile.asked);
    }

    @Test
    void thePlacesTakeTheKeysOfTheTransformedChunk() throws Exception {
        String rebuild = "net/minecraft/client/renderer/chunk/RenderChunk.func_178581_b(FFFLnet/minecraft/client/renderer/chunk/ChunkCompileTaskGenerator;)V#";
        assertTrue(List.of((String[]) field(CoremodSitesR8B1122.TILE_FOUND, "keys")).contains(rebuild + "after:ifnull"));
        assertTrue(List.of((String[]) field(CoremodSitesR8B1122.BLOCKS_DONE, "keys")).contains(rebuild + "after:goto"));
    }
}
