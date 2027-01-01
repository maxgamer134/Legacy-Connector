package org.kylebeep.legacyconnector.compat.tinkers;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Compat label (Tinkers' Classic, mod id {@code tinkersclassic}, which this project does not compile against): the registration methods of
 * its classes, by reflection. Classic reads no data pack for materials or smeltery recipes; its own content and its add-ons call these.
 */
final class ClassicApi1122 {
    private static final String P = "pl.kalinos.tinkersclassic.";
    /** The hooks of a trait that a 1.12.2 trait's code answers ({@link LegacyTraits1122}). */
    static final Set<String> HOOKS = Set.of("damage", "onHit", "afterHit", "miningSpeed", "afterBlockBreak", "onToolDamage", "onUpdate");

    private final ClassLoader loader;
    private final Class<?> material, trait, head, handle, extra, materials, ranged, role, materialItems, smeltery, traits, traitImpls, modifiers, modifier;
    private Class<?> legacyModifier;

    ClassicApi1122(ClassLoader loader) throws ClassNotFoundException {
        this.loader = loader;
        material = load("core.TinkerMaterial");
        trait = load("core.TinkerMaterial$Trait");
        head = load("core.MaterialStats$Head");
        handle = load("core.MaterialStats$Handle");
        extra = load("core.MaterialStats$Extra");
        materials = load("core.Materials");
        ranged = load("core.RangedStats");
        role = load("core.PartType$Role");
        materialItems = load("recipe.MaterialItems");
        smeltery = load("smeltery.SmelteryRegistry");
        traits = load("traits.TraitImpl");
        traitImpls = load("traits.TraitImpls");
        modifiers = load("modifiers.Modifiers");
        modifier = load("modifiers.Modifier");
    }

    private Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(P + name, false, loader); // initialized on first use: some build their content then
    }

    // ---- materials -----------------------------------------------------------------------------------------------------------------

    Object material(String id) throws ReflectiveOperationException {
        return materials.getMethod("byId", String.class).invoke(null, id);
    }

    Object addMaterial(String id, int color, ClassicData1122.Stats s, ClassicData1122.Traits t) throws ReflectiveOperationException {
        Object h = s.head() == null ? null : head.getConstructor(int.class, float.class, float.class, int.class)
                .newInstance(Math.max(1, s.head().durability()), s.head().miningSpeed(), s.head().attack(), s.head().harvestLevel());
        Object hd = s.handle() == null ? null : handle.getConstructor(float.class, int.class).newInstance(s.handle().modifier(), s.handle().durability());
        Object e = s.extraDurability() == null ? null : extra.getConstructor(int.class).newInstance(s.extraDurability());
        Object made = material.getConstructor(String.class, int.class, head, handle, extra, List.class, List.class)
                .newInstance(id, color, h, hd, e, traitList(t.head()), traitList(t.all()));
        materials.getMethod("register", material).invoke(null, made);
        if (s.bow() != null) ranged("bow", "RangedStats$Bow", made, new Class<?>[] {float.class, float.class, float.class},
                s.bow().drawSpeed(), s.bow().range(), s.bow().bonusDamage());
        if (s.bowString() != null) ranged("bowstring", "RangedStats$BowString", made, new Class<?>[] {float.class}, s.bowString());
        if (s.shaft() != null) ranged("shaft", "RangedStats$Shaft", made, new Class<?>[] {float.class, int.class}, s.shaft().modifier(), s.shaft().bonusAmmo());
        if (s.fletching() != null) ranged("fletching", "RangedStats$Fletching", made, new Class<?>[] {float.class, float.class},
                s.fletching().accuracy(), s.fletching().modifier());
        for (var own : t.roles().entrySet()) {
            ranged.getMethod("traits", material, role, List.class).invoke(null, made, role.getMethod("valueOf", String.class).invoke(null, own.getKey()),
                    traitList(own.getValue()));
        }
        return made;
    }

    private void ranged(String method, String type, Object made, Class<?>[] params, Object... args) throws ReflectiveOperationException {
        Class<?> stats = load("core." + type);
        ranged.getMethod(method, material, stats).invoke(null, made, stats.getConstructor(params).newInstance(args));
    }

    private List<Object> traitList(List<ClassicData1122.Trait> list) throws ReflectiveOperationException {
        Method of = trait.getMethod("of", String.class, int.class);
        List<Object> out = new ArrayList<>();
        for (ClassicData1122.Trait t : list) out.add(of.invoke(null, t.id(), t.level()));
        return List.copyOf(out);
    }

    /** An item ({@code {"item":...}}) or tag ({@code {"tag":...}}) worth {@code value} units of the material. */
    void materialItem(Object made, ResourceLocation id, boolean tag, int value) throws ReflectiveOperationException {
        if (tag) {
            materialItems.getMethod("add", material, TagKey.class, int.class).invoke(null, made, TagKey.create(Registries.ITEM, id), value);
        } else {
            Supplier<Item> item = () -> BuiltInRegistries.ITEM.get(id);
            materialItems.getMethod("add", material, Supplier.class, int.class).invoke(null, made, item, value);
        }
    }

    // ---- traits and modifiers ------------------------------------------------------------------------------------------------------

    /** The ids of the traits Classic has code for. */
    Set<String> traitIds() throws ReflectiveOperationException {
        Set<String> out = new HashSet<>();
        Field f = traitImpls.getDeclaredField("TRAITS");
        f.setAccessible(true);
        if (f.get(null) instanceof Map<?, ?> m) for (Object k : m.keySet()) out.add(String.valueOf(k));
        return out;
    }

    /** Registers a trait whose hooks named in {@link #HOOKS} call {@code handler}; the others keep the interface's defaults. */
    void addTrait(String id, InvocationHandler handler) throws ReflectiveOperationException {
        Object impl = Proxy.newProxyInstance(traits.getClassLoader(), new Class<?>[] {traits}, (proxy, method, args) -> {
            if (HOOKS.contains(method.getName())) return handler.invoke(proxy, method, args);
            if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
            return switch (method.getName()) {
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> "legacy trait " + id;
            };
        });
        traitImpls.getMethod("register", String.class, traits).invoke(null, id, impl);
    }

    /** Whether Classic's modifiers were built already: from then on a new material has no sharpening kit modifier of its own. */
    boolean modifiersBuilt() throws ReflectiveOperationException {
        Field f = load("modifiers.ModifierImpls").getDeclaredField("initialized");
        f.setAccessible(true);
        return f.getBoolean(null);
    }

    void fortify(Object made) throws ReflectiveOperationException {
        Constructor<?> c = load("modifiers.ModifierImpls$Fortify").getDeclaredConstructor(material);
        c.setAccessible(true);
        modifiers.getMethod("register", modifier).invoke(null, c.newInstance(made));
    }

    /** The modifier of that id, or null. Classic builds its modifiers on the first call. */
    Object modifier(String id) throws ReflectiveOperationException {
        return modifiers.getMethod("get", String.class).invoke(null, id);
    }

    /** A new modifier that takes one free modifier once, on any tool, and whose hooks call {@code handler}. */
    @SuppressWarnings("unchecked")
    Object addModifier(String id, int color, InvocationHandler handler) throws ReflectiveOperationException {
        if (legacyModifier == null) legacyModifier = ForwardingSubclass.define(modifier, traits, HOOKS);
        Object made = ForwardingSubclass.create(legacyModifier, id, color, handler);
        Field aspects = modifier.getDeclaredField("aspects");
        aspects.setAccessible(true);
        List<Object> list = (List<Object>) aspects.get(made);
        list.add(modifier.getField("SINGLE").get(null));
        list.add(load("modifiers.Modifier$FreeAspect").getConstructor(int.class).newInstance(1));
        modifiers.getMethod("register", modifier).invoke(null, made);
        return made;
    }

    void modifierItem(Object mod, Ingredient ingredient, int needed, int matched) throws ReflectiveOperationException {
        modifier.getMethod("addItem", Ingredient.class, int.class, int.class).invoke(mod, ingredient, needed, matched);
    }

    // ---- smeltery ------------------------------------------------------------------------------------------------------------------

    boolean hasMetal(Fluid fluid) throws ReflectiveOperationException {
        return smeltery.getMethod("metalForFluid", Fluid.class).invoke(null, fluid) != null;
    }

    /**
     * The fluid as a Classic metal: its ingots, nuggets, blocks and ores (common tags of {@code names}) melt into it, it casts them back, and
     * with a material the material's parts are cast from it and melt into it.
     */
    void addMetal(ResourceLocation fluid, int color, int temperature, Object made, String... names) throws ReflectiveOperationException {
        Class<?> molten = load("smeltery.ModFluids$Molten");
        Class<?> look = load("smeltery.ModFluids$Look");
        Object m = molten.getConstructor(String.class, int.class, int.class, look, String[].class)
                .newInstance(fluid.getPath(), color, temperature, look.getField("METAL").get(null), new String[0]);
        molten.getField("source").set(m, DeferredHolder.create(Registries.FLUID, fluid));
        smeltery.getMethod("addMetal", molten, material, String[].class).invoke(null, m, made, names);
    }

    /** A melting of one item; checked before Classic's melting of the metals' tags. */
    void addMelting(Predicate<ItemStack> input, ResourceLocation fluid, int amount, int temperature) throws ReflectiveOperationException {
        Constructor<?> c = load("smeltery.SmelteryRegistry$Melting").getConstructor(FluidStack.class, int.class);
        Supplier<Object> result = () -> {
            try {
                return c.newInstance(stack(fluid, amount), temperature);
            } catch (InvocationTargetException | InstantiationException | IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
        smeltery.getMethod("addMelting", Predicate.class, Supplier.class).invoke(null, input, result);
    }

    void addCasting(boolean basin, Predicate<ItemStack> cast, boolean consumesCast, ResourceLocation fluid, int amount, Supplier<ItemStack> result, int time)
            throws ReflectiveOperationException {
        Class<?> hook = load("smeltery.SmelteryRegistry$CastingHook");
        Constructor<?> casting = load("smeltery.SmelteryRegistry$Casting").getConstructor(ItemStack.class, int.class, boolean.class, int.class);
        Object proxy = Proxy.newProxyInstance(hook.getClassLoader(), new Class<?>[] {hook}, (self, method, args) -> {
            if (method.getName().equals("find")) {
                ItemStack in = (ItemStack) args[0];
                Fluid poured = (Fluid) args[1];
                if (!poured.builtInRegistryHolder().key().location().equals(fluid) || !cast.test(in)) return null;
                ItemStack out = result.get();
                return out.isEmpty() ? null : casting.newInstance(out.copy(), amount, consumesCast, Math.max(1, time));
            }
            return switch (method.getName()) {
                case "equals" -> self == args[0];
                case "hashCode" -> System.identityHashCode(self);
                default -> "legacy casting " + fluid;
            };
        });
        smeltery.getMethod(basin ? "addBasinCasting" : "addTableCasting", hook).invoke(null, proxy);
    }

    void addAlloy(ResourceLocation result, int amount, List<ResourceLocation> inputs, List<Integer> amounts) throws ReflectiveOperationException {
        Class<?> alloy = load("smeltery.SmelteryRegistry$Alloy");
        Constructor<?> c = alloy.getConstructor(FluidStack.class, List.class);
        Supplier<Object> made = () -> {
            try {
                List<FluidStack> in = new ArrayList<>();
                for (int i = 0; i < inputs.size(); i++) in.add(stack(inputs.get(i), amounts.get(i)));
                return c.newInstance(stack(result, amount), List.copyOf(in));
            } catch (InvocationTargetException | InstantiationException | IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
        smeltery.getMethod("addAlloy", Supplier.class).invoke(null, made);
    }

    /** Whether Classic makes an alloy of this result itself (its {@code alloys()} reads the config, which may not be loaded yet). */
    static boolean nativeAlloy(ResourceLocation result) {
        return result.getNamespace().equals(ClassicData1122.ID) && Set.of("obsidian", "clay", "pigiron", "knightslime", "manyullyn", "bronze",
                "electrum", "alubrass", "brass", "netherite").contains(result.getPath().replaceFirst("^molten_", ""));
    }

    void addFuel(ResourceLocation fluid, int duration) throws ReflectiveOperationException {
        Supplier<Fluid> of = () -> BuiltInRegistries.FLUID.get(fluid);
        smeltery.getMethod("addFuel", Supplier.class, int.class).invoke(null, of, duration);
    }

    /** The colour of a Classic fluid ({@code ModFluids.ALL}), or white. */
    static int fluidColor(ClassLoader loader, String id) {
        try {
            Object all = Class.forName(P + "smeltery.ModFluids", true, loader).getField("ALL").get(null);
            Object molten = all instanceof Map<?, ?> m ? m.get(id) : null;
            return molten == null ? 0xFFFFFF : org.kylebeep.legacyconnector.util.Declared.publicField(molten.getClass(), "color").getInt(molten);
        } catch (ReflectiveOperationException | LinkageError e) {
            return 0xFFFFFF;
        }
    }

    private static FluidStack stack(ResourceLocation fluid, int amount) {
        return new FluidStack(BuiltInRegistries.FLUID.get(fluid), Math.max(1, amount));
    }
}
