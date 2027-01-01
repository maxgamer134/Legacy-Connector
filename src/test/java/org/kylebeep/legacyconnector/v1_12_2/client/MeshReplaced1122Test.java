package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient;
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
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's renderer in {@code Minecraft.blockRenderDispatcher} is asked for the blocks of a chunk, as 1.12.2's chunk compiler asked it. */
class MeshReplaced1122Test {
    private static final BlockPos AT = new BlockPos(100, 64, -20);
    private static final BakedQuad GAMES = new BakedQuad(new int[32], -1, Direction.UP, null, true);
    private static final List<BlockRenderLayer> ASKED = new ArrayList<>();

    /** Hands every block on to the game's. */
    public static class HandsOn extends BlockRendererDispatcher {
        public HandsOn() {
            super(null, null);
        }

        @Override
        public boolean renderBlock(IBlockState state, BlockPos pos, IBlockAccess world, BufferBuilder buffer) {
            ASKED.add(MinecraftForgeClient.getRenderLayer());
            return super.renderBlock(state, pos, world, buffer);
        }
    }

    /** Draws one square at the block. */
    public static class Draws extends HandsOn {
        boolean besides;

        @Override
        public boolean renderBlock(IBlockState state, BlockPos pos, IBlockAccess world, BufferBuilder buffer) {
            if (besides) super.renderBlock(state, pos, world, buffer);
            else ASKED.add(MinecraftForgeClient.getRenderLayer());
            for (int[] c : new int[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                buffer.pos(pos.getX() + c[0], pos.getY() + 1, pos.getZ() + c[1]).color(255, 255, 255, 255).tex(0, 0).lightmap(0, 0).endVertex();
            }
            return true;
        }
    }

    private static void active(boolean value) throws Exception {
        var f = MeshReplaced1122.class.getDeclaredField("active");
        f.setAccessible(true);
        f.setBoolean(null, value);
    }

    @BeforeEach
    void on() throws Exception {
        GameForTests.boot();
        ASKED.clear();
        active(true);
    }

    @AfterEach
    void off() throws Exception {
        active(false);
    }

    private static BakedModel model() {
        var sides = new java.util.EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : Direction.values()) sides.put(side, List.of());
        return new SimpleBakedModel(List.of(GAMES), sides, true, true, true, null, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY,
                net.neoforged.neoforge.client.RenderTypeGroup.EMPTY);
    }

    private static BakedModel ask(BlockRendererDispatcher dispatcher, BakedModel model) {
        return MeshReplaced1122.ask(dispatcher, model, Blocks.STONE.getDefaultState(), AT, null);
    }

    private static List<BakedQuad> quads(BakedModel model, RenderType type) {
        return model.getQuads(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), null, RandomSource.create(1), ModelData.EMPTY, type);
    }

    @Test
    void aBlockHandedOnKeepsItsModel() throws Exception {
        BakedModel model = model();
        assertSame(model, ask(Allocated.of(HandsOn.class), model));
        assertEquals(List.of(BlockRenderLayer.SOLID), ASKED, "once for the one layer stone accepts, with that layer set");
        assertEquals(null, MinecraftForgeClient.getRenderLayer(), "and taken back");
    }

    @Test
    void whatTheModDrewIsTheBlock() throws Exception {
        BakedModel drawn = ask(Allocated.of(Draws.class), model());
        List<BakedQuad> quads = quads(drawn, RenderType.solid());
        assertEquals(1, quads.size());
        assertNotSame(GAMES, quads.get(0));
        assertEquals(0.0F, Float.intBitsToFloat(quads.get(0).getVertices()[0]), 1e-4F, "relative to the block");
        assertEquals(1.0F, Float.intBitsToFloat(quads.get(0).getVertices()[1]), 1e-4F);
        assertEquals(List.of(RenderType.solid()), drawn.getRenderTypes(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), RandomSource.create(1), ModelData.EMPTY).asList());
        assertEquals(List.of(), quads(drawn, RenderType.translucent()));
    }

    @Test
    void whatItAddsComesBesideTheGames() throws Exception {
        var adds = Allocated.of(Draws.class);
        adds.besides = true;
        List<BakedQuad> quads = quads(ask(adds, model()), RenderType.solid());
        assertEquals(2, quads.size());
        assertSame(GAMES, quads.get(0));
    }

    /** The way a chunk compiler takes: a block of 1.12.2 is asked for, one of a later game keeps its look, and so does everything without a mod's renderer. */
    @Test
    void theChunkCompilersQuestion() throws Exception {
        var level = (net.minecraft.world.level.BlockAndTintGetter) java.lang.reflect.Proxy.newProxyInstance(MeshReplaced1122Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.BlockAndTintGetter.class}, (proxy, method, args) -> {
                    throw new UnsupportedOperationException(method.getName());
                });
        var pos = new net.minecraft.core.BlockPos(100, 64, -20);
        BakedModel model = model();
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        BakedModel drawn = MeshReplaced1122.of(Allocated.of(Draws.class), model, level, pos, stone);
        assertNotSame(model, drawn);
        assertEquals(1, quads(drawn, RenderType.solid()).size());
        ASKED.clear();
        // a legacy object of the block does not make it one of 1.12.2's
        org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.blockForModern(net.minecraft.world.level.block.Blocks.CHERRY_PLANKS);
        org.junit.jupiter.api.Assertions.assertNotNull(org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.legacyBlockOf(net.minecraft.world.level.block.Blocks.CHERRY_PLANKS), "a mod has met it");
        assertSame(model, MeshReplaced1122.of(Allocated.of(Draws.class), model, level, pos, net.minecraft.world.level.block.Blocks.CHERRY_PLANKS.defaultBlockState()));
        assertEquals(List.of(), ASKED, "1.12.2 had no cherry planks");
        active(false);
        assertSame(model, MeshReplaced1122.of(model, level, pos, stone));
    }

    /** By the table of the game, whether or not anything asked for the block before. */
    @Test
    void whichBlocks1122Had() {
        for (var block : List.of(net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.WALL_TORCH, net.minecraft.world.level.block.Blocks.WATER_CAULDRON,
                net.minecraft.world.level.block.Blocks.POTTED_POPPY, net.minecraft.world.level.block.Blocks.ATTACHED_MELON_STEM, net.minecraft.world.level.block.Blocks.OAK_LEAVES,
                net.minecraft.world.level.block.Blocks.PRISMARINE_BRICKS, net.minecraft.world.level.block.Blocks.PURPLE_CONCRETE_POWDER)) {
            assertTrue(MeshReplaced1122.known(block), "" + block);
        }
        for (var block : List.of(net.minecraft.world.level.block.Blocks.CHERRY_PLANKS, net.minecraft.world.level.block.Blocks.DEEPSLATE, net.minecraft.world.level.block.Blocks.BLAST_FURNACE,
                net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE, net.minecraft.world.level.block.Blocks.POTTED_CHERRY_SAPLING)) {
            assertFalse(MeshReplaced1122.known(block), "" + block);
        }
    }

    /** Only the question's own block in the question's own buffer is handed on; anything else a mod has the game's renderer draw is drawn. */
    @Test
    void outsideAQuestionNothingIsHandedOn() throws Exception {
        var buffer = new BufferBuilder(64);
        assertFalse(MeshReplaced1122.handedOn(Blocks.STONE.getDefaultState(), AT, buffer));
        boolean[] seen = new boolean[3];
        class Looks extends BlockRendererDispatcher {
            Looks() {
                super(null, null);
            }

            @Override
            public boolean renderBlock(IBlockState state, BlockPos pos, IBlockAccess world, BufferBuilder own) {
                seen[0] = MeshReplaced1122.handedOn(Blocks.DIRT.getDefaultState(), pos, own);
                seen[1] = MeshReplaced1122.handedOn(state, pos, new BufferBuilder(64));
                seen[2] = MeshReplaced1122.handedOn(state, new BlockPos(pos), own);
                return true;
            }
        }
        ask(new Looks(), model());
        assertFalse(seen[0]);
        assertFalse(seen[1]);
        assertTrue(seen[2]);
    }

    /** The chunk compiler hands over the model it looked up, and the game's block renderer looks it up once more: it has to find the same one. */
    @Test
    void theModelLookedUpAgainIsTheModsToo() {
        BakedModel games = model(), mods = model(), inner = model();
        assertSame(games, MeshReplaced1122.drawn(games));
        MeshReplaced1122.drawing(mods, () -> {
            assertSame(mods, MeshReplaced1122.drawn(games));
            MeshReplaced1122.drawing(inner, () -> assertSame(inner, MeshReplaced1122.drawn(games)));
            MeshReplaced1122.drawing(null, () -> assertSame(games, MeshReplaced1122.drawn(games), "a block no mod changed"));
            assertSame(mods, MeshReplaced1122.drawn(games));
        });
        assertSame(games, MeshReplaced1122.drawn(games));
    }

    @Test
    void theGamesRendererLooksTheModelUpItself() throws Exception {
        var type = new org.objectweb.asm.tree.ClassNode();
        try (var in = net.minecraft.client.renderer.block.BlockRenderDispatcher.class.getResourceAsStream("BlockRenderDispatcher.class")) {
            new org.objectweb.asm.ClassReader(in).accept(type, 0);
        }
        int asked = 0;
        for (var method : type.methods) {
            if (!method.name.equals("renderBatched")) continue;
            for (var insn : method.instructions) if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.equals("getBlockModel")) asked++;
        }
        assertEquals(1, asked);
    }
}
