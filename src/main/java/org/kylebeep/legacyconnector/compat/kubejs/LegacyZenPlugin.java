package org.kylebeep.legacyconnector.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.generator.KubeDataGenerator;
import dev.latvian.mods.kubejs.plugin.ClassFilter;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.plugin.builtin.event.ServerEvents;
import dev.latvian.mods.kubejs.recipe.KubeRecipe;
import dev.latvian.mods.kubejs.recipe.RecipesKubeEvent;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.ScriptManager;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.script.SourceLine;
import dev.latvian.mods.kubejs.script.data.GeneratedDataStage;
import dev.latvian.mods.kubejs.server.tag.TagKubeEvent;
import dev.latvian.mods.kubejs.util.KubeResourceLocation;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.registries.datamaps.builtin.FurnaceFuel;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.kylebeep.legacyconnector.core.scripts.LegacyScripts;
import org.kylebeep.legacyconnector.core.scripts.ScriptEntityDrops;
import org.kylebeep.legacyconnector.core.scripts.ScriptFunctions;
import org.kylebeep.legacyconnector.core.scripts.ScriptItemProperties;
import org.kylebeep.legacyconnector.core.scripts.ScriptStacks;
import org.kylebeep.legacyconnector.core.scripts.ScriptTooltips;
import org.kylebeep.legacyconnector.core.scripts.ScriptRecipeJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy ZenScript on KubeJS (registered in {@code kubejs.plugins.txt}, so only KubeJS ever loads this class). On each server script load
 * the MineTweaker 3 / CraftTweaker 4 files of {@code legacy-scripts/1.7.10} and {@code legacy-scripts/1.12.2} are translated
 * ({@code zen/ZenTranslator}) into {@code .legacyconnector/kubejs/<version>/} and loaded as server scripts with the {@code LegacyZen}
 * binding; after loading they run in CraftTweaker's order ({@link LegacyZen#runAll}). Their recipe changes go through KubeJS's recipe
 * event, ore dictionary edits through its item tag event and furnace fuels through its data map generator. Switch:
 * {@code scripts.kubejs} (on); off, or without KubeJS, the data path ({@code core/scripts/LegacyScripts}) reads the files as before.
 */
public final class LegacyZenPlugin implements KubeJSPlugin {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ZenScript");
    static final String NS = "legacyconnector";

    /** The runtime of the current server script load. */
    private static volatile LegacyZen current;
    /** The runtime of the startup script load: its quiet pass reads the item properties (ScriptItemProperties). */
    private static volatile LegacyZen startup;
    private static volatile ZenChanges changes = new ZenChanges();

    private static boolean enabled() {
        return LegacyScripts.kubeJsRunsZenScript();
    }

    @Override
    public void registerClasses(ClassFilter filter) {
        filter.allow("org.kylebeep.legacyconnector.compat.kubejs");
    }

    @Override
    public void beforeScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType == ScriptType.STARTUP) {
            if (!enabled()) return;
            // the same files as startup scripts: they only register their bodies here; ScriptItemProperties runs them quietly when
            // NeoForge builds the items' default components, for the item properties CraftTweaker set at startup
            startup = new LegacyZen(new GameZenHost());
            loadTranslated(manager, false);
            return;
        }
        if (manager.scriptType != ScriptType.SERVER || !enabled()) return;
        current = new LegacyZen(new GameZenHost());
        loadTranslated(manager, true);
    }

    private static void loadTranslated(ScriptManager manager, boolean log) {
        Path game = FMLPaths.GAMEDIR.get();
        Path out = game.resolve(".legacyconnector").resolve("kubejs");
        List<String> versions = new ArrayList<>(List.of("1.7.10"));
        if (!LegacyScripts.originalCraftTweaker4Runs()) versions.add("1.12.2");
        try {
            var report = ZenScriptFiles.translate(game.resolve("legacy-scripts"), out, versions);
            if (report.files() == 0) return;
            if (log) LOG.info("Legacy ZenScript: {} file(s), {} translated now ({} diagnostic(s)), loaded as KubeJS server scripts from {}",
                    report.files(), report.translated(), report.diagnostics(), game.relativize(out));
            manager.loadPackFromDirectory(out, NS, false);
        } catch (Exception e) {
            LOG.error("Legacy ZenScript could not be translated for KubeJS", e);
        }
    }

    /** The startup scripts' quiet run (both sides), or null without legacy scripts. */
    private static volatile java.util.function.Supplier<ZenChanges> startupRun;

    /**
     * {@code game.setLocalization}: entries of KubeJS's generated client language files, which sit above the mods' own resources. CraftTweaker
     * wrote the loaded language table; a language change reloads the resources, so an entry for "the language in use" follows it.
     */
    @Override
    public void generateLang(dev.latvian.mods.kubejs.client.LangKubeEvent event) {
        var run = startupRun;
        if (run == null) return;
        try {
            var entries = run.get().languages;
            if (!entries.isEmpty()) ZenLangClient.add(event, entries);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Legacy ZenScript language entries could not be generated", e);
        }
    }

    @Override
    public void registerBindings(BindingRegistry bindings) {
        if (bindings.type() == ScriptType.SERVER && current != null) bindings.add("LegacyZen", current);
        if (bindings.type() == ScriptType.STARTUP && startup != null) bindings.add("LegacyZen", startup);
    }

    @Override
    public void afterScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType == ScriptType.STARTUP) {
            LegacyZen zen = startup;
            if (zen == null || zen.registered() == 0) return;
            // one quiet run per game, asked by whichever comes first: the default components (ScriptItemProperties, registries frozen) or
            // the client's generated language entries (the first resource reload, after the registries froze in ClientModLoader.begin)
            java.util.function.Supplier<ZenChanges> run = com.google.common.base.Suppliers.memoize(() -> {
                ZenChanges quiet = zen.runQuiet(manager.contextFactory.enter());
                applyLegacyProperties(quiet);
                // a client's own run of the scripts: its functions draw the script tooltips and test script ingredients on this side
                if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())
                    ScriptFunctions.client(quiet.functions.isEmpty() ? null : new ZenFunctions(zen, quiet.functions, manager.contextFactory::enter));
                return quiet;
            });
            startupRun = run;
            ScriptItemProperties.source(() -> properties(zen, run.get()));
            return;
        }
        if (manager.scriptType != ScriptType.SERVER || current == null) return;
        LegacyZen zen = current;
        try {
            // this data load's registries (on the first load no server exists yet): legacy enchantment tags convert through them
            var registries = dev.latvian.mods.kubejs.util.RegistryAccessContainer.current;
            if (registries != null) ScriptStacks.registries(registries.access());
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No KubeJS registry access for legacy script tags: {}", e.toString());
        }
        ZenChanges result = zen.registered() == 0 ? new ZenChanges() : zen.runAll(manager.contextFactory.enter());
        changes = result;
        if (zen.registered() > 0) {
            LOG.info("Legacy ZenScript run: {}", result.summary());
            if (!result.unresolved.isEmpty()) LOG.info("Legacy ZenScript members not available: {}", result.unresolved);
            if (!result.losses.isEmpty()) LOG.info("Legacy ZenScript parts a modern recipe cannot hold: {}", result.losses);
            result.skipped.forEach((file, why) -> LOG.info("Legacy ZenScript {} skipped: {}", file, why));
            if (!result.properties.isEmpty())
                LOG.info("Legacy ZenScript: {} item propert(ies) set, applied at startup as default components ({} applied this launch)",
                        result.properties.size(), ScriptItemProperties.applied().size());
        }
        ScriptTooltips.set(result.tooltipEntries());
        ScriptEntityDrops.set(result.dropChanges());
        applyLegacyProperties(result);
        ScriptFunctions.server(result.functions.isEmpty() ? null : new ZenFunctions(zen, result.functions, manager.contextFactory::enter));
        if (!result.functions.isEmpty()) LOG.info("Legacy ZenScript: {} script function(s) kept for crafting, tooltips and drops", result.functions.size());
        ServerEvents.RECIPES.listenJava(ScriptType.SERVER, null, event -> {
            applyRecipes((RecipesKubeEvent) event, changes);
            return EventResult.PASS;
        });
        ServerEvents.TAGS.listenJava(ScriptType.SERVER, Registries.ITEM, event -> {
            applyTags((TagKubeEvent) event, changes);
            return EventResult.PASS;
        });
        ServerEvents.GENERATE_DATA.listenJava(ScriptType.SERVER, GeneratedDataStage.LAST, event -> {
            applyFuels((KubeDataGenerator) event, changes);
            applyLoot((KubeDataGenerator) event, changes);
            return EventResult.PASS;
        });
    }

    private static void applyRecipes(RecipesKubeEvent event, ZenChanges c) {
        ScriptRecipeJson.Removals removals = c.removals;
        int removed = 0;
        if (!removals.isEmpty()) {
            java.util.function.Function<Identifier, List<String>> tagItems = itemTags(event);
            ScriptRecipeJson.SameResult same = sameResult(event);
            for (KubeRecipe recipe : event.originalRecipes.values()) {
                if (recipe.removed || recipe.id == null) continue;
                var json = recipe.json != null ? recipe.json : recipe.originalJson;
                if (ScriptRecipeJson.removes(removals, recipe.id, json, tagItems, same)) {
                    recipe.remove();
                    removed++;
                }
            }
        }
        int added = 0;
        for (ZenChanges.Recipe r : c.recipes.values()) {
            var result = event.parseJson(r.json().deepCopy(), SourceLine.of("legacy-scripts/" + r.file(), 0));
            if (result.result().isPresent()) {
                result.result().get().id(new KubeResourceLocation(Identifier.fromNamespaceAndPath(NS, "scripts/" + r.path())));
                added++;
            } else {
                LOG.warn("legacy-scripts/{}: recipe {} not added: {}", r.file(), r.path(),
                        result.error().map(Object::toString).orElse("unknown error"));
            }
        }
        if (added + removed > 0) LOG.info("Legacy ZenScript recipes: {} added, {} removed", added, removed);
    }

    /**
     * Exact removals compare stacks, not JSON: both results decoded with this reload's registries, the same item and the same components
     * (the count aside); a result that does not decode is compared as JSON.
     */
    private static ScriptRecipeJson.SameResult sameResult(RecipesKubeEvent event) {
        com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> ops;
        try {
            ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, event.registries.access());
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No KubeJS registries for legacy exact recipe removals: {}", e.toString());
            return ScriptRecipeJson.SAME_COMPONENTS;
        }
        return (script, recipe) -> {
            var a = net.minecraft.world.item.ItemStack.CODEC.parse(ops, script).result();
            var b = net.minecraft.world.item.ItemStack.CODEC.parse(ops, recipe).result();
            if (a.isEmpty() || b.isEmpty()) return ScriptRecipeJson.SAME_COMPONENTS.test(script, recipe);
            return net.minecraft.world.item.ItemStack.isSameItemSameComponents(a.get(), b.get());
        };
    }

    /** This reload's item tags (KubeJS keeps them for its recipe event), in each tag's order, for the removal filters' first items. */
    private static java.util.function.Function<Identifier, List<String>> itemTags(RecipesKubeEvent event) {
        Map<net.minecraft.tags.TagKey<net.minecraft.world.item.Item>, List<net.minecraft.core.Holder<net.minecraft.world.item.Item>>> bound;
        try {
            var lookup = event.registries.cachedItemTags;
            bound = lookup == null ? Map.of() : lookup.bindingMap();
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No KubeJS item tags for legacy recipe removal filters: {}", e.toString());
            bound = Map.of();
        }
        Map<net.minecraft.tags.TagKey<net.minecraft.world.item.Item>, List<net.minecraft.core.Holder<net.minecraft.world.item.Item>>> tags = bound;
        return tag -> {
            List<net.minecraft.core.Holder<net.minecraft.world.item.Item>> items = tags.get(net.minecraft.tags.TagKey.create(Registries.ITEM, tag));
            if (items == null) return List.of();
            List<String> out = new ArrayList<>();
            for (var h : items) h.unwrapKey().ifPresent(k -> out.add(k.identifier().toString()));
            return out;
        };
    }

    private static void applyTags(TagKubeEvent event, ZenChanges c) {
        for (Map.Entry<String, Set<String>> e : c.tagAdds.entrySet()) {
            event.add(Identifier.parse(e.getKey()), e.getValue().toArray());
        }
        for (Map.Entry<String, Set<String>> e : c.tagRemoves.entrySet()) {
            event.remove(Identifier.parse(e.getKey()), e.getValue().toArray());
        }
    }

    /** The item properties of a startup pass, with modern ids. */
    /** Block and fluid properties of legacy-hosted blocks and fluids, set on the legacy objects (each run sets them again). */
    static void applyLegacyProperties(ZenChanges c) {
        int set = 0;
        for (ZenChanges.LegacyProperty p : c.legacyProperties) {
            Object v = Z.norm(p.value());
            if (!(v instanceof Number n)) continue;
            boolean done = p.kind().equals("block")
                    ? org.kylebeep.legacyconnector.core.scripts.ScriptLegacyProperties.setHardness(p.version(), p.name(), n.floatValue())
                    : org.kylebeep.legacyconnector.core.scripts.ScriptLegacyProperties.setFluid(p.version(), p.name(), p.property(), Math.round(n.floatValue()));
            if (done) set++;
        }
        if (set > 0) LOG.info("Legacy ZenScript: {} block and fluid propert(ies) set on legacy-hosted blocks and fluids", set);
    }

    static List<ScriptItemProperties.Property> properties(LegacyZen zen, ZenChanges c) {
        List<ScriptItemProperties.Property> out = new ArrayList<>();
        for (ZenChanges.Property p : c.properties) {
            String id = zen.host().modernItemId(p.version(), p.name(), p.meta());
            if (id == null) continue;
            Object v = Z.norm(p.value());
            out.add(new ScriptItemProperties.Property(id, p.version(), p.name(), p.property(), v instanceof Number ? v : v == null ? null : Z.str(v)));
        }
        return out;
    }

    private static void applyLoot(KubeDataGenerator generator, ZenChanges c) {
        Map<String, JsonObject> modifiers = c.lootModifiers();
        if (modifiers.isEmpty()) return;
        JsonArray entries = new JsonArray();
        modifiers.forEach((path, json) -> {
            generator.json(Identifier.fromNamespaceAndPath(NS, "loot_modifiers/" + path), json);
            entries.add(NS + ":" + path);
        });
        JsonObject global = new JsonObject();
        global.addProperty("replace", false);
        global.add("entries", entries);
        generator.json(Identifier.fromNamespaceAndPath("neoforge", "loot_modifiers/global_loot_modifiers"), global);
    }

    private static void applyFuels(KubeDataGenerator generator, ZenChanges c) {
        if (c.fuels.isEmpty()) return;
        generator.dataMap(NeoForgeDataMaps.FURNACE_FUELS, file -> {
            for (Map.Entry<String, Integer> e : c.fuels.entrySet()) {
                if (e.getKey().startsWith("#")) {
                    var tag = net.minecraft.tags.TagKey.create(Registries.ITEM, Identifier.parse(e.getKey().substring(1)));
                    if (e.getValue() <= 0) file.removeTag(tag);
                    else file.addTag(tag, new FurnaceFuel(e.getValue()));
                    continue;
                }
                var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(e.getKey()));
                if (item == Items.AIR) continue;
                if (e.getValue() <= 0) file.remove(item);
                else file.add(item, new FurnaceFuel(e.getValue()));
            }
        });
    }
}
