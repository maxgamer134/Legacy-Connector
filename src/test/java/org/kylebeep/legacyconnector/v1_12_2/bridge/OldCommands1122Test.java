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

    /** {@code CommandBase.parseBlockPos} counted from the sender's block, everything else from its exact place. */
    @Test
    void whatTheLineCountsFrom() {
        for (String line : new String[] {"setblock ~ ~1 ~ stone", "fill ~ ~ ~ ~2 ~ ~ stone", "spawnpoint", "spawnpoint @p ~ ~ ~", "testforblock ~ ~ ~ stone"}) {
            assertTrue(OldCommands1122.byBlock(line), line);
        }
        for (String line : new String[] {"tp ~ ~5 ~", "summon pig ~ ~ ~", "playsound block.note.pling master @a", "spawnpoint @p", "execute @p ~ ~ ~ setblock ~ ~ ~ stone"}) {
            assertFalse(OldCommands1122.byBlock(line), line);
        }
    }

    private String now(String old) {
        String line = OldCommands1122.translate(old);
        assertNull(game.error(line));
        return line;
    }

    private CompoundTag data(String old) throws Exception {
        String line = now(old);
        return TagParser.parseTag(line.substring(line.indexOf('{')));
    }

    @Test
    void summonedMobsKeepNameItemsAndEffects() throws Exception {
        String line = "/summon Zombie ~ ~1 ~ {CustomName:\"Herobrine\",CustomNameVisible:1,IsVillager:0,IsBaby:0,CanBreakDoors:1,"
                + "ArmorItems:[{id:diamond_boots,Count:1,tag:{Unbreakable:1,ench:[{id:0,lvl:5}]}},{},{},{}]}";
        assertTrue(now(line).startsWith("summon minecraft:zombie ~ ~1 ~ {"));
        CompoundTag zombie = data(line);
        assertEquals("\"Herobrine\"", zombie.getString("CustomName"));
        CompoundTag boots = zombie.getList("ArmorItems", 10).getCompound(0);
        assertEquals("minecraft:diamond_boots", boots.getString("id"));
        assertTrue(boots.getCompound("components").contains("minecraft:enchantments"), boots.toString());
        CompoundTag pigman = data("/summon zombie_pigman ~ ~ ~ {Silent:1,ActiveEffects:[{Id:14,Amplifier:0,Duration:19980,ShowParticles:1b}]}");
        assertEquals("minecraft:invisibility", pigman.getList("active_effects", 10).getCompound(0).getString("id"));
        assertTrue(now("/summon Boat 1 2 3").equals("summon minecraft:boat 1 2 3"));
        assertTrue(now("summon PigZombie ~ ~ ~").equals("summon minecraft:zombified_piglin ~ ~ ~")); // hosted 1.10.2 and older
    }

    /** The player's game sends a clicked command as the text has it. */
    @Test
    void aClickedCommandIsOneOfToday() throws Exception {
        assertEquals("data merge block 10 64 -5 {isDemat:1}", now("/blockdata 10 64 -5 {isDemat:1}"));
        assertEquals("data merge block ~ ~1 ~ {Lock:\"\"}", now("blockdata ~ ~1 ~ {Lock:\"\"}"));
        assertEquals("/data merge block 10 64 -5 {isDemat:1}", clicked("/blockdata 10 64 -5 {isDemat:1}"));
        assertEquals("/gamemode creative", clicked("/gamemode 1"));
        for (String same : new String[] {"/tp 1 2 3", "/mine do it", "no command"}) assertEquals(same, clicked(same));
        var suggested = legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent.Action.SUGGEST_COMMAND;
        assertEquals("/gamemode 1", new legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent(suggested, "/gamemode 1").mcc$modern().getValue());
        var old = legacyconnector.v1_7_10.net.minecraft.event.ClickEvent.Action.RUN_COMMAND;
        assertEquals("/gamemode creative", new legacyconnector.v1_7_10.net.minecraft.event.ClickEvent(old, "/gamemode 1").mcc$modern().getValue());
    }

    private static String clicked(String command) {
        var run = legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent.Action.RUN_COMMAND;
        var text = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("x");
        text.getStyle().setClickEvent(new legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent(run, command));
        return text.mcc$modern().getStyle().getClickEvent().getValue();
    }

    @Test
    void ridersAreConvertedToo() throws Exception {
        CompoundTag bat = data("/summon Bat ~ ~1 ~ {Passengers:[{id:\"tnt\",Fuse:80}]}");
        CompoundTag tnt = bat.getList("Passengers", 10).getCompound(0);
        assertEquals("minecraft:tnt", tnt.getString("id"));
        assertEquals(80, tnt.getShort("fuse"));
        assertEquals("minecraft:end_crystal", data("/summon xp_orb ~ ~1 ~ {Value:1,Passengers:[{id:\"ender_crystal\"}]}").getList("Passengers", 10).getCompound(0).getString("id"));
        assertEquals("minecraft:skeleton", data("/summon Bat ~ ~1 ~ {Passengers:[{id:\"Skeleton\"}]}").getList("Passengers", 10).getCompound(0).getString("id"));
    }

    @Test
    void itemEntitiesAndFrames() throws Exception {
        assertEquals("minecraft:cookie", data("/summon item ~ ~1 ~ {Item:{id:\"minecraft:cookie\",Count:8b}}").getCompound("Item").getString("id"));
        assertEquals(8, data("/summon item ~ ~1 ~ {Item:{id:\"minecraft:cookie\",Count:8b}}").getCompound("Item").getInt("count"));
        assertEquals(3, data("/summon item_frame ~ ~ ~1 {Item:{id:\"minecraft:stick\", Count:1b},Facing:0,ItemRotation:7}").getByte("Facing")); // south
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

    private legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation answered(net.minecraft.world.item.ItemStack held, String line, net.minecraft.network.chat.Component said) throws Exception {
        var answers = new OldAnswers1122(line);
        answers.runs(game.dispatcher(), org.kylebeep.legacyconnector.core.commands.HoldingBob.source(held), OldCommands1122.translate("/" + line));
        return (legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation) answers.old(net.minecraft.network.chat.Component.empty().append(said).withStyle(net.minecraft.ChatFormatting.RED));
    }

    /** Today one message says that an item does not take the enchantment and that it has another it does not go with; the old game had two. */
    @Test
    void whyAnItemIsNotEnchanted() throws Exception {
        var world = new EnchantmentWorld(net.minecraft.core.HolderSet.direct(net.minecraft.world.item.Items.DIAMOND_BOOTS.builtInRegistryHolder()), "minecraft:protection").join();
        game = new ParsedLines(MigrateContext.registries());
        var said = net.minecraft.network.chat.Component.translatable("commands.enchant.failed.incompatible", "Boots");
        var stick = answered(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), "enchant @s 0 1", said);
        assertEquals("commands.enchant.cantEnchant", stick.getKey());
        assertEquals(0, stick.getFormatArgs().length);
        var boots = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS);
        world.enchant(boots, net.minecraft.core.component.DataComponents.ENCHANTMENTS, "minecraft:protection", 3);
        var both = answered(boots, "enchant @s 0 2", said);
        assertEquals("commands.enchant.cantCombine", both.getKey());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Object[] {named(2), named(3)}, both.getFormatArgs());
        var high = net.minecraft.network.chat.Component.translatable("commands.enchant.failed.level", 9, 5);
        var tooBig = answered(boots, "enchant @s 0 9", high);
        assertEquals("commands.generic.num.tooBig", tooBig.getKey());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Object[] {9, 5}, tooBig.getFormatArgs());
        assertEquals("commands.enchant.cantEnchant", answered(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK), "enchant @s 0 9", high).getKey());
    }

    private static String named(int level) {
        return "minecraft:protection " + net.minecraft.network.chat.Component.translatable("enchantment.level." + level).getString();
    }

    /** By the name of whom the line meant. */
    @Test
    void whoHasNoEffect() throws Exception {
        var none = answered(net.minecraft.world.item.ItemStack.EMPTY, "effect @s clear", net.minecraft.network.chat.Component.translatable("commands.effect.clear.everything.failed"));
        assertEquals("commands.effect.failure.notActive.all", none.getKey());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Object[] {"Bob"}, none.getFormatArgs());
        var one = answered(net.minecraft.world.item.ItemStack.EMPTY, "effect @s 1 0", net.minecraft.network.chat.Component.translatable("commands.effect.clear.specific.failed"));
        assertEquals("commands.effect.failure.notActive", one.getKey());
        assertEquals("Bob", one.getFormatArgs()[1]);
    }

    /** The server heard of a success whatever the game rule said. */
    @Test
    void whoHearsOfASuccess() throws Exception {
        var server = org.kylebeep.legacyconnector.Allocated.of(QuietServer.class);
        assertTrue(OldCommands1122.told(CommandBridge1122.sender(from(server)), server));
        assertTrue(OldCommands1122.told(org.kylebeep.legacyconnector.Allocated.of(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.class), server));
        assertFalse(OldCommands1122.told(CommandBridge1122.sender(from(net.minecraft.commands.CommandSource.NULL)), server));
    }

    /** Its worlds tell nobody what a command did. */
    private static final class QuietServer extends net.minecraft.server.dedicated.DedicatedServer {
        private QuietServer() {
            super(null, null, null, null, null, null, null, null);
        }

        @Override
        public net.minecraft.world.level.GameRules getGameRules() {
            var rules = new net.minecraft.world.level.GameRules();
            rules.getRule(net.minecraft.world.level.GameRules.RULE_SENDCOMMANDFEEDBACK).set(false, null);
            return rules;
        }
    }

    private static net.minecraft.commands.CommandSourceStack from(net.minecraft.commands.CommandSource source) {
        return new net.minecraft.commands.CommandSourceStack(source, net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec2.ZERO, null, 4, "Server",
                net.minecraft.network.chat.Component.literal("Server"), null, null);
    }

    @Test
    void theWeatherTurns() {
        assertEquals("weather clear", org.kylebeep.legacyconnector.core.commands.NativeCommands.downfall(OldCommands1122.translate("/toggledownfall"), true));
        assertEquals("weather rain", org.kylebeep.legacyconnector.core.commands.NativeCommands.downfall(OldCommands1122.translate("/toggledownfall"), false));
        assertEquals("say toggledownfall", org.kylebeep.legacyconnector.core.commands.NativeCommands.downfall("say toggledownfall", false));
        assertEquals("commands.downfall.success", ((legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation) new OldAnswers1122("toggledownfall")
                .old(net.minecraft.network.chat.Component.translatable("commands.weather.set.rain"))).getKey());
    }

    /** {@code /xp} counted what the player had before. */
    @Test
    void theExperienceBefore() throws Exception {
        var player = org.kylebeep.legacyconnector.Allocated.of(net.neoforged.neoforge.common.util.FakePlayer.class);
        player.experienceLevel = 7;
        player.totalExperience = 91;
        var source = new net.minecraft.commands.CommandSourceStack(net.minecraft.commands.CommandSource.NULL, net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec2.ZERO, null, 4,
                "Bob", net.minecraft.network.chat.Component.literal("Bob"), null, player);
        for (var line : new String[] {"xp 3L @s", "xp 3 @s", "effect @s clear"}) {
            var answers = new OldAnswers1122(line);
            answers.runs(game.dispatcher(), source, OldCommands1122.translate("/" + line));
            assertEquals(line.equals("xp 3L @s") ? Integer.valueOf(7) : line.equals("xp 3 @s") ? Integer.valueOf(91) : null, answers.experience());
        }
    }
}
