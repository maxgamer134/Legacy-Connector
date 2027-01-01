package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.IRenderChunkFactory;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.VboChunkFactory;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The factory of the grid of render chunks: 1.12.2 asked it for each of them, numbered in the order they are made. */
class ChunkFactory1122Test {
    public static class Placed extends RenderChunk {
        int number, x, y, z;

        public Placed() {
            super(null, null, 0);
        }

        @Override
        public void setPosition(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    @Test
    void aModsFactoryMakesTheWholeGrid() {
        GameForTests.boot();
        List<Placed> made = new ArrayList<>();
        IRenderChunkFactory factory = (world, renderer, number) -> {
            try {
                var chunk = Allocated.of(Placed.class);
                chunk.number = number;
                made.add(chunk);
                return chunk;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        };
        var grid = new ViewFrustum(null, 2, null, factory);
        assertEquals(5 * 16 * 5, made.size());
        for (int i = 0; i < made.size(); i++) assertEquals(i, made.get(i).number);
        RenderChunk[] all = ViewFrustum.mcc$get$renderChunks(grid);
        // 1.12.2's place in the array: (z * 16 + y) * 5 + x
        var one = (Placed) all[(3 * 16 + 7) * 5 + 4];
        assertEquals(List.of(64, 112, 48), List.of(one.x, one.y, one.z));
        assertSame(made.get(0), all[0]);
        grid.updateChunkPositions(1000, 1000);
        assertEquals(true, Math.abs(one.x - 1000) <= 48 && Math.abs(one.z - 1000) <= 48, one.x + " " + one.z);
    }

    @Test
    void theGamesOwnFactoriesMakeNone() {
        assertEquals(true, ViewFrustum.mcc$gamesOwn(null));
        assertEquals(true, ViewFrustum.mcc$gamesOwn(new VboChunkFactory()));
        assertEquals(false, ViewFrustum.mcc$gamesOwn((world, renderer, number) -> null));
    }

    /** A mod puts its factory in and has the renderer load again: that makes the grid, and not the mere fetching of the renderer before it. */
    @Test
    void fetchingTheRendererMakesNoGrid() throws Exception {
        var type = new org.objectweb.asm.tree.ClassNode();
        try (var in = RenderGlobal.class.getResourceAsStream("RenderGlobal.class")) {
            new org.objectweb.asm.ClassReader(in).accept(type, 0);
        }
        assertEquals(false, reaches(type, "mcc$instance", "mcc$followFactory", new java.util.HashSet<>()));
        assertEquals(true, reaches(type, "mcc$tick", "mcc$followFactory", new java.util.HashSet<>()));
        assertEquals(true, reaches(type, "loadRenderers", "mcc$gridOfFactory", new java.util.HashSet<>()));
    }

    private static boolean reaches(org.objectweb.asm.tree.ClassNode type, String from, String to, java.util.Set<String> seen) {
        if (from.equals(to)) return true;
        if (!seen.add(from)) return false;
        for (var method : type.methods) {
            if (!method.name.equals(from)) continue;
            for (var insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals(type.name) && reaches(type, call.name, to, seen)) return true;
            }
        }
        return false;
    }
}
