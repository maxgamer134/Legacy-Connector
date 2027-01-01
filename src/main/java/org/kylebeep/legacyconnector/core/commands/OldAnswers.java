package org.kylebeep.legacyconnector.core.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * What the game's commands answer, in the words of an old version: a mod that runs a command as a sender of its own reads the message's key and arguments.
 * An answer that has no counterpart, or whose arguments the game does not tell any more, stays as it is.
 *
 * @param <T> the version's text class
 */
public abstract class OldAnswers<T> {
    /** The old key and which of today's arguments it had, in its order. */
    public record Old(String key, int... arguments) {}

    private static final Map<String, Old> COMMON = new HashMap<>();

    private static void common(String now, String old, int... arguments) {
        key(COMMON, now, old, arguments);
    }

    /** Today's key and the old one, both without {@code commands.}, and which of today's arguments the old one had. */
    protected static void key(Map<String, Old> keys, String now, String old, int... arguments) {
        keys.put("commands." + now, new Old("commands." + old, arguments));
    }

    // setblock, summon and setworldspawn told no position (or no angle): the words of the same key today have a place for it, so it is given too
    static {
        common("setblock.failed", "setblock.noChange");
        common("setblock.success", "setblock.success", 0, 1, 2);
        common("give.success.single", "give.success", 1, 0, 2);
        common("clear.success.single", "clear.success", 1, 0);
        common("clear.failed.single", "clear.failure", 0);
        common("teleport.success.entity.single", "tp.success", 0, 1);
        common("teleport.success.location.single", "tp.success.coordinates", 0, 1, 2, 3);
        common("time.set", "time.set", 0);
        common("weather.set.clear", "weather.clear");
        common("weather.set.rain", "weather.rain");
        common("weather.set.thunder", "weather.thunder");
        common("gamerule.set", "gamerule.success", 0, 1);
        common("enchant.failed.entity", "enchant.cantEnchant");
        common("enchant.failed.itemless", "enchant.noItem");
        common("enchant.failed.incompatible", "enchant.cantEnchant");
        common("enchant.failed.level", "generic.num.tooBig", 0, 1);
        common("enchant.success.single", "enchant.success");
        common("effect.give.success.single", "effect.success", 0, 1, 2);
        common("effect.clear.everything.success.single", "effect.success.removed.all", 0);
        common("effect.clear.specific.success.single", "effect.success.removed", 0, 1);
        common("summon.success", "summon.success", 0);
        common("summon.failed", "summon.failed");
        common("summon.failed.uuid", "summon.failed");
        common("summon.invalidPosition", "summon.outOfWorld");
        common("experience.add.points.success.single", "xp.success", 0, 1);
        common("experience.add.levels.success.single", "xp.success.levels", 0, 1);
        common("spawnpoint.success.single", "spawnpoint.success", 5, 0, 1, 2);
        common("setworldspawn.success", "setworldspawn.success", 0, 1, 2, 3);
        common("playsound.success.single", "playsound.success", 0, 1);
    }

    /** The words of the line as the mod wrote it; the first is the command's name. */
    protected final String[] words;
    /** The last answer was told in the old words, so what the game adds to it (where in the line the fault is) is not told. */
    private boolean told;
    /** The line as the game runs it: today's messages leave out what the old ones named. */
    private CommandDispatcher<CommandSourceStack> dispatcher;
    private CommandSourceStack source;
    private String now;

    protected OldAnswers(String line) {
        words = line.trim().split(" +");
        words[0] = words[0].toLowerCase(Locale.ROOT);
        if (words[0].startsWith("minecraft:")) words[0] = words[0].substring("minecraft:".length());
    }

    /** The game is about to run {@code line} for {@code source}. */
    public final void runs(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source, String line) {
        this.dispatcher = dispatcher;
        this.source = source;
        now = line;
    }

    /** What the game read as the argument {@code name} of the line; null when it has none of this kind. */
    private <A> A read(String name, Class<A> type) {
        if (dispatcher == null) return null;
        for (var part = dispatcher.parse(now, source).getContext(); part != null; part = part.getChild()) {
            var argument = part.getArguments().get(name);
            if (argument != null && type.isInstance(argument.getResult())) return type.cast(argument.getResult());
        }
        return null;
    }

    /** Whom the line is about; null when that is nobody, or not known. */
    protected final Entity target() {
        EntitySelector who = read("targets", EntitySelector.class);
        if (who == null) who = read("target", EntitySelector.class);
        try {
            var found = who == null ? null : who.findEntities(source);
            return found == null || found.isEmpty() ? null : found.get(0);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            return null;
        }
    }

    /** The name of an enchantment with its level. */
    protected String enchantment(Holder<Enchantment> enchantment, int level) {
        return Enchantment.getFullname(enchantment, level).getString();
    }

    /** The old command asked in this order: an item, one that takes the enchantment, the level, the enchantments it has. Null when the line does not tell. */
    @SuppressWarnings("unchecked")
    private T enchanting(boolean failed, boolean levelIsFine) {
        if (!(target() instanceof LivingEntity target)) return null;
        var stack = target.getMainHandItem();
        Holder<Enchantment> wanted = read("enchantment", Holder.class);
        if (wanted == null) return null;
        if (stack.isEmpty()) return text("commands.enchant.noItem", failed);
        if (!stack.supportsEnchantment(wanted)) return text("commands.enchant.cantEnchant", failed);
        if (!levelIsFine) return null;
        Integer level = read("level", Integer.class);
        for (var has : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
            if (!Enchantment.areCompatible(wanted, has.getKey()))
                return text("commands.enchant.cantCombine", failed, enchantment(wanted, level == null ? 1 : level), enchantment(has.getKey(), has.getIntValue()));
        }
        return null;
    }

    /** The keys only this version had. */
    protected abstract Map<String, Old> own();

    /** The version's commands with a usage line of the name {@code commands.<command>.usage}. */
    protected abstract Set<String> withUsage();

    /** The version's commands that say {@code commands.<command>.outOfWorld}. */
    protected abstract Set<String> outOfWorld();

    /** A translated text; the arguments are as {@link #argument} gave them. */
    protected abstract T text(String key, boolean failed, Object... arguments);

    /** Today's text as one of the version. */
    protected abstract T asItIs(Component message);

    /** An argument of the message {@code key} (the old one) as the version had it. */
    protected abstract Object argument(String key, Component argument);

    /** The number of the effect a line names, or -1. */
    protected abstract int effect(String word);

    /** Whether a sender is the game's own (a player, a command block, the console): people read there, in the words of their language, and get today's message. */
    public static boolean read(Object sender) {
        return sender instanceof GamesSender || sender.getClass().getName().startsWith("legacyconnector.");
    }

    /** The message in the old words; null for one the old game did not tell. */
    public final T old(Component message) {
        // a failure is an empty red text with the message in it
        boolean failed = message.getContents() == PlainTextContents.EMPTY && message.getSiblings().size() == 1
                && message.getStyle().getColor() != null && message.getStyle().getColor().getValue() == net.minecraft.ChatFormatting.RED.getColor();
        Component said = failed ? message.getSiblings().get(0) : message;
        if (failed && told && pointsAtTheLine(said)) return null;
        T old = said.getContents() instanceof TranslatableContents words ? old(words, failed) : null;
        told = old != null;
        return old == null ? asItIs(message) : old;
    }

    private static boolean pointsAtTheLine(Component said) {
        for (Component part : said.getSiblings()) if (part.getContents() instanceof TranslatableContents t && t.getKey().equals("command.context.here")) return true;
        return false;
    }

    private T old(TranslatableContents said, boolean failed) {
        String key = said.getKey();
        Object[] now = said.getArgs();
        if (words[0].equals("gamerule")) {
            if (key.equals("commands.gamerule.query") && now.length == 2) return asItIs(Component.literal(now[0] + " = " + now[1]));
            if (key.equals("command.unknown.argument") && (words.length == 2 || words.length == 3)) return text("commands.gamerule.norule", failed, words[1]);
            if (key.equals("parsing.bool.invalid") && words.length > 2) return text("commands.generic.boolean.invalid", failed, words[2]);
        }
        if (key.startsWith("command.unknown.") || key.startsWith("command.expected.") || key.startsWith("parsing."))
            return withUsage().contains(words[0]) ? text("commands.generic.usage", failed, text("commands." + words[0] + ".usage", false)) : null;
        if (key.equals("argument.pos.unloaded") || key.equals("argument.pos.outofworld"))
            return outOfWorld().contains(words[0]) ? text("commands." + words[0] + ".outOfWorld", failed) : null;
        if (key.equals("commands.time.set") && words.length > 2 && words[1].equals("add") && words[2].matches("\\d{1,9}"))
            return text("commands.time.added", failed, Integer.valueOf(words[2]));
        if (key.equals("commands.effect.clear.everything.failed") && words.length > 1) {
            Entity target = target();
            return text("commands.effect.failure.notActive.all", failed, target == null ? words[1] : target.getName().getString());
        }
        if (key.equals("commands.effect.clear.specific.failed")) {
            Entity target = target();
            return target != null && read("effect", Holder.class) instanceof Holder<?> effect && effect.value() instanceof MobEffect kind
                    ? text("commands.effect.failure.notActive", failed, argument("commands.effect.failure.notActive", kind.getDisplayName()), target.getName().getString()) : null;
        }
        if (key.equals("commands.enchant.failed.incompatible") || key.equals("commands.enchant.failed.level")) {
            T old = enchanting(failed, key.endsWith(".incompatible"));
            if (old != null) return old;
        }
        if (words[0].equals("toggledownfall") && key.startsWith("commands.weather.set.")) return text("commands.downfall.success", failed);
        Old old = own().containsKey(key) ? own().get(key) : COMMON.get(key);
        if (old == null) return null;
        String name = old.key;
        Object[] arguments = new Object[old.arguments.length];
        for (int i = 0; i < arguments.length; i++) {
            if (old.arguments[i] >= now.length) return null;
            Object argument = now[old.arguments[i]];
            arguments[i] = argument instanceof Component text ? argument(name, text) : argument;
        }
        switch (name) {
            case "commands.tp.success.coordinates" -> {
                if (words[0].equals("teleport")) name = "commands.teleport.success.coordinates";
                for (int i = 1; i < arguments.length; i++) if (arguments[i] instanceof String number && number.matches("-?\\d+(\\.\\d+)?")) arguments[i] = Double.valueOf(number);
            }
            case "commands.xp.success.levels" -> {
                if (arguments[0] instanceof Integer levels && levels < 0) {
                    name = "commands.xp.success.negative.levels";
                    arguments[0] = -levels;
                }
            }
            case "commands.effect.success" -> { // /effect <player> <effect> [seconds] [amplifier]
                int id = words.length > 2 ? effect(words[2]) : -1;
                if (id < 0) return null;
                int amplifier = words.length > 4 && words[4].matches("\\d{1,3}") ? Integer.parseInt(words[4]) : 0;
                arguments = new Object[] {arguments[0], id, amplifier, arguments[1], arguments[2]};
            }
            default -> {}
        }
        return text(name, failed, arguments);
    }
}
