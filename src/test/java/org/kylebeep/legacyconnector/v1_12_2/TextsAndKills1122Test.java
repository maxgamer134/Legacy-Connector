package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.IScoreCriteria;
import legacyconnector.v1_12_2.net.minecraft.stats.StatBase;
import legacyconnector.v1_12_2.net.minecraft.stats.StatList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentScore;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentSelector;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentUtils;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Texts with scores and selectors are resolved for who sees them; statistics are what an objective can count, kills among them. */
class TextsAndKills1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Somebody who sees nobody and has no server. */
    private static ICommandSender nobody() {
        return (ICommandSender) Proxy.newProxyInstance(ICommandSender.class.getClassLoader(), new Class<?>[] {ICommandSender.class}, (proxy, method, args) ->
                method.getReturnType() == boolean.class ? (Object) false : method.isDefault() && !method.getName().equals("getServer") ? InvocationHandler.invokeDefault(proxy, method, args) : null);
    }

    @Test
    void everyPartOfATextIsResolved() throws CommandException {
        var text = new TextComponentTranslation("some.key", new TextComponentSelector("@e[r=1]"), 4, new TextComponentString("in").appendText(" side"));
        text.getStyle().setColor(TextFormatting.RED);
        text.appendSibling(new TextComponentSelector("@e[r=1]"));
        var out = (TextComponentTranslation) TextComponentUtils.processComponent(nobody(), text, null);
        assertNotSame(text, out);
        assertEquals("some.key", out.getKey());
        assertEquals("", ((TextComponentString) out.getFormatArgs()[0]).getUnformattedText());
        assertEquals(4, out.getFormatArgs()[1]);
        assertEquals("in side", ((TextComponentString) out.getFormatArgs()[2]).getUnformattedText());
        assertEquals(TextFormatting.RED, out.getStyle().getColor());
        assertEquals("", out.getSiblings().get(0).getUnformattedText());
        assertEquals("@e[r=1]", ((TextComponentSelector) text.getFormatArgs()[0]).getSelector(), "the text itself stays");
    }

    @Test
    void aScoreIsOfOneName() throws CommandException {
        var score = (TextComponentScore) TextComponentUtils.processComponent(nobody(), new TextComponentScore("Alex", "kills"), null);
        assertEquals("Alex", score.getName());
        assertEquals("kills", score.getObjective());
        assertThrows(CommandException.class, () -> TextComponentUtils.processComponent(nobody(), new TextComponentScore("@e[r=1]", "kills"), null));
    }

    /** 1.12.2 sent the value with the text (ITextComponent.Serializer writes and reads "value"); a client has no scores to look one up in. */
    @Test
    void aResolvedScoreIsShownWithItsNumber() {
        var score = new TextComponentScore("Alex", "kills");
        assertTrue(score.mcc$modern().getContents() instanceof net.minecraft.network.chat.contents.ScoreContents, "not resolved yet: the game looks it up");
        score.setValue("3");
        score.getStyle().setColor(TextFormatting.RED);
        var text = new TextComponentString("Points: ").appendSibling(score.appendText(" by Alex")).mcc$modern();
        assertEquals("Points: 3 by Alex", text.getString());
        assertEquals(net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED), text.getSiblings().get(0).getStyle().getColor());
    }

    @Test
    void anObjectiveCountsAStatistic() {
        IScoreCriteria jumps = StatList.JUMP.getCriteria();
        assertEquals("stat.jump", jumps.getName());
        assertSame(jumps, IScoreCriteria.INSTANCES.get("stat.jump"));
        assertSame(Stats.CUSTOM.get(Stats.JUMP), jumps.mcc$modern());
        assertSame(jumps, IScoreCriteria.mcc$of(jumps.mcc$modern()));
        assertSame(ObjectiveCriteria.DUMMY, new StatBase("stat.ofAMod", new TextComponentString("Of a mod")).getCriteria().mcc$modern());
    }

    @Test
    void killsAreCountedByTheGame() {
        var pigman = new ResourceLocation("minecraft", "zombie_pigman");
        var kills = StatList.mcc$kills(pigman, "PigZombie", false);
        assertEquals("stat.killEntity.PigZombie", kills.statId);
        assertSame(Stats.ENTITY_KILLED.get(EntityType.ZOMBIFIED_PIGLIN), kills.mcc$modern());
        assertSame(Stats.ENTITY_KILLED_BY.get(EntityType.ZOMBIFIED_PIGLIN), StatList.mcc$kills(pigman, "PigZombie", true).mcc$modern());
    }
}
