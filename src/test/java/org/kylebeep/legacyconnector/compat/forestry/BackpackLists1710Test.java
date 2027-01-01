package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.forestry.api.storage.BackpackManager;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.server.packs.PackType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What mods add to Forestry's own backpacks arrives there. */
class BackpackLists1710Test {
    private BackpackLists.Own miner;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.registerLegacyMeta();
    }

    @BeforeEach
    void packs() {
        miner = new BackpackLists.Own("miner", () -> "Miner's Backpack", () -> new int[2], s -> s.getItem() == Items.diamond);
        BackpackManager.definitions.put("miner", miner);
        FMLInterModComms.mcc$drain("Forestry");
    }

    @AfterEach
    void clear() {
        BackpackManager.definitions.remove("miner");
        for (var list : BackpackManager.backpackItems) list.clear();
        FMLInterModComms.mcc$drain("Forestry");
    }

    private static TreeSet<String> tag(String backpack) {
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        BackpackLists.DATA.contribute(PackType.SERVER_DATA, out);
        Supplier<byte[]> file = out.get("data/forestry/tags/item/backpack/allow/" + backpack + ".json");
        if (file == null) return null;
        TreeSet<String> ids = new TreeSet<>();
        for (var v : JsonParser.parseString(new String(file.get(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("values")) {
            ids.add(v.getAsJsonObject().get("id").getAsString());
        }
        return ids;
    }

    @Test
    void theMessageAddsToTheBackpack() {
        FMLInterModComms.mcc$receive("Forestry", "add-backpack-items", "miner@minecraft:stick ; minecraft:coal:1;minecraft:dye:*", "sender");
        BackpackLists.messages();
        assertTrue(miner.isValidItem(new ItemStack(Items.stick)));
        assertTrue(miner.isValidItem(new ItemStack(Items.coal, 1, 1)));
        assertFalse(miner.isValidItem(new ItemStack(Items.coal, 1, 0)));
        assertTrue(miner.isValidItem(new ItemStack(Items.dye, 1, 4)) && miner.isValidItem(new ItemStack(Items.dye, 1, 15)));
        assertTrue(miner.isValidItem(new ItemStack(Items.diamond)), "what the backpack takes by itself");
        var ids = tag("miner");
        assertTrue(ids.containsAll(List.of("minecraft:stick", "minecraft:charcoal", "minecraft:lapis_lazuli", "minecraft:bone_meal")), ids.toString());
        assertFalse(ids.contains("minecraft:coal"), ids.toString());
    }

    @Test
    void theOldListsCountToo() {
        BackpackManager.backpackItems[1].add(new ItemStack(Items.flint));
        assertEquals(new TreeSet<>(List.of("minecraft:flint")), tag("digger"));
        assertNull(tag("miner"), "nothing added, no file");
    }

    @Test
    void aBrokenMessageHarmsNoOther() {
        FMLInterModComms.mcc$receive("Forestry", "add-backpack-items", "nobody@minecraft:stick", "sender");
        FMLInterModComms.mcc$receive("Forestry", "add-backpack-items", "minecraft:stick", "sender");
        FMLInterModComms.mcc$receive("Forestry", "add-farmable-crop", "farmWheat@minecraft:stick", "sender");
        FMLInterModComms.mcc$receive("Forestry", "add-backpack-items", "miner@stick;minecraft:coal:x;nomod:noitem;minecraft:flint", "sender");
        BackpackLists.messages();
        assertEquals(new TreeSet<>(List.of("minecraft:flint")), tag("miner"));
    }
}
