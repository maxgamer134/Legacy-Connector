package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a creature of an original 1.7.10 world held stays in its hand, and what it wore stays on it. */
class OriginalEquipmentTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static CompoundTag upgraded(String equipment) throws Exception {
        CompoundTag chunk = TagParser.parseCompoundFully("{Level:{xPos:0,zPos:0,Sections:[],TerrainPopulated:1b,Entities:[{id:\"Zombie\",Pos:[3.0d,101.0d,5.0d],Equipment:"
                + equipment + "}]}}");
        CompoundTag out = (CompoundTag) DataFixers.getDataFixer()
                .update(References.CHUNK, new Dynamic<>(NbtOps.INSTANCE, chunk), -1, 3955).getValue();
        CompoundTag zombie = org.kylebeep.legacyconnector.core.OldNbt.list(out, "entities", 10).getCompoundOrEmpty(0);
        OriginalPlayers.equipment(zombie);
        return zombie;
    }

    private static String id(CompoundTag entity, String list, int slot) {
        return org.kylebeep.legacyconnector.core.OldNbt.list(entity, list, 10).getCompoundOrEmpty(slot).getStringOr("id", "");
    }

    @Test
    void heldAndWornAfterTheUpgrade() throws Exception {
        CompoundTag zombie = upgraded("[{id:276,Count:1b},{id:313,Count:1b},{},{},{id:310,Count:1b}]");
        assertEquals("minecraft:diamond_sword", id(zombie, "HandItems", 0));
        assertEquals("minecraft:diamond_boots", id(zombie, "ArmorItems", 0));
        assertEquals("minecraft:diamond_helmet", id(zombie, "ArmorItems", 3));
    }

    @Test
    void onlyAHeldItem() throws Exception {
        CompoundTag zombie = upgraded("[{id:276,Count:1b},{},{},{},{}]");
        assertEquals("minecraft:diamond_sword", id(zombie, "HandItems", 0));
        assertEquals("", id(zombie, "ArmorItems", 0));
    }

    @Test
    void onceForEachCreature() throws Exception {
        CompoundTag zombie = upgraded("[{id:276,Count:1b},{id:313,Count:1b},{},{},{}]");
        assertFalse(zombie.contains("Equipment"), "the old list is what says the two are still swapped");
        CompoundTag once = zombie.copy();
        OriginalPlayers.equipment(zombie);
        assertEquals(once, zombie);
        // as the game saves it, and reads it again
        CompoundTag saved = TagParser.parseCompoundFully(once.toString());
        OriginalPlayers.equipment(saved);
        assertEquals(once, saved);
    }

    @Test
    void aCreatureSavedByAnEarlierBuildStaysAsItWasSaved() throws Exception {
        // swapped and saved by the game since: nothing says that these lists are wrong, so they are not touched
        CompoundTag swapped = TagParser.parseCompoundFully("{id:\"minecraft:zombie\",ArmorItems:[{id:\"minecraft:diamond_sword\",count:1},{},{},{}],"
                + "HandItems:[{id:\"minecraft:diamond_boots\",count:1},{}]}");
        CompoundTag before = swapped.copy();
        OriginalPlayers.equipment(swapped);
        assertEquals(before, swapped);
    }
}
