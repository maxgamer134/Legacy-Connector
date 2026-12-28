package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacyStructureFiles.Placed;

/** The structure files of what old mods build in code. */
class LegacyStructureFilesTest {
    private static final Identifier TOWER = Identifier.fromNamespaceAndPath("mymod", "tower");
    @TempDir
    Path packs;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    @BeforeEach
    void newWorld() {
        LegacyStructureFiles.forget();
    }

    /** {@code n} bricks upwards from a place. */
    private static Map<BlockPos, Placed> bricks(int x, int n) {
        Map<BlockPos, Placed> out = new HashMap<>();
        for (int i = 0; i < n; i++) out.put(new BlockPos(x, 70 + i, -300), new Placed(Blocks.BRICKS.defaultBlockState(), null));
        return out;
    }

    private Path file() {
        return LegacyStructureFiles.file(packs, TOWER);
    }

    @Test
    void theGameReadsTheFile() throws Exception {
        var blocks = bricks(500, 3);
        CompoundTag chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        chest.putInt("x", 501);
        blocks.put(new BlockPos(501, 70, -299), new Placed(Blocks.CHEST.defaultBlockState(), chest));
        blocks.put(new BlockPos(500, 90, -300), new Placed(Blocks.AIR.defaultBlockState(), null)); // cut into the ground above
        LegacyStructureFiles.write(file(), LegacyStructureFiles.template(blocks));

        assertTrue(file().endsWith("old_mod_structures/data/mymod/structure/tower.nbt"));
        assertTrue(Files.isRegularFile(packs.resolve("old_mod_structures/pack.mcmeta")));
        CompoundTag tag = NbtIo.readCompressed(file(), NbtAccounter.unlimitedHeap());
        assertFalse(tag.toString().contains("x:501"), "the place in the world stays out");
        StructureTemplate template = new StructureTemplate();
        template.load(BuiltInRegistries.BLOCK, tag);
        assertEquals("2x3x2", template.getSize().getX() + "x" + template.getSize().getY() + "x" + template.getSize().getZ());
        assertEquals(4, org.kylebeep.legacyconnector.core.OldNbt.list(tag, "blocks", Tag.TAG_COMPOUND).size());
    }

    @Test
    void theLargestBuildIsKept() {
        assertNotNull(LegacyStructureFiles.add(TOWER, null, bricks(0, 5), file()));
        assertNull(LegacyStructureFiles.add(TOWER, null, bricks(0, 4), file()));
        CompoundTag larger = LegacyStructureFiles.add(TOWER, null, bricks(0, 9), file());
        LegacyStructureFiles.write(file(), larger);
        LegacyStructureFiles.forget(); // the world is opened again
        assertNull(LegacyStructureFiles.add(TOWER, null, bricks(0, 9), file()));
        assertNotNull(LegacyStructureFiles.add(TOWER, null, bricks(0, 10), file()));
        for (int i = 0; i < LegacyStructureFiles.BUILDS; i++) LegacyStructureFiles.add(TOWER, null, bricks(0, 1), file());
        assertNull(LegacyStructureFiles.add(TOWER, null, bricks(0, 50), file()), "enough of them were looked at");
    }

    @Test
    void theChunksOfOneStructureAreJoined() {
        LegacyStructureFiles.add(TOWER, "start 1", bricks(0, 5), file());
        assertNull(LegacyStructureFiles.add(TOWER, "start 2", bricks(40, 5), file()), "another one, no larger");
        CompoundTag both = LegacyStructureFiles.add(TOWER, "start 1", bricks(16, 5), file());
        assertEquals(10, org.kylebeep.legacyconnector.core.OldNbt.list(both, "blocks", Tag.TAG_COMPOUND).size());
        assertEquals(17, org.kylebeep.legacyconnector.core.OldNbt.list(both, "size", Tag.TAG_INT).getIntOr(0, 0));
    }
}
