package org.kylebeep.legacyconnector.compat.tinkers;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label: keyed by the mod ids {@code tconstruct} (1.12.2, an API library here) and the native successors ({@code modernfoundry},
 * {@code tconstruct}). When a native 1.21.1 Tinkers' Construct replaces the 1.12.2 one, its add-ons (TAIGA, PlusTiC, ...) still register
 * into the original {@code TinkerRegistry} (relocated API library, see the loader's {@code TinkersApiRelocation1122}). Everything they
 * register is written here as native data, the way the 1.7.10 lane does it ({@link FoundryTinkers1710}):
 * <ul>
 * <li>materials (definition, head/handle/guard/binding/limb/bowstring stats on the native scale, traits); a material the native mod
 *     already has (same name) is not redefined and maps to the native one;</li>
 * <li>traits become the native modifier of the same name; the others, with the optional stand-in mod installed, its modifier that runs
 *     the add-on's own trait code;</li>
 * <li>the items that make parts of a material ({@code material} recipes; ore names become common tags), casting and melting of a
 *     material's parts from its fluid, melting and casting of an integration's ingots, nuggets, blocks, ores and dusts;</li>
 * <li>melting, table and basin casting, alloys (not those the native mod ships), smeltery fuels and entity melting;</li>
 * <li>client: render info (colour) and names of the new materials and stand-in modifiers.</li>
 * </ul>
 * A native fluid of the same name is preferred over the hosted legacy fluid. Not mapped (counted in the log): tools built on the 1.12.2
 * tool classes, drying rack recipes, and trait code without the stand-in. Switch: {@code bridges.tconstruct1122.enabled}.
 */
public final class FoundryTinkers1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FoundryTinkers");
    private static final String API = "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.library.";
    /** Namespace of the generated client lang file (material and stand-in modifier names). */
    private static final String LANG = "assets/legacyconnector_tinkers/lang/en_us.json";

    private FoundryTinkers1122() {}

    public static void register() {
        // data in the bottom recipe pack (the pack's own data overrides it), client files (render info, names) in the main pack
        GeneratedPack.addRecipeContributor((type, out) -> {
            if (type == PackType.SERVER_DATA) contribute(type, out);
        });
        GeneratedPack.addContributor((type, out) -> {
            if (type == PackType.CLIENT_RESOURCES) contribute(type, out);
        });
    }

    /** One 1.12.2 material read from the registry. */
    private record Mat(Object material, String identifier, String id, boolean nativeOne) {}

    static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (!LegacyConfig.bridgeEnabled("tconstruct1122")) return;
        String nativeId = NativeTinkers.id();
        if (nativeId == null) return;
        FoundryData1710.NS = nativeId;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> registry;
        try {
            registry = Class.forName(API + "TinkerRegistry", true, loader);
        } catch (ClassNotFoundException | LinkageError absent) {
            return; // no 1.12.2 Tinkers' Construct API in the pack
        }
        try {
            if (type == PackType.SERVER_DATA) data(registry, out);
            else client(registry, out);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read the Tinkers' Construct 1.12.2 add-on registrations", e);
        }
    }

    // ---- reading -----------------------------------------------------------------------------------------------------------------

    /** Every add-on material: the registry's, and those of material integrations whose registration step never ran. */
    private static List<Mat> materials(Class<?> registry, Set<String> nativeMaterials) throws ReflectiveOperationException {
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        List<Object> all = new ArrayList<>();
        for (Object m : new LinkedHashSet<>(declaredMap(registry, "materials").values())) {
            if (m != null && seen.put(m, true) == null) all.add(m);
        }
        for (Object integration : integrations(registry)) {
            Object m = field(integration, "material");
            if (m != null && seen.put(m, true) == null) all.add(m);
        }
        Method trace = registry.getMethod("getTrace", Class.forName(API + "materials.Material", false, registry.getClassLoader()));
        List<Mat> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Object m : all) {
            String identifier = (String) field(m, "identifier");
            String path = FoundryData1122.path(identifier);
            if (path.isEmpty() || path.equals("unknown")) continue;
            boolean nativeOne = nativeMaterials.contains(path);
            String ns;
            if (nativeOne) {
                ns = FoundryData1710.NS;
            } else {
                ns = namespace(trace.invoke(null, m));
            }
            String id = ns + ":" + path;
            if (!ids.add(id)) continue;
            out.add(new Mat(m, identifier, id, nativeOne));
        }
        return out;
    }

    /**
     * The namespace of a material in the installed Tinkers: the mod that registered it. One an add-on only queued is registered by the original's own step
     * ({@link MeltingTable1122}, as Tinkers) and has no owner of its own: it keeps the name it has in saved tools, which is the one of a material without an owner.
     */
    static String namespace(Object owner) {
        String ns = owner instanceof ModContainer c && c.getModId() != null ? FoundryData1122.path(c.getModId()) : "";
        return ns.isEmpty() || ns.equals("tconstruct") ? FoundryData1710.MATERIAL_NS : ns;
    }

    private static List<?> integrations(Class<?> registry) {
        try {
            return new ArrayList<>((Collection<?>) registry.getMethod("getMaterialIntegrations").invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return List.of();
        }
    }

    /** The trait objects by identifier, from the trait and modifier registries. */
    private static Map<String, Object> traitObjects(Class<?> registry) throws ReflectiveOperationException {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String name : new String[] {"traits", "modifiers"}) {
            for (var e : declaredMap(registry, name).entrySet()) {
                if (e.getKey() instanceof String k && e.getValue() != null) out.putIfAbsent(k, e.getValue());
            }
        }
        return out;
    }

    // ---- server data -------------------------------------------------------------------------------------------------------------

    private static void data(Class<?> registry, Map<String, Supplier<byte[]>> out) throws ReflectiveOperationException {
        FoundryOut w = new FoundryOut(out, "foundry1122");
        Set<String> nativeMaterials = FoundryOut.nativeNames("tinkering/materials/definition");
        Set<String> nativeModifiers = FoundryOut.nativeModifiers();
        Set<String> nativeAlloys = FoundryOut.nativeNames("recipe/smeltery/alloys");
        String standIn = NativeTinkers.standIn(NativeTinkers.STANDIN_1122) ? NativeTinkers.STANDIN_1122 : null;
        String library = NativeTinkers.library(FoundryData1710.NS);
        OreNames ores = new OreNames();
        Set<String> standInTraits = new LinkedHashSet<>();

        List<Mat> mats = materials(registry, nativeMaterials);
        Set<String> written = new HashSet<>();
        for (Mat mat : mats) {
            if (mat.nativeOne()) {
                w.skipped("materials (already native)");
                continue;
            }
            if (writeMaterial(w, mat, nativeModifiers, standIn, standInTraits)) written.add(mat.id());
        }
        for (Mat mat : mats) {
            if (!written.contains(mat.id())) continue;
            materialItems(w, mat, ores);
            materialFluid(w, mat);
        }
        integrations(w, registry, library, written);
        melting(w, registry, ores, library);
        for (boolean basin : new boolean[] {false, true}) casting(w, registry, basin, ores);
        alloys(w, registry, nativeAlloys);
        fuels(w, registry);
        entityMelting(w, registry);
        modifiers(w, registry, nativeModifiers, standIn, standInTraits, ores);
        if (standIn != null) {
            for (String trait : standInTraits) {
                w.put("data/" + standIn + "/tinkering/modifiers/" + FoundryData1122.path(trait) + ".json",
                        FoundryData1710.standInModifier(standIn + ":legacy_trait", "trait", trait), "modifiers (stand-in, run the add-on's trait code)");
            }
        }
        report(w, registry, standIn);
    }

    private static boolean writeMaterial(FoundryOut w, Mat mat, Set<String> nativeModifiers, String standIn, Set<String> standInTraits)
            throws ReflectiveOperationException {
        Object m = mat.material();
        Method getStats = Declared.publicMethod(m.getClass(), "getStats", String.class);
        Object head = getStats.invoke(m, "head");
        Object handle = getStats.invoke(m, "handle");
        Object extra = getStats.invoke(m, "extra");
        Object bow = getStats.invoke(m, "bow");
        Object bowString = getStats.invoke(m, "bowstring");
        FoundryData1122.Head h = head == null ? null : new FoundryData1122.Head(intField(head, "durability"), floatField(head, "miningspeed"),
                floatField(head, "attack"), intField(head, "harvestLevel"));
        FoundryData1122.Handle hd = handle == null ? null : new FoundryData1122.Handle(floatField(handle, "modifier"), intField(handle, "durability"));
        FoundryData1122.Bow b = bow == null ? null : new FoundryData1122.Bow(floatField(bow, "drawspeed"), floatField(bow, "range"), floatField(bow, "bonusDamage"));
        JsonObject stats = FoundryData1122.stats(new FoundryData1122.Stats(h, hd, extra != null, b, bowString != null));
        if (stats == null) {
            w.skipped("materials (no tool stats)");
            return false;
        }
        ResourceLocation id = ResourceLocation.parse(mat.id());
        String base = "data/" + id.getNamespace() + "/tinkering/materials/";
        boolean craftable = (boolean) Declared.publicMethod(m.getClass(), "isCraftable").invoke(m);
        w.put(base + "definition/" + id.getPath() + ".json", FoundryData1122.definition(h == null ? 0 : h.harvestLevel(), craftable), "materials");
        w.put(base + "stats/" + id.getPath() + ".json", stats, "material stats");
        // traits: the material's map holds the default list and one list per stat type
        Map<String, Integer> defaults = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> perStat = new TreeMap<>();
        Object traitMap = field(m, "traits");
        if (traitMap instanceof Map<?, ?> map) {
            for (var e : map.entrySet()) {
                String stat = e.getKey() instanceof String s ? FoundryData1122.statType(s) : null;
                Map<String, Integer> into = stat == null ? defaults : perStat.computeIfAbsent(stat, k -> new LinkedHashMap<>());
                if (!(e.getValue() instanceof Collection<?> traits)) continue;
                for (Object trait : traits) {
                    FoundryData1122.Trait t = trait(trait);
                    if (t == null) continue;
                    String modifier = FoundryData1122.traitModifier(t.name(), nativeModifiers, standIn);
                    if (modifier == null) {
                        w.skipped("material traits (no native modifier of that name)");
                        continue;
                    }
                    if (standIn != null && modifier.startsWith(standIn + ":")) standInTraits.add(t.name());
                    FoundryData1122.addTrait(into, modifier, t.level());
                }
            }
        }
        JsonObject traits = FoundryData1122.traits(defaults, perStat);
        if (traits != null) w.put(base + "traits/" + id.getPath() + ".json", traits, "material traits");
        return true;
    }

    /** A trait's base name and level: {@code AbstractTraitLeveled} says them, other traits by their identifier. */
    private static FoundryData1122.Trait trait(Object trait) {
        if (trait == null) return null;
        Object name = field(trait, "name");
        Object levels = field(trait, "levels");
        if (name instanceof String n && levels instanceof Integer l) return new FoundryData1122.Trait(n, l);
        try {
            String identifier = (String) Declared.publicMethod(trait.getClass(), "getIdentifier").invoke(trait);
            return identifier == null ? null : new FoundryData1122.Trait(identifier, 1);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The material's own items ({@code RecipeMatch}): {@code material} recipes. */
    private static void materialItems(FoundryOut w, Mat mat, OreNames ores) {
        Object items = field(mat.material(), "items");
        if (!(items instanceof Collection<?> matches)) return;
        Set<String> seen = new HashSet<>();
        for (Object match : List.copyOf(matches)) {
            JsonObject ingredient = ingredient(match, ores);
            int[] nv = FoundryData1122.materialValue(intField(match, "amountNeeded"), intField(match, "amountMatched"));
            if (ingredient == null || nv == null) {
                w.skipped("material items");
                continue;
            }
            if (!seen.add(ingredient.toString())) continue;
            w.recipe("material", FoundryData1122.materialRecipe(w.recipeId("material"), ingredient, mat.id(), nv));
        }
    }

    /** A castable material's parts cast from and melt back into its fluid, one ingot (90 mB) per material unit. */
    private static void materialFluid(FoundryOut w, Mat mat) throws ReflectiveOperationException {
        Object m = mat.material();
        if (!(boolean) Declared.publicMethod(m.getClass(), "isCastable").invoke(m)) return;
        Fluid fluid = (Fluid) Declared.publicMethod(m.getClass(), "getFluid").invoke(m);
        String fluidId = fluidId(fluid);
        if (fluidId == null) {
            w.skipped("material fluid casting (no fluid)");
            return;
        }
        int temperature = FoundryData1122.temperature(fluid.getTemperature());
        w.recipe("material_fluid", FoundryData1710.materialFluid(w.recipeId("material_fluid"), fluidId, 90, mat.id(), temperature));
        w.recipe("material_melting", FoundryData1710.materialMelting(w.recipeId("material_melting"), mat.id(), fluidId, 90, temperature));
    }

    /**
     * An integration with a fluid and an ore suffix: its ingots, nuggets and blocks are made in the part builder (non-native materials),
     * melt (with its ores and dusts) and are cast, by common tag. 1.12.2 Tinkers' integration module did this; a fluid of the native mod
     * already has these recipes there.
     */
    /** The registered material whose fluid is {@code fluid}, or null. */
    private static Object materialOf(Class<?> registry, Fluid fluid) throws ReflectiveOperationException {
        for (Object m : declaredMap(registry, "materials").values()) {
            if (m != null && field(m, "fluid") == fluid) return m;
        }
        return null;
    }

    private static void integrations(FoundryOut w, Class<?> registry, String library, Set<String> written) throws ReflectiveOperationException {
        // material integrations, then the add-ons' own registerOredictMeltingCasting calls (recorded, the original builds nothing here)
        Map<String, Object[]> entries = new LinkedHashMap<>();
        for (Object integration : integrations(registry)) {
            if (field(integration, "oreSuffix") instanceof String suffix && !suffix.isEmpty() && field(integration, "fluid") instanceof Fluid f) {
                entries.putIfAbsent(suffix, new Object[] {f, field(integration, "material")});
            }
        }
        for (var e : OredictCasting1122.recorded().entrySet()) {
            if (e.getValue() instanceof Fluid f) entries.putIfAbsent(e.getKey(), new Object[] {f, materialOf(registry, f)});
        }
        for (var entry : entries.entrySet()) {
            String suffix = entry.getKey();
            Fluid fluid = (Fluid) entry.getValue()[0];
            String fluidId = fluidId(fluid);
            if (fluidId == null || fluidId.startsWith(FoundryData1710.NS + ":")) {
                w.skipped("ore dictionary melting and casting (native fluid, native recipes)");
                continue;
            }
            int temperature = fluid.getTemperature();
            Object material = entry.getValue()[1];
            String materialPath = material == null ? null : FoundryData1122.path((String) field(material, "identifier"));
            String materialId = null;
            if (materialPath != null) {
                materialId = namespace(traceOf(registry, material)) + ":" + materialPath;
                if (!written.contains(materialId)) materialId = null; // a native material, or one without tool stats
            }
            for (FoundryData1122.Shape shape : FoundryData1122.SHAPES) {
                if (OreDictionary.getOres(shape.orePrefix() + suffix, false).isEmpty()) continue;
                String tag = FoundryData1122.commonTag(shape, suffix);
                JsonObject melt = FoundryData1122.melting(w.recipeId("melting"), FoundryData1122.tag(tag), fluidId, shape.legacyAmount(), temperature);
                melt.add("neoforge:conditions", FoundryData1122.tagFilled(library, tag));
                w.recipe("melting", melt);
                if (shape.castable()) {
                    boolean basin = shape.cast() == null;
                    int amount = shape.legacyAmount();
                    int cool = Math.max(1, FoundryData1710.meltTime(FoundryData1122.temperature(temperature), FoundryData1710.amount(amount)) * 3 / 4);
                    if (basin) {
                        JsonObject cast = FoundryData1122.casting(w.recipeId("casting_basin"), true, null, false, fluidId, amount, FoundryData1122.tag(tag), cool);
                        cast.add("neoforge:conditions", FoundryData1122.tagFilled(library, tag));
                        w.recipe("casting_basin", cast);
                    } else {
                        for (String use : new String[] {"multi_use", "single_use"}) {
                            JsonObject cast = FoundryData1122.casting(w.recipeId("casting_table"), false,
                                    FoundryData1122.tag(FoundryData1710.NS + ":casts/" + use + "/" + shape.cast()), use.equals("single_use"),
                                    fluidId, amount, FoundryData1122.tag(tag), cool);
                            cast.add("neoforge:conditions", FoundryData1122.tagFilled(library, tag));
                            w.recipe("casting_table", cast);
                        }
                    }
                }
                if (materialId != null && (shape.orePrefix().equals("ingot") || shape.orePrefix().equals("nugget") || shape.orePrefix().equals("block"))) {
                    int[] nv = FoundryData1122.materialValue(1, shape.legacyAmount());
                    JsonObject recipe = FoundryData1122.materialRecipe(w.recipeId("material"), FoundryData1122.tag(tag), materialId, nv);
                    recipe.add("neoforge:conditions", FoundryData1122.tagFilled(library, tag));
                    w.recipe("material", recipe);
                }
            }
        }
    }

    private static void melting(FoundryOut w, Class<?> registry, OreNames ores, String library) throws ReflectiveOperationException {
        for (Object recipe : (Collection<?>) registry.getMethod("getAllMeltingRecipies").invoke(null)) {
            if (OredictCasting1122.own(recipe)) continue; // the native mod's own, or written by integrations()
            FluidStack output = field(recipe, "output") instanceof FluidStack s ? s : null;
            String fluidId = output == null ? null : fluidId(output.getFluid());
            Object input = field(recipe, "input");
            JsonObject ingredient = input == null ? null : ingredient(input, ores);
            if (fluidId == null || ingredient == null || output.amount <= 0) {
                w.skipped("melting");
                continue;
            }
            if (toolPartInput(input)) {
                w.skipped("melting (tool part: the native mod melts its parts by material)");
                continue;
            }
            if (ingredient.has("item") && FoundryData1710.coveredNatively(ingredient.get("item").getAsString())) {
                w.skipped("melting (vanilla, native has its own)");
                continue;
            }
            // the output is what the matched items melt into; the native recipe melts one item
            int amount = Math.max(1, output.amount / Math.max(1, intField(input, "amountNeeded")));
            JsonObject json = FoundryData1122.melting(w.recipeId("melting"), ingredient, fluidId, amount, intField(recipe, "temperature"));
            if (ingredient.has("tag")) json.add("neoforge:conditions", FoundryData1122.tagFilled(library, ingredient.get("tag").getAsString()));
            w.recipe("melting", json);
        }
    }

    /** Whether a melting input (a {@code RecipeMatch}) matches tool parts: the 1.12.2 smeltery melts every part of every castable material. */
    private static boolean toolPartInput(Object match) {
        try {
            if (Declared.publicMethod(match.getClass(), "getInputs").invoke(match) instanceof List<?> inputs) {
                for (Object stack : inputs) if (stack instanceof ItemStack s && toolPart(s)) return true;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
        return false;
    }

    /** Whether the stack is a 1.12.2 tool part ({@code IToolPart}): the native mod casts its parts from every material's fluid itself. */
    private static boolean toolPart(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        try {
            Class<?> part = Class.forName(API + "tools.IToolPart", false, Thread.currentThread().getContextClassLoader());
            return part.isInstance(stack.getItem());
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static void casting(FoundryOut w, Class<?> registry, boolean basin, OreNames ores) throws ReflectiveOperationException {
        String kind = basin ? "casting_basin" : "casting_table";
        for (Object recipe : (Collection<?>) registry.getMethod(basin ? "getAllBasinCastingRecipes" : "getAllTableCastingRecipes").invoke(null)) {
            try {
                ItemStack result = (ItemStack) Declared.publicMethod(recipe.getClass(), "getResult").invoke(recipe);
                FluidStack fluid = (FluidStack) Declared.publicMethod(recipe.getClass(), "getFluid").invoke(recipe);
                String outputId = itemId(result);
                String fluidId = fluid == null ? null : fluidId(fluid.getFluid());
                if (FoundryData1710.coveredNatively(outputId)) {
                    w.skipped(kind + " (vanilla output, native has its own)");
                    continue;
                }
                JsonObject cast = null;
                Object match = field(recipe, "cast");
                String shape = match == null ? null : castShape(match);
                if (match != null && shape == null) {
                    cast = ingredient(match, ores);
                    if (cast == null) {
                        w.skipped(kind + (toolPart(result) ? " (tool part: the native part casting makes it from material_fluid)"
                                : " (a cast this game does not have)"));
                        continue;
                    }
                }
                if (outputId == null || fluidId == null || fluid.amount <= 0) {
                    w.skipped(kind);
                    continue;
                }
                boolean consumes = (boolean) Declared.publicMethod(recipe.getClass(), "consumesCast").invoke(recipe);
                int time = (int) Declared.publicMethod(recipe.getClass(), "getTime").invoke(recipe);
                JsonObject made = Tinkers1122On1710.castShape(result) != null ? FoundryData1122.item(outputId) : FoundryOut.output(Stacks1122.toModern(result));
                if (shape != null) { // the original's ingot, nugget or gem cast: the native casts of the shape
                    for (String use : new String[] {"multi_use", "single_use"}) {
                        w.recipe(kind, FoundryData1122.casting(w.recipeId(kind), basin, FoundryData1122.tag(FoundryData1710.NS + ":casts/" + use + "/" + shape),
                                use.equals("single_use"), fluidId, fluid.amount, made, time));
                    }
                    continue;
                }
                w.recipe(kind, FoundryData1122.casting(w.recipeId(kind), basin, cast, consumes, fluidId, fluid.amount, made, time));
            } catch (NoSuchMethodException e) {
                w.skipped(kind + " (not a plain casting recipe)");
            }
        }
    }

    /** The shape of a casting recipe's cast when it is one of the original's ({@code TinkerSmeltery.castIngot}...), or null. */
    private static String castShape(Object match) throws ReflectiveOperationException {
        List<?> inputs = (List<?>) Declared.publicMethod(match.getClass(), "getInputs").invoke(match);
        return inputs == null || inputs.isEmpty() ? null : Tinkers1122On1710.castShape(inputs.get(0));
    }

    private static void alloys(FoundryOut w, Class<?> registry, Set<String> nativeAlloys) throws ReflectiveOperationException {
        for (Object alloy : (Collection<?>) registry.getMethod("getAlloys").invoke(null)) {
            FluidStack result = (FluidStack) Declared.publicMethod(alloy.getClass(), "getResult").invoke(alloy);
            List<?> parts = (List<?>) Declared.publicMethod(alloy.getClass(), "getFluids").invoke(alloy);
            String resultId = result == null ? null : fluidId(result.getFluid());
            List<String> inputs = new ArrayList<>();
            List<Integer> amounts = new ArrayList<>();
            boolean ok = resultId != null && parts != null;
            if (ok) {
                for (Object p : parts) {
                    String id = p instanceof FluidStack s ? fluidId(s.getFluid()) : null;
                    if (id == null) {
                        ok = false;
                        break;
                    }
                    inputs.add(id);
                    amounts.add(((FluidStack) p).amount);
                }
            }
            if (!ok || inputs.size() < 2) {
                w.skipped("alloys");
                continue;
            }
            if (FoundryOut.nativeAlloy(resultId, nativeAlloys)) {
                w.skipped("alloys (native has its own)");
                continue;
            }
            int temperature = FoundryData1122.temperature(result.getFluid().getTemperature());
            w.recipe("alloy", FoundryData1710.alloy(w.recipeId("alloy"), inputs, amounts, resultId, result.amount, temperature));
        }
    }

    private static void fuels(FoundryOut w, Class<?> registry) throws ReflectiveOperationException {
        for (var e : declaredMap(registry, "smelteryFuels").entrySet()) {
            if (!(e.getKey() instanceof FluidStack fuel) || fuel.getFluid() == null) continue;
            String id = fluidId(fuel.getFluid());
            if (id == null || id.equals("minecraft:lava") || id.equals(FoundryData1710.NS + ":blazing_blood")) {
                w.skipped("fuels (native has its own)");
                continue;
            }
            int duration = e.getValue() instanceof Number n ? n.intValue() : 80;
            // the 1.12.2 duration is for the registered amount; the native fuel burns 50 mB at a time
            int per50 = Math.max(1, Math.round(duration * 50f / Math.max(1, FoundryData1710.amount(Math.max(1, fuel.amount)))));
            w.recipe("melting_fuel", FoundryData1122.fuel(w.recipeId("melting_fuel"), id, per50, fuel.getFluid().getTemperature()));
        }
    }

    private static void entityMelting(FoundryOut w, Class<?> registry) throws ReflectiveOperationException {
        for (var e : declaredMap(registry, "entityMeltingRegistry").entrySet()) {
            FluidStack result = e.getValue() instanceof FluidStack s ? s : null;
            ResourceLocation entity = e.getKey() == null ? null : ResourceLocation.tryParse(e.getKey().toString().toLowerCase(java.util.Locale.ROOT));
            String fluidId = result == null ? null : fluidId(result.getFluid());
            if (entity == null || fluidId == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(entity) || entity.getNamespace().equals("minecraft")) {
                w.skipped("entity melting");
                continue;
            }
            w.recipe("entity_melting", FoundryData1122.entityMelting(w.recipeId("entity_melting"), entity.toString(), fluidId, result.amount));
        }
    }

    /**
     * Add-on modifiers applied with items ({@code TinkerRegistry.registerModifier}): an extra input recipe of the native modifier of the
     * same name, or with the stand-in, a recipe of its modifier that runs the add-on's code.
     */
    private static void modifiers(FoundryOut w, Class<?> registry, Set<String> nativeModifiers, String standIn, Set<String> standInTraits,
                                  OreNames ores) throws ReflectiveOperationException {
        for (var e : declaredMap(registry, "modifiers").entrySet()) {
            Object modifier = e.getValue();
            if (!(e.getKey() instanceof String identifier) || modifier == null) continue;
            if (ToolStandIns1122.OWN_MODIFIERS.contains(identifier)) continue; // the original's own: the native mod has its versions
            Object items = field(modifier, "items");
            if (!(items instanceof Collection<?> matches) || matches.isEmpty()) continue;
            FoundryData1122.Trait t = trait(modifier);
            String name = t == null ? identifier : t.name();
            String result = FoundryData1122.traitModifier(name, nativeModifiers, standIn);
            if (result == null) {
                w.skipped("modifiers (no native modifier of that name)");
                continue;
            }
            if (standIn != null && result.startsWith(standIn + ":")) standInTraits.add(name);
            List<JsonObject> ingredients = new ArrayList<>();
            for (Object match : List.copyOf(matches)) {
                JsonObject ingredient = ingredient(match, ores);
                if (ingredient == null) continue;
                for (int i = 0; i < Math.max(1, intField(match, "amountNeeded")) && ingredients.size() < 5; i++) ingredients.add(ingredient);
                break; // the first match is the modifier's main recipe; the others are alternatives
            }
            if (ingredients.isEmpty()) {
                w.skipped("modifiers (no item this game has)");
                continue;
            }
            JsonObject recipe = FoundryData1710.modifier(w.recipeId("modifier"), result, List.of());
            var array = new com.google.gson.JsonArray();
            ingredients.forEach(array::add);
            recipe.add("inputs", array);
            w.recipe("modifier", recipe);
        }
    }

    private static void report(FoundryOut w, Class<?> registry, String standIn) throws ReflectiveOperationException {
        Collection<?> toolTypes = declaredCollection(registry, "tools");
        Set<String> toolNames = new java.util.TreeSet<>();
        for (Object tool : toolTypes) {
            if (tool == null) continue;
            toolNames.add(tool.getClass().getSimpleName());
            // no tool station here builds it: not offered in a creative tab (or JEI, which lists the tabs)
            if (tool instanceof legacyconnector.v1_12_2.net.minecraft.item.Item item) item.setCreativeTab(null);
        }
        int drying = declaredCollection(registry, "dryingRegistry").size();
        // a native tool is a different item with its own definition: an add-on's ToolCore tools stay 1.12.2 items without a tool station recipe
        LOG.info("Tinkers' Construct 1.12.2 add-on registrations exported to {}:{}\n  not mapped (no equivalent there, kept in the API library): "
                        + "{} tool types {}, {} drying rack recipes{}", NativeTinkers.displayName(FoundryData1710.NS), w.summary(), toolTypes.size(), toolNames, drying,
                standIn != null ? "" : ", trait code with no native modifier of that name (the optional " + NativeTinkers.STANDIN_1122 + " stand-in runs it)");
    }

    // ---- client ------------------------------------------------------------------------------------------------------------------

    private static void client(Class<?> registry, Map<String, Supplier<byte[]>> out) throws ReflectiveOperationException {
        Set<String> nativeMaterials = FoundryOut.nativeNames("tinkering/materials/definition");
        JsonObject lang = new JsonObject();
        for (Mat mat : materials(registry, nativeMaterials)) {
            if (mat.nativeOne()) continue;
            Object m = mat.material();
            ResourceLocation id = ResourceLocation.parse(mat.id());
            Object color = field(m, "materialTextColor");
            JsonObject info = FoundryData1122.renderInfo(color instanceof Integer c ? c : 0xFFFFFF);
            byte[] bytes = info.toString().getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + id.getNamespace() + "/tinkering/materials/" + id.getPath() + ".json", () -> bytes);
            String name = localized(m, mat.identifier());
            lang.addProperty("material." + id.getNamespace() + "." + id.getPath(), name);
        }
        if (NativeTinkers.standIn(NativeTinkers.STANDIN_1122)) {
            for (var e : traitObjects(registry).entrySet()) {
                FoundryData1122.Trait t = trait(e.getValue());
                if (t == null) continue;
                String key = "modifier." + NativeTinkers.STANDIN_1122 + "." + FoundryData1122.path(t.name());
                if (!lang.has(key)) lang.addProperty(key, localized(e.getValue(), t.name()));
                try {
                    Object desc = Declared.publicMethod(e.getValue().getClass(), "getLocalizedDesc").invoke(e.getValue());
                    if (desc instanceof String d && !d.isBlank() && !lang.has(key + ".description")) {
                        lang.addProperty(key + ".description", d);
                        lang.addProperty(key + ".flavor", d);
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                    // no description
                }
            }
        }
        if (lang.size() > 0) {
            byte[] bytes = lang.toString().getBytes(StandardCharsets.UTF_8);
            out.put(LANG, () -> bytes);
        }
    }

    private static String localized(Object owner, String fallback) {
        try {
            Object n = Declared.publicMethod(owner.getClass(), "getLocalizedName").invoke(owner);
            if (n instanceof String s && !s.isBlank() && !s.contains(".name")) return s;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // the translation is not there
        }
        StringBuilder sb = new StringBuilder();
        for (String part : FoundryData1122.path(fallback).split("_")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    // ---- conversion --------------------------------------------------------------------------------------------------------------

    /** The ingredient of a {@code RecipeMatch}: an item, or the common tag of its ore name; null when this game has no such item. */
    private static JsonObject ingredient(Object match, OreNames ores) {
        String kind = match.getClass().getSimpleName();
        if (kind.endsWith("Oredict")) {
            Object entry = field(match, "oredictEntry");
            String ore = entry instanceof List<?> list ? ores.nameOf(list) : null;
            return ore == null ? null : FoundryData1122.tag(OreDictBridge.tagFor(ore).toString());
        }
        Object template = field(match, "template");
        if (template == null && field(match, "itemStacks") instanceof List<?> stacks && stacks.size() == 1) template = stacks.get(0);
        String id = template instanceof ItemStack s ? itemId(s) : null;
        return id == null ? null : FoundryData1122.item(id);
    }

    private static String itemId(ItemStack legacy) {
        if (legacy == null || legacy.isEmpty()) return null;
        String shape = Tinkers1122On1710.castShape(legacy);
        if (shape != null) { // a recipe that makes one of the original's casts: the native gold cast of the shape
            var id = ResourceLocation.fromNamespaceAndPath(NativeTinkers.id(), shape + "_cast");
            return BuiltInRegistries.ITEM.containsKey(id) ? id.toString() : null;
        }
        try {
            var modern = Stacks1122.toModern(legacy);
            if (modern == null || modern.isEmpty()) return null;
            return BuiltInRegistries.ITEM.getKey(modern.getItem()).toString();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The native fluid of the same name, else the hosted legacy fluid's modern id. */
    private static String fluidId(Fluid fluid) {
        if (fluid == null) return null;
        String nativeFluid = FoundryData1710.nativeFluid(fluid.getName(), id -> BuiltInRegistries.FLUID.containsKey(ResourceLocation.parse(id)));
        if (nativeFluid != null) return nativeFluid;
        var modern = FluidBridge1122.modernOf(fluid);
        if (modern == null) return null;
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(modern);
        return key == null || key.getPath().equals("empty") ? null : key.toString();
    }

    /** Ore names by their stacks, built on first use: {@code RecipeMatch.Oredict} keeps a copy of the list, not the name. */
    private static final class OreNames {
        private Map<String, List<String>> index;

        String nameOf(List<?> stacks) {
            if (index == null) {
                Map<String, List<String>> byName = new HashMap<>();
                for (String name : OreDictionary.getOreNames()) byName.put(name, keys(OreDictionary.getOres(name, false)));
                index = FoundryData1122.oreIndex(byName);
            }
            List<String> k = new ArrayList<>(keys(stacks));
            Collections.sort(k);
            List<String> names = index.get(String.join(",", k));
            return names == null ? null : FoundryData1122.pickOreName(names);
        }

        private static List<String> keys(List<?> stacks) {
            List<String> out = new ArrayList<>();
            for (Object o : stacks) {
                if (o instanceof ItemStack s && !s.isEmpty()) out.add(System.identityHashCode(s.getItem()) + "@" + s.mcc$rawDamage());
            }
            return out;
        }
    }

    // ---- reflection --------------------------------------------------------------------------------------------------------------

    private static Object traceOf(Class<?> registry, Object material) {
        try {
            return registry.getMethod("getTrace", Class.forName(API + "materials.Material", false, registry.getClassLoader())).invoke(null, material);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Object field(Object owner, String name) {
        for (Class<?> c = owner.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(owner);
            } catch (NoSuchFieldException ignored) {
                // superclass
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    private static int intField(Object owner, String name) {
        return field(owner, name) instanceof Number n ? n.intValue() : 0;
    }

    private static float floatField(Object owner, String name) {
        return field(owner, name) instanceof Number n ? n.floatValue() : 0f;
    }

    private static Map<?, ?> declaredMap(Class<?> owner, String name) throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null) instanceof Map<?, ?> m ? m : Map.of();
    }

    private static Collection<?> declaredCollection(Class<?> owner, String name) throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null) instanceof Collection<?> c ? c : List.of();
    }
}
