package org.kylebeep.legacyconnector.core.commands;

import java.util.Locale;
import java.util.Set;

/**
 * A command line as mods up to 1.12.2 wrote it into their code and data, in the words of the present game: entity names and data tags of {@code summon},
 * damage and data tags of {@code give}, metadata of {@code setblock} and {@code fill}, numbers of effects and game modes, the old {@code execute},
 * selectors. What it cannot tell stays as it is, so a line that is already in the present form passes. Only for lines a mod runs through the old API:
 * what a player types belongs to the game's own parser.
 */
public final class OldCommandLine {
    /** What only the version's own registries can say. Null: the text stays. */
    public interface Names {
        /** Id and data ({@code "minecraft:tnt {fuse:80s}"}) of an old entity name and its data tag ("" for none). */
        String entity(String name, String tag);

        /** The present id of an old entity name. */
        String entityType(String name);

        /** An item as commands write it, its components included. */
        String item(String name, int damage, String tag);

        /** The id alone of the item with that damage. */
        String itemType(String name, int damage);

        /** A block with its state and data. {@code data}: metadata, {@code property=value,...} or "" for none. */
        String block(String name, String data, String tag);

        /** A data tag for a block that is there already, as the game's parser reads it. */
        default String data(String tag) {
            return tag;
        }

        /** An effect's id, from its number or name. */
        String effect(String name);

        /** An enchantment's id, from its number. */
        default String enchantment(int id) {
            return null;
        }
    }

    private static final Set<String> SETBLOCK_MODES = Set.of("replace", "keep", "destroy");
    private static final Set<String> FILL_MODES = Set.of("replace", "keep", "destroy", "hollow", "outline");
    private static final Set<String> EXECUTE_NOW = Set.of("align", "anchored", "as", "at", "facing", "if", "in", "on", "positioned", "rotated", "run", "store", "summon", "unless");

    private static final Set<String> GAMES = Set.of("summon", "give", "setblock", "blockdata", "fill", "effect", "clear", "xp", "gamemode", "defaultgamemode", "difficulty", "weather",
            "scoreboard", "execute", "enchant", "locate", "replaceitem", "kill", "tp", "teleport", "tell", "tellraw", "title", "playsound", "stopsound", "particle", "spawnpoint");

    private OldCommandLine() {}

    /**
     * The command (without its slash) to send for a chat line that came from a mod's code. A mod's own chat screen sends what the player typed the same
     * way, so a line the server's command tree takes as it is ({@code present}) is never touched, though {@code clear Bob stone 5} once meant something else.
     */
    public static String sent(String line, java.util.function.Predicate<String> present, java.util.function.UnaryOperator<String> translate) {
        String command = line.substring(1);
        return !isGames(line) || present.test(command) ? command : translate.apply(line);
    }

    /** The command of a text that runs it when clicked: the player's game sends it as it is, so it has the present form already. */
    public static String clicked(String line, java.util.function.UnaryOperator<String> translate) {
        if (!isGames(line)) return line;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return "/" + sent(line, command -> server != null && NativeCommands.understands(server.getCommands().getDispatcher(), server.createCommandSourceStack(), command), translate);
    }

    /** Whether a line with a slash is for one of the game's commands {@link #translate} knows; a mod's own takes its words as they are. */
    public static boolean isGames(String line) {
        return line.startsWith("/") && GAMES.contains(line.substring(1).split(" ", 2)[0]);
    }

    /** The line without a leading slash, in the present form. */
    public static String translate(String line, Names names) {
        String text = line.strip();
        if (text.startsWith("/")) text = text.substring(1);
        try {
            return new Line(text, names).translate();
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands").debug("The command '{}' stays as the mod wrote it", text, e);
            return text;
        }
    }

    /** The name of a game mode given as a number, a letter or a name; null for anything else. */
    public static String gameMode(String mode) {
        return switch (mode.toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival" -> "survival";
            case "1", "c", "creative" -> "creative";
            case "2", "a", "adventure" -> "adventure";
            case "3", "sp", "spectator" -> "spectator";
            default -> null;
        };
    }

    private static final class Line {
        private final String text;
        private final String[] words;
        private final int[] starts;
        private final Names names;

        Line(String text, Names names) {
            this.text = text;
            this.names = names;
            this.words = text.split(" +");
            this.starts = new int[words.length];
            for (int i = 0, at = 0; i < words.length; i++) {
                starts[i] = text.indexOf(words[i], at);
                at = starts[i] + words[i].length();
            }
        }

        /** The word at that place, "" after the last. */
        String word(int i) {
            return i < words.length ? words[i] : "";
        }

        /** The text from that word on, as it was written. */
        String rest(int i) {
            return i < words.length ? text.substring(starts[i]) : "";
        }

        String target(int i) {
            return OldSelectors.token(word(i), this::type);
        }

        private String type(String old) {
            String now = names.entityType(old);
            return now == null ? old : now;
        }

        private static String or(String made, String old) {
            return made == null ? old : made;
        }

        private static String join(String... parts) {
            StringBuilder out = new StringBuilder();
            for (String p : parts) if (!p.isEmpty()) out.append(out.isEmpty() ? "" : " ").append(p);
            return out.toString();
        }

        /** The line with only its selectors changed, up to the first word that opens data or text in brackets. */
        private String selectors() {
            StringBuilder out = new StringBuilder();
            int from = 0;
            for (int i = 1; i < words.length && !words[i].startsWith("{") && !words[i].startsWith("["); i++) {
                String now = target(i);
                if (now.equals(words[i])) continue;
                out.append(text, from, starts[i]).append(now);
                from = starts[i] + words[i].length();
            }
            return out.append(text, from, text.length()).toString();
        }

        String translate() {
            String made = words.length < 2 ? null : switch (words[0]) {
                case "summon" -> summon();
                case "give" -> give();
                case "setblock" -> setblock();
                case "blockdata" -> words.length < 5 ? null : join("data merge block", word(1), word(2), word(3), names.data(rest(4)));
                case "fill" -> fill();
                case "effect" -> effect();
                case "clear" -> clear();
                case "xp" -> experience();
                case "gamemode", "defaultgamemode" -> gameMode(word(1)) == null ? null : join(words[0], gameMode(word(1)), target(2));
                case "difficulty" -> difficulty();
                case "weather" -> number(word(2)) ? join("weather", word(1), word(2) + "s") : null; // seconds then, ticks now
                case "scoreboard" -> objective();
                case "execute" -> execute();
                case "enchant" -> number(word(2)) ? join("enchant", target(1), or(names.enchantment(Integer.parseInt(word(2))), word(2)), rest(3)) : null;
                case "locate" -> words.length == 2 ? join("locate structure", structure(word(1))) : null;
                case "replaceitem" -> replaceItem();
                default -> null;
            };
            return made == null ? selectors() : made;
        }

        private static boolean number(String word) {
            return word.matches("-?\\d{1,9}");
        }

        private String summon() {
            String made = names.entity(word(1), rest(5));
            if (made == null) return null;
            int space = made.indexOf(' ');
            String id = space < 0 ? made : made.substring(0, space), tag = space < 0 ? "" : made.substring(space + 1);
            if (words.length < 5) return tag.isEmpty() || words.length > 2 ? join("summon", id, rest(2)) : join("summon", id, "~ ~ ~", tag);
            return join("summon", id, word(2), word(3), word(4), tag);
        }

        private String give() {
            String item = word(2);
            if (item.isEmpty() || item.indexOf('[') >= 0 || item.indexOf('{') >= 0) return null;
            int damage = number(word(4)) ? Integer.parseInt(word(4)) : 0;
            return join("give", target(1), or(names.item(item, damage, rest(5)), item), word(3));
        }

        private String clear() {
            String item = word(2);
            if (item.isEmpty() || item.startsWith("#") || item.indexOf('[') >= 0) return null;
            int damage = number(word(3)) ? Integer.parseInt(word(3)) : -1;
            boolean old = words.length > 4;
            // "clear player item count" is the present form, "clear player item damage" the old one: this line is old
            String count = old && number(word(4)) && Integer.parseInt(word(4)) >= 0 ? word(4) : "";
            return join("clear", target(1), or(names.itemType(item, damage), item), count);
        }

        private boolean present(String block) {
            return block.isEmpty() || block.indexOf('[') >= 0 || block.indexOf('{') >= 0;
        }

        private String setblock() {
            if (present(word(4))) return null;
            boolean noData = SETBLOCK_MODES.contains(word(5));
            int mode = noData ? 5 : 6;
            String block = names.block(word(4), noData ? "" : word(5), rest(mode + 1));
            return block == null ? null : join("setblock", word(1), word(2), word(3), block, word(mode));
        }

        private String fill() {
            if (present(word(7))) return null;
            boolean noData = FILL_MODES.contains(word(8));
            int mode = noData ? 8 : 9;
            boolean filter = word(mode).equals("replace") && !word(mode + 1).isEmpty() && !word(mode + 1).startsWith("{");
            String block = names.block(word(7), noData ? "" : word(8), filter ? "" : rest(mode + 1));
            if (block == null) return null;
            String out = join("fill", word(1), word(2), word(3), word(4), word(5), word(6), block, word(mode));
            return filter ? join(out, filter(word(mode + 1), word(mode + 2))) : out;
        }

        /** A block to look for: without data every state of it. */
        private String filter(String block, String data) {
            if (present(block) || block.startsWith("#")) return block;
            boolean any = data.isEmpty() || data.equals("*") || data.startsWith("-");
            String made = or(names.block(block, any ? "" : data, ""), block);
            return any && made.indexOf('[') >= 0 ? made.substring(0, made.indexOf('[')) : made;
        }

        private String effect() {
            if (word(1).equals("give") || word(1).equals("clear") && words.length > 2 && !word(2).equals("clear")) return null;
            if (word(2).isEmpty()) return null;
            if (word(2).equals("clear")) return join("effect clear", target(1));
            String id = or(names.effect(word(2)), word(2));
            if (word(3).equals("0")) return join("effect clear", target(1), id);
            return join("effect give", target(1), id, rest(3));
        }

        private String experience() {
            if (!word(1).matches("-?\\d{1,9}[lL]?")) return null;
            boolean levels = !number(word(1));
            String amount = levels ? word(1).substring(0, word(1).length() - 1) : word(1);
            return join("experience add", word(2).isEmpty() ? "@s" : target(2), amount, levels ? "levels" : "points");
        }

        private String difficulty() {
            String name = switch (word(1).toLowerCase(Locale.ROOT)) {
                case "0", "p" -> "peaceful";
                case "1", "e" -> "easy";
                case "2", "n" -> "normal";
                case "3", "h" -> "hard";
                default -> null;
            };
            return name == null ? null : join("difficulty", name);
        }

        /** {@code replaceitem block <x> <y> <z>|entity <who> <slot> <item> [count] [damage] [tag]}. */
        private String replaceItem() {
            boolean block = word(1).equals("block");
            int slot = block ? 5 : 3;
            if (!block && !word(1).equals("entity") || word(slot + 1).isEmpty()) return null;
            String item = word(slot + 1), where = word(slot).startsWith("slot.") ? word(slot).substring(5) : word(slot);
            int damage = number(word(slot + 3)) ? Integer.parseInt(word(slot + 3)) : 0;
            if (item.indexOf('[') < 0 && item.indexOf('{') < 0) item = or(names.item(item, damage, rest(slot + 4)), item);
            return join("item replace", block ? join("block", word(2), word(3), word(4)) : join("entity", target(2)),
                    where.equals("weapon") ? "weapon.mainhand" : where, "with", item, word(slot + 2));
        }

        private static String structure(String name) {
            String lower = name.toLowerCase(Locale.ROOT);
            return switch (lower) {
                case "village" -> "#minecraft:village";
                case "mineshaft" -> "#minecraft:mineshaft";
                case "temple" -> "#minecraft:ruined_portal";
                case "monument" -> "minecraft:ocean_monument";
                case "endcity" -> "minecraft:end_city";
                default -> name.contains(":") || name.startsWith("#") ? name : "minecraft:" + lower;
            };
        }

        /** The display name of an objective was plain text. */
        private String objective() {
            String shown = rest(5);
            if (!word(1).equals("objectives") || !word(2).equals("add") || shown.isEmpty() || shown.startsWith("{") || shown.startsWith("[") || shown.startsWith("\"")) return null;
            return join("scoreboard objectives add", word(3), word(4), "\"" + shown.replace("\\", "\\\\").replace("\"", "\\\"") + "\"");
        }

        /** {@code execute <who> <x> <y> <z> [detect <x> <y> <z> <block> <data>] <command>}. */
        private String execute() {
            if (EXECUTE_NOW.contains(word(1)) || words.length < 6) return null;
            boolean detect = word(5).equals("detect");
            int command = detect ? 11 : 5;
            if (rest(command).isEmpty()) return null;
            String at = join(word(2), word(3), word(4));
            String out = join("execute as", target(1), "at @s", at.equals("~ ~ ~") ? "" : "positioned " + at);
            if (detect) out = join(out, "if block", word(6), word(7), word(8), filter(word(9), word(10)));
            return join(out, "run", OldCommandLine.translate(rest(command), names));
        }
    }
}
