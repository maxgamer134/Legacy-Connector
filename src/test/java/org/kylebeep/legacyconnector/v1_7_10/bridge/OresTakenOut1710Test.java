package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BoundItemTags;
import org.kylebeep.legacyconnector.GameForTests;

/** The ore blocks of a tag are registered each time the tags are bound, but not one a script took out of the name. */
class OresTakenOut1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aTakenOutOreIsNotPublishedAgain() {
        String name = "oreTakenOutTest", other = "oreTakenOutTestOther", mirrored = "oreTakenOutTestMirrored";
        try (var tags = new BoundItemTags(Map.of(OreDictBridge.tagFor(name), List.of(Items.IRON_ORE), OreDictBridge.tagFor(other), List.of(Items.IRON_ORE),
                OreDictBridge.tagFor(mirrored), List.of(Items.GOLD_ORE)))) {
            OreDictBridge.tagsChanged();
            List<ItemStack> kept = OreDictionary.getOres(name);
            assertEquals(1, kept.size());
            Runnable undo = OreDictionary.mcc$takeOut(name, List.of(new ItemStack(Blocks.iron_ore)));
            Runnable undoMirror = OreDictionary.mcc$mirror(mirrored, name);
            assertEquals(0, OreDictBridge.publishModernOres(name));
            assertEquals(0, OreDictBridge.publishModernOres(mirrored));
            assertTrue(OreDictionary.getOres(name).isEmpty());
            assertTrue(kept.isEmpty(), "a list a mod kept follows the script");
            assertTrue(OreDictionary.getOres(mirrored).isEmpty(), "the mirrored name shows the other list");
            assertEquals(1, OreDictBridge.publishModernOres(other));
            undoMirror.run();
            undo.run();
            assertEquals(1, kept.size());
            assertEquals(1, OreDictBridge.publishModernOres(name));
            assertEquals(1, OreDictBridge.publishModernOres(mirrored));
        } finally {
            OreDictBridge.tagsChanged();
        }
    }
}
