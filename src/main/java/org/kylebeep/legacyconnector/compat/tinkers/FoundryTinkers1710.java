package org.kylebeep.legacyconnector.compat.tinkers;

import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label: keyed by the mod ids {@code tconstruct} (legacy) and {@code modernfoundry} (native, the 1.21.1 Tinkers' Construct
 * successor). Mirrors {@code FoundryMaterials1122} for the 1.7.10 lane: the legacy Tinkers' Construct library keeps running for the
 * add-ons that call it, and everything it and its add-ons register is also written as Modern Foundry data: tool materials (definition,
 * stats, traits, bow limbs), the items that make parts of a material, the molten fluid casting and melting of materials, smeltery
 * melting, casting table and basin recipes, alloys, smeltery fuels, and alternative inputs for native modifiers. Switch:
 * {@code bridges.tconstruct1710.enabled}. What has no Modern Foundry counterpart (tool types, tool parts' item classes, custom
 * modifiers, drying rack) stays in the legacy library and is counted in the log.
 */
public final class FoundryTinkers1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FoundryTinkers");
    private static final String LIB = "tconstruct.library.";

    private FoundryTinkers1710() {}

    public static void register() {
        GeneratedPack.addRecipeContributor(FoundryTinkers1710::contribute);
        GeneratedPack.addContributor(FoundryTinkers1710::client);
    }

    /**
     * Client resources of the exported materials: the translation ({@code material.<ns>.<path>}, the key Modern Foundry shows) and the
     * render info (colour) its part and tool models are tinted with. Without them a part shows no name and the default grey.
     */
    static void client(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES || !LegacyConfig.bridgeEnabled("tconstruct1710")) return;
        String nativeId = NativeTinkers.id();
        if (nativeId == null) return;
        FoundryData1710.NS = nativeId;
        try {
            Class<?> registry = Class.forName(LIB + "TConstructRegistry", true, Thread.currentThread().getContextClassLoader());
            Set<String> nativeMaterials = FoundryOut.nativeNames("tinkering/materials/definition");
            Map<?, ?> tool = (Map<?, ?>) registry.getField("toolMaterials").get(null);
            JsonObject lang = new JsonObject();
            int count = 0;
            for (Object m : tool.values()) {
                String name = (String) get(m, "materialName");
                String snake = FoundryData1710.snake(name);
                if (snake.isEmpty() || nativeMaterials.contains(snake)) continue;
                int color = FoundryData1710.color((Integer) get(m, "primaryColor"), (String) get(m, "tipStyle"));
                byte[] info = FoundryData1710.renderInfo(color, snake).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.put("assets/" + FoundryData1710.MATERIAL_NS + "/tinkering/materials/" + snake + ".json", () -> info);
                lang.addProperty("material." + FoundryData1710.MATERIAL_NS + "." + snake, displayName(m, snake));
                count++;
            }
            if (count > 0) {
                byte[] bytes = lang.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.put("assets/legacyconnector_tinkers/lang/en_us.json", () -> bytes);
                LOG.info("Legacy Tinkers' Construct materials exported to {} client resources: {} names and render infos", NativeTinkers.displayName(nativeId), count);
            }
        } catch (ClassNotFoundException ignored) {
            // no legacy Tinkers' Construct library loaded
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read the legacy Tinkers' Construct material names", e);
        }
    }

    /** The material's name as the original shows it: its translation, the {@code displayName} it cached, else the capitalised id. */
    private static String displayName(Object m, String snake) {
        try {
            String key = (String) get(m, "localizationString");
            String translated = key == null ? null : org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.get("en_us", key);
            if (FoundryData1710.isName(translated, key)) return translated;
            Object localized = Declared.publicMethod(m.getClass(), "localizedName").invoke(m);
            if (localized instanceof String s && FoundryData1710.isName(s, key)) return s;
            if (get(m, "displayName") instanceof String s && FoundryData1710.isName(s, key)) return s;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // the translation is not available here
        }
        return FoundryData1710.title(snake);
    }

    static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || !LegacyConfig.bridgeEnabled("tconstruct1710")) return;
        String nativeId = NativeTinkers.id();
        if (nativeId == null) return;
        FoundryData1710.NS = nativeId;
        nativeAlloys = null;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            Class<?> registry = Class.forName(LIB + "TConstructRegistry", true, loader);
            FoundryOut w = new FoundryOut(out, "foundry");
            Set<String> nativeMaterials = FoundryOut.nativeNames("tinkering/materials/definition");
            Set<String> nativeModifiers = FoundryOut.nativeModifiers();
            Map<String, String> materialIds = materials(registry, w, nativeMaterials);
            materialItems(loader, w, materialIds);
            smeltery(loader, registry, w);
            modifiers(registry, w, nativeModifiers);
            report(loader, registry, w);
        } catch (ClassNotFoundException ignored) {
            // no legacy Tinkers' Construct library loaded
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read the legacy Tinkers' Construct registrations", e);
        }
    }

    // ---- materials ---------------------------------------------------------------------------------------------------------------

    /** Writes the materials Modern Foundry lacks; returns the legacy material name (snake_case) to native material id for all of them. */
    private static Map<String, String> materials(Class<?> registry, FoundryOut w, Set<String> nativeMaterials) throws ReflectiveOperationException {
        Map<?, ?> tool = (Map<?, ?>) registry.getField("toolMaterials").get(null);
        Map<?, ?> bows = (Map<?, ?>) registry.getField("bowMaterials").get(null);
        Map<String, String> ids = new LinkedHashMap<>(); // legacy material id (as string) -> native id
        for (Map.Entry<?, ?> e : tool.entrySet()) {
            Object m = e.getValue();
            String name = (String) get(m, "materialName");
            String snake = FoundryData1710.snake(name);
            if (snake.isEmpty()) {
                w.skipped("materials");
                continue;
            }
            if (nativeMaterials.contains(snake)) {
                ids.put(String.valueOf(e.getKey()), FoundryData1710.NS + ":" + snake);
                w.skipped("materials (already native)");
                continue;
            }
            Object bow = bows.get(e.getKey());
            FoundryData1710.Material material = new FoundryData1710.Material(name, (Integer) get(m, "harvestLevel"), (Integer) get(m, "durability"),
                    (Integer) get(m, "miningspeed"), (Integer) get(m, "attack"), (Float) get(m, "handleModifier"), (Integer) get(m, "reinforced"),
                    (Float) get(m, "stonebound"), bow == null ? null : (Integer) get(bow, "drawspeed"), bow == null ? null : (Float) get(bow, "flightSpeedMax"),
                    bow == null ? null : (Integer) get(bow, "durability"), true);
            String base = "data/" + FoundryData1710.MATERIAL_NS + "/tinkering/materials/";
            w.put(base + "definition/" + snake + ".json", FoundryData1710.definition(material), "materials");
            w.put(base + "stats/" + snake + ".json", FoundryData1710.stats(material), "material stats");
            JsonObject traits = FoundryData1710.traits(material);
            if (traits != null) w.put(base + "traits/" + snake + ".json", traits, "material traits");
            ids.put(String.valueOf(e.getKey()), FoundryData1710.MATERIAL_NS + ":" + snake);
        }
        return ids;
    }

    /** {@code PatternBuilder.registerMaterial / registerFullMaterial}: items that make parts of a material, and what they melt to. */
    private static void materialItems(ClassLoader loader, FoundryOut w, Map<String, String> materialIds) throws ReflectiveOperationException {
        Class<?> builderClass = Class.forName(LIB + "crafting.PatternBuilder", true, loader);
        Object builder = builderClass.getField("instance").get(null);
        List<?> keys = (List<?>) builderClass.getField("materials").get(builder);
        Map<?, ?> sets = (Map<?, ?>) builderClass.getField("materialSets").get(builder);
        Class<?> smelteryClass = Class.forName(LIB + "crafting.Smeltery", true, loader);
        Set<String> seen = new HashSet<>();
        for (Object key : keys) {
            String setKey = (String) get(key, "key");
            Object set = sets.get(setKey);
            String materialId = set == null ? null : materialIds.get(String.valueOf(get(set, "materialID")));
            Item item = (Item) get(key, "item");
            int damage = (Integer) get(key, "damage");
            int value = (Integer) get(key, "value");
            String itemId = item == null ? null : itemId(new ItemStack(item, 1, damage));
            if (materialId == null || itemId == null) {
                w.skipped("material items", setKey + (itemId == null ? " item" : " material"));
                continue;
            }
            if (!seen.add(itemId + ">" + materialId)) continue;
            w.recipe("material", FoundryData1710.materialItem("legacyconnector:foundry/material_" + w.next("material"),
                    new FoundryData1710.MaterialItem(itemId, setKey, value), materialId));
            // The material's molten form: what the item melts into, scaled to one unit.
            FluidStack melt = (FluidStack) smelteryClass.getMethod("getSmelteryResult", ItemStack.class).invoke(null, new ItemStack(item, 1, damage));
            Integer temperature = (Integer) smelteryClass.getMethod("getLiquifyTemperature", ItemStack.class).invoke(null, new ItemStack(item, 1, damage));
            String fluid = melt == null ? null : fluidId(melt);
            if (fluid != null && temperature != null && value >= 2 && !materialId.startsWith(FoundryData1710.NS + ":")) {
                int unit = FoundryData1710.amount(melt.amount * 2 / value);
                String base = "legacyconnector:foundry/";
                w.recipe("material_fluid", FoundryData1710.materialFluid(base + "material_fluid_" + w.next("material_fluid"), fluid, unit, materialId, temperature));
                w.recipe("material_melting", FoundryData1710.materialMelting(base + "material_melting_" + w.next("material_melting"), materialId, fluid, unit, temperature));
            }
        }
    }

    // ---- smeltery ----------------------------------------------------------------------------------------------------------------

    private static void smeltery(ClassLoader loader, Class<?> registry, FoundryOut w) throws ReflectiveOperationException {
        Class<?> smeltery = Class.forName(LIB + "crafting.Smeltery", true, loader);
        Map<?, ?> melting = (Map<?, ?>) smeltery.getMethod("getSmeltingList").invoke(null);
        Map<?, ?> temperatures = (Map<?, ?>) smeltery.getMethod("getTemperatureList").invoke(null);
        for (Map.Entry<?, ?> entry : melting.entrySet()) {
            Item item = (Item) get(entry.getKey(), "item");
            int meta = (Integer) get(entry.getKey(), "meta");
            Integer temperature = (Integer) temperatures.get(entry.getKey());
            FluidStack result = (FluidStack) entry.getValue();
            String itemId = item == null ? null : itemId(new ItemStack(item, 1, meta));
            String fluid = fluidId(result);
            if (FoundryData1710.coveredNatively(itemId)) {
                w.skipped("melting (vanilla, native has its own)");
                continue;
            }
            if (itemId == null || fluid == null || temperature == null) {
                w.skipped("melting", itemId + " > " + result.getFluid().getName());
                continue;
            }
            w.recipe("melting", FoundryData1710.melting("legacyconnector:foundry/melting_" + w.next("melting"), itemId, fluid, result.amount, temperature));
        }
        for (boolean basin : new boolean[] {false, true}) {
            Object casting = registry.getMethod(basin ? "getBasinCasting" : "getTableCasting").invoke(null);
            if (casting == null) continue; // the old mod creates these when it starts, and it does not run next to a native one
            for (Object recipe : (Collection<?>) Declared.publicMethod(casting.getClass(), "getCastingRecipes").invoke(casting)) {
                FluidStack metal = (FluidStack) get(recipe, "castingMetal");
                ItemStack output = (ItemStack) get(recipe, "output");
                ItemStack cast = (ItemStack) get(recipe, "cast");
                String fluid = fluidId(metal);
                String outputId = output == null ? null : itemId(output);
                String castId = cast == null ? null : itemId(cast);
                if (FoundryData1710.coveredNatively(outputId)) {
                    w.skipped("casting (vanilla output, native has its own)");
                    continue;
                }
                if (fluid == null || outputId == null || cast != null && castId == null) {
                    w.skipped("casting", outputId);
                    continue;
                }
                String kind = basin ? "casting_basin" : "casting_table";
                var document = FoundryData1710.casting("legacyconnector:foundry/" + kind + "_" + w.next(kind), basin, castId,
                        (Boolean) get(recipe, "consumeCast"), fluid, metal.amount, outputId, (Integer) get(recipe, "coolTime"));
                var made = FoundryOut.output(ItemStack.mcc$toModern(output));
                if (made.has("nbt")) document.add("result", made);
                w.recipe(kind, document);
            }
        }
        for (Object alloy : (List<?>) smeltery.getMethod("getAlloyList").invoke(null)) {
            FluidStack result = (FluidStack) get(alloy, "result");
            List<String> inputs = new ArrayList<>();
            List<Integer> amounts = new ArrayList<>();
            boolean ok = fluidId(result) != null;
            String missing = ok ? null : result.getFluid().getName();
            for (Object mixer : (List<?>) get(alloy, "mixers")) {
                String id = fluidId((FluidStack) mixer);
                if (id == null) {
                    ok = false;
                    if (missing == null) missing = ((FluidStack) mixer).getFluid().getName();
                } else {
                    inputs.add(id);
                    amounts.add(((FluidStack) mixer).amount);
                }
            }
            if (!ok || inputs.size() < 2) {
                w.skipped("alloys", missing);
                continue;
            }
            String resultId = fluidId(result);
            if (alreadyNative(resultId)) {
                w.skipped("alloys (native has its own)");
                continue;
            }
            w.recipe("alloy", FoundryData1710.alloy("legacyconnector:foundry/alloy_" + w.next("alloy"), inputs, amounts, resultId, result.amount, 700));
        }
        Field fuels = smeltery.getDeclaredField("smelteryFuels");
        fuels.setAccessible(true);
        Map<?, ?> fuelMap = (Map<?, ?>) fuels.get(smeltery.getField("instance").get(null));
        for (Map.Entry<?, ?> e : fuelMap.entrySet()) {
            Integer[] data = (Integer[]) e.getValue();
            String id = nativeFluidOf((Fluid) e.getKey());
            if (id == null || id.equals("minecraft:lava") || id.equals(FoundryData1710.NS + ":blazing_blood") || data == null || data.length < 2) {
                w.skipped("fuels");
                continue;
            }
            w.recipe("melting_fuel", FoundryData1710.fuel("legacyconnector:foundry/fuel_" + w.next("melting_fuel"), id, data[0], data[1]));
        }
    }

    // ---- modifiers ---------------------------------------------------------------------------------------------------------------

    /** Items an add-on's own 1.7.10 modifier takes become an extra input of the native modifier of the same name. */
    private static void modifiers(Class<?> registry, FoundryOut w, Set<String> nativeModifiers) throws ReflectiveOperationException {
        Class<?> builder = Class.forName(LIB + "crafting.ModifyBuilder", true, Thread.currentThread().getContextClassLoader());
        List<?> modifiers = (List<?>) builder.getField("itemModifiers").get(builder.getField("instance").get(null));
        boolean standIn = NativeTinkers.standIn(NativeTinkers.STANDIN_1710);
        Set<String> written = new HashSet<>();
        for (Object modifier : modifiers) {
            if (modifier.getClass().getName().startsWith("tconstruct.")) continue; // the original ones: native has them
            String legacyKey = (String) get(modifier, "key");
            String key = FoundryData1710.snake(legacyKey);
            String result;
            if (nativeModifiers.contains(key)) {
                result = FoundryData1710.NS + ":" + key;
            } else if (standIn && !key.isEmpty()) {
                // the stand-in's modifier runs the add-on's own code (its ActiveToolMod hooks) for the legacy key
                result = NativeTinkers.STANDIN_1710 + ":" + key;
                if (written.add(key)) {
                    w.put("data/" + NativeTinkers.STANDIN_1710 + "/tinkering/modifiers/" + key + ".json",
                            FoundryData1710.standInModifier(NativeTinkers.STANDIN_1710 + ":legacy_modifier", "key", legacyKey), "modifiers (stand-in)");
                    // tool tooltips name the modifier: the add-on's key, spaced (the generated lang file serves it)
                    String name = "modifier." + NativeTinkers.STANDIN_1710 + "." + key;
                    org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_us", name, legacyKey.replaceAll("([a-z])([A-Z])", "$1 $2"));
                    org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_us", name + ".description",
                            "Runs the 1.7.10 modifier's own effect.");
                }
            } else {
                w.skipped("modifiers (no native modifier of that name)");
                continue;
            }
            List<String> inputs = new ArrayList<>();
            for (Object stack : (List<?>) get(modifier, "stacks")) {
                String id = stack instanceof ItemStack s ? itemId(s) : null;
                if (id != null) inputs.add(id);
            }
            if (inputs.isEmpty()) {
                w.skipped("modifiers");
                continue;
            }
            if (inputs.size() > 5) inputs = inputs.subList(0, 5); // a tinker station takes five
            w.recipe("modifier", FoundryData1710.modifier(w.recipeId("modifier"), result, inputs));
        }
    }

    // ---- report ------------------------------------------------------------------------------------------------------------------

    private static void report(ClassLoader loader, Class<?> registry, FoundryOut w) throws ReflectiveOperationException {
        String sb = w.summary();
        int tools = ((Collection<?>) registry.getField("tools").get(null)).size();
        int drying = 0;
        try {
            drying = ((Collection<?>) Class.forName(LIB + "crafting.DryingRackRecipes", true, loader).getField("recipes").get(null)).size();
        } catch (ClassNotFoundException | NoSuchFieldException ignored) {
            // older library
        }
        LOG.info("Legacy Tinkers' Construct registrations exported to {}:{}\n  not mapped (no equivalent there, kept in the "
                + "legacy library): {} tool types, {} drying rack recipes, tool part and tool item classes{}", NativeTinkers.displayName(FoundryData1710.NS), sb, tools, drying,
                NativeTinkers.standIn(NativeTinkers.STANDIN_1710) ? "" : ", custom modifier code (the optional " + NativeTinkers.STANDIN_1710 + " stand-in runs it)");
    }

    // ---- helpers -----------------------------------------------------------------------------------------------------------------

    private static Object get(Object owner, String name) throws ReflectiveOperationException {
        Field f = Declared.publicField(owner.getClass(), name);
        return f.get(owner);
    }

    private static String itemId(ItemStack legacy) {
        var modern = ItemStack.mcc$toModern(legacy);
        if (modern.isEmpty()) return null;
        return BuiltInRegistries.ITEM.getKey(modern.getItem()).toString();
    }

    private static String fluidId(FluidStack stack) {
        return stack == null ? null : nativeFluidOf(stack.getFluid());
    }

    private static String nativeFluidOf(Fluid fluid) {
        if (fluid == null) return null;
        return FoundryData1710.nativeFluid(fluid.getName(), id -> BuiltInRegistries.FLUID.containsKey(ResourceLocation.parse(id)));
    }

    private static Set<String> nativeAlloys;

    /** The native mod already ships an alloy that makes {@code fluidId}: the packaged recipe documents are named after the output fluid. */
    private static boolean alreadyNative(String fluidId) {
        if (nativeAlloys == null) nativeAlloys = FoundryOut.nativeNames("recipe/smeltery/alloys");
        return FoundryOut.nativeAlloy(fluidId, nativeAlloys);
    }
}
