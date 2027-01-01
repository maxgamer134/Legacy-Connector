package org.kylebeep.legacyconnector.compat.tinkers;

import com.google.gson.JsonObject;
import java.lang.reflect.InvocationHandler;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label: keyed by the mod ids {@code tconstruct} (1.12.2, an API library here) and {@code tinkersclassic}. The counterpart of
 * {@link FoundryTinkers1122} for Tinkers' Classic, which has no data pack for materials or smeltery recipes: once every 1.12.2 postInit ran, what
 * the add-ons registered in the original {@code TinkerRegistry} is registered in Classic's own classes ({@link ClassicApi1122}):
 * <ul>
 * <li>materials with their stats (tools, bows, bowstrings, arrow shafts, fletchings) and the items that make their parts; a material
 *     Classic already has (same name) keeps Classic's numbers;</li>
 * <li>traits Classic has by name are Classic's; the others run the add-on's own trait code ({@link LegacyTraits1122});</li>
 * <li>modifier items for Classic's modifier of the same name, else a new modifier that runs the add-on's code;</li>
 * <li>metals (melting, ingot, block and part casting), melting, casting, alloys and smeltery fuels.</li>
 * </ul>
 * The same switch as the other export: {@code bridges.tconstruct1122.enabled}.
 */
public final class ClassicTinkers1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ClassicTinkers");
    private static final String LANG = "assets/legacyconnector_tinkers/lang/en_us.json";

    /** A name for the client's language file: the key and the legacy object (or name) that says it. */
    private record Named(String key, Object owner, String fallback, boolean description) {}

    private static final List<Named> NAMES = new ArrayList<>();
    private static boolean done;

    private final ClassicApi1122 api;
    private final Class<?> registry;
    private final Map<String, int[]> counts = new LinkedHashMap<>();
    private final FoundryTinkers1122.OreNames ores = new FoundryTinkers1122.OreNames();
    /** Classic material by the 1.12.2 material object's identifier, the new ones and Classic's own. */
    private final Map<String, Object> materials = new LinkedHashMap<>();
    private final Set<String> own = new HashSet<>();

    private ClassicTinkers1122(ClassicApi1122 api, Class<?> registry) {
        this.api = api;
        this.registry = registry;
    }

    public static void contributeClientNames() {
        GeneratedPack.addContributor((type, out) -> {
            if (type != PackType.CLIENT_RESOURCES || NAMES.isEmpty()) return;
            JsonObject lang = new JsonObject();
            for (Named n : NAMES) {
                if (!n.description()) {
                    lang.addProperty(n.key(), FoundryTinkers1122.localized(n.owner(), n.fallback()));
                    continue;
                }
                try {
                    if (Declared.publicMethod(n.owner().getClass(), "getLocalizedDesc").invoke(n.owner()) instanceof String d && !d.isBlank()) {
                        lang.addProperty(n.key(), d);
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                    // no description
                }
            }
            byte[] bytes = lang.toString().getBytes(StandardCharsets.UTF_8);
            out.put(LANG, () -> bytes);
        });
    }

    /** After every 1.12.2 postInit, once the 1.12.2 fluids have modern ones. */
    public static synchronized void register() {
        if (done || !NativeTinkers.classic() || !LegacyConfig.bridgeEnabled("tconstruct1122")) return;
        done = true;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> registry;
        try {
            registry = Class.forName(FoundryTinkers1122.API + "TinkerRegistry", true, loader);
        } catch (ClassNotFoundException | LinkageError absent) {
            return; // no 1.12.2 Tinkers' Construct API in the pack
        }
        ClassicTinkers1122 run;
        try {
            run = new ClassicTinkers1122(new ClassicApi1122(loader), registry);
        } catch (ClassNotFoundException | LinkageError e) {
            LOG.warn("This Tinkers' Classic release does not have the classes the 1.12.2 add-ons' registrations go to: {}", e.toString());
            return;
        }
        // materials first: Classic builds its modifiers on first use, one sharpening kit modifier per material there is then
        run.step("materials", run::materials);
        run.step("metals", run::metals);
        run.step("melting", run::melting);
        run.step("casting", () -> {
            run.casting(false);
            run.casting(true);
        });
        run.step("alloys", run::alloys);
        run.step("fuels", run::fuels);
        run.step("modifiers", run::modifiers);
        run.report();
    }

    private interface Step {
        void run() throws ReflectiveOperationException;
    }

    /** Each kind on its own: a failure in one must not cost the others. */
    private void step(String name, Step step) {
        try {
            step.run();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not register the 1.12.2 add-ons' {} in Tinkers' Classic", name, e);
        }
    }

    private void count(String kind) {
        counts.computeIfAbsent(kind, k -> new int[1])[0]++;
    }

    private void report() {
        StringBuilder sb = new StringBuilder();
        counts.forEach((k, v) -> sb.append(k).append(": ").append(v[0]).append(", "));
        Collection<?> tools = List.of();
        try {
            tools = FoundryTinkers1122.declaredCollection(registry, "tools");
            for (Object tool : tools) {
                // no tool station here builds it: not offered in a creative tab (or JEI, which lists the tabs)
                if (tool instanceof legacyconnector.v1_12_2.net.minecraft.item.Item item) item.setCreativeTab(null);
            }
        } catch (ReflectiveOperationException ignored) {
            // no tool list
        }
        // one line: log readers keep only the lines that start with a time stamp
        LOG.info("Tinkers' Construct 1.12.2 add-on registrations made in Tinkers' Classic: {}not mapped: {} tool types, entity melting, "
                + "drying rack recipes", sb, tools.size());
    }

    // ---- materials -----------------------------------------------------------------------------------------------------------------

    private void materials() throws ReflectiveOperationException {
        Set<String> nativeTraits = api.traitIds();
        Set<String> legacyTraits = new HashSet<>();
        boolean late = api.modifiersBuilt();
        for (FoundryTinkers1122.Mat mat : FoundryTinkers1122.materials(registry, Set.of())) {
            Object m = mat.material();
            String id = FoundryData1122.path(mat.identifier());
            if (materials.containsKey(mat.identifier())) continue;
            Object existing = api.material(id);
            if (existing != null) {
                materials.put(mat.identifier(), existing);
                count(own.contains(id) ? "materials skipped (two of one name)" : "materials Classic already has");
                continue;
            }
            ClassicData1122.Stats stats = stats(m);
            if (stats.empty()) {
                count("materials skipped (no tool stats)");
                continue;
            }
            // traits by stat type; the add-on's names by the id Classic knows them by
            Map<String, List<FoundryData1122.Trait>> byStat = new LinkedHashMap<>();
            Map<String, FoundryData1122.Trait> named = new LinkedHashMap<>();
            Map<String, Object> objects = new LinkedHashMap<>();
            if (FoundryTinkers1122.field(m, "traits") instanceof Map<?, ?> map) {
                for (var e : map.entrySet()) {
                    if (!(e.getValue() instanceof Collection<?> traits)) continue;
                    List<FoundryData1122.Trait> list = byStat.computeIfAbsent((String) e.getKey(), k -> new ArrayList<>());
                    for (Object trait : traits) {
                        FoundryData1122.Trait t = FoundryTinkers1122.trait(trait);
                        if (t == null) continue;
                        list.add(t);
                        named.putIfAbsent(FoundryData1122.path(t.name()), t);
                        objects.putIfAbsent(FoundryData1122.path(t.name()), trait);
                    }
                }
            }
            ClassicData1122.Traits traits = ClassicData1122.traits(byStat, trait -> {
                if (nativeTraits.contains(trait)) return true;
                FoundryData1122.Trait t = named.get(trait);
                boolean code = t != null && LegacyTraits1122.known(t.name(), t.level());
                if (!code) count("material traits skipped (no code to run)");
                return code;
            });
            Object color = FoundryTinkers1122.field(m, "materialTextColor");
            Object made = api.addMaterial(id, color instanceof Integer c ? c & 0xFFFFFF : 0xFFFFFF, stats, traits);
            materials.put(mat.identifier(), made);
            own.add(id);
            count("materials");
            NAMES.add(new Named("material.tinkersclassic." + id, m, mat.identifier(), false));
            for (List<ClassicData1122.Trait> list : allLists(traits)) {
                for (ClassicData1122.Trait t : list) {
                    if (nativeTraits.contains(t.id()) || !legacyTraits.add(t.id())) continue;
                    String name = named.get(t.id()).name();
                    api.addTrait(t.id(), traitHandler(name));
                    count("traits running the add-on's code");
                    NAMES.add(new Named("trait.tinkersclassic." + t.id(), objects.get(t.id()), name, false));
                    NAMES.add(new Named("trait.tinkersclassic." + t.id() + ".desc", objects.get(t.id()), name, true));
                }
            }
            if (late) api.fortify(made);
            materialItems(m, made);
        }
    }

    private static List<List<ClassicData1122.Trait>> allLists(ClassicData1122.Traits t) {
        List<List<ClassicData1122.Trait>> out = new ArrayList<>(t.roles().values());
        out.add(t.head());
        out.add(t.all());
        return out;
    }

    private static ClassicData1122.Stats stats(Object material) throws ReflectiveOperationException {
        var getStats = Declared.publicMethod(material.getClass(), "getStats", String.class);
        Object head = getStats.invoke(material, "head"), handle = getStats.invoke(material, "handle"), extra = getStats.invoke(material, "extra");
        Object bow = getStats.invoke(material, "bow"), string = getStats.invoke(material, "bowstring");
        Object shaft = getStats.invoke(material, "shaft"), fletching = getStats.invoke(material, "fletching");
        return new ClassicData1122.Stats(
                head == null ? null : new FoundryData1122.Head(FoundryTinkers1122.intField(head, "durability"),
                        FoundryTinkers1122.floatField(head, "miningspeed"), FoundryTinkers1122.floatField(head, "attack"),
                        FoundryTinkers1122.intField(head, "harvestLevel")),
                handle == null ? null : new FoundryData1122.Handle(FoundryTinkers1122.floatField(handle, "modifier"),
                        FoundryTinkers1122.intField(handle, "durability")),
                extra == null ? null : FoundryTinkers1122.intField(extra, "extraDurability"),
                bow == null ? null : new FoundryData1122.Bow(FoundryTinkers1122.floatField(bow, "drawspeed"),
                        FoundryTinkers1122.floatField(bow, "range"), FoundryTinkers1122.floatField(bow, "bonusDamage")),
                string == null ? null : FoundryTinkers1122.floatField(string, "modifier"),
                shaft == null ? null : new ClassicData1122.Shaft(FoundryTinkers1122.floatField(shaft, "modifier"),
                        FoundryTinkers1122.intField(shaft, "bonusAmmo")),
                fletching == null ? null : new ClassicData1122.Fletching(FoundryTinkers1122.floatField(fletching, "accuracy"),
                        FoundryTinkers1122.floatField(fletching, "modifier")));
    }

    /** The material's own items, for the part builder and repairs; a material that is only cast has them from its metal. */
    private void materialItems(Object legacy, Object made) throws ReflectiveOperationException {
        if (!(boolean) Declared.publicMethod(legacy.getClass(), "isCraftable").invoke(legacy)
                && (boolean) Declared.publicMethod(legacy.getClass(), "isCastable").invoke(legacy)) return;
        if (!(FoundryTinkers1122.field(legacy, "items") instanceof Collection<?> matches)) return;
        Set<String> seen = new HashSet<>();
        for (Object match : List.copyOf(matches)) {
            JsonObject ingredient = FoundryTinkers1122.ingredient(match, ores);
            int value = ClassicData1122.itemValue(FoundryTinkers1122.intField(match, "amountNeeded"), FoundryTinkers1122.intField(match, "amountMatched"));
            if (ingredient == null || value == 0) {
                count("material items skipped");
                continue;
            }
            if (!seen.add(ingredient.toString())) continue;
            boolean tag = ingredient.has("tag");
            api.materialItem(made, ResourceLocation.parse(ingredient.get(tag ? "tag" : "item").getAsString()), tag, value);
            count("material items");
        }
    }

    // ---- metals --------------------------------------------------------------------------------------------------------------------

    /** One metal to make: the fluid, its material (or null) and the metal names its common tags end in. */
    private static final class Metal {
        Object material;
        int color = 0xFFFFFF;
        final int temperature;
        final Set<String> names = new LinkedHashSet<>();

        Metal(int temperature) {
            this.temperature = temperature;
        }
    }

    private void metals() throws ReflectiveOperationException {
        Map<ResourceLocation, Metal> metals = new LinkedHashMap<>();
        // material integrations and the add-ons' registerOredictMeltingCasting calls name the ore dictionary metal of a fluid
        for (Object integration : FoundryTinkers1122.integrations(registry)) {
            if (FoundryTinkers1122.field(integration, "oreSuffix") instanceof String suffix && !suffix.isEmpty()
                    && FoundryTinkers1122.field(integration, "fluid") instanceof Fluid f) {
                metal(metals, f, ClassicData1122.metalName(suffix));
            }
        }
        for (var e : OredictCasting1122.recorded().entrySet()) {
            if (e.getValue() instanceof Fluid f) metal(metals, f, ClassicData1122.metalName(e.getKey()));
        }
        for (Object m : FoundryTinkers1122.declaredMap(registry, "materials").values()) {
            if (m == null || !(boolean) Declared.publicMethod(m.getClass(), "isCastable").invoke(m)) continue;
            String identifier = (String) FoundryTinkers1122.field(m, "identifier");
            Object made = materials.get(identifier);
            if (made == null || !own.contains(FoundryData1122.path(identifier))) continue;
            Fluid fluid = (Fluid) Declared.publicMethod(m.getClass(), "getFluid").invoke(m);
            Metal metal = metal(metals, fluid, null);
            if (metal == null) {
                count("material casting skipped (no fluid)");
            } else if (metal.material == null) {
                metal.material = made;
                if (FoundryTinkers1122.field(m, "materialTextColor") instanceof Integer c) metal.color = c & 0xFFFFFF;
                if (metal.names.isEmpty()) metal.names.add(FoundryData1122.path(identifier));
            }
        }
        for (var e : metals.entrySet()) {
            if (api.hasMetal(BuiltInRegistries.FLUID.get(e.getKey()))) {
                count("metals Classic already has");
                continue;
            }
            Metal metal = e.getValue();
            if (metal.names.isEmpty()) continue;
            api.addMetal(e.getKey(), metal.color, metal.temperature, metal.material, metal.names.toArray(String[]::new));
            count("metals");
        }
    }

    private Metal metal(Map<ResourceLocation, Metal> metals, Fluid fluid, String name) {
        ResourceLocation id = fluidId(fluid);
        if (id == null) return null;
        Metal metal = metals.computeIfAbsent(id, k -> new Metal(fluid.getTemperature()));
        if (name != null && !name.isEmpty()) metal.names.add(name);
        return metal;
    }

    /** Classic's fluid of the same name, else the hosted legacy fluid's modern id. */
    private static ResourceLocation fluidId(Fluid fluid) {
        if (fluid == null) return null;
        for (String candidate : ClassicData1122.fluidCandidates(fluid.getName())) {
            ResourceLocation id = ResourceLocation.parse(candidate);
            if (BuiltInRegistries.FLUID.containsKey(id)) return id;
        }
        var modern = FluidBridge1122.modernOf(fluid);
        if (modern == null) return null;
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(modern);
        return key == null || key.getPath().equals("empty") ? null : key;
    }

    // ---- smeltery ------------------------------------------------------------------------------------------------------------------

    /** The test of a {@code {"item":...}} or {@code {"tag":...}} document. */
    private static Predicate<ItemStack> predicate(JsonObject ingredient) {
        if (ingredient.has("tag")) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(ingredient.get("tag").getAsString()));
            return s -> s.is(tag);
        }
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ingredient.get("item").getAsString()));
        return s -> s.is(item);
    }

    private void melting() throws ReflectiveOperationException {
        for (Object recipe : (Collection<?>) registry.getMethod("getAllMeltingRecipies").invoke(null)) {
            if (OredictCasting1122.own(recipe)) continue; // Classic's own, or its metals'
            FluidStack output = FoundryTinkers1122.field(recipe, "output") instanceof FluidStack s ? s : null;
            ResourceLocation fluid = output == null ? null : fluidId(output.getFluid());
            Object input = FoundryTinkers1122.field(recipe, "input");
            JsonObject ingredient = input == null ? null : FoundryTinkers1122.ingredient(input, ores);
            if (fluid == null || ingredient == null || output.amount <= 0) {
                count("melting skipped");
                continue;
            }
            if (FoundryTinkers1122.toolPartInput(input)
                    || ingredient.has("item") && FoundryData1710.coveredNatively(ingredient.get("item").getAsString())) {
                count("melting skipped (Classic has its own)");
                continue;
            }
            int amount = Math.max(1, output.amount / Math.max(1, FoundryTinkers1122.intField(input, "amountNeeded")));
            api.addMelting(predicate(ingredient), fluid, amount, FoundryTinkers1122.intField(recipe, "temperature"));
            count("melting");
        }
    }

    private void casting(boolean basin) throws ReflectiveOperationException {
        String kind = basin ? "basin casting" : "table casting";
        for (Object recipe : (Collection<?>) registry.getMethod(basin ? "getAllBasinCastingRecipes" : "getAllTableCastingRecipes").invoke(null)) {
            try {
                var result = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) Declared.publicMethod(recipe.getClass(), "getResult").invoke(recipe);
                FluidStack poured = (FluidStack) Declared.publicMethod(recipe.getClass(), "getFluid").invoke(recipe);
                String output = FoundryTinkers1122.itemId(result);
                ResourceLocation fluid = poured == null ? null : fluidId(poured.getFluid());
                if (FoundryData1710.coveredNatively(output) || FoundryTinkers1122.toolPart(result)) {
                    count(kind + " skipped (Classic has its own)");
                    continue;
                }
                Predicate<ItemStack> cast = ItemStack::isEmpty;
                Object match = FoundryTinkers1122.field(recipe, "cast");
                if (match != null) {
                    String shape = FoundryTinkers1122.castShape(match);
                    JsonObject ingredient = shape != null ? FoundryData1122.item(ClassicData1122.castItem(shape))
                            : FoundryTinkers1122.ingredient(match, ores);
                    if (ingredient == null) {
                        count(kind + " skipped (a cast this game does not have)");
                        continue;
                    }
                    cast = predicate(ingredient);
                }
                if (output == null || fluid == null || poured.amount <= 0) {
                    count(kind + " skipped");
                    continue;
                }
                ItemStack made = Tinkers1122On1710.castShape(result) != null
                        ? new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(output))) : Stacks1122.toModern(result).copy();
                Supplier<ItemStack> supplier = () -> made;
                api.addCasting(basin, cast, (boolean) Declared.publicMethod(recipe.getClass(), "consumesCast").invoke(recipe), fluid, poured.amount,
                        supplier, (int) Declared.publicMethod(recipe.getClass(), "getTime").invoke(recipe));
                count(kind);
            } catch (NoSuchMethodException e) {
                count(kind + " skipped (not a plain casting recipe)");
            }
        }
    }

    private void alloys() throws ReflectiveOperationException {
        for (Object alloy : (Collection<?>) registry.getMethod("getAlloys").invoke(null)) {
            FluidStack result = (FluidStack) Declared.publicMethod(alloy.getClass(), "getResult").invoke(alloy);
            List<?> parts = (List<?>) Declared.publicMethod(alloy.getClass(), "getFluids").invoke(alloy);
            ResourceLocation out = result == null ? null : fluidId(result.getFluid());
            List<ResourceLocation> inputs = new ArrayList<>();
            List<Integer> amounts = new ArrayList<>();
            boolean ok = out != null && parts != null;
            if (ok) {
                for (Object p : parts) {
                    ResourceLocation id = p instanceof FluidStack s ? fluidId(s.getFluid()) : null;
                    if (id == null) {
                        ok = false;
                        break;
                    }
                    inputs.add(id);
                    amounts.add(((FluidStack) p).amount);
                }
            }
            if (!ok || inputs.size() < 2) {
                count("alloys skipped");
                continue;
            }
            if (ClassicApi1122.nativeAlloy(out)) {
                count("alloys Classic already has");
                continue;
            }
            api.addAlloy(out, result.amount, inputs, amounts);
            count("alloys");
        }
    }

    private void fuels() throws ReflectiveOperationException {
        for (var e : FoundryTinkers1122.declaredMap(registry, "smelteryFuels").entrySet()) {
            if (!(e.getKey() instanceof FluidStack fuel) || fuel.getFluid() == null) continue;
            ResourceLocation id = fluidId(fuel.getFluid());
            if (id == null || id.toString().equals("minecraft:lava")) {
                count("fuels skipped (Classic has its own)");
                continue;
            }
            api.addFuel(id, ClassicData1122.fuelDuration(e.getValue() instanceof Number n ? n.intValue() : 80, fuel.amount));
            count("fuels");
        }
    }

    // ---- modifiers -----------------------------------------------------------------------------------------------------------------

    private void modifiers() throws ReflectiveOperationException {
        Set<String> seen = new HashSet<>();
        for (var e : FoundryTinkers1122.declaredMap(registry, "modifiers").entrySet()) {
            Object modifier = e.getValue();
            if (!(e.getKey() instanceof String identifier) || modifier == null || ToolStandIns1122.OWN_MODIFIERS.contains(identifier)) continue;
            if (!(FoundryTinkers1122.field(modifier, "items") instanceof Collection<?> matches) || matches.isEmpty()) continue;
            FoundryData1122.Trait t = FoundryTinkers1122.trait(modifier);
            String name = t == null ? identifier : t.name();
            String id = FoundryData1122.path(name);
            if (id.isEmpty() || !seen.add(id)) continue;
            // every RecipeMatch is another way to apply it
            List<Object[]> items = new ArrayList<>();
            for (Object match : List.copyOf(matches)) {
                JsonObject ingredient = FoundryTinkers1122.ingredient(match, ores);
                if (ingredient == null) continue;
                Ingredient of = ingredient.has("tag")
                        ? Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(ingredient.get("tag").getAsString())))
                        : Ingredient.of(BuiltInRegistries.ITEM.get(ResourceLocation.parse(ingredient.get("item").getAsString())));
                items.add(new Object[] {of, Math.max(1, FoundryTinkers1122.intField(match, "amountNeeded")),
                        Math.max(1, FoundryTinkers1122.intField(match, "amountMatched"))});
            }
            if (items.isEmpty()) {
                count("modifiers skipped (no item this game has)");
                continue;
            }
            Object target = api.modifier(id);
            if (target == null) {
                if (!LegacyTraits1122.known(name, 1)) {
                    count("modifiers skipped (no code to run)");
                    continue;
                }
                int color = FoundryTinkers1122.field(modifier, "color") instanceof Integer c ? c & 0xFFFFFF : 0xFFFFFF;
                target = api.addModifier(id, color, traitHandler(name));
                NAMES.add(new Named("modifier.tinkersclassic." + id, modifier, name, false));
                NAMES.add(new Named("modifier.tinkersclassic." + id + ".desc", modifier, name, true));
                count("modifiers running the add-on's code");
            } else {
                count("items for Classic's modifiers");
            }
            for (Object[] item : items) api.modifierItem(target, (Ingredient) item[0], (Integer) item[1], (Integer) item[2]);
        }
    }

    /** Classic's trait hooks ({@code TraitImpl}) answered by the 1.12.2 trait's code; the trait level is each hook's last argument. */
    static InvocationHandler traitHandler(String name) {
        return (proxy, method, a) -> {
            int level = Math.max(1, (Integer) a[a.length - 1]);
            ItemStack tool = (ItemStack) a[0];
            return switch (method.getName()) {
                case "damage" -> LegacyTraits1122.damage(name, level, tool, (LivingEntity) a[1], (LivingEntity) a[2], (Float) a[3], (Float) a[4],
                        (Boolean) a[5]);
                case "onHit" -> {
                    LegacyTraits1122.onHit(name, level, tool, (LivingEntity) a[1], (LivingEntity) a[2], (Float) a[3], (Boolean) a[4]);
                    yield null;
                }
                case "afterHit" -> {
                    LegacyTraits1122.afterHit(name, level, tool, (LivingEntity) a[1], (LivingEntity) a[2], (Float) a[3], (Boolean) a[4], (Boolean) a[5]);
                    yield null;
                }
                case "miningSpeed" -> LegacyTraits1122.breakSpeed(name, level, tool, (Player) a[1], (BlockState) a[2], (BlockPos) a[3], (Float) a[4],
                        (Float) a[5]);
                case "afterBlockBreak" -> {
                    LegacyTraits1122.afterBlockBreak(name, level, tool, (Level) a[1], (BlockState) a[2], (BlockPos) a[3], (LivingEntity) a[4],
                            (Boolean) a[5]);
                    yield null;
                }
                case "onToolDamage" -> LegacyTraits1122.toolDamage(name, level, tool, (Integer) a[2], (LivingEntity) a[3]);
                case "onUpdate" -> {
                    LegacyTraits1122.inventoryTick(name, level, tool, (Level) a[1], (Entity) a[2], (Integer) a[3], (Boolean) a[4]);
                    yield null;
                }
                default -> null;
            };
        };
    }
}
