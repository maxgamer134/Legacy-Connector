package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.VanillaLangKeys;

/** A mod's own command sender hears the game's commands in the words of 1.7.10. */
class OldAnswers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Component failure(Component said) {
        return Component.empty().append(said).withStyle(ChatFormatting.RED);
    }

    private static ChatComponentTranslation words(IChatComponent text) {
        return (ChatComponentTranslation) text;
    }

    @Test
    void failuresHaveTheOldKeys() {
        var same = words(new OldAnswers1710("setblock ~ ~ ~ stone").old(failure(Component.translatable("commands.setblock.failed"))));
        assertEquals("commands.setblock.noChange", same.getKey());
        assertEquals(EnumChatFormatting.RED, same.getChatStyle().getColor());
        var nobody = words(new OldAnswers1710("give Nobody stone").old(failure(Component.translatable("argument.entity.notfound.player"))));
        assertEquals("commands.generic.player.notFound", nobody.getKey());
        assertEquals(0, nobody.getFormatArgs().length);
        var answers = new OldAnswers1710("setblock here");
        var usage = words(answers.old(failure(Component.translatable("command.unknown.argument"))));
        assertEquals("commands.generic.usage", usage.getKey());
        assertEquals("commands.setblock.usage", ((ChatComponentTranslation) usage.getFormatArgs()[0]).getKey());
        assertNull(answers.old(failure(Component.empty().append("setblock here").append(Component.translatable("command.context.here")))));
    }

    /** A player is a name and no text. */
    @Test
    void successesHaveTheOldArguments() {
        var levels = words(new OldAnswers1710("xp 3L A").old(Component.translatable("commands.experience.add.levels.success.single", 3, Component.literal("A"))));
        assertEquals("commands.xp.success.levels", levels.getKey());
        assertArrayEquals(new Object[] {3, "A"}, levels.getFormatArgs());
        var moved = words(new OldAnswers1710("tp A 1 64 2").old(Component.translatable("commands.teleport.success.location.single", Component.literal("A"), "1.500000", "64.000000", "2.500000")));
        assertArrayEquals(new Object[] {"A", 1.5, 64.0, 2.5}, moved.getFormatArgs());
        var given = words(new OldAnswers1710("effect A 1 30 2").old(Component.translatable("commands.effect.give.success.single", Component.translatable("effect.minecraft.speed"),
                Component.literal("A"), 30)));
        assertEquals("commands.effect.success", given.getKey());
        assertTrue(given.getFormatArgs()[0] instanceof IChatComponent);
        assertArrayEquals(new Object[] {1, 2, "A", 30}, java.util.Arrays.copyOfRange(given.getFormatArgs(), 1, 5));
    }

    /** A mod may hand the message on to a player: every old key has words. */
    @Test
    void theOldKeysHaveWords() {
        for (String key : new String[] {"setblock.noChange", "setblock.outOfWorld", "fill.tooManyBlocks", "fill.outOfWorld", "clone.tooManyBlocks", "clone.noOverlap", "clone.outOfWorld",
                "summon.outOfWorld", "clear.success", "clear.testing", "clear.failure", "tp.success", "tp.success.coordinates", "weather.clear", "weather.rain", "weather.thunder",
                "gamerule.success", "gamerule.norule", "generic.boolean.invalid", "effect.success", "effect.success.removed", "effect.success.removed.all", "effect.failure.notActive.all", "xp.success", "xp.success.levels",
                "xp.success.negative.levels", "spawnpoint.success", "playsound.success", "kill.success", "kill.successful", "time.added", "enchant.success", "give.success", "enchant.cantEnchant", "enchant.cantCombine",
                "effect.failure.notActive", "downfall.success", "generic.num.tooBig",
                "setblock.usage", "fill.usage", "clone.usage", "give.usage", "clear.usage", "kill.usage", "tp.usage", "teleport.usage", "time.usage", "weather.usage", "gamemode.usage",
                "gamerule.usage", "difficulty.usage", "enchant.usage", "effect.usage", "summon.usage", "xp.usage", "spawnpoint.usage", "setworldspawn.usage", "playsound.usage"})
            assertNotNull(VanillaLangKeys.text("commands." + key, k -> true, k -> k), key);
    }

    /** A command block shows what it is told: today's words, not old keys. */
    @Test
    void theGamesOwnSendersReadTodaysWords() {
        org.junit.jupiter.api.Assertions.assertTrue(OldAnswers1710.read(CommandBridge1710.sender(new net.minecraft.commands.CommandSourceStack(net.minecraft.commands.CommandSource.NULL, net.minecraft.world.phys.Vec3.ZERO,
                net.minecraft.world.phys.Vec2.ZERO, null, 2, "@", Component.literal("@"), null, null))));
    }

    @Test
    void theRulesOfTheWorld() {
        assertEquals("aRule = 5", new OldAnswers1710("gamerule aRule").old(Component.translatable("commands.gamerule.query", "aRule", "5")).getUnformattedText());
        var none = words(new OldAnswers1710("gamerule aRule 5").old(failure(Component.translatable("command.unknown.argument"))));
        assertEquals("commands.gamerule.norule", none.getKey());
        assertArrayEquals(new Object[] {"aRule"}, none.getFormatArgs());
        assertEquals("commands.generic.boolean.invalid", words(new OldAnswers1710("gamerule aRule maybe").old(failure(Component.translatable("parsing.bool.invalid", "maybe")))).getKey());
    }

    @Test
    void anItemThatTakesNoEnchantment() {
        var not = words(new OldAnswers1710("enchant A 16 1").old(failure(Component.translatable("commands.enchant.failed.incompatible", "Boots"))));
        assertEquals("commands.enchant.cantEnchant", not.getKey());
        assertEquals(0, not.getFormatArgs().length);
        var high = words(new OldAnswers1710("enchant A 16 9").old(failure(Component.translatable("commands.enchant.failed.level", 9, 5))));
        assertEquals("commands.generic.num.tooBig", high.getKey());
        assertArrayEquals(new Object[] {9, 5}, high.getFormatArgs());
    }
}
