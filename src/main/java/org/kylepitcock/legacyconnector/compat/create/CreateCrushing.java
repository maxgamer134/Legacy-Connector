package org.kylepitcock.legacyconnector.compat.create;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.ModList;
import org.kylepitcock.legacyconnector.compat.machines.Crushing;
import org.kylepitcock.legacyconnector.compat.machines.OwnItems;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;

/**
 * Create's crushing wheels learn what the legacy crushers crush: every {@link Crushing#all()} recipe whose input Create has no crushing
 * or milling recipe for becomes a {@code create:crushing} recipe in the generated data pack. Ore processing stays local: a legacy ore
 * Create has a crushed ore of ({@code ore<Metal>} -> {@code create:crushed_raw_<metal>}) crushes like Create's own ores (crushed ore,
 * 75 % another, 75 % an experience nugget), other ores are left out ({@link OwnItems#isOre}); everything else gives the input's own
 * mod's items where it has them ({@link OwnItems}).
 */
public final class CreateCrushing {
    private static final Pattern ITEM = Pattern.compile("\"item\"\\s*:\\s*\"([^\"]+)\"");

    private CreateCrushing() {}

    public static void register() {
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type != PackType.SERVER_DATA || Crushing.all().isEmpty()) return;
            Set<String> taken = existingInputs();
            int n = 0;
            for (Crushing.Recipe r : Crushing.all()) {
                String in = id(r.input());
                if (in == null || taken.contains(in)) continue;
                StringBuilder json;
                String crushed = crushedOre(r.input());
                if (crushed != null) {
                    // an ore Create has a crushed ore of crushes like Create's own ores: crushed ore, 75 % another, 75 % an experience nugget
                    json = new StringBuilder("{\"type\":\"create:crushing\",\"ingredients\":[{\"item\":\"").append(in)
                            .append("\"}],\"processing_time\":250,\"results\":[").append(result(crushed, 1, 1f)).append(',')
                            .append(result(crushed, 1, 0.75f)).append(',').append(result("create:experience_nugget", 1, 0.75f));
                } else {
                    // ore processing stays local: an ore Create has no crushed ore of is not Create's to process
                    if (OwnItems.isOre(r.input())) continue;
                    // anything else gives the input's own mod's items where it has them (its dust), not the first registered crusher's
                    String home = OwnItems.owner(r.input());
                    var output = OwnItems.fit(r.output(), home);
                    String main = id(output);
                    if (main == null) continue;
                    json = new StringBuilder("{\"type\":\"create:crushing\",\"ingredients\":[{\"item\":\"").append(in)
                            .append("\"}],\"processing_time\":").append(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(output) > 1 ? 250 : 150).append(",\"results\":[")
                            .append(result(main, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(output), 1f));
                    var secondary = OwnItems.fit(r.secondary(), home);
                    String second = secondary == null ? null : id(secondary);
                    if (second != null && r.chance() > 0) json.append(',').append(result(second, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(secondary), r.chance() / 100f));
                }
                taken.add(in);
                json.append("]}");
                byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
                String path = in.replace(':', '/').toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
                out.put("data/legacyconnector/recipe/crushing/" + path + ".json", () -> bytes);
                n++;
            }
            if (n > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Create").info("{} crushing recipe(s) of legacy machines added to Create", n);
        });
    }

    /** {@code create:crushed_raw_<metal>} when the stack is an {@code ore<Metal>} and Create (or an add-on) has that crushed ore. */
    private static String crushedOre(legacyconnector.v1_7_10.net.minecraft.item.ItemStack legacy) {
        try {
            for (int id : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreIDs(legacy)) {
                String name = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreName(id);
                if (name == null || !name.startsWith("ore") || name.length() <= 3 || !Character.isUpperCase(name.charAt(3))) continue;
                String metal = name.substring(3).replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
                ResourceLocation crushed = ResourceLocation.tryBuild("create", "crushed_raw_" + metal);
                if (crushed != null && BuiltInRegistries.ITEM.containsKey(crushed)) return crushed.toString();
            }
        } catch (RuntimeException | LinkageError e) {
            // no ore dictionary entry
        }
        return null;
    }

    private static String result(String id, int count, float chance) {
        return "{\"id\":\"" + id + "\"" + (count > 1 ? ",\"count\":" + count : "") + (chance < 1f ? ",\"chance\":" + chance : "") + "}";
    }

    /** The modern item id of a legacy stack, or null when it has no item of its own (no variant, or a component-only subtype). */
    private static String id(legacyconnector.v1_7_10.net.minecraft.item.ItemStack legacy) {
        try {
            var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacy);
            if (modern.isEmpty() || !modern.getComponentsPatch().isEmpty()) return null;
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(modern.getItem());
            return key == null || key.equals(BuiltInRegistries.ITEM.getDefaultKey()) ? null : key.toString();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Item inputs of every crushing and milling recipe the mod files ship. */
    private static Set<String> existingInputs() {
        Set<String> out = new HashSet<>();
        for (var info : ModList.get().getModFiles()) {
            try {
                Path data = info.getFile().findResource("data");
                if (data == null || !Files.isDirectory(data)) continue;
                try (var walk = Files.walk(data, 8)) {
                    walk.filter(f -> {
                        String p = f.toString().replace('\\', '/');
                        return p.endsWith(".json") && (p.contains("/recipe/crushing/") || p.contains("/recipe/milling/")
                                || p.contains("/recipes/crushing/") || p.contains("/recipes/milling/"));
                    }).forEach(f -> {
                        try {
                            Matcher m = ITEM.matcher(Files.readString(f));
                            while (m.find()) out.add(m.group(1));
                        } catch (java.io.IOException | RuntimeException ignored) {
                            // unreadable file
                        }
                    });
                }
            } catch (java.io.IOException | RuntimeException ignored) {
                // a mod file that cannot be listed
            }
        }
        return out;
    }
}
