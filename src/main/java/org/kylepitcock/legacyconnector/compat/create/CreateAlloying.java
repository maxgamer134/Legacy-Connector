package org.kylepitcock.legacyconnector.compat.create;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.ModList;
import org.kylepitcock.legacyconnector.compat.machines.Alloying;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.OreDictBridge;

/**
 * Create's mixer makes the legacy machines' alloys: every {@link Alloying#all()} alloy whose output no shipped mixing recipe makes
 * becomes a heated {@code create:mixing} recipe in the generated data pack (as Create's own brass). Inputs with an ingot or dust ore
 * dictionary name use its common tag, so any mod's copper or tin counts.
 */
public final class CreateAlloying {
    private static final Pattern ID = Pattern.compile("\"(?:id|item)\"\\s*:\\s*\"([^\"]+)\"");

    private CreateAlloying() {}

    public static void register() {
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type != PackType.SERVER_DATA || Alloying.all().isEmpty()) return;
            Set<String> made = existingResults();
            int n = 0;
            for (Alloying.Alloy a : Alloying.all()) {
                String result = id(a.output());
                if (result == null || made.contains(result)) continue;
                StringBuilder ingredients = new StringBuilder();
                boolean ok = true;
                for (ItemStack in : a.inputs()) {
                    String ingredient = ingredient(in);
                    if (ingredient == null) {
                        ok = false;
                        break;
                    }
                    for (int i = 0; i < Math.max(1, Alloying.count(in)); i++) {
                        if (ingredients.length() > 0) ingredients.append(',');
                        ingredients.append(ingredient);
                    }
                }
                if (!ok) continue;
                made.add(result);
                int count = Math.max(1, Alloying.count(a.output()));
                String json = "{\"type\":\"create:mixing\",\"heat_requirement\":\"heated\",\"ingredients\":[" + ingredients
                        + "],\"results\":[{\"id\":\"" + result + "\"" + (count > 1 ? ",\"count\":" + count : "") + "}]}";
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                String path = result.replace(':', '/').toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
                out.put("data/legacyconnector/recipe/mixing/" + path + ".json", () -> bytes);
                n++;
            }
            if (n > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Create").info("{} alloy(s) of legacy machines added to Create's mixer", n);
        });
    }

    private static String ingredient(ItemStack in) {
        for (int id : OreDictionary.getOreIDs(in)) {
            String name = OreDictionary.getOreName(id);
            if (!name.startsWith("ingot") && !name.startsWith("dust")) continue;
            try {
                ResourceLocation tag = OreDictBridge.tagFor(name);
                if (tag != null) return "{\"tag\":\"" + tag + "\"}";
            } catch (RuntimeException | LinkageError ignored) {
                // fall back to the item
            }
        }
        String item = id(in);
        return item == null ? null : "{\"item\":\"" + item + "\"}";
    }

    private static String id(ItemStack legacy) {
        try {
            var modern = ItemStack.mcc$toModern(legacy);
            if (modern.isEmpty() || !modern.getComponentsPatch().isEmpty()) return null;
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(modern.getItem());
            return key == null || key.equals(BuiltInRegistries.ITEM.getDefaultKey()) ? null : key.toString();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Result items of every mixing recipe the mod files ship (ingredient items too: a near miss only skips one alloy). */
    private static Set<String> existingResults() {
        Set<String> out = new HashSet<>();
        for (var info : ModList.get().getModFiles()) {
            try {
                Path data = info.getFile().findResource("data");
                if (data == null || !Files.isDirectory(data)) continue;
                try (var walk = Files.walk(data, 8)) {
                    walk.filter(f -> {
                        String p = f.toString().replace('\\', '/');
                        return p.endsWith(".json") && (p.contains("/recipe/mixing/") || p.contains("/recipes/mixing/"));
                    }).forEach(f -> {
                        try {
                            String text = Files.readString(f);
                            int results = text.indexOf("\"results\"");
                            if (results < 0) return;
                            Matcher m = ID.matcher(text.substring(results));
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
