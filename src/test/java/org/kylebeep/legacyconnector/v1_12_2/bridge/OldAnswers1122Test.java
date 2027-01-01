package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own command sender hears the game's commands in the words of 1.12.2. */
class OldAnswers1122Test {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    /** As {@code CommandSourceStack.sendFailure} hands it over. */
    private static Component failure(Component said) {
        return Component.empty().append(said).withStyle(ChatFormatting.RED);
    }

    private static TextComponentTranslation words(ITextComponent text) {
        return (TextComponentTranslation) text;
    }

    @Test
    void failuresHaveTheOldKeys() {
        var same = words(new OldAnswers1122("setblock ~ ~ ~ stone").old(failure(Component.translatable("commands.setblock.failed"))));
        assertEquals("commands.setblock.noChange", same.getKey());
        assertEquals(TextFormatting.RED, same.getStyle().getColor());
        assertEquals("commands.fill.outOfWorld", words(new OldAnswers1122("fill 0 0 0 1 1 1 stone").old(failure(Component.translatable("argument.pos.unloaded")))).getKey());
        var large = words(new OldAnswers1122("fill 0 0 0 99 99 99 stone").old(failure(Component.translatable("commands.fill.toobig", 32768, 1000000))));
        assertEquals("commands.fill.tooManyBlocks", large.getKey());
        assertArrayEquals(new Object[] {1000000, 32768}, large.getFormatArgs());
    }

    @Test
    void successesHaveTheOldKeysAndArguments() {
        var given = words(new OldAnswers1122("give A stone 3").old(Component.translatable("commands.give.success.single", 3, Component.translatable("chat.square_brackets", "Stone"), Component.literal("A"))));
        assertEquals("commands.give.success", given.getKey());
        assertEquals("chat.square_brackets", words((ITextComponent) given.getFormatArgs()[0]).getKey());
        assertEquals(3, given.getFormatArgs()[1]);
        assertEquals("A", given.getFormatArgs()[2]);
        var killed = words(new OldAnswers1122("kill A").old(Component.translatable("commands.kill.success.single", Component.literal("A"))));
        assertEquals("A", ((ITextComponent) killed.getFormatArgs()[0]).getUnformattedText());
        assertEquals("commands.setblock.success", words(new OldAnswers1122("setblock 1 2 3 stone").old(Component.translatable("commands.setblock.success", 1, 2, 3))).getKey());
        assertArrayEquals(new Object[] {20}, words(new OldAnswers1122("time add 20").old(Component.translatable("commands.time.set", 6020))).getFormatArgs());
        var levels = words(new OldAnswers1122("xp -3L A").old(Component.translatable("commands.experience.add.levels.success.single", -3, "A")));
        assertEquals("commands.xp.success.negative.levels", levels.getKey());
        assertEquals(3, levels.getFormatArgs()[0]);
    }

    @Test
    void anEffectAndAPlaceAreToldInNumbers() {
        var given = words(new OldAnswers1122("effect A speed 30 2").old(Component.translatable("commands.effect.give.success.single", Component.translatable("effect.minecraft.speed"),
                Component.literal("A"), 30)));
        assertEquals("commands.effect.success", given.getKey());
        assertEquals(1, given.getFormatArgs()[1]);
        assertEquals(2, given.getFormatArgs()[2]);
        assertEquals(30, given.getFormatArgs()[4]);
        var moved = words(new OldAnswers1122("tp A 1 64 -2").old(Component.translatable("commands.teleport.success.location.single", Component.literal("A"), "1.500000", "64.000000", "-1.500000")));
        assertEquals("commands.tp.success.coordinates", moved.getKey());
        assertEquals(-1.5, moved.getFormatArgs()[3]);
    }

    /** The old game told how a command is written and nothing more; today a second message shows the place in the line. */
    @Test
    void aWrongLineTellsTheUsage() {
        var answers = new OldAnswers1122("setblock here");
        var usage = words(answers.old(failure(Component.translatable("command.unknown.argument"))));
        assertEquals("commands.generic.usage", usage.getKey());
        assertEquals("commands.setblock.usage", ((TextComponentTranslation) usage.getFormatArgs()[0]).getKey());
        assertNull(answers.old(failure(Component.empty().append("setblock here").append(Component.translatable("command.context.here")))));
    }

    @Test
    void anAnswerWithoutACounterpartStays() {
        assertEquals("anything", new OldAnswers1122("someones command").old(Component.literal("anything")).getUnformattedText());
        assertEquals("some.key", words(new OldAnswers1122("someones command").old(Component.translatable("some.key"))).getKey());
    }

    @Test
    void whatIsCounted() {
        assertEquals(CommandResultStats.Type.AFFECTED_BLOCKS, OldAnswers1122.counted("setblock ~ ~ ~ stone"));
        assertEquals(CommandResultStats.Type.QUERY_RESULT, OldAnswers1122.counted("time query day"));
        assertNull(OldAnswers1122.counted("time set 0"));
    }

    /** The console, a remote console and a command block show what they are told: today's words, not old keys. */
    @Test
    void theGamesOwnSendersReadTodaysWords() throws Exception {
        org.junit.jupiter.api.Assertions.assertTrue(OldAnswers1122.read(CommandBridge1122.sender(new net.minecraft.commands.CommandSourceStack(net.minecraft.commands.CommandSource.NULL,
                net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec2.ZERO, null, 4, "Server", Component.literal("Server"), null, null))));
        org.junit.jupiter.api.Assertions.assertFalse(OldAnswers1122.read(new Object()));
    }

    @Test
    void theRulesOfTheWorld() {
        assertEquals("aRule = 5", new OldAnswers1122("gamerule aRule").old(Component.translatable("commands.gamerule.query", "aRule", "5")).getUnformattedText());
        var none = words(new OldAnswers1122("gamerule aRule 5").old(failure(Component.translatable("command.unknown.argument"))));
        assertEquals("commands.gamerule.norule", none.getKey());
        assertArrayEquals(new Object[] {"aRule"}, none.getFormatArgs());
        assertEquals("commands.generic.boolean.invalid", words(new OldAnswers1122("gamerule aRule maybe").old(failure(Component.translatable("parsing.bool.invalid", "maybe")))).getKey());
    }

    @Test
    void anItemThatTakesNoEnchantment() {
        var not = words(new OldAnswers1122("enchant A 16 1").old(failure(Component.translatable("commands.enchant.failed.incompatible", "Boots"))));
        assertEquals("commands.enchant.cantEnchant", not.getKey());
        assertEquals(0, not.getFormatArgs().length);
        var high = words(new OldAnswers1122("enchant A 16 9").old(failure(Component.translatable("commands.enchant.failed.level", 9, 5))));
        assertEquals("commands.generic.num.tooBig", high.getKey());
        assertArrayEquals(new Object[] {9, 5}, high.getFormatArgs());
    }
}
