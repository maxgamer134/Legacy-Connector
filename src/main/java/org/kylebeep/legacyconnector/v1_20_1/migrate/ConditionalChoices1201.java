package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraft.resources.ResourceLocation;

/**
 * Forge's {@code forge:conditional} recipe and conditional advancement (1.13.2 to 1.20.1): one file with several branches, read as the first branch whose
 * conditions hold, under the file's id. 1.21.1 has no such file, so the loader writes the branches as files of their own ({@code name}, {@code name_alt1}, ...),
 * which gave the second branch another id than its mod, a script or an advancement asks for, and two recipes when the conditions of two branches hold. Before
 * the game reads the files the branches are one again.
 */
public final class ConditionalChoices1201 {
    /** The loader's {@code DataConverter1201.CHOICES_KEY} and {@code CHOICE_OF_KEY}. */
    static final String CHOICES = "legacyconnector:choices";
    static final String CHOICE_OF = "legacyconnector:choice_of";

    private ConditionalChoices1201() {}

    /** Before the recipes or advancements of a reload are read. */
    public static void choose(Map<ResourceLocation, JsonElement> files) {
        if (files != null && RecipeCompat.legacyReadersPresent()) {
            choose(files, file -> CraftingHelper.processConditions(file, "neoforge:conditions", null));
        }
    }

    static void choose(Map<ResourceLocation, JsonElement> files, Predicate<JsonObject> holds) {
        List<ResourceLocation> first = null;
        List<ResourceLocation> further = null;
        for (var e : files.entrySet()) {
            if (!(e.getValue() instanceof JsonObject file)) continue;
            if (file.has(CHOICES)) (first == null ? first = new ArrayList<>() : first).add(e.getKey());
            else if (file.get(CHOICE_OF) instanceof JsonPrimitive of && !named(e.getKey(), of.getAsString())) (further == null ? further = new ArrayList<>() : further).add(e.getKey());
        }
        if (first != null) {
            for (ResourceLocation id : first) {
                JsonObject chosen = chosen(files, id, holds);
                chosen.remove(CHOICES);
                chosen.remove(CHOICE_OF);
                files.put(id, chosen);
            }
        }
        // also those of a file that another pack replaced: Forge had only the file of the uppermost pack
        if (further != null) further.forEach(files::remove);
    }

    /** A branch that a mod's own pack already serves under the file's id. */
    private static boolean named(ResourceLocation id, String name) {
        return id.getPath().substring(id.getPath().lastIndexOf('/') + 1).equals(name);
    }

    private static JsonObject chosen(Map<ResourceLocation, JsonElement> files, ResourceLocation id, Predicate<JsonObject> holds) {
        JsonObject first = (JsonObject) files.get(id);
        int count = first.get(CHOICES).getAsInt();
        for (int i = 0; i < count; i++) {
            JsonObject branch = i == 0 ? first : files.get(id.withSuffix("_alt" + i)) instanceof JsonObject o && o.has(CHOICE_OF) ? o : null;
            if (branch == null) continue;
            try {
                if (holds.test(branch)) return branch;
            } catch (RuntimeException unreadable) {
                return branch; // the game reports what is wrong with it, under the id its mod gave it
            }
        }
        return first; // no branch holds: skipped by its own conditions
    }
}
