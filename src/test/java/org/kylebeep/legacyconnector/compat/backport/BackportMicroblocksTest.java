package org.kylebeep.legacyconnector.compat.backport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** The microblock materials of copies that are switched off: the game's block under the name a saved microblock holds. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BackportMicroblocksTest {
    private record Made(Block block, int meta) {
        BlockState state() {
            return BlockBridge.toModern(block, meta);
        }
    }

    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void on() {
        Flags.BACKPORT_COPIES.set("etfuturum");
    }

    @AfterEach
    void off() {
        Flags.BACKPORT_COPIES.clear();
    }

    private static Map<String, Made> made(BackportMicroblocks.Listed listed) throws ReflectiveOperationException {
        Map<String, Made> out = new HashMap<>();
        BackportMicroblocks.add(listed, (name, meta, block, blockMeta) -> assertEquals(null, out.put(name + " " + meta, new Made(block, blockMeta))));
        return out;
    }

    @Test
    void theListedNamesGetTheGamesBlocks() throws Exception {
        Map<String, Set<Integer>> list = Map.of("etfuturum:concrete", Set.of(0, 5, 15), "etfuturum:blue_ice", Set.of(0), "etfuturum:purpur_block", Set.of(0),
                "etfuturum:no_such_block", Set.of(0), "minecraft:stone", Set.of(0));
        var made = made((name, meta) -> list.getOrDefault(name, Set.of()).contains(meta));
        assertEquals(Set.of("etfuturum:concrete 0", "etfuturum:concrete 5", "etfuturum:concrete 15", "etfuturum:blue_ice 0", "etfuturum:purpur_block 0"), made.keySet());
        assertSame(Blocks.WHITE_CONCRETE, made.get("etfuturum:concrete 0").state().getBlock());
        assertSame(Blocks.LIME_CONCRETE, made.get("etfuturum:concrete 5").state().getBlock());
        assertSame(Blocks.BLACK_CONCRETE, made.get("etfuturum:concrete 15").state().getBlock());
        assertSame(Blocks.BLUE_ICE, made.get("etfuturum:blue_ice 0").state().getBlock());
        assertSame(Blocks.PURPUR_BLOCK, made.get("etfuturum:purpur_block 0").state().getBlock());
    }

    /** Whatever a pack lists: block and metadata of 1.7.10 that are the game's block of the table. */
    @Test
    void everyCopyReadsBackAsItsBlock() throws Exception {
        var wrong = new TreeSet<String>();
        var made = made((name, meta) -> true);
        made.forEach((key, m) -> {
            int space = key.indexOf(' ');
            BlockState state = BackportIds.stateOf(key.substring(0, space), Integer.parseInt(key.substring(space + 1)));
            if (m.state().getBlock() != state.getBlock()) wrong.add(key + ": " + state.getBlock() + " became " + m.state().getBlock());
        });
        assertTrue(made.size() > 1000, made.size() + "");
        assertEquals(Set.of(), wrong);
    }

    @Test
    void nothingWhileTheCopiesAreOn() throws Exception {
        Flags.BACKPORT_COPIES.set("");
        assertEquals(Map.of(), made((name, meta) -> true));
    }
}
