package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;
import org.kylebeep.legacyconnector.core.commands.ParsedLines;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Lines local 1.12.2 mods run (Chance Cubes' rewards) and the usual ones of quest books, against the game's own commands. */
class OldCommands1122Test {
    private ParsedLines game;

    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
        // the wrappers register on first use, as in the game
        assertTrue(Items.DIAMOND_BOOTS != null && Blocks.WOOL != null && Blocks.WALL_SIGN != null);
        legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(Blocks.WOOL);
    }

    @BeforeEach
    void enterWorld() {
        new EnchantmentWorld("minecraft:protection", "minecraft:knockback").join();
        game = new ParsedLines(MigrateContext.registries());
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    private String now(String old) {
        String line = OldCommands1122.translate(old);
        assertNull(game.error(line));
        return line;
    }

    private CompoundTag data(String old) throws Exception {
        String line = now(old);
        return TagParser.parseCompoundFully(line.substring(line.indexOf('{')));
    }

    @Test
    void summonedMobsKeepNameItemsAndEffects() throws Exception {
        String line = "/summon Zombie ~ ~1 ~ {CustomName:\"Herobrine\",CustomNameVisible:1,IsVillager:0,IsBaby:0,CanBreakDoors:1,"
                + "ArmorItems:[{id:diamond_boots,Count:1,tag:{Unbreakable:1,ench:[{id:0,lvl:5}]}},{},{},{}]}";
        assertTrue(now(line).startsWith("summon minecraft:zombie ~ ~1 ~ {"));
        CompoundTag zombie = data(line);
        assertEquals("\"Herobrine\"", zombie.getStringOr("CustomName", ""));
        CompoundTag boots = org.kylebeep.legacyconnector.core.OldNbt.list(zombie, "ArmorItems", 10).getCompoundOrEmpty(0);
        assertEquals("minecraft:diamond_boots", boots.getStringOr("id", ""));
        assertTrue(boots.getCompoundOrEmpty("components").contains("minecraft:enchantments"), boots.toString());
        CompoundTag pigman = data("/summon zombie_pigman ~ ~ ~ {Silent:1,ActiveEffects:[{Id:14,Amplifier:0,Duration:19980,ShowParticles:1b}]}");
        assertEquals("minecraft:invisibility", org.kylebeep.legacyconnector.core.OldNbt.list(pigman, "active_effects", 10).getCompoundOrEmpty(0).getStringOr("id", ""));
        assertTrue(now("/summon Boat 1 2 3").equals("summon minecraft:boat 1 2 3"));
        assertTrue(now("summon PigZombie ~ ~ ~").equals("summon minecraft:zombified_piglin ~ ~ ~")); // hosted 1.10.2 and older
    }

    @Test
    void ridersAreConvertedToo() throws Exception {
        CompoundTag bat = data("/summon Bat ~ ~1 ~ {Passengers:[{id:\"tnt\",Fuse:80}]}");
        CompoundTag tnt = org.kylebeep.legacyconnector.core.OldNbt.list(bat, "Passengers", 10).getCompoundOrEmpty(0);
        assertEquals("minecraft:tnt", tnt.getStringOr("id", ""));
        assertEquals(80, tnt.getShortOr("fuse", (short) 0));
        assertEquals("minecraft:end_crystal", org.kylebeep.legacyconnector.core.OldNbt.list(data("/summon xp_orb ~ ~1 ~ {Value:1,Passengers:[{id:\"ender_crystal\"}]}"), "Passengers", 10).getCompoundOrEmpty(0).getStringOr("id", ""));
        assertEquals("minecraft:skeleton", org.kylebeep.legacyconnector.core.OldNbt.list(data("/summon Bat ~ ~1 ~ {Passengers:[{id:\"Skeleton\"}]}"), "Passengers", 10).getCompoundOrEmpty(0).getStringOr("id", ""));
    }

    @Test
    void itemEntitiesAndFrames() throws Exception {
        assertEquals("minecraft:cookie", data("/summon item ~ ~1 ~ {Item:{id:\"minecraft:cookie\",Count:8b}}").getCompoundOrEmpty("Item").getStringOr("id", ""));
        assertEquals(8, data("/summon item ~ ~1 ~ {Item:{id:\"minecraft:cookie\",Count:8b}}").getCompoundOrEmpty("Item").getIntOr("count", 0));
        assertEquals(3, data("/summon item_frame ~ ~ ~1 {Item:{id:\"minecraft:stick\", Count:1b},Facing:0,ItemRotation:7}").getByteOr("Facing", (byte) 0)); // south
    }

    @Test
    void aSignOnAWall() {
        String sign = now("/setblock ~-2 ~1 ~0 minecraft:wall_sign 2 replace {Text1:\"{\\\"text\\\":\\\"Help Me!\\\"}\"}");
        assertTrue(sign.startsWith("setblock ~-2 ~1 ~0 minecraft:oak_wall_sign[facing=north"), sign);
        assertTrue(sign.contains("front_text") && sign.contains("Help Me!") && sign.endsWith(" replace"), sign);
    }

    @Test
    void damageIsAnotherItemOrState() {
        assertEquals("give @p minecraft:red_wool 2", now("/give @p minecraft:wool 2 14"));
        assertTrue(now("/give @p minecraft:diamond_boots 1 5 {display:{Name:\"Old boots\"}}").matches("give @p minecraft:diamond_boots\\[.*Old boots.*] 1"));
        assertEquals("setblock 1 2 3 minecraft:red_wool", now("setblock 1 2 3 wool 14"));
        assertEquals("setblock 1 2 3 minecraft:red_wool", now("setblock 1 2 3 wool color=red"));
        assertEquals("fill 0 0 0 1 1 1 minecraft:red_wool replace minecraft:stone", now("fill 0 0 0 1 1 1 wool 14 replace stone"));
        assertEquals("clear @p minecraft:red_wool", now("clear @p wool 14"));
        assertEquals("effect give @p minecraft:speed 30 1", now("effect @p 1 30 1"));
        assertEquals("effect give @p minecraft:speed 30 1", now("effect @p minecraft:speed 30 1"));
    }

    @Test
    void enchantmentNumbersStructuresAndSlots() {
        assertEquals("enchant @p minecraft:knockback 1", now("/enchant @p 19 1"));
        assertEquals("item replace entity @p armor.head with minecraft:red_wool 1", now("/replaceitem entity @p slot.armor.head wool 1 14"));
        assertEquals("locate structure minecraft:stronghold", OldCommands1122.translate("/locate Stronghold"));
    }

    @Test
    void aLineTheGameTakesIsSentAsItIs() {
        java.util.function.UnaryOperator<String> sent = s -> org.kylebeep.legacyconnector.core.commands.OldCommandLine.sent(s, game::understands, OldCommands1122::translate);
        for (String s : new String[] {"clear @p stone 5", "weather rain 600", "give @p minecraft:red_wool 3", "enchant @p knockback 1", "time set day", "warp @p[r=5]"})
            assertEquals(s, sent.apply("/" + s));
        assertEquals("give @p minecraft:red_wool 1", sent.apply("/give @p minecraft:wool 1 14"));
        assertEquals("gamemode creative @p", sent.apply("/gamemode 1 @p"));
    }

    @Test
    void theOtherWordsAreUnderstood() {
        for (String s : new String[] {"/weather thunder 20000", "/gamemode 1 @p", "xp 5L @p", "difficulty 2", "/scoreboard objectives add d deathCount My Deaths",
                "/execute @p ~ ~1 ~ detect ~ ~ ~ wool 14 give @p stone 1 1"}) now(s);
    }

    @Test
    void whatNobodyKnowsStays() {
        assertEquals("give @p minecraft:red_wool 3", OldCommands1122.translate("give @p minecraft:red_wool 3"));
        assertEquals("summon minecraft:zombie ~ ~ ~ {broken", OldCommands1122.translate("summon Zombie ~ ~ ~ {broken"));
        assertFalse(OldCommands1122.translate("setblock 1 2 3 no_such_block 4").contains("air"));
    }
}
