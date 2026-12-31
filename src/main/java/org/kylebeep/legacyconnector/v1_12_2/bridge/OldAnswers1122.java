package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.core.commands.OldAnswers;

/** {@link OldAnswers} of 1.12.2. */
final class OldAnswers1122 extends OldAnswers<ITextComponent> {
    private static final Map<String, Old> OWN = new HashMap<>();

    static {
        key(OWN, "fill.toobig", "fill.tooManyBlocks", 1, 0);
        key(OWN, "fill.failed", "fill.failed");
        key(OWN, "fill.success", "fill.success", 0);
        key(OWN, "clone.toobig", "clone.tooManyBlocks", 1, 0);
        key(OWN, "clone.overlap", "clone.noOverlap");
        key(OWN, "clone.failed", "clone.failed");
        key(OWN, "clone.success", "clone.success", 0);
        key(OWN, "clear.test.single", "clear.testing", 1, 0);
        key(OWN, "kill.success.single", "kill.successful", 0);
        key(OWN, "time.query", "time.query", 0);
    }

    private static final Set<String> USAGE = Set.of("setblock", "fill", "clone", "give", "clear", "kill", "tp", "teleport", "time", "weather", "gamemode",
            "gamerule", "difficulty", "enchant", "effect", "summon", "xp", "spawnpoint", "setworldspawn", "playsound");
    private static final Set<String> OUT_OF_WORLD = Set.of("setblock", "fill", "clone", "summon");

    /** The answers of this line, as the mod wrote it. */
    OldAnswers1122(String line) {
        super(line);
    }

    @Override
    protected Map<String, Old> own() {
        return OWN;
    }

    @Override
    protected Set<String> withUsage() {
        return USAGE;
    }

    @Override
    protected Set<String> outOfWorld() {
        return OUT_OF_WORLD;
    }

    @Override
    protected ITextComponent text(String key, boolean failed, Object... arguments) {
        var text = new TextComponentTranslation(key, arguments);
        if (failed) text.getStyle().setColor(TextFormatting.RED);
        return text;
    }

    @Override
    protected ITextComponent asItIs(Component message) {
        return Texts1122.legacy(message);
    }

    /** Players and sounds were names; items, effects and who was killed were texts. */
    @Override
    protected Object argument(String key, Component argument) {
        return argument.getContents() instanceof net.minecraft.network.chat.contents.PlainTextContents && !key.equals("commands.kill.successful") ? argument.getString()
                : Texts1122.legacy(argument);
    }

    @Override
    protected int effect(String word) {
        Potion potion = word.matches("\\d{1,3}") ? Potion.getPotionById(Integer.parseInt(word))
                : Potion.getPotionFromResourceLocation(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(word).toString());
        return potion == null ? -1 : Potion.getIdFromPotion(potion);
    }

    /** What {@code /xp} counts: the levels (of a line in levels) or the points the player has before; null for another line. */
    Integer experience() {
        if (!words[0].equals("xp") || words.length < 2 || !(target() instanceof net.minecraft.world.entity.player.Player player)) return null;
        return words[1].endsWith("l") || words[1].endsWith("L") ? player.experienceLevel : player.totalExperience;
    }

    /** A message of the command handler itself. */
    static ITextComponent failure(String key) {
        var text = new TextComponentTranslation(key);
        text.getStyle().setColor(TextFormatting.RED);
        return text;
    }

    /** What the command's result counts (the statistics of a sender), or null. */
    static CommandResultStats.Type counted(String line) {
        String[] words = line.trim().split(" +");
        return switch (words[0].toLowerCase(Locale.ROOT)) {
            case "setblock", "fill", "clone" -> CommandResultStats.Type.AFFECTED_BLOCKS;
            case "clear", "enchant" -> CommandResultStats.Type.AFFECTED_ITEMS;
            case "gamerule" -> CommandResultStats.Type.QUERY_RESULT;
            case "time" -> words.length > 1 && words[1].equals("query") ? CommandResultStats.Type.QUERY_RESULT : null;
            default -> null;
        };
    }
}
