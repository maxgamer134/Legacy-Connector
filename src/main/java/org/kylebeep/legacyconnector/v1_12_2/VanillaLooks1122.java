package org.kylebeep.legacyconnector.v1_12_2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.kylebeep.legacyconnector.core.flatten.OldVanillaStates;
import org.kylebeep.legacyconnector.core.pack.ChosenBlockstates;
import org.kylebeep.legacyconnector.core.pack.ModAssetIndex;

/**
 * The game's own blocks under the names 1.12.2 gave their looks: the block state file and the variant in it ({@code minecraft:oak_leaves#normal},
 * {@code oak_log#axis=y}). The files come from 1.12.2's {@code BlockModelShapes.registerAllBlocks}, whose state mappers named a file by a property's value.
 *
 * <p>Two things go by them: a mod's own {@code assets/minecraft/blockstates/} file, whose names say nothing to today's game, is written out for the states of
 * today it stood for ({@link #write}), and a mod that asks the baked models for such a name gets the model of those states ({@link #named}).
 */
public final class VanillaLooks1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Models");

    /** @param variant the variant's own name where the mapper gave one ({@code all}, {@code normal}); null: made of the properties */
    record Look(String file, Map<String, String> properties, String variant) {}

    /** Old block: the property whose value named the file, and what was put behind the value ({@code StateMap.Builder.withName, withSuffix}). */
    private static final Map<String, String[]> NAMED = new HashMap<>();

    static {
        for (String block : new String[] {"stone", "prismarine", "double_plant", "stonebrick", "sand", "dirt"}) NAMED.put(block, new String[] {"variant", ""});
        for (String block : new String[] {"sandstone", "red_sandstone", "tallgrass", "yellow_flower", "red_flower"}) NAMED.put(block, new String[] {"type", ""});
        for (String block : new String[] {"wool", "carpet", "stained_hardened_clay", "stained_glass_pane", "stained_glass", "concrete", "concrete_powder"}) {
            NAMED.put(block, new String[] {"color", "_" + block});
        }
        for (String block : new String[] {"leaves", "monster_egg", "log", "planks"}) NAMED.put(block, new String[] {"variant", "_" + block});
        NAMED.put("leaves2", new String[] {"variant", "_leaves"});
        NAMED.put("log2", new String[] {"variant", "_log"});
        NAMED.put("cobblestone_wall", new String[] {"variant", "_wall"});
        NAMED.put("double_wooden_slab", new String[] {"variant", "_double_slab"});
        NAMED.put("double_stone_slab", new String[] {"variant", "_double_slab"});
        NAMED.put("double_stone_slab2", new String[] {"variant", "_double_slab"});
        NAMED.put("wooden_slab", new String[] {"variant", "_slab"});
        NAMED.put("stone_slab", new String[] {"variant", "_slab"});
        NAMED.put("stone_slab2", new String[] {"variant", "_slab"});
        NAMED.put("sapling", new String[] {"type", "_sapling"});
    }

    private VanillaLooks1122() {}

    /** The file and variant of an old state; every other block's file has its registry name. */
    static Look look(OldVanillaStates.Old old) {
        Map<String, String> properties = old.properties();
        switch (old.block()) {
            case "quartz_block" -> {
                String kind = properties.get("variant");
                if (kind.startsWith("lines_")) return new Look("quartz_column", Map.of("axis", kind.substring("lines_".length())), null);
                return new Look(kind.equals("chiseled") ? "chiseled_quartz_block" : "quartz_block", Map.of(), "normal");
            }
            case "deadbush" -> {
                return new Look("dead_bush", Map.of(), "normal");
            }
            default -> {
                String[] named = NAMED.get(old.block());
                if (named == null) return new Look(old.block(), properties, null);
                Map<String, String> rest = new HashMap<>(properties);
                String file = rest.remove(named[0]) + named[1];
                String variant = old.block().startsWith("double_stone_slab") ? "true".equals(properties.get("seamless")) ? "all" : "normal" : null;
                return new Look(file, rest, variant);
            }
        }
    }

    private record Named(BlockState state, Look look) {}

    /** Every state of today's game that 1.12.2 had, by the file of its look. Made when a name is first asked for. */
    private static final class Files {
        static final Map<String, List<Named>> ALL = read();

        private static Map<String, List<Named>> read() {
            Map<String, List<Named>> out = new HashMap<>();
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!vanilla(block)) continue;
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    OldVanillaStates.Old old = OldVanillaStates.of(state);
                    if (old == null) break; // the block is new
                    Look look = look(old);
                    out.computeIfAbsent(look.file(), k -> new ArrayList<>()).add(new Named(state, look));
                }
            }
            return out;
        }
    }

    private static boolean vanilla(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft") && block.getClass().getName().startsWith("net.minecraft.");
    }

    /**
     * How well a variant's name fits a look: the number of its properties, -1 when one says something else. 1.12.2 put every property into the name that its
     * mapper did not leave out, so of several fitting names the longest is the state's.
     */
    static int fits(String variant, Look look) {
        if (look.variant() != null) return look.variant().equals(variant) ? 0 : -1;
        if (variant.isEmpty() || variant.equals("normal")) return 0;
        String[] parts = variant.split(",");
        for (String part : parts) {
            int equals = part.indexOf('=');
            if (equals < 0 || !part.substring(equals + 1).equals(look.properties().get(part.substring(0, equals)))) return -1;
        }
        return parts.length;
    }

    /** The states of today a vanilla block's old model name stood for; empty when there was no such name. */
    public static List<BlockState> named(String file, String variant) {
        List<BlockState> out = new ArrayList<>();
        for (Named one : Files.ALL.getOrDefault(file, List.of())) if (fits(variant, one.look()) >= 0) out.add(one.state());
        return out;
    }

    /** Writes the block state files mods of 1.12.2 have for the game's own blocks as files of today; the last loaded mod's variant is the one that stays. */
    static void write(Map<String, Supplier<byte[]>> out) {
        Map<String, JsonObject> byBlock = new LinkedHashMap<>();
        java.util.Set<String> files = new java.util.TreeSet<>();
        for (String path : ModAssetIndex.ofOldModsInTheGamesNamespace()) {
            if (path.startsWith("blockstates/") && path.endsWith(".json")) files.add(path.substring("blockstates/".length(), path.length() - ".json".length()));
        }
        for (String file : files) {
            JsonObject all = null;
            for (var path : ModAssetIndex.ofOldMods("1.12.2", "minecraft", "blockstates/" + file + ".json")) {
                try {
                    JsonElement read = JsonParser.parseString(java.nio.file.Files.readString(path, StandardCharsets.UTF_8));
                    if (!(read instanceof JsonObject state)) continue;
                    if (state.has("forge_marker")) {
                        LOG.info("The block state file {} of a 1.12.2 mod for a block of the game is in Forge's form, which is not translated", file);
                        continue;
                    }
                    all = all == null ? state : ChosenBlockstates.merged(all, state);
                } catch (java.io.IOException | RuntimeException e) {
                    LOG.warn("The block state file {} of a 1.12.2 mod could not be read: {}", file, e.toString());
                }
            }
            if (all == null) continue;
            try {
                translate(file, all).forEach((block, state) -> byBlock.merge(block, state, ChosenBlockstates::merged));
            } catch (RuntimeException e) {
                LOG.warn("The block state file {} of a 1.12.2 mod could not be translated: {}", file, e.toString());
            }
        }
        byBlock.forEach((block, state) -> {
            byte[] bytes = state.toString().getBytes(StandardCharsets.UTF_8);
            out.putIfAbsent("assets/minecraft/blockstates/" + block + ".json", () -> bytes);
        });
        if (!byBlock.isEmpty()) LOG.info("1.12.2 mods give {} block(s) of the game a look of their own", byBlock.size());
    }

    /**
     * An old file as files of today, by block. Only the states it named are in them: the game reads every pack's file of a block, each over the ones below it.
     */
    static Map<String, JsonObject> translate(String file, JsonObject old) {
        Map<Block, List<Named>> blocks = new LinkedHashMap<>();
        for (Named one : Files.ALL.getOrDefault(file, List.of())) blocks.computeIfAbsent(one.state().getBlock(), k -> new ArrayList<>()).add(one);
        Map<String, JsonObject> out = new LinkedHashMap<>();
        blocks.forEach((block, states) -> {
            JsonObject made = new JsonObject();
            if (old.get("variants") instanceof JsonObject variants) {
                JsonObject now = new JsonObject();
                for (Named one : states) {
                    JsonElement best = null;
                    int most = -1;
                    for (var variant : variants.entrySet()) {
                        int fits = fits(variant.getKey(), one.look());
                        if (fits > most) {
                            most = fits;
                            best = variant.getValue();
                        }
                    }
                    if (best != null) now.add(key(one.state()), models(best));
                }
                if (now.size() > 0) made.add("variants", now);
            }
            if (old.get("multipart") instanceof JsonArray parts) {
                // a file of parts speaks for every state of a block; none of the old ones shared a block with another file
                if (states.size() == block.getStateDefinition().getPossibleStates().size()) {
                    made.add("multipart", parts(parts, block, states.get(0).look()));
                } else LOG.info("The block state file {} of a 1.12.2 mod covers only a part of {}: its multipart form is not translated", file, block);
            }
            if (made.size() > 0) out.put(BuiltInRegistries.BLOCK.getKey(block).getPath(), made);
        });
        return out;
    }

    private static String key(BlockState state) {
        StringBuilder out = new StringBuilder();
        for (Property<?> property : state.getProperties()) {
            if (!out.isEmpty()) out.append(',');
            out.append(property.getName()).append('=').append(valueName(state, property));
        }
        return out.toString();
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** A variant's model or list of models; 1.12.2 looked for them in {@code models/block/} ({@code Variant.Deserializer}), today's names say the folder. */
    private static JsonElement models(JsonElement old) {
        if (old instanceof JsonArray many) {
            JsonArray out = new JsonArray();
            for (JsonElement one : many) out.add(models(one));
            return out;
        }
        if (!(old instanceof JsonObject one) || !one.has("model")) return old;
        JsonObject out = new JsonObject();
        for (String same : new String[] {"x", "y", "uvlock", "weight"}) if (one.has(same)) out.add(same, one.get(same));
        String name = one.get("model").getAsString();
        int suffix = name.indexOf('#');
        if (suffix > 0) name = name.substring(0, suffix);
        int colon = name.indexOf(':');
        String path = name.substring(colon + 1);
        out.addProperty("model", (colon < 0 ? "minecraft" : name.substring(0, colon)) + ":" + (path.startsWith("block/") || path.startsWith("builtin/") ? path : "block/" + path));
        return out;
    }

    private static JsonArray parts(JsonArray old, Block block, Look look) {
        JsonArray out = new JsonArray();
        for (JsonElement element : old) {
            if (!(element instanceof JsonObject part) || !part.has("apply")) continue;
            JsonObject now = new JsonObject();
            if (part.get("when") instanceof JsonObject when) {
                JsonObject condition = condition(when, block, look);
                if (condition == null) continue;
                if (condition.size() > 0) now.add("when", condition);
            }
            now.add("apply", models(part.get("apply")));
            out.add(now);
        }
        return out;
    }

    /** The condition in today's properties: empty when it always holds, null when it never does. */
    private static JsonObject condition(JsonObject old, Block block, Look look) {
        for (String word : new String[] {"OR", "AND"}) {
            if (!(old.get(word) instanceof JsonArray clauses)) continue;
            JsonArray kept = new JsonArray();
            for (JsonElement clause : clauses) {
                JsonObject now = clause instanceof JsonObject o ? condition(o, block, look) : null;
                boolean always = now != null && now.size() == 0;
                if (word.equals("OR") && always) return new JsonObject();
                if (word.equals("AND") && now == null) return null;
                if (now != null && !always) kept.add(now);
            }
            if (kept.isEmpty()) return word.equals("OR") ? null : new JsonObject();
            JsonObject out = new JsonObject();
            out.add(word, kept);
            return out;
        }
        JsonObject out = new JsonObject();
        for (var one : old.entrySet()) {
            String name = one.getKey(), values = one.getValue().getAsString();
            boolean not = values.startsWith("!");
            if (not) values = values.substring(1);
            Property<?> property = block.getStateDefinition().getProperty(name);
            if (property == null) {
                // the same for every state of today's block, which has the value in its name
                if (List.of(values.split("\\|")).contains(look.properties().get(name)) == not) return null;
                continue;
            }
            List<String> now = new ArrayList<>();
            for (String value : values.split("\\|")) {
                if (property.getValue(value).isPresent()) now.add(value);
                else if (value.equals("true") && property.getValue("low").isPresent()) now.addAll(List.of("low", "tall")); // a wall's side
                else if (value.equals("false") && property.getValue("none").isPresent()) now.add("none");
            }
            if (now.isEmpty()) {
                if (!not) return null;
                continue;
            }
            out.addProperty(name, (not ? "!" : "") + String.join("|", now));
        }
        return out;
    }
}
