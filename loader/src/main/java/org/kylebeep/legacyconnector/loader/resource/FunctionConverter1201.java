package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts the 1.20.1 command dialect used by datapack functions and Palladium
 * command properties to the 1.21.1 command dialect. Rewrites are deliberately
 * limited to syntax proven in inspected legacy resources; unknown SNBT shapes
 * are left intact for diagnostics rather than guessed at.
 */
public final class FunctionConverter1201 {
    private static final Pattern LEGACY_PARTICLE =
            Pattern.compile("\\bparticle\\s+(minecraft:dust|dust|(?:minecraft:)?block|(?:minecraft:)?item)(?=\\s)");
    private static final Pattern EMPTY_STACK =
            Pattern.compile("\\{id:[\\\"']?([a-zA-Z0-9_./:-]+)[\\\"']?,Count:0(?:b)?\\}");
    private static final Pattern STACK_WITH_CUSTOM_MODEL_DATA =
            Pattern.compile("\\{id:[\\\"']?([a-zA-Z0-9_./:-]+)[\\\"']?,Count:(\\d+)(?:[bBsSlL])?,tag:\\{CustomModelData:(\\d+)(?:[bBsSlL])?\\}\\}");
    private static final Pattern LEGACY_ITEM_STACK =
            Pattern.compile("\\{id:[\\\"']?([a-zA-Z0-9_./:-]+)[\\\"']?,Count:(\\d+)(?:[bBsSlL])?\\}");
    private static final Pattern ATTRIBUTE_ENTRY =
            Pattern.compile("Attributes:\\[\\{Name:([^,]+),Base:([^}]+)\\}\\]");
    private static final Pattern ENCHANTED_ITEM =
            Pattern.compile("([a-zA-Z0-9_./:-]+)\\{Enchantments:\\[\\{lvl:(\\d+),id:([a-zA-Z0-9_./:-]+)\\}\\]\\}");

    private FunctionConverter1201() {}

    public static final class Stats {
        public int changedFiles;
        public int rewrittenCommands;
        public int droppedIncompleteCommands;
        public final Map<String, Integer> categories = new LinkedHashMap<>();
        void hit(String category) { categories.merge(category, 1, Integer::sum); }
    }

    /** Converts every .mcfunction resource, preserving path and line endings. */
    public static Map<String, byte[]> convertAll(Map<String, byte[]> entries, Stats stats) {
        Map<String, byte[]> out = new LinkedHashMap<>(entries);
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!entry.getKey().endsWith(".mcfunction")) continue;
            String source = new String(entry.getValue(), StandardCharsets.UTF_8);
            String separator = source.contains("\r\n") ? "\r\n" : "\n";
            String[] lines = source.split("\\r?\\n", -1);
            StringBuilder migrated = new StringBuilder(source.length() + 128);
            int rewritten = 0;
            for (int i = 0; i < lines.length; i++) {
                String next;
                if (isOrphanedEarthSpikesSelector(entry.getKey(), lines[i])) {
                    next = "# Legacy Connector: omitted an incomplete, actionless EarthSpikes execute selector.";
                    stats.droppedIncompleteCommands++;
                    stats.hit("incomplete_command_dropped");
                } else {
                    next = convertCommand(lines[i]);
                }
                if (!next.equals(lines[i])) rewritten++;
                migrated.append(next);
                if (i + 1 < lines.length) migrated.append(separator);
            }
            String result = migrated.toString();
            if (!result.equals(source)) {
                out.put(entry.getKey(), result.getBytes(StandardCharsets.UTF_8));
                stats.changedFiles++;
                stats.rewrittenCommands += rewritten;
                stats.hit("command_lines");
            }
        }
        return out;
    }

    /** Translate inspected particle option forms and item/entity NBT fields. */
    private static boolean isOrphanedEarthSpikesSelector(String path, String line) {
        return path.endsWith("afomni/function/aliens/vax/earth_spikes.mcfunction")
                && line.trim().equals(
                        "execute as @e[type=armor_stand, tag=earth_spike, scores={afomni.EarthSpikes=..90}]");
    }

    public static String convertCommand(String command) {
        if (command == null || command.isEmpty()) return command;
        String result = command.replaceAll("(?<![a-zA-Z0-9_./-])minecraft:grass(?![a-zA-Z0-9_./-])", "minecraft:short_grass");
        try {
            result = convertParticle(result);
        } catch (IllegalStateException malformed) {
            // a command the old game could not run either: it stays, and the function with it is refused as it was
        }
        result = convertParticleOptions(result);
        result = convertModifiers(result);
        result = convertCommandNames(result);
        result = convertTaggedStacks(result);
        result = convertItemStacks(result);
        result = convertEntityNbt(result);
        result = convertEnchantedItemArgument(result);
        result = convertItemArgumentNbt(result);
        return result;
    }

    /** An item argument with NBT where a command takes an item ({@code give <target> <item>{...}}, {@code ... with <item>{...}}, {@code clear <target> <item>{...}}). */
    private static final Pattern ITEM_ARGUMENT_NBT = Pattern.compile("\\b(give\\s+\\S+\\s+|\\bwith\\s+|clear\\s+\\S+\\s+|mine\\s+\\S+\\s+\\S+\\s+\\S+\\s+)(#?[a-z0-9_.-]+:[a-z0-9_./-]+|#?[a-z0-9_./-]+)\\{");

    /**
     * 1.20.1 item arguments carried NBT ({@code aether:zanite_pickaxe{Unbreakable:1}}); 1.21.1's take components ({@code [minecraft:unbreakable={}]}). The
     * NBT goes through the same mapping as recipe results; the mod's own keys become {@code minecraft:custom_data}. One that cannot be mapped is left.
     */
    static String convertItemArgumentNbt(String command) {
        Matcher m = ITEM_ARGUMENT_NBT.matcher(command);
        StringBuilder out = new StringBuilder();
        int from = 0;
        while (m.find(from)) {
            int open = m.end() - 1;
            int close = matchingBrace(command, open);
            if (close < 0) break;
            String id = resourceId(m.group(2));
            String converted = null;
            try {
                boolean test = m.group(1).startsWith("clear"); // it tests stacks, it makes none
                boolean tagged = m.group(2).startsWith("#");
                JsonObject components = tagged && !test ? null : ItemComponents1201.toComponents(tagged ? null : id, Snbt1201.parseCompound(command.substring(open, close + 1)));
                // a tag names no item, so only the keys that are the mod's own can be asked for
                if (components != null && tagged && !(components.size() == 1 && components.has("minecraft:custom_data"))) components = null;
                if (components != null && !test) ItemComponents1201.mark(components);
                if (components != null) converted = (tagged ? m.group(2) : id) + componentList(components);
                // 1.20.1 removed stacks whose tag held these keys among others; "=" would ask for a stack whose data is nothing else
                if (converted != null && test) converted = converted.replace("minecraft:custom_data=", "minecraft:custom_data~");
            } catch (RuntimeException e) {
                converted = null;
            }
            out.append(command, from, m.start(2));
            out.append(converted != null ? converted : command.substring(m.start(2), close + 1));
            from = close + 1;
        }
        out.append(command.substring(from));
        return out.toString();
    }

    private static final Pattern TAGGED_STACK =
            Pattern.compile("\\{id:[\"']?([a-zA-Z0-9_./:-]+)[\"']?,(?:Count:(\\d+)[bBsSlL]?,)?tag:(?=\\{)");
    private static final Pattern COUNT_AFTER = Pattern.compile("(?:,Count:(\\d+)[bBsSlL]?)?\\}");

    /** A stack with a tag in entity or block data ({@code {id:x,Count:1b,tag:{...}}}): its tag becomes components as an item argument's does. */
    private static String convertTaggedStacks(String command) {
        Matcher m = TAGGED_STACK.matcher(command);
        StringBuilder out = new StringBuilder();
        int from = 0;
        while (m.find(from)) {
            int close = matchingBrace(command, m.end());
            if (close < 0) break;
            Matcher end = COUNT_AFTER.matcher(command).region(close + 1, command.length());
            String now = null;
            if (end.lookingAt()) {
                try {
                    String id = resourceId(m.group(1)), count = m.group(2) != null ? m.group(2) : end.group(1); // a selector's nbt may name none
                    JsonObject components = ItemComponents1201.toComponents(id, Snbt1201.parseCompound(command.substring(m.end(), close + 1)));
                    if (components != null) now = "{id:\"" + id + "\"" + (count == null ? "" : ",count:" + count) + ",components:" + componentMap(components) + "}";
                } catch (RuntimeException e) {
                    now = null; // as it was: the fields the other steps know
                }
            }
            int next = now == null ? m.end() : end.end();
            out.append(command, from, m.start()).append(now == null ? command.substring(m.start(), next) : now);
            from = next;
        }
        return out.append(command.substring(from)).toString();
    }

    private static String componentMap(JsonObject components) {
        StringBuilder b = new StringBuilder("{");
        for (var e : components.entrySet()) {
            if (b.length() > 1) b.append(',');
            b.append(quote(e.getKey())).append(':').append(componentValue(e));
        }
        return b.append('}').toString();
    }

    private static String componentValue(Map.Entry<String, JsonElement> e) {
        return e.getKey().equals("minecraft:custom_data") && e.getValue().isJsonPrimitive() ? e.getValue().getAsString() : snbt(e.getValue());
    }

    private static int matchingBrace(String s, int open) {
        int depth = 0;
        boolean quoted = false;
        char quote = 0;
        for (int i = open; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quoted) {
                if (c == '\\') i++;
                else if (c == quote) quoted = false;
            } else if (c == '"' || c == '\'') {
                quoted = true;
                quote = c;
            } else if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    /** {@code [k=v,...]} of an item argument; values are SNBT ({@code custom_data} is SNBT already). */
    private static String componentList(JsonObject components) {
        StringBuilder b = new StringBuilder("[");
        for (var e : components.entrySet()) {
            if (b.length() > 1) b.append(',');
            b.append(e.getKey()).append('=').append(componentValue(e));
        }
        return b.append(']').toString();
    }

    private static String snbt(JsonElement e) {
        if (e == null || e.isJsonNull()) return "{}";
        if (e.isJsonObject()) {
            StringBuilder b = new StringBuilder("{");
            for (var en : e.getAsJsonObject().entrySet()) {
                if (b.length() > 1) b.append(',');
                b.append(quote(en.getKey())).append(':').append(snbt(en.getValue()));
            }
            return b.append('}').toString();
        }
        if (e.isJsonArray()) {
            StringBuilder b = new StringBuilder("[");
            for (JsonElement x : e.getAsJsonArray()) {
                if (b.length() > 1) b.append(',');
                b.append(snbt(x));
            }
            return b.append(']').toString();
        }
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (p.isString()) return quote(p.getAsString());
        return p.getAsString();
    }

    private static String quote(String s) {
        return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static String convertParticle(String command) {
        Matcher match = LEGACY_PARTICLE.matcher(command);
        if (!match.find()) return command;
        String kind = match.group(1);
        String[] args = command.substring(match.end()).trim().split("\\s+");
        if (args.length == 1 && args[0].isEmpty()) {
            throw new IllegalStateException("Incomplete legacy particle command: " + command);
        }

        String modernType;
        int consumed;
        // the position and the delta/speed/count part after the particle are optional ("particle dust 1 0 0 1 ^ ^ ^1" is complete): only the particle's
        // own options are required
        if (kind.equals("minecraft:dust") || kind.equals("dust")) {
            if (args.length < 4) throw new IllegalStateException("Incomplete legacy dust particle command: " + command);
            // 1.21's particle option is SNBT with a homogeneous numeric list. Legacy
            // Brigadier float arguments may be written as integers (for example "1"),
            // but SNBT would decode those as TAG_Int beside TAG_Double color components.
            modernType = "minecraft:dust{color:[" + particleDouble(args[0]) + ","
                    + particleDouble(args[1]) + "," + particleDouble(args[2])
                    + "],scale:" + particleDouble(args[3]) + "}";
            consumed = 4;
        } else if (kind.endsWith("block")) {
            if (args.length < 1) throw new IllegalStateException("Incomplete legacy block particle command: " + command);
            modernType = "minecraft:block{block_state:\"" + resourceId(args[0]) + "\"}";
            consumed = 1;
        } else {
            if (args.length < 1) throw new IllegalStateException("Incomplete legacy item particle command: " + command);
            modernType = "minecraft:item{item:" + itemStack(args[0]) + "}";
            consumed = 1;
        }

        StringBuilder suffix = new StringBuilder();
        for (int i = consumed; i < args.length; i++) {
            if (suffix.length() > 0) suffix.append(' ');
            suffix.append(args[i]);
        }
        return command.substring(0, match.start()) + "particle " + modernType
                + (suffix.length() == 0 ? "" : " " + suffix);
    }

    private static final String NUMBER = "[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)";
    private static final Pattern DELAY_PARTICLE = Pattern.compile("\\bparticle\\s+(?:minecraft:)?(shriek|sculk_charge)\\s+(" + NUMBER + ")(?=\\s+[~^\\d.+-])");
    private static final Pattern TRANSITION_PARTICLE = Pattern.compile("\\bparticle\\s+(?:minecraft:)?dust_color_transition\\s+("
            + NUMBER + ")\\s+(" + NUMBER + ")\\s+(" + NUMBER + ")\\s+(" + NUMBER + ")\\s+(" + NUMBER + ")\\s+(" + NUMBER + ")\\s+(" + NUMBER + ")");

    /** The other particles whose options were words of their own before 1.20.5: the delay of a shriek, the roll of a sculk charge, two colours. */
    private static String convertParticleOptions(String command) {
        Matcher m = DELAY_PARTICLE.matcher(command);
        if (m.find()) {
            String option = m.group(1).equals("shriek") ? "delay:" + (int) Double.parseDouble(m.group(2)) : "roll:" + particleDouble(m.group(2));
            // a position is three words: a first number followed by two only was the x of a particle without options
            if (command.substring(m.end()).trim().split("\\s+").length >= 3) {
                return command.substring(0, m.start()) + "particle minecraft:" + m.group(1) + "{" + option + "}" + command.substring(m.end());
            }
        }
        m = TRANSITION_PARTICLE.matcher(command);
        if (m.find()) {
            return command.substring(0, m.start()) + "particle minecraft:dust_color_transition{from_color:[" + particleDouble(m.group(1)) + ","
                    + particleDouble(m.group(2)) + "," + particleDouble(m.group(3)) + "],scale:" + particleDouble(m.group(4)) + ",to_color:["
                    + particleDouble(m.group(5)) + "," + particleDouble(m.group(6)) + "," + particleDouble(m.group(7)) + "]}" + command.substring(m.end());
        }
        return convertEffectParticle(command);
    }

    private static final Pattern EFFECT_PARTICLE = Pattern.compile("\\bparticle\\s+(?:minecraft:)?(ambient_entity_effect|entity_effect)(?![\\w:{])");

    /**
     * The mob effect swirls took their colour from the velocity ({@code delta * speed} with a count of 0) and had a second, faint type for beacon
     * effects; 1.21 has one type whose colour is an option.
     */
    private static String convertEffectParticle(String command) {
        Matcher m = EFFECT_PARTICLE.matcher(command);
        if (!m.find()) return command;
        String alpha = m.group(1).startsWith("ambient") ? "0.15" : "1.0";
        String rest = command.substring(m.end()).trim();
        String[] args = rest.isEmpty() ? new String[0] : rest.split("\\s+");
        String colour = "1.0,1.0,1.0";
        // position, delta, speed, count
        if (args.length >= 8 && args[7].equals("0") && java.util.stream.IntStream.range(3, 7).allMatch(i -> args[i].matches(NUMBER))) {
            double speed = Double.parseDouble(args[6]);
            colour = java.util.stream.IntStream.range(3, 6)
                    .mapToObj(i -> String.valueOf(Math.max(0, Math.min(1, Double.parseDouble(args[i]) * speed)))).collect(java.util.stream.Collectors.joining(","));
            args[3] = args[4] = args[5] = "0";
        }
        return command.substring(0, m.start()) + "particle minecraft:entity_effect{color:[" + colour + "," + alpha + "]}"
                + (args.length == 0 ? "" : " " + String.join(" ", args));
    }

    private static final Pattern MODIFIER_ADD = Pattern.compile("(\\bmodifier\\s+add\\s+)([0-9a-fA-F]+(?:-[0-9a-fA-F]+){4})\\s+"
            + "(?:\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|[^\\s\"']+)\\s+(\\S+)\\s+(add|multiply_base|multiply|add_value|add_multiplied_base|add_multiplied_total)(?![a-z_])");
    private static final Pattern MODIFIER_OF = Pattern.compile("(\\bmodifier\\s+(?:remove|value\\s+get)\\s+)([0-9a-fA-F]+(?:-[0-9a-fA-F]+){4})");

    /** {@code attribute ... modifier add <uuid> <name> <value> <operation>} is {@code add <id> <value> <operation>} in 1.21, with new operation names. */
    private static String convertModifiers(String command) {
        if (!command.contains("modifier")) return command;
        Matcher m = MODIFIER_ADD.matcher(command);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String operation = switch (m.group(4)) { // 1.20.5 wrote the new names already, with the uuid and name still
                case "add" -> "add_value";
                case "multiply_base" -> "add_multiplied_base";
                case "multiply" -> "add_multiplied_total";
                default -> m.group(4);
            };
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + modifier(m.group(2)) + " " + m.group(3) + " " + operation));
        }
        m.appendTail(out);
        m = MODIFIER_OF.matcher(out.toString());
        out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + modifier(m.group(2))));
        m.appendTail(out);
        return out.toString();
    }

    private static String modifier(String uuid) {
        try {
            return ItemComponents1201.modifierId(java.util.UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return uuid;
        }
    }

    private static final Pattern OLD_SWEEPING = Pattern.compile("(\\benchant\\s+\\S+\\s+)(?:minecraft:)?sweeping(?![a-z_])");
    private static final Pattern GRASS_WORD = Pattern.compile("(\\breplace\\s+)grass(?![a-z0-9_])");
    private static final Pattern STRING_FLAG = Pattern.compile("(\"(?:bold|italic|underlined|strikethrough|obfuscated)\"\\s*:\\s*)\"(true|false)\"");

    /** Names and text forms 1.20.x read and 1.21.1 refuses, each of which makes the game drop the whole function. */
    private static String convertCommandNames(String command) {
        String out = command;
        if (out.contains("sweeping")) out = OLD_SWEEPING.matcher(out).replaceAll("$1minecraft:sweeping_edge");
        if (out.contains("grass")) out = GRASS_WORD.matcher(out).replaceAll("$1short_grass");
        if (out.contains("\"true\"") || out.contains("\"false\"")) out = STRING_FLAG.matcher(out).replaceAll("$1$2");
        return out;
    }

    /** Render a legacy Brigadier float as a decimal SNBT number (TAG_Double). */
    private static String particleDouble(String source) {
        if (source == null || !source.matches("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?")) {
            throw new IllegalStateException("Unrecognized legacy dust particle float: " + source);
        }
        if (source.indexOf('.') >= 0 || source.indexOf('e') >= 0 || source.indexOf('E') >= 0) {
            return source;
        }
        return source + ".0";
    }

    private static String itemStack(String source) {
        int brace = source.indexOf('{');
        String id = brace < 0 ? source : source.substring(0, brace);
        String customModelData = null;
        if (brace >= 0) {
            if (!source.endsWith("}")) throw new IllegalStateException("Unrecognized legacy item particle stack: " + source);
            String nbt = source.substring(brace + 1, source.length() - 1);
            Matcher cmd = Pattern.compile("CustomModelData:(\\d+)(?:[bBsSlL])?").matcher(nbt);
            if (!cmd.matches()) throw new IllegalStateException("Unrecognized legacy item particle NBT: " + source);
            customModelData = cmd.group(1);
        }
        String itemId = resourceId(id);
        StringBuilder stack = new StringBuilder("{id:\"").append(itemId).append("\"");
        if (customModelData != null) {
            stack.append(",components:{\"minecraft:custom_model_data\":").append(customModelData).append("}");
        }
        return stack.append("}").toString();
    }

    private static String resourceId(String id) {
        return id.contains(":") ? id : "minecraft:" + id;
    }

    private static String convertItemStacks(String source) {
        Matcher stack = STACK_WITH_CUSTOM_MODEL_DATA.matcher(source);
        StringBuffer out = new StringBuffer();
        while (stack.find()) {
            String id = resourceId(stack.group(1));
            String value = "{id:\"" + id + "\",count:" + stack.group(2)
                    + ",components:{\"minecraft:custom_model_data\":" + stack.group(3) + "}}";
            stack.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        stack.appendTail(out);
        source = out.toString();

        Matcher empty = EMPTY_STACK.matcher(source);
        out = new StringBuffer();
        while (empty.find()) empty.appendReplacement(out, Matcher.quoteReplacement("{}"));
        empty.appendTail(out);
        source = out.toString();

        Matcher legacyStack = LEGACY_ITEM_STACK.matcher(source);
        out = new StringBuffer();
        while (legacyStack.find()) {
            String id = resourceId(legacyStack.group(1));
            String value = "{id:\"" + id + "\",count:" + legacyStack.group(2) + "}";
            legacyStack.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        legacyStack.appendTail(out);
        source = out.toString();

        return source.replaceAll("tag:\\{CustomModelData:(\\d+)\\}",
                "components:{\"minecraft:custom_model_data\":$1}");
    }

    private static String convertEntityNbt(String source) {
        source = source.replace("ActiveEffects:", "active_effects:")
                .replaceAll("\\bId:14(?:[bBsSlL])?\\b", "id:\"minecraft:invisibility\"")
                .replace("Amplifier:", "amplifier:")
                .replace("Duration:", "duration:")
                .replace("ShowParticles:", "show_particles:");

        Matcher attributes = ATTRIBUTE_ENTRY.matcher(source);
        StringBuffer out = new StringBuffer();
        while (attributes.find()) {
            String name = attributes.group(1).trim().replaceAll("^([\"'])(.*)\\1$", "$2");
            String id = resourceId(DataConverter1201.mapAttributeId(name));
            String value = "attributes:[{id:\"" + id + "\",base:" + attributes.group(2) + "}]";
            attributes.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        attributes.appendTail(out);
        return out.toString();
    }

    private static String convertEnchantedItemArgument(String source) {
        Matcher item = ENCHANTED_ITEM.matcher(source);
        StringBuffer out = new StringBuffer();
        while (item.find()) {
            String id = resourceId(item.group(1));
            String enchantment = resourceId(item.group(3));
            String value = id + "[minecraft:enchantments={levels:{\"" + enchantment + "\":" + item.group(2) + "}}]";
            item.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        item.appendTail(out);
        return out.toString();
    }
}
