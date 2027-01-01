package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.IScoreCriteria;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntry;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntryItem;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.RandomValueRange;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.EntityHasScore;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;

/** A loot table written by the old manager's Gson holds all of it, as 1.12.2's own writers did: the name, the functions and the conditions too. */
class WrittenBack1122Test {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text.replace('\'', '"'));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{'function':'minecraft:set_count','count':{'min':1,'max':4}}",
        "{'function':'minecraft:set_count','count':5,'conditions':[{'condition':'minecraft:random_chance','chance':0.5}]}",
        "{'function':'minecraft:set_data','data':{'min':0,'max':15}}",
        "{'function':'minecraft:set_damage','damage':{'min':0.25,'max':0.5}}",
        "{'function':'minecraft:set_nbt','tag':'{a:1b}'}",
        "{'function':'minecraft:looting_enchant','count':{'min':0,'max':1},'limit':3}",
        "{'function':'minecraft:looting_enchant','count':{'min':0,'max':1}}",
        "{'function':'minecraft:enchant_randomly'}",
        "{'function':'minecraft:enchant_randomly','enchantments':['minecraft:sharpness','minecraft:unbreaking']}",
        "{'function':'minecraft:enchant_with_levels','levels':{'min':20,'max':39},'treasure':true}",
        "{'function':'minecraft:furnace_smelt'}",
        "{'function':'minecraft:set_attributes','modifiers':[{'name':'a','attribute':'generic.armor','operation':'addition','amount':2,'slot':'head'},"
            + "{'name':'b','attribute':'generic.luck','operation':'multiply_total','amount':{'min':1,'max':2},'id':'00000000-0000-0001-0000-000000000002','slot':['mainhand','offhand']}]}"})
    void aFunction(String text) {
        var gson = LootTableManager.GSON_INSTANCE;
        assertEquals(json(text), gson.toJsonTree(gson.fromJson(json(text), LootFunction.class)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{'condition':'minecraft:killed_by_player','inverse':true}",
        "{'condition':'minecraft:random_chance','chance':0.25}",
        "{'condition':'minecraft:random_chance_with_looting','chance':0.25,'looting_multiplier':0.5}",
        "{'condition':'minecraft:entity_properties','properties':{'minecraft:on_fire':true},'entity':'this'}",
        "{'condition':'minecraft:entity_scores','scores':{'kills':{'min':1,'max':3},'won':2},'entity':'killer'}"})
    void aCondition(String text) {
        var gson = LootTableManager.GSON_INSTANCE;
        assertEquals(json(text), gson.toJsonTree(gson.fromJson(json(text), LootCondition.class)));
    }

    @Test
    void aWholeTable() {
        String text = "{'pools':[{'name':'ours','rolls':{'min':1,'max':2},'bonus_rolls':{'min':0,'max':1},"
                + "'entries':[{'entryName':'a','weight':3,'quality':1,'conditions':[{'condition':'minecraft:random_chance','chance':0.5}],'type':'item',"
                + "'functions':[{'function':'minecraft:set_count','count':5}],'name':'minecraft:stick'},"
                + "{'entryName':'b','weight':1,'quality':0,'type':'loot_table','name':'minecraft:chests/igloo_chest'},"
                + "{'entryName':'c','weight':2,'quality':0,'type':'empty'}],"
                + "'conditions':[{'condition':'minecraft:killed_by_player','inverse':false}]}]}";
        var gson = LootTableManager.GSON_INSTANCE;
        assertEquals(json(text), gson.toJsonTree(gson.fromJson(json(text), LootTable.class)));
    }

    /** A condition of today's game keeps today's words; what has no name at all is refused, as it was. */
    @Test
    void whatTheOldGameHadNoWordsFor() {
        var gson = LootTableManager.GSON_INSTANCE;
        assertEquals(json("{'condition':'minecraft:survives_explosion'}"),
                gson.toJsonTree(new NativeLootCondition1122(ExplosionCondition.survivesExplosion().build()), LootCondition.class));
        assertThrows(IllegalArgumentException.class,
                () -> gson.toJsonTree(new LootEntryItem(null, 1, 0, new LootFunction[0], new LootCondition[0], "x"), LootEntry.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{'type':'item'}", "{'type':'loot_table'}", "{'type':'item','name':'minecraft:stick','functions':[{}]}", "{'type':'empty','conditions':[{}]}",
        "{'type':'empty','conditions':[{'condition':'minecraft:random_chance'}]}",
        "{'type':'item','name':'minecraft:stick','functions':[{'function':'minecraft:set_count','count':{'min':1}}]}"})
    void aMissingValueIsABrokenTable(String text) {
        assertThrows(com.google.gson.JsonParseException.class, () -> LootTableManager.GSON_INSTANCE.fromJson(json(text), LootEntry.class));
    }

    private static final class Scores extends EntityHasScore {
        Scores() {
            super(Map.of(), LootContext.EntityTarget.THIS);
        }

        boolean fits(Entity entity, Scoreboard board, int from, int to) {
            return entityScoreMatch(entity, board, "kills", new RandomValueRange(from, to));
        }
    }

    @Test
    void aScoreWithinItsRange() {
        var pig = new EntityPig((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        var board = new Scoreboard();
        var asked = new Scores();
        assertFalse(asked.fits(pig, board, 0, 9), "no such objective");
        var kills = board.addScoreObjective("kills", IScoreCriteria.DUMMY);
        assertFalse(asked.fits(pig, board, 0, 9), "no score yet");
        board.getOrCreateScore(pig.getCachedUniqueIdString(), kills).setScorePoints(3);
        assertTrue(asked.fits(pig, board, 3, 9));
        assertFalse(asked.fits(pig, board, 4, 9));
    }
}
