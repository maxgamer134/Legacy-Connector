package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.VisGraph;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What coremods put into the block loop of a compiled chunk has the effect it had in 1.12.2. */
class ChunkBlockHooks1122Test {
    private static final BlockPos AT = new BlockPos(100, 64, -20);
    private static final BakedQuad GAMES = new BakedQuad(new int[32], -1, Direction.UP, null, true);
    private static final List<String> SAID = new ArrayList<>();
    private static BufferBuilder now;
    private static boolean alone;

    public static class Hooks {
        /** Every block is drawn in the cut out layer besides its own. */
        public static boolean takes(Block block, IBlockState state, BlockRenderLayer layer) {
            SAID.add("takes " + layer.name());
            return layer == BlockRenderLayer.CUTOUT_MIPPED || block.canRenderInLayer(state, layer);
        }

        public static boolean shown(IBlockState state) {
            SAID.add("shown");
            return state.getBlock() != Blocks.DIRT;
        }

        public static void buffer(BufferBuilder buffer) {
            SAID.add("buffer");
            now = buffer;
        }

        /** Adds a square in the cut out layer; the block itself stays the game's, unless the hook draws alone. */
        public static boolean draw(BlockRendererDispatcher dispatcher, IBlockState state, BlockPos pos, IBlockAccess world, BufferBuilder buffer, BlockRenderLayer layer) {
            SAID.add("draw " + layer.name());
            if (layer == BlockRenderLayer.CUTOUT_MIPPED || alone) square(now == null ? buffer : now, pos.getX(), pos.getY() + 1, pos.getZ());
            return alone || state.getBlock().canRenderInLayer(state, layer) && dispatcher.renderBlock(state, pos, world, buffer);
        }

        public static boolean answer(boolean drawn, Block block) {
            SAID.add("answer " + drawn);
            return true;
        }

        public static void start(RenderChunk chunk, float x, float y, float z, ChunkCompileTaskGenerator task, CompiledChunk compiled, BlockPos from, BlockPos to, World world,
                IBlockAccess blocks, VisGraph graph, HashSet<TileEntity> tiles, boolean[] used, BlockRendererDispatcher dispatcher) {
            SAID.add("start " + chunk.getPosition().getX() + " " + from.getY() + " " + to.getZ() + " " + used.length);
            BufferBuilder buffer = task.getRegionRenderCacheBuilder().getWorldRendererByLayerId(BlockRenderLayer.CUTOUT.ordinal());
            compiled.setLayerStarted(BlockRenderLayer.CUTOUT);
            chunk.preRenderBlocks(buffer, from);
            square(buffer, from.getX() + 3, from.getY() + 4, from.getZ() + 5);
            used[BlockRenderLayer.CUTOUT.ordinal()] = true;
        }

        public static void upload(BlockRenderLayer layer, BufferBuilder buffer, RenderChunk chunk, CompiledChunk compiled, double distance) {
            SAID.add("upload " + layer.name() + " " + chunk.getPosition().getX());
            for (int i = 0; i < 4; i++) buffer.addVertexData(new int[] {Float.floatToRawIntBits(i % 4 / 2), Float.floatToRawIntBits(0.5F), Float.floatToRawIntBits(i % 2), -1, 0, 0, 0});
        }
    }

    private static void square(BufferBuilder buffer, int x, int y, int z) {
        for (int[] c : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) buffer.pos(x + c[0], y, z + c[1]).color(255, 255, 255, 255).tex(0, 0).lightmap(0, 0).endVertex();
    }

    private PlacesForTests places;

    private static void blocks(boolean value) throws Exception {
        var f = CoremodSitesChunk1122.class.getDeclaredField("blocks");
        f.setAccessible(true);
        f.setBoolean(null, value);
    }

    @BeforeEach
    void on() throws Exception {
        GameForTests.boot();
        SAID.clear();
        now = null;
        alone = false;
        places = new PlacesForTests(Hooks.class);
        blocks(true);
    }

    @AfterEach
    void off() throws Exception {
        blocks(false);
        places.close();
    }

    private static BakedModel model() {
        var sides = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : Direction.values()) sides.put(side, List.of());
        return new SimpleBakedModel(List.of(GAMES), sides, true, true, true, null, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY,
                net.neoforged.neoforge.client.RenderTypeGroup.EMPTY);
    }

    private static BakedModel ask(BakedModel model, Block block) {
        return MeshReplaced1122.ask(BlockRendererDispatcher.mcc$instance(), model, block.getDefaultState(), AT, null);
    }

    private static List<BakedQuad> quads(BakedModel model, RenderType type) {
        return model.getQuads(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), null, RandomSource.create(), ModelData.EMPTY, type);
    }

    private static List<RenderType> types(BakedModel model) {
        return model.getRenderTypes(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), RandomSource.create(), ModelData.EMPTY).asList();
    }

    @Test
    void aBlockKeepsItsModelAndGetsWhatAHookAddsInAnotherLayer() throws Exception {
        places.hook(CoremodSitesChunk1122.LAYER_ASKED, "takes").hook(CoremodSitesChunk1122.BLOCK_DRAWN, "draw");
        BakedModel model = model(), drawn = ask(model, Blocks.STONE);
        assertNotSame(model, drawn);
        assertEquals(List.of("takes SOLID", "draw SOLID", "takes CUTOUT_MIPPED", "draw CUTOUT_MIPPED", "takes CUTOUT", "takes TRANSLUCENT"), SAID);
        assertEquals(EnumSet.of(BlockRenderLayer.SOLID, BlockRenderLayer.CUTOUT_MIPPED), layers(types(drawn)));
        assertSame(GAMES, quads(drawn, RenderType.solid()).getFirst(), "the game's own faces");
        List<BakedQuad> added = quads(drawn, RenderType.cutoutMipped());
        assertEquals(1, added.size());
        assertNotSame(GAMES, added.getFirst());
        assertEquals(1.0F, Float.intBitsToFloat(added.getFirst().getVertices()[1]), 1.0E-5F, "above the block, which the quads are relative to");
    }

    private static EnumSet<BlockRenderLayer> layers(List<RenderType> types) {
        EnumSet<BlockRenderLayer> out = EnumSet.noneOf(BlockRenderLayer.class);
        for (RenderType type : types) out.add(CompiledChunk.mcc$layer(type));
        return out;
    }

    @Test
    void aHookThatDrawsTheBlockItselfTakesTheGamesModelAway() throws Exception {
        places.hook(CoremodSitesChunk1122.BLOCK_DRAWN, "draw");
        alone = true;
        BakedModel drawn = ask(model(), Blocks.STONE);
        assertEquals(1, quads(drawn, RenderType.solid()).size());
        assertNotSame(GAMES, quads(drawn, RenderType.solid()).getFirst());
    }

    @Test
    void aBlockAHookLeavesOutIsNotDrawn() throws Exception {
        places.hook(CoremodSitesChunk1122.BLOCK_ASKED, "shown");
        BakedModel model = model();
        assertSame(model, ask(model, Blocks.STONE), "every other block is as it was");
        BakedModel gone = ask(model, Blocks.DIRT);
        assertTrue(types(gone).isEmpty());
        for (RenderType type : List.of(RenderType.solid(), RenderType.cutout())) assertTrue(quads(gone, type).isEmpty());
    }

    @Test
    void theHooksOfALayerRunInTheOrderOfTheOldLoop() throws Exception {
        places.hook(CoremodSitesChunk1122.BLOCK_ASKED, "shown").hook(CoremodSitesChunk1122.LAYER_BUFFER, "buffer").hook(CoremodSitesChunk1122.BLOCK_DRAWN, "draw")
                .hook(CoremodSitesChunk1122.BLOCK_ANSWER, "answer");
        alone = true;
        BakedModel drawn = ask(model(), Blocks.STONE);
        assertEquals(List.of("shown", "buffer", "draw SOLID", "answer true"), SAID);
        assertEquals(1, quads(drawn, RenderType.solid()).size(), "drawn through the buffer the hook was given");
    }

    private static com.mojang.blaze3d.vertex.BufferBuilder mesh() {
        return new com.mojang.blaze3d.vertex.BufferBuilder(new ByteBufferBuilder(4096), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
    }

    private static CoremodSitesChunk1122.Section section(net.minecraft.core.BlockPos origin, BlockRenderLayer... layers) {
        BlockPos from = BlockPos.mcc$of(origin);
        return new CoremodSitesChunk1122.Section(null, origin, new CoremodSitesChunk1122.Cache(null, from, from), List.of(), layers.length == 0 ? EnumSet.noneOf(BlockRenderLayer.class)
                : EnumSet.copyOf(List.of(layers)));
    }

    private static RenderChunk chunk(net.minecraft.core.BlockPos origin) {
        RenderChunk chunk = new RenderChunk(null, null, 0);
        chunk.setPosition(origin.getX(), origin.getY(), origin.getZ());
        return chunk;
    }

    @Test
    void geometryForTheWholeChunkGoesIntoItsLayer() throws Exception {
        places.hook(CoremodSitesChunk1122.BLOCKS_START, "start");
        var origin = new net.minecraft.core.BlockPos(16, 32, 48);
        for (int round = 0; round < 2; round++) {
            SAID.clear();
            Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> meshes = new LinkedHashMap<>();
            CoremodSitesChunk1122.start(chunk(origin), section(origin), type -> meshes.computeIfAbsent(type, t -> mesh()));
            assertEquals(List.of("start 16 32 63 " + BlockRenderLayer.values().length), SAID);
            assertEquals(List.of(RenderType.cutout()), List.copyOf(meshes.keySet()), "no layer is begun for nothing");
            try (var built = meshes.get(RenderType.cutout()).buildOrThrow()) {
                assertEquals(4, built.drawState().vertexCount(), "compile " + round);
                var first = built.vertexBuffer();
                assertEquals(List.of(3.0F, 4.0F, 5.0F), List.of(first.getFloat(0), first.getFloat(4), first.getFloat(8)), "relative to the section's corner");
            }
        }
    }

    @Test
    void anotherChunkBuilderGetsTheLayersPlacesToo() throws Exception {
        places.hook(CoremodSitesR8B1122.UPLOAD, "upload");
        var origin = new net.minecraft.core.BlockPos(16, 32, 48);
        Map<RenderType, com.mojang.blaze3d.vertex.BufferBuilder> meshes = new LinkedHashMap<>();
        CoremodSitesR8B1122.builtElsewhere(chunk(origin), origin, List.of(), EnumSet.of(BlockRenderLayer.TRANSLUCENT, BlockRenderLayer.SOLID),
                type -> meshes.computeIfAbsent(type, t -> mesh()));
        assertEquals(List.of("upload SOLID 16", "upload TRANSLUCENT 16"), SAID);
        assertEquals(2, meshes.size());
        for (var mesh : meshes.values()) try (var built = mesh.buildOrThrow()) {
            assertEquals(4, built.drawState().vertexCount());
        }
        assertEquals(null, CoremodSitesR8B1122.building(origin), "nothing is being built any more");
    }
}
