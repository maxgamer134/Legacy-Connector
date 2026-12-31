package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.SetLoreFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Loot JSON in 1.20.1's words that a mod reads from a folder of its own (AdvancedLootInfo's fake_loot), where the loader converts nothing. */
class LootOfOwnFolders1201Test {
    private static final String KILLER = "{'condition':'minecraft:entity_properties','entity':'killer','predicate':{'type':'minecraft:creeper'}}";
    private static final String LORE = "{'function':'minecraft:set_lore','replace':true,'lore':[{'text':'old'}]}";
    private static final String ENTRY = "{'type':'minecraft:item','name':'minecraft:piglin_head','conditions':[" + KILLER + "],'functions':[" + LORE + "]}";
    private static final String POOL = "{'rolls':1.0,'bonus_rolls':0.0,'conditions':[" + KILLER + "],'entries':[{'type':'minecraft:alternatives','children':[" + ENTRY + "]}]}";

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static <T> T read(String json, Class<T> type) {
        Gson gson = LegacyLootDeserializers.createLootTableSerializer().create();
        return gson.fromJson(json.replace('\'', '"'), type);
    }

    @Test
    void theKillerIsTheAttacker() {
        var c = assertInstanceOf(LootItemEntityPropertyCondition.class, read(KILLER, LootItemCondition.class));
        assertEquals(LootContext.EntityTarget.ATTACKER, c.entityTarget());
    }

    @Test
    void aFunctionIsReadInItsOldWords() {
        assertInstanceOf(SetLoreFunction.class, read(LORE, LootItemFunction.class));
    }

    @Test
    void aTableAndItsPartsAreRead() {
        assertInstanceOf(LootPoolEntryContainer.class, read(ENTRY, LootPoolEntryContainer.class));
        LootPool pool = read(POOL, LootPool.class);
        // a pool's own conditions are not taken for a library's list that guards a file
        assertEquals(1, LegacyLootDeserializers.createLootTableSerializer().create().toJsonTree(pool, LootPool.class).getAsJsonObject().getAsJsonArray("conditions").size());
        assertInstanceOf(LootTable.class, read("{'type':'minecraft:entity','pools':[" + POOL + "]}", LootTable.class));
    }

    @Test
    void whatNoVersionKnowsIsStillRefused() {
        assertThrows(JsonParseException.class, () -> read("{'condition':'minecraft:no_such_condition'}", LootItemCondition.class));
    }
}
