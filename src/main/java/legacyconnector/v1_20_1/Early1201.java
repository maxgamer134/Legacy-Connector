package legacyconnector.v1_20_1;

import org.kylebeep.legacyconnector.util.Declared;

/**
 * Helpers for the Forge 1.20.1 calls a mod makes before the game classes may load: in a mixin config plugin ({@code onLoad}, {@code shouldApplyMixin}), a
 * mixin connector or a coremod (reflection, FML's loading list). They name no Minecraft or NeoForge game class in their signatures and none is loaded with
 * this class: {@link ForgeApi1201} and {@link ForgeApiTail1201} name hundreds, and loading either from a plugin loaded game classes before every mixin config
 * was prepared ({@code Holder} for one; the mixins of every other mod that target them then fail with "loaded too early"). The rows of
 * {@code forge-call-rewrites.tsv} with the prefix {@code Early.} point here.
 */
public final class Early1201 {
    private Early1201() {}

    private static final String LOOT_POOL = "net.minecraft.world.level.storage.loot.LootPool";
    /**
     * The loot classes whose lists were arrays in every Forge from 1.16.5 to 1.20.1 (Forge only patched {@code LootPool}'s): an entry's conditions, a
     * composite entry's children, a composite condition's terms. A mod walking a table reads them as arrays; what it writes into such an array (a
     * wrapped condition) does not reach the table.
     */
    private static final java.util.Set<String> LOOT_NESTED = java.util.Set.of("net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer",
            "net.minecraft.world.level.storage.loot.entries.CompositeEntryBase", "net.minecraft.world.level.storage.loot.predicates.CompositeLootItemCondition");
    private static final String FLUID_STACK = "net.neoforged.neoforge.fluids.FluidStack";
    private static final String FLUID = "net.minecraft.world.level.material.Fluid";

    /** {@code Holder.value()} of a holder, reached reflectively (no game class is named here); any other value unchanged. */
    /**
     * The {@code Field} copies a mod got for Forge's {@code FluidStack.fluidDelegate} (they are NeoForge's {@code fluid}): a read of one answers the
     * fluid's holder, as Forge's field held. By identity, since every copy of {@code fluid} is equal; a mod looks the field up once.
     */
    private static final java.util.Set<java.lang.reflect.Field> FLUID_DELEGATES =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /** A fluid's built-in registry holder (a {@code Holder.Reference}, what Forge's {@code fluidDelegate} held); by name, see {@link #fieldSet}. */
    private static Object fluidHolder(Object fluid) {
        try {
            return Declared.publicMethod(fluid.getClass(), "builtInRegistryHolder").invoke(fluid);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return fluid;
        }
    }

    private static Object holderValue(Object value) {
        // Forge 1.18.2's IRegistryDelegate (a mod's own delegate object; the layer's RegistryDelegate1182 is a Supplier): the entry it stands for
        if (value instanceof java.util.function.Supplier<?> delegate) {
            try {
                return delegate.get();
            } catch (RuntimeException e) {
                return value;
            }
        }
        for (Class<?> c = value.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                if (!i.getName().equals("net.minecraft.core.Holder")) continue;
                try {
                    return i.getMethod("value").invoke(value);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return value;
                }
            }
        }
        return value;
    }

    /**
     * {@code Field.get} in mod code: the three lists of a {@code LootPool} (entries, conditions, functions) were arrays in 1.20.1 and mods add loot to a
     * table by reading them reflectively; a list is handed out as the array they cast it to.
     */
    /** {@code Item.maxDamage}/{@code maxStackSize} looked up by reflection (names only: this class runs in mixin config plugins). */
    private static final String REFLECTED_FIELDS_1165 = "org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165";

    private static final String ADVANCEMENTS = "net.minecraft.advancements.";

    public static Object fieldGet(java.lang.reflect.Field field, Object target) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) return org.kylebeep.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.get(field, target);
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            return org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(field, target);
        }
        if (field.getDeclaringClass().getName().equals(CONFIG_INTERNALS_1201)) {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.get(field, target);
        }
        // a stand-in for a game object (Forge 40's model bakery): the field is read of the object behind it
        if (target != null && !field.getDeclaringClass().isInstance(target)) target = org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveFields1201.receiver(target);
        Object value;
        try {
            value = field.get(target);
        } catch (IllegalAccessException e) {
            if (!CallerAccess1201.openFor(field, target)) throw e;   // the mod's own member: Java allowed its code, the routed call is the layer's
            value = field.get(target);
        }
        if (value instanceof java.util.List<?> list && field.getDeclaringClass().getName().equals(LOOT_POOL)) {
            return !"functions".equals(field.getName()) && forgeLootListsCaller() ? LootPoolArrays1201.changeable(field, target, list) : LootPoolArrays1201.toArray(field.getName(), list, value);
        }
        if (value instanceof java.util.List<?> list && LOOT_NESTED.contains(field.getDeclaringClass().getName())) return LootPoolArrays1201.toArray(field.getName(), list, value);
        if (field.getName().equals("delegate") && field.getDeclaringClass().getName().startsWith(GUAVA_MEMOIZER) && target != null) return memoizerDelegate(field, target, value);
        if (value != null && FLUID_DELEGATES.contains(field)) return fluidHolder(value);
        if (value != null && field.getDeclaringClass().getName().startsWith(ADVANCEMENTS)) {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.AdvancementFields1201.old(field, target, value);
        }
        return value;
    }

    /**
     * Whether the mod code that read a {@code LootPool} list was written for 1.17.1 or older: Forge 28 to 36 had patched the pool's entries and
     * conditions into lists, which their mods cast to and add to (functions stayed an array). Forge 40 (1.18.2) kept vanilla's arrays (its patched
     * {@code LootPool} only adds a name and a frozen flag; Aquaculture casts the entries to an array), as 1.19 and 1.20.1 did, so that code gets
     * arrays. 1.17.1 is kept with 1.16.5 (not checked against Forge 37), 1.13.2 with 1.14.4 (not checked against Forge 25).
     */
    private static boolean forgeLootListsCaller() {
        Class<?> caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass).filter(c -> c != Early1201.class).findFirst().orElse(null));
        String v = org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(caller);
        return v.startsWith("1.13") || v.startsWith("1.14") || v.startsWith("1.15") || v.startsWith("1.16") || v.startsWith("1.17");
    }

    private static final String GUAVA_MEMOIZER = "com.google.common.base.Suppliers$";
    private static final String CONFIG_INTERNALS_1201 = "org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201";

    /**
     * The {@code delegate} of a Guava memoizing supplier, read by a mod that wraps it (it then sets its own delegate around the old one). Guava 31
     * (Forge 1.18.2 to 1.20.1) kept the original there; Guava 32 replaces it with a sentinel that throws once the value is computed, and calls a new
     * delegate again. A computed memoizer answers a supplier of its value, so the mod's wrapper adds to the value instead of failing.
     */
    private static Object memoizerDelegate(java.lang.reflect.Field field, Object target, Object value) {
        // the sentinel is a lambda of Guava's own class (Suppliers$NonSerializableMemoizingSupplier$$Lambda); an original delegate is the game's or a mod's
        if (value != null && value.getClass().getName().startsWith(GUAVA_MEMOIZER) && target instanceof com.google.common.base.Supplier<?> memoizer) {
            Object computed = memoizer.get();
            return (com.google.common.base.Supplier<Object>) () -> computed;
        }
        return value;
    }

    /** {@code Field.set} in mod code: the array a mod built for a {@code LootPool} list goes back as a list. */
    public static void fieldSet(java.lang.reflect.Field field, Object target, Object value) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.set(field, target, value);
            return;
        }
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.set(field, target, value);
            return;
        }
        if (field.getDeclaringClass().getName().equals(CONFIG_INTERNALS_1201)) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.set(field, target, value);
            return;
        }
        if (value instanceof Object[] array && field.getType() == java.util.List.class
                && (field.getDeclaringClass().getName().equals(LOOT_POOL) || LOOT_NESTED.contains(field.getDeclaringClass().getName()))) {
            value = java.util.List.of(array);
        }
        if (field.getDeclaringClass().getName().startsWith(ADVANCEMENTS)) {
            value = org.kylebeep.legacyconnector.v1_20_1.migrate.AdvancementFields1201.current(field, value);
        }
        // Forge's FluidStack.fluidDelegate (a Holder.Reference) is NeoForge's FluidStack.fluid (the fluid itself): see classGetDeclaredField. Names only:
        // this runs in mixin config plugins, and resolving Holder here (an instanceof) loaded it before KubeJS's Holder mixin was prepared
        if (value != null && field.getName().equals("fluid") && field.getDeclaringClass().getName().equals(FLUID_STACK)
                && field.getType().getName().equals(FLUID) && !field.getType().isInstance(value)) {
            value = holderValue(value);
            // a holder not bound yet (a library's own Holder.Reference, bound to its fluid later, written before the stack's setFluid): Forge kept
            // the delegate apart from the fluid; NeoForge's stack has the fluid alone, which the mod sets right after, so there is nothing to write
            if (value == null || !field.getType().isInstance(value)) return;
        }
        try {
            field.set(target, value);
        } catch (IllegalAccessException e) {
            // a static final the mod made writable the Java 8 way (FinalFields1201)
            if (FinalFields1201.put(field, target, value)) return;
            if (!CallerAccess1201.openFor(field, target)) throw e;
            field.set(target, value);
        }
    }

    /** {@code Field.getInt} in mod code: a stand-in of an item field that became a data component ({@link ComponentFields1201}) reads the component. */
    public static int fieldGetInt(java.lang.reflect.Field field, Object target) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) return org.kylebeep.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.getInt(field, target);
        if (FinalFields1201.isModifiers(field)) return FinalFields1201.getModifiers(target);
        // a stand-in of a field 1.21.1 no longer has (an access row's helper answers it, ReflectedFields1165): its value unboxed, as Field.getInt widens
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            Object value = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(field, target);
            if (value instanceof Number n) return n.intValue();
            if (value instanceof Character c) return c;
            if (value == null && field.getName().equals("legacy$absent")) return 0; // a field nothing answers
            throw new IllegalArgumentException("Legacy Connector: the field is not an int (" + (value == null ? "null" : value.getClass().getName()) + ")");
        }
        try {
            return field.getInt(target);
        } catch (IllegalAccessException e) {
            if (!CallerAccess1201.openFor(field, target)) throw e;
            return field.getInt(target);
        }
    }

    /** {@code Field.getFloat} in mod code: a stand-in answers by its row's helper ({@code Camera.yRot}), as {@link #fieldGetInt}. */
    public static float fieldGetFloat(java.lang.reflect.Field field, Object target) throws IllegalAccessException {
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            Object value = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(field, target);
            if (value instanceof Number n && !(value instanceof Double)) return n.floatValue();
            if (value instanceof Character c) return c;
            if (value == null && field.getName().equals("legacy$absent")) return 0; // a field nothing answers
            throw new IllegalArgumentException("Legacy Connector: the field is not a float (" + (value == null ? "null" : value.getClass().getName()) + ")");
        }
        try {
            return field.getFloat(target);
        } catch (IllegalAccessException e) {
            if (!CallerAccess1201.openFor(field, target)) throw e;
            return field.getFloat(target);
        }
    }

    /** {@code Field.setFloat} in mod code: a stand-in's goes to its row's helper, as {@link #fieldSetInt}. */
    public static void fieldSetFloat(java.lang.reflect.Field field, Object target, float value) throws IllegalAccessException {
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.set(field, target, value);
            return;
        }
        try {
            field.setFloat(target, value);
        } catch (IllegalAccessException e) {
            if (FinalFields1201.put(field, target, value)) return;
            if (!CallerAccess1201.openFor(field, target)) throw e;
            field.setFloat(target, value);
        }
    }

    /** {@code Field.setInt} in mod code: a stand-in of an item field that became a data component writes the component. */
    public static void fieldSetInt(java.lang.reflect.Field field, Object target, int value) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.setInt(field, target, value);
            return;
        }
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.set(field, target, value);
            return;
        }
        if (FinalFields1201.isModifiers(field)) {
            FinalFields1201.setModifiers(target, value);
            return;
        }
        try {
            field.setInt(target, value);
        } catch (IllegalAccessException e) {
            if (FinalFields1201.put(field, target, value)) return;
            if (!CallerAccess1201.openFor(field, target)) throw e;
            field.setInt(target, value);
        }
    }

    /**
     * {@code Method.invoke} in mod code: a method a reflective lookup answered with a stand-in of
     * {@link org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201} is static and takes the receiver of an instance method as its first argument.
     */
    public static Object methodInvoke(java.lang.reflect.Method method, Object target, Object... args)
            throws IllegalAccessException, java.lang.reflect.InvocationTargetException {
        if (Reflect1201.isCallRow(method)) return org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.invoke(method, target, args);
        if (Reflect1201.isAdapter(method)) {
            String missing = org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.missingSymbol(method);
            if (missing != null) {
                throw new java.lang.reflect.InvocationTargetException(org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLink1201Runtime.unresolved(missing));
            }
            return method.invoke(null, Reflect1201.adapterArguments(method, target, args));
        }
        // Item.toString() through reflection (a script engine calling it for a script): the item's 1.20.1 name, see RoundCompat.itemName
        if (target != null && method.getParameterCount() == 0 && "toString".equals(method.getName())
                && method.getDeclaringClass().getName().equals("net.minecraft.world.item.Item")) {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.itemNameOf(target);
        }
        try {
            return method.invoke(target, args);
        } catch (IllegalAccessException e) {
            if (!CallerAccess1201.openFor(method, target)) throw e;
            return method.invoke(target, args);
        }
    }

    /** {@code Constructor.newInstance} in mod code: a constructor a lookup answered from the call rows ({@code CallRows1201}) runs its row. */
    public static Object constructorNewInstance(java.lang.reflect.Constructor<?> constructor, Object... args)
            throws InstantiationException, IllegalAccessException, java.lang.reflect.InvocationTargetException {
        if (Reflect1201.isCallRow(constructor)) return org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.newInstance(constructor, args);
        try {
            return constructor.newInstance(args);
        } catch (IllegalAccessException e) {
            if (!CallerAccess1201.openFor(constructor, null)) throw e;
            return constructor.newInstance(args);
        }
    }

    /**
     * {@code Class.getConstructor} in mod code: a Minecraft constructor that 1.20.1 had public and 1.21.1 made private ({@code ResourceLocation(String,
     * String)}, replaced by factories) is still handed out to reflective callers, made accessible, instead of a NoSuchMethodException.
     */
    /** Stand-in for Forge 1.20.1's {@code ItemStack.capNBT} (a stack's capability data): always null, as on a stack without capability data. */
    @SuppressWarnings("unused")
    private static Object forgeItemStackCapNBT;

    /**
     * {@code Class.getAnnotation} in mod code. The translator moves a mod's {@code @Mod} annotation from its main class to the generated
     * {@code <Main>_LcModEntry} FML constructs (ModConstructors1201); a library that reads the annotation of the mod class it was handed (LibX's
     * {@code ModX}: "Mod class has no @Mod annotation", and the mod registered nothing) gets the entry class's.
     */
    public static <A extends java.lang.annotation.Annotation> A classGetAnnotation(Class<?> owner, Class<A> type) {
        A found = owner.getAnnotation(type);
        if (found != null || !type.getName().equals("net.neoforged.fml.common.Mod")) return found;
        Class<?> entry = modEntryOf(owner);
        return entry == null ? null : entry.getAnnotation(type);
    }

    /** {@code Class.isAnnotationPresent}, the same way as {@link #classGetAnnotation}. */
    public static boolean classIsAnnotationPresent(Class<?> owner, Class<? extends java.lang.annotation.Annotation> type) {
        return classGetAnnotation(owner, type) != null;
    }

    private static Class<?> modEntryOf(Class<?> owner) {
        try {
            return Class.forName(owner.getName() + "_LcModEntry", false, owner.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            try {
                return Class.forName(relocatedModEntry(owner), false, owner.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e2) {
                return null;
            }
        }
    }

    /**
     * Where the loader's SplitPackageResolver puts a mod entry whose package went to another jar (two mods sharing one package): a package named after
     * the main class ({@code SplitPackageResolver.relocatedEntry}; keep the two in step).
     */
    public static String relocatedModEntry(Class<?> owner) {
        String main = owner.getName();
        return "legacyconnector_entry." + main.replace('.', '_') + "." + main.substring(main.lastIndexOf('.') + 1) + "_LcModEntry";
    }

    /**
     * {@code Class.getDeclaredField} in mod code. A field Forge 1.20.1 added to a game class that NeoForge 1.21.1 does not have (capabilities became data
     * components) is answered with a static stand-in holding null: an item stack key that reflects {@code ItemStack.capNBT} in its static initializer
     * failed on the first server tick and stopped the server.
     */
    /** {@code Class.getDeclaredFields()}: {@code Registry}'s include the registry key constants 1.19.3 moved out (ReflectionCompat). */
    public static java.lang.reflect.Field[] classGetDeclaredFields(Class<?> owner) {
        java.lang.reflect.Field[] fields = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredFields(owner);
        // a mod that takes a private field of the game by its position gets the one its own version declared there
        return isGameClass(owner) ? org.kylebeep.legacyconnector.v1_20_1.migrate.OldFieldOrder1201.view(owner, fields) : fields;
    }

    private static boolean isGameClass(Class<?> owner) {
        return owner.getName().startsWith("net.minecraft.") || owner.getName().startsWith("com.mojang.blaze3d.");
    }

    /** {@code Field.getType()}: a stand-in answers the type of the field it stands for. */
    public static Class<?> fieldGetType(java.lang.reflect.Field field) {
        return field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)
                ? org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.type(field) : field.getType();
    }

    /** {@code Field.getName()}: as {@link #fieldGetType}. */
    public static String fieldGetName(java.lang.reflect.Field field) {
        return field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)
                ? org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.name(field) : field.getName();
    }

    /** {@code Field.getModifiers()}: as {@link #fieldGetType}. */
    public static int fieldGetModifiers(java.lang.reflect.Field field) {
        return field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)
                ? org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.modifiers(field) : field.getModifiers();
    }

    /** {@code Class.getFields()}: as {@link #classGetDeclaredFields}, for the public fields. */
    public static java.lang.reflect.Field[] classGetFields(Class<?> owner) {
        return org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.withMovedRegistryFields(owner, owner.getFields());
    }

    public static java.lang.reflect.Field classGetDeclaredField(Class<?> owner, String name) throws NoSuchFieldException {
        // Java 8's final-field hack (Field.modifiers, hidden since Java 12): a placeholder whose writes mark the field writable (FinalFields1201)
        if (owner == java.lang.reflect.Field.class && "modifiers".equals(name)) return FinalFields1201.MODIFIERS;
        // Forge's field where NeoForge's class has a different one of the same name (the item model shaper's locations): the stand-in
        if ("locations".equals(name)) {
            java.lang.reflect.Field forgeFirst = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.forgeFieldFirst(owner, name);
            if (forgeFirst != null) return forgeFirst;
        }
        try {
            java.lang.reflect.Field found = owner.getDeclaredField(name);
            // a game field 1.21.1 kept by name but not by type: the access row's stand-in, in the type the mod was written for
            return org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.gameField(found)
                    ? org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.retyped(found) : found;
        } catch (NoSuchFieldException e) {
            if ("capNBT".equals(name) && owner.getName().equals("net.minecraft.world.item.ItemStack")) {
                java.lang.reflect.Field f = Early1201.class.getDeclaredField("forgeItemStackCapNBT");
                f.setAccessible(true);
                return f;
            }
            // Forge's FluidStack kept its fluid as a Holder.Reference "fluidDelegate"; NeoForge keeps the fluid in "fluid". A mod that rewrites a stack's
            // fluid through it (Phosphophyllite's fluid stack, in its static initializer) gets that field; fieldSet turns the holder it writes into its fluid
            // (and fieldGet turns the fluid back into its holder for a copy handed out here)
            if ("fluidDelegate".equals(name) && owner.getName().equals(FLUID_STACK)) {
                java.lang.reflect.Field fluid = owner.getDeclaredField("fluid");
                FLUID_DELEGATES.add(fluid);
                return fluid;
            }
            // Forge's ForgeConfigSpec.childConfig (the loaded file): a stand-in that fieldGet answers with the NeoForge-loaded config as a file config
            if ("childConfig".equals(name) && org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.isChildConfig(owner, name)) {
                return org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.childConfigField();
            }
            // Forge's ModConfig.configData (its private data): a stand-in that fieldGet answers with getConfigData() and fieldSet stores as the loaded data
            if ("configData".equals(name) && owner.getName().equals("net.neoforged.fml.config.ModConfig")) {
                return org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.configDataField();
            }
            // Item.maxDamage / maxStackSize are default data components now: a stand-in that fieldGet/fieldSet turn into the component
            java.lang.reflect.Field component = ComponentFields1201.find(owner, name);
            if (component != null) return component;
            // a game field 1.21.1 no longer has that a forward stage's access row answers (DisconnectedScreen.reason, SpawnEggItem.color1, ...): the
            // stand-in ObfuscationReflectionHelper already hands out, so getDeclaredField finds what a direct read of the field reads
            java.lang.reflect.Field standIn = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(owner, name);
            if (standIn != null) return standIn;
            java.lang.reflect.Field moved = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.movedUp(owner, name);
            if (moved != null) return moved;
            throw e;
        }
    }

    /** Classes {@code ReflectiveAdapters1201} answers lookups on, by name: loading the adapters (and their game classes) for any other owner would be early. */
    private static final java.util.Set<String> ADAPTED_OWNERS = java.util.Set.of("net.neoforged.neoforge.registries.DeferredHolder", "net.neoforged.neoforge.registries.GameData",
            "net.neoforged.fml.config.ModConfig", "net.neoforged.fml.config.ConfigTracker", "legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler",
            "net.minecraft.world.level.storage.loot.BuiltInLootTables");

    /**
     * {@code Class.getDeclaredMethod} in mod code: a Forge 1.20.1 method that NeoForge 1.21.1 does not have and that mods reach by reflection is answered
     * with its adapter ({@code ReflectiveAdapters1201}; {@code methodInvoke} passes the receiver). Registrate for 1.19 looks up
     * {@code RegistryObject.updateReference(IForgeRegistry)} this way in a static initializer, where the 1.20 build used
     * {@code ObfuscationReflectionHelper.findMethod}; without the adapter every block it registered failed.
     */
    public static java.lang.reflect.Method classGetDeclaredMethod(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        try {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.ofItsVersion(owner.getDeclaredMethod(name, params));
        } catch (NoSuchMethodException e) {
            if (ADAPTED_OWNERS.contains(owner.getName())) {
                java.lang.reflect.Method adapter = org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.find(owner, name,
                        params == null ? new Class<?>[0] : params);
                if (adapter != null) return adapter;
            }
            // a method the mod's version had: what a direct call of it is sent to
            java.lang.reflect.Method row = org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.declaredMethod(owner, name, params);
            if (row != null) return row;
            throw e;
        }
    }

    /** {@code Class.getMethod} in mod code: as {@link #classGetDeclaredMethod}, with the super classes. A method that is there but not public stays unfound, as in Java. */
    public static java.lang.reflect.Method classGetMethod(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        try {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.ofItsVersion(owner.getMethod(name, params));
        } catch (NoSuchMethodException e) {
            if (ADAPTED_OWNERS.contains(owner.getName())) {
                java.lang.reflect.Method adapter = org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.find(owner, name,
                        params == null ? new Class<?>[0] : params);
                if (adapter != null) return adapter;
            }
            java.lang.reflect.Method row = org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.publicMethod(owner, name, params);
            if (row != null) return row;
            throw e;
        }
    }

    /** {@code Class.getField} in mod code: a game field 1.21.1 no longer has or has with another type, as {@link #classGetDeclaredField} answers it. */
    public static java.lang.reflect.Field classGetField(Class<?> owner, String name) throws NoSuchFieldException {
        try {
            java.lang.reflect.Field found = owner.getField(name);
            return org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.gameField(found)
                    ? org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.retyped(found) : found;
        } catch (NoSuchFieldException e) {
            java.lang.reflect.Field standIn = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.standIn(owner, name);
            if (standIn == null) standIn = org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.ofRegistryEntry(owner, name);
            if (standIn != null) return standIn;
            throw e;
        }
    }

    public static java.lang.reflect.Constructor<?> classGetConstructor(Class<?> owner, Class<?>... types) throws NoSuchMethodException {
        try {
            return owner.getConstructor(types);
        } catch (NoSuchMethodException e) {
            if (owner.getName().startsWith("net.minecraft.")) {
                try {
                    java.lang.reflect.Constructor<?> declared = owner.getDeclaredConstructor(types);
                    declared.setAccessible(true);
                    return declared;
                } catch (NoSuchMethodException | RuntimeException ignored) {
                    // the constructor is gone, not hidden: a row for direct calls of it may answer
                }
            }
            java.lang.reflect.Constructor<?> row = org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.constructor(owner, types);
            if (row != null) return row;
            throw e;
        }
    }

    /**
     * Constructors whose 1.20.1 parameter list 1.21.1 changed, looked up reflectively by mods: owner and the old parameter types -> a layer subclass with
     * that constructor (its instances are the owner's type). Names only, so this class loads no game class.
     */
    private static final java.util.Map<String, String> CONSTRUCTOR_STAND_INS = java.util.Map.of(
            "net.minecraft.client.resources.model.ModelBakery$ModelBakerImpl(net.minecraft.client.resources.model.ModelBakery,java.util.function.BiFunction,net.minecraft.resources.ResourceLocation)",
            "org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyModelBakerImpl");

    /**
     * {@code Class.forName(name)}: a name the translation never saw (a script's string, a config value) is the 1.20.1 binary name. The loader maps class
     * names in the mods' own code; one that fails here is retried as the layer's facade of that Forge class (the class a reference in code links to).
     */
    public static Class<?> classForName(String name) throws ClassNotFoundException {
        ClassLoader loader = Early1201.class.getClassLoader();
        Class<?> old = OldReflection1201.named(name);
        if (old != null) return old;
        try {
            return Class.forName(name, true, loader);
        } catch (ClassNotFoundException missing) {
            // the caller's own loader is the game layer's, as this class's is; a thread's context loader is asked too, as a backstop
            ClassLoader context = Thread.currentThread().getContextClassLoader();
            if (context != null && context != loader) {
                try {
                    return Class.forName(name, true, context);
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // not there either
                }
            }
            if (name != null && name.startsWith("net.minecraftforge.")) {
                try {
                    return Class.forName("legacyconnector.v1_20_1." + name, true, loader);
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // the mod gets the failure for what it asked
                }
            }
            throw missing;
        }
    }

    /** {@code Class.getDeclaredConstructor(types)}: a constructor 1.21.1 changed answers a stand-in subclass's (Balm builds the model baker so). */
    public static java.lang.reflect.Constructor<?> classGetDeclaredConstructor(Class<?> owner, Class<?>... types) throws NoSuchMethodException {
        try {
            return owner.getDeclaredConstructor(types);
        } catch (NoSuchMethodException e) {
            String standIn = owner.getName().startsWith("net.minecraft.") ? CONSTRUCTOR_STAND_INS.get(constructorKey(owner, types)) : null;
            if (standIn != null) {
                try {
                    return Class.forName(standIn, true, Early1201.class.getClassLoader()).getDeclaredConstructor(types);
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError ignored) {
                    // fall through: the mod gets the failure for what it asked
                }
            }
            java.lang.reflect.Constructor<?> row = org.kylebeep.legacyconnector.v1_20_1.migrate.CallRows1201.constructor(owner, types);
            if (row != null) return row;
            throw e;
        }
    }

    static String constructorKey(Class<?> owner, Class<?>... types) {
        StringBuilder b = new StringBuilder(owner.getName()).append('(');
        if (types != null) for (int i = 0; i < types.length; i++) b.append(i == 0 ? "" : ",").append(types[i] == null ? "null" : types[i].getName());
        return b.append(')').toString();
    }

    /** {@code ModFileInfo.versionString()}: NeoForge's own file reports the Forge 1.20.1 version (mods gate on "47.x or higher"), any other file its own. */
    public static String modFileVersionString(net.neoforged.fml.loading.moddiscovery.ModFileInfo file) {
        for (var mod : file.getMods()) {
            if ("neoforge".equals(mod.getModId())) return legacyconnector.v1_20_1.net.minecraftforge.versions.forge.ForgeVersion.FORGE_VERSION;
        }
        return file.versionString();
    }

    /**
     * Forge's {@code ModFileInfo.getModLoaderVersion()}: the range of the {@code loaderVersion} the jar's mods.toml declares (Forge read it from there).
     * NeoForge keeps the toml ({@code getConfigElement}) and lists the same range per language loader; null when neither has one.
     */
    public static org.apache.maven.artifact.versioning.VersionRange modFileLoaderVersion(net.neoforged.fml.loading.moddiscovery.ModFileInfo file) {
        java.util.Optional<Object> declared = file.getConfigElement("loaderVersion");
        if (declared.isPresent()) {
            try {
                return org.apache.maven.artifact.versioning.VersionRange.createFromVersionSpec(String.valueOf(declared.get()));
            } catch (org.apache.maven.artifact.versioning.InvalidVersionSpecificationException e) {
                // fall through to the language loaders
            }
        }
        var loaders = file.requiredLanguageLoaders();
        return loaders.isEmpty() ? null : loaders.get(0).acceptedVersions();
    }

    /**
     * {@code ModFileInfo.getTrustData()}: Forge's answered empty for a jar without signatures; NeoForge's reads the jar's signers and fails on a jar
     * that has none (the translated jar), and mods called it in their constructor only to log it.
     */
    public static java.util.Optional<String> modFileTrustData(net.neoforged.fml.loading.moddiscovery.ModFileInfo file) {
        try {
            return file.getTrustData();
        } catch (RuntimeException e) {
            return java.util.Optional.empty();
        }
    }

    /** {@code FMLLoader.getLaunchHandler()}: the field is private in FML 4. */
    public static net.neoforged.fml.loading.targets.CommonLaunchHandler launchHandler() {
        try {
            java.lang.reflect.Field f = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("commonLaunchHandler");
            f.setAccessible(true);
            return (net.neoforged.fml.loading.targets.CommonLaunchHandler) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * {@code FMLLoader.isProduction()} asked, or {@code FMLEnvironment.production} read, by a legacy mod: always true. A legacy jar is a release build; its "development" branch is for the mod's own
     * workspace (debug content, extra checks, unlocked tiers) and never what a player gets, also when the host game itself runs from a development
     * workspace (the layer's own test launches).
     */
    /** Forge 1.20.1 {@code FMLEnvironment.naming}: "srg" in a release game (what a legacy jar is built for, see {@link #isProduction()}). */
    public static String naming() {
        return isProduction() ? "srg" : "mcp";
    }

    public static boolean isProduction() {
        return true;
    }

    /**
     * {@code ModFile.getLocator()} (Forge 36 to 1.18) and {@code getProvider()} (1.19, 1.20): FML 4 has no mod locator objects; the stand-in answers from
     * the mod file itself (mods read their own resources through it).
     */
    public static legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator modFileLocator(net.neoforged.fml.loading.moddiscovery.ModFile file) {
        return legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator.FILES;
    }

    /** {@code IModFile.getLocator()}, the same. */
    public static legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator modFileLocator(net.neoforged.neoforgespi.locating.IModFile file) {
        return legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator.FILES;
    }

    /** {@code ModFile.getProvider()} (1.19, 1.20), the same stand-in as its parent type. */
    public static legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModProvider modFileProvider(net.neoforged.fml.loading.moddiscovery.ModFile file) {
        return legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator.FILES;
    }

    /** {@code IModFile.getProvider()}, the same. */
    public static legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModProvider modFileProvider(net.neoforged.neoforgespi.locating.IModFile file) {
        return legacyconnector.v1_20_1.net.minecraftforge.forgespi.locating.IModLocator.FILES;
    }

    /**
     * {@code FMLLoader.getNameFunction(naming)} (Forge 36 to 47; FML 4 has no naming services): the function that maps an SRG name to the running game's
     * name. The layer translates every name of a legacy jar before it runs, so for "srg" (the naming a release jar asks for) the function answers the
     * name it is given; any other naming has no function, as in Forge when no service provided it.
     */
    public static java.util.Optional<java.util.function.BiFunction<legacyconnector.v1_20_1.cpw.mods.modlauncher.api.INameMappingService.Domain, String, String>> nameFunction(
            String naming) {
        return "srg".equals(naming) ? java.util.Optional.of((domain, name) -> name) : java.util.Optional.empty();
    }

    /** {@code LoadingModList.getErrors()}: FML 4 keeps issues of every severity. */
    public static java.util.List<net.neoforged.fml.ModLoadingIssue> loadingErrors(net.neoforged.fml.loading.LoadingModList list) {
        return list.getModLoadingIssues().stream().filter(i -> i.severity() == net.neoforged.fml.ModLoadingIssue.Severity.ERROR).toList();
    }

    // ---- the mods folder (moved here from ForgeApiTail1201: mods list the folder from their mixin config plugin, where that class may not load)

    /**
     * Forge 1.20.1 loaded every mod from {@code mods/}; Legacy Connector takes 1.20.1 jars from {@code mods/1.20.1/}. A mod that finds its own jar (or
     * its add-ons' jars) by listing the mods folder ({@code new File("./mods").listFiles()}, {@code Files.list}) sees the jars of that subfolder too,
     * after the folder's own entries, as it did on Forge. Any other folder lists as before.
     */
    public static java.io.File[] fileListFiles(java.io.File dir) {
        return withLegacyJars(dir, dir.listFiles(), f -> true, modsDir());
    }

    public static java.io.File[] fileListFiles(java.io.File dir, java.io.FileFilter filter) {
        return withLegacyJars(dir, dir.listFiles(filter), f -> filter == null || filter.accept(f), modsDir());
    }

    public static java.io.File[] fileListFiles(java.io.File dir, java.io.FilenameFilter filter) {
        return withLegacyJars(dir, dir.listFiles(filter), f -> filter == null || filter.accept(f.getParentFile(), f.getName()), modsDir());
    }

    public static java.util.stream.Stream<java.nio.file.Path> filesList(java.nio.file.Path dir) throws java.io.IOException {
        return filesList(dir, modsDir());
    }

    static java.util.stream.Stream<java.nio.file.Path> filesList(java.nio.file.Path dir, java.nio.file.Path mods) throws java.io.IOException {
        java.util.stream.Stream<java.nio.file.Path> own = java.nio.file.Files.list(dir);
        // a folder inside a jar (a mod listing its own bundled packs) is never the mods folder, and has no File to compare
        if (mods == null || dir.getFileSystem() != java.nio.file.FileSystems.getDefault() || !sameDir(dir.toFile(), mods)) return own;
        java.nio.file.Path legacy = mods.resolve(LEGACY_FOLDER);
        if (!java.nio.file.Files.isDirectory(legacy)) return own;
        // the subfolder's paths under the caller's own spelling of the mods folder (a relative "./mods" stays relative)
        java.util.List<java.nio.file.Path> extra = new java.util.ArrayList<>();
        try (java.util.stream.Stream<java.nio.file.Path> s = java.nio.file.Files.list(legacy)) {
            s.filter(java.nio.file.Files::isRegularFile).forEach(f -> extra.add(dir.resolve(LEGACY_FOLDER).resolve(f.getFileName().toString())));
        }
        return java.util.stream.Stream.concat(own, extra.stream()).onClose(own::close);
    }

    static final String LEGACY_FOLDER = "1.20.1";

    static java.io.File[] withLegacyJars(java.io.File dir, java.io.File[] listed, java.util.function.Predicate<java.io.File> accept, java.nio.file.Path mods) {
        if (listed == null || mods == null || !sameDir(dir, mods)) return listed;
        java.io.File[] legacy = new java.io.File(dir, LEGACY_FOLDER).listFiles(java.io.File::isFile);
        if (legacy == null || legacy.length == 0) return listed;
        java.util.List<java.io.File> all = new java.util.ArrayList<>(java.util.Arrays.asList(listed));
        for (java.io.File f : legacy) if (accept.test(f)) all.add(f);
        return all.toArray(new java.io.File[0]);
    }

    private static boolean sameDir(java.io.File dir, java.nio.file.Path mods) {
        try {
            return dir.toPath().toAbsolutePath().normalize().equals(mods);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static java.nio.file.Path modsDir() {
        try {
            return net.neoforged.fml.loading.FMLPaths.MODSDIR.get().toAbsolutePath().normalize();
        } catch (RuntimeException | LinkageError e) {
            return null;   // FML paths not set up (a test, a tool run outside the game): nothing to add
        }
    }

    // ---- the mod list and mod infos (moved here from ForgeApiTail1201: mods ask for other mods and their versions from their mixin config plugins)

    /**
     * {@code ModList.get().isLoaded(id)} before FML has built the mod list (a mixin reaching a mod class initializer during the vanilla registry bootstrap, which 1.21.1
     * runs before any mod loads): the loading list answers, as Forge's mod list was complete from the start.
     */
    public static boolean modListIsLoaded(net.neoforged.fml.ModList list, String modId) {
        modId = forgeModId(modId);
        if (list != null) {
            return list.isLoaded(modId) || (!fmlId(modId).equals(modId) && list.isLoaded(fmlId(modId))) || (reservedHostId(modId) != null && list.isLoaded(reservedHostId(modId)));
        }
        var loading = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
        return loading != null && (loading.getModFileById(modId) != null || loading.getModFileById(fmlId(modId)) != null
                || (reservedHostId(modId) != null && loading.getModFileById(reservedHostId(modId)) != null));
    }

    /**
     * The FML id a hosted 1.20.1 mod with a reserved id loads under ({@code computercraft} -> {@code computercraft_legacy}, the loader's reserved id
     * units), or null for any other id. Native mods do not see that copy; legacy code does, also when the id reaches {@code ModList} as a value (a mod's
     * own {@code isModLoaded(String)} helper), which the loader's constant rewrite cannot follow.
     */
    static String reservedHostId(String modId) {
        if (modId == null) return null;
        String id = modId.toLowerCase(java.util.Locale.ROOT);
        return org.kylebeep.legacyconnector.core.Ids.reserved(id) ? org.kylebeep.legacyconnector.core.Ids.modernModId(id) : null;
    }

    private static final java.util.regex.Pattern VALID_MOD_ID = java.util.regex.Pattern.compile("^[a-z][a-z0-9_]{1,63}$");

    /**
     * The id a mod declared with {@code -} or {@code .} (Forge 1.16 allowed them) loads under: lower case, {@code -} and {@code .} as {@code _} (the
     * loader's ModIdChars1201 makes the same change in mods.toml; the original stays the mod's namespace). Legacy code still asks for the original id.
     */
    public static String fmlId(String modId) {
        if (modId == null || VALID_MOD_ID.matcher(modId).matches()) return modId;
        String fixed = modId.toLowerCase(java.util.Locale.ROOT).replace('-', '_').replace('.', '_');
        return VALID_MOD_ID.matcher(fixed).matches() ? fixed : modId;
    }

    /**
     * The id a legacy lookup of Forge's own mod uses here: Forge 1.20.1's mod list answers {@code "forge"} (its mod file, container, isLoaded), NeoForge
     * has the same mod as {@code "neoforge"}. A mod reading Forge's file in a static initializer (Ender IO's conduit bundle reads its mod info to tell
     * Forge from NeoForge 1.20.1) otherwise got null and failed, and with it every conduit placed. What the mod then reads of that mod answers as Forge
     * 1.20.1's: {@link #modInfoDisplayName}, {@link #modInfoVersion}, the file's {@code versionString()} ({@link #modFileVersionString}).
     */
    static String forgeModId(String modId) {
        return "forge".equals(modId) ? "neoforge" : modId;
    }

    /**
     * {@code IModInfo.getDisplayName()} in legacy code: NeoForge's own mod answers as Forge 1.20.1's ({@code "Forge"}). Legacy lookups of {@code "forge"}
     * find NeoForge's mod ({@link #forgeModId}); mods tell Forge from NeoForge 1.20.1 by this name (Tinkers' {@code Util.isNeo()}), and on Forge 1.20.1
     * it never said NeoForge.
     */
    public static String modInfoDisplayName(net.neoforged.neoforgespi.language.IModInfo info) {
        return "neoforge".equals(info.getModId()) ? "Forge" : info.getDisplayName();
    }

    private static volatile org.apache.maven.artifact.versioning.ArtifactVersion forgeVersion;

    /**
     * Forge 1.20.1's {@code MavenVersionStringHelper.artifactVersionToString}, which NeoForge 1.21.1 lacks. A library's mixin config plugin prints the
     * mod list with it while Mixin prepares its configs.
     */
    public static String artifactVersionToString(org.apache.maven.artifact.versioning.ArtifactVersion artifactVersion) {
        return artifactVersion.toString();
    }

    /** {@code IModInfo.getVersion()} in legacy code: NeoForge's own mod answers with the Forge 1.20.1 build (mods gate on "47.x or higher"), any other the one it declared. */
    public static org.apache.maven.artifact.versioning.ArtifactVersion modInfoVersion(net.neoforged.neoforgespi.language.IModInfo info) {
        if (!"neoforge".equals(info.getModId())) return org.kylebeep.legacyconnector.v1_20_1.migrate.ModInfo1201.modVersion(info);
        var v = forgeVersion;
        if (v == null) forgeVersion = v = new org.apache.maven.artifact.versioning.DefaultArtifactVersion(
                legacyconnector.v1_20_1.net.minecraftforge.versions.forge.ForgeVersion.FORGE_VERSION);
        return v;
    }

    /** {@code ModList.getModContainerById(id)}, also for an id Forge 1.16 allowed and NeoForge loads under its valid form ({@link #fmlId}). */
    public static java.util.Optional<? extends net.neoforged.fml.ModContainer> modContainerById(net.neoforged.fml.ModList list, String modId) {
        modId = forgeModId(modId);
        var c = list.getModContainerById(modId);
        if (c.isEmpty() && !fmlId(modId).equals(modId)) c = list.getModContainerById(fmlId(modId));
        String hosted = c.isEmpty() ? reservedHostId(modId) : null;
        return hosted == null ? c : list.getModContainerById(hosted);
    }

    /**
     * {@code LoadingModList.getModFileById("forge")}: Forge's own mod file (a mixin config plugin reading the Forge version before deciding which compatibility mixins
     * apply). NeoForge's file is the same thing under the id {@code neoforge}; its version is answered as the Forge 1.20.1 build ({@link #modFileVersionString}).
     */
    public static net.neoforged.fml.loading.moddiscovery.ModFileInfo loadingFileById(net.neoforged.fml.loading.LoadingModList list, String modId) {
        modId = forgeModId(modId);
        var f = list.getModFileById(modId);
        return f != null || fmlId(modId).equals(modId) ? f : list.getModFileById(fmlId(modId));
    }

    /**
     * Forge 1.20.1's {@code ModFileScanData.getTargets()}: the mods of the scanned file by id (Forge mapped each to its language loader). NeoForge has no
     * such map; mods use it to ask whether a scan belongs to a mod ({@code getTargets().get(modId) != null}, Titanium's plugin and annotation lookup), so
     * the file's own mods answer, each with its mod info as the non-null value.
     */
    public static java.util.Map<String, Object> scanDataTargets(net.neoforged.neoforgespi.language.ModFileScanData data) {
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (net.neoforged.neoforgespi.language.IModFileInfo file : data.getIModInfoData()) {
            for (net.neoforged.neoforgespi.language.IModInfo mod : file.getMods()) out.putIfAbsent(mod.getModId(), mod);
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    /** The layer's own mod id: its annotated classes (plugins of native mods' APIs) are never a legacy mod's to load. */
    static final String LAYER_MOD_ID = "legacyconnector";

    /**
     * {@code ModList.get().getAllScanData()} for a 1.20.1 mod: every mod file's scan data but the layer's own. A legacy library that loads the classes
     * carrying its annotation (a tooltip library's plugin annotation, say) otherwise finds the layer's plugins for the NATIVE build of that library,
     * written against its newer API, and fails to load them ("Error loading plugin ... NoClassDefFoundError" for a class the legacy API lacks).
     */
    public static java.util.List<net.neoforged.neoforgespi.language.ModFileScanData> allScanData(net.neoforged.fml.ModList list) {
        return withoutMod(list.getAllScanData(), LAYER_MOD_ID);
    }

    static java.util.List<net.neoforged.neoforgespi.language.ModFileScanData> withoutMod(
            java.util.List<net.neoforged.neoforgespi.language.ModFileScanData> all, String modId) {
        java.util.List<net.neoforged.neoforgespi.language.ModFileScanData> out = new java.util.ArrayList<>(all.size());
        for (net.neoforged.neoforgespi.language.ModFileScanData data : all) {
            if (!scanDataTargets(data).containsKey(modId)) out.add(data);
        }
        return out.size() == all.size() ? all : java.util.Collections.unmodifiableList(out);
    }

    /** {@code ModList.get().getModFileById(id)}, with the same early fallback as {@link #modListIsLoaded}. */
    public static net.neoforged.neoforgespi.language.IModFileInfo modListFileById(net.neoforged.fml.ModList list, String modId) {
        modId = forgeModId(modId);
        if (list != null) {
            var f = list.getModFileById(modId);
            return f != null || fmlId(modId).equals(modId) ? f : list.getModFileById(fmlId(modId));
        }
        var loading = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
        if (loading == null) return null;
        var f = loading.getModFileById(modId);
        return f != null || fmlId(modId).equals(modId) ? f : loading.getModFileById(fmlId(modId));
    }

    /** {@code ModList.getModContainerByObject(mod)} (removed in NeoForge): the container whose jar holds the class of the mod instance. */
    public static java.util.Optional<? extends net.neoforged.fml.ModContainer> modContainerByObject(net.neoforged.fml.ModList list, Object mod) {
        if (mod == null) return java.util.Optional.empty();
        String name = mod.getClass().getName();
        for (net.neoforged.fml.ModContainer c : list.getSortedMods()) {
            var scan = c.getModInfo().getOwningFile().getFile().getScanResult();
            if (scan == null) continue;
            for (var data : scan.getClasses()) {
                if (data.clazz().getClassName().equals(name)) return java.util.Optional.of(c);
            }
        }
        return java.util.Optional.empty();
    }
}
