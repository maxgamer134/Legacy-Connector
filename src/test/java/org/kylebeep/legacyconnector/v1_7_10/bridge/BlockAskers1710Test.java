package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFence;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPane;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.kylebeep.legacyconnector.core.SolidFaces.Asker;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** Each block of the game that joins, hangs on or stands on a mod's 1.7.10 block asks it what 1.7.10's asked. The expected answers follow the original's bytecode. */
class BlockAskers1710Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);
    private static final Set<Asker> SIDES = EnumSet.of(Asker.FENCE, Asker.WALL, Asker.PANE, Asker.WALL_TORCH, Asker.LADDER, Asker.TRIPWIRE_HOOK);
    private static final Set<Asker> DRAWN = EnumSet.of(Asker.FENCE, Asker.WALL, Asker.WIRE_CLIMBS, Asker.WIRE_DRAWN_UP);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static class Heard extends Block {
        final Set<String> asked = new TreeSet<>();
        boolean drawn, side, torch;

        Heard(Material material) {
            super(material);
            opaque = false;
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return drawn;
        }

        @Override
        public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
            if (asked != null) asked.add("side " + side.name() + " " + x + " " + y + " " + z);
            return this.side;
        }

        @Override
        public boolean canPlaceTorchOnTop(World world, int x, int y, int z) {
            asked.add("torch");
            return torch;
        }
    }

    private static Set<Asker> yes(Block block) throws ReflectiveOperationException {
        var state = LegacyBlockAdapter.create(block).block().defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withWorldData().withServer();
        if (block instanceof Heard heard) heard.asked.clear();
        Set<Asker> out = EnumSet.noneOf(Asker.class);
        for (Asker asker : Asker.values()) {
            Boolean holds = SolidFaces.old(asker, Blocks.OAK_FENCE, state, level, AT, SIDES.contains(asker) ? Direction.EAST : Direction.UP);
            if (holds == null) throw new AssertionError(asker + " got no answer");
            if (holds) out.add(asker);
        }
        return out;
    }

    @Test
    void everyAskerHasItsOwnQuestion() throws Exception {
        var no = new Heard(Material.rock);
        assertEquals(EnumSet.noneOf(Asker.class), yes(no));
        assertEquals(Set.of("side EAST 1 64 2", "side UP 1 64 2", "torch"), no.asked);

        var side = new Heard(Material.rock);
        side.side = true;
        assertEquals(EnumSet.complementOf(EnumSet.copyOf(DRAWN)), yes(side), "isSideSolid");
        var torch = new Heard(Material.rock);
        torch.torch = true;
        assertEquals(EnumSet.of(Asker.TORCH), yes(torch), "canPlaceTorchOnTop");
        var drawn = new Heard(Material.rock);
        drawn.drawn = true;
        assertEquals(DRAWN, yes(drawn), "drawn as a normal block");
        var gourd = new Heard(Material.gourd);
        gourd.drawn = true;
        assertEquals(EnumSet.of(Asker.WIRE_CLIMBS, Asker.WIRE_DRAWN_UP), yes(gourd), "nothing joins a melon");
    }

    @Test
    void theUsualKinds() throws Exception {
        assertEquals(EnumSet.allOf(Asker.class), yes(new Block(Material.rock) {}));
        assertEquals(EnumSet.of(Asker.TORCH), yes(new BlockFence("a", Material.wood)), "a mod's fence joins only its own kind");
        assertEquals(EnumSet.of(Asker.PANE), yes(new BlockPane("a", "b", Material.glass, true) {}));
    }
}
