package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.reflect.Field;
import net.minecraft.server.MinecraftServer;

/**
 * Fields that 1.16 mods read by reflection and whose type changed since: the loader turns their SRG id into a name of this class
 * ({@code Mcp1165Names.REFLECTED_STAND_INS}), the lookup on the game class fails and answers this class's field, and {@code Field.get} in mod code (routed
 * through {@code Early1201}) gives the value in the 1.16 type.
 * <p>
 * Also fields Forge added that NeoForge 1.21.1 has no counterpart for, looked up by their Forge name ({@code ObfuscationReflectionHelper.findField}): Forge
 * 1.17 to 1.20.1's {@code ItemStack.capNBT} (the stack's capability data; Sophisticated Core hashes and compares stacks with it) reads as null, no
 * capability data, as for a stack without capabilities.
 */
public final class ReflectedFields1165 {
    /** {@code MinecraftServer.resources} of 1.16 ({@code ServerResources}); never holds a value. */
    public static Object legacy$serverResources;
    /** Forge's {@code ItemStack.capNBT}; never holds a value. */
    public static Object capNBT;
    /** Forge 36's {@code Item.toolClasses} (tool type -> level): the item's live map ({@code Harvest1165.toolClasses}). Never holds a value. */
    public static Object toolClasses;
    /**
     * Forge 36's {@code Item.ister} (the item's renderer supplier, from {@code Item.Properties.setISTER}): reads as a supplier of the renderer the item
     * has ({@code Isters1165}), null when it has none or on a dedicated server; a write gives the item that renderer, as a library setting it at client
     * setup did in Forge 36. Never holds a value.
     */
    public static Object ister;
    // --- ATM8 client gaps
    /** Forge 1.17-1.19.2's {@code Screen.tooltipFont} (the font of the tooltip being drawn); reads as the game's font. Never holds a value. */
    public static Object tooltipFont;
    // --- END ATM8 client gaps
    /**
     * Forge 1.16's {@code RenderTypeLookup.blockRenderChecks} (block delegate -> the render layers it draws in), which a connected textures library
     * reads to keep a block's own layers when it adds its models' ones. NeoForge keeps a block's layers as a render type set
     * ({@code ItemBlockRenderTypes.getRenderLayers}); the stand-in reads as a map answering that set as the predicate. Never holds a value.
     */
    public static Object blockRenderChecks;

    /**
     * Forge 36's {@code ItemModelMesherForge.locations} (item delegate -> its model location; an instance field of the mesher, which is NeoForge's
     * {@code ItemModelShaper}): a read-only map answering an item or its delegate with the model location the game draws it with.
     */
    public static Object locations;

    /**
     * 1.16's {@code FlatLevelGeneratorSettings.STRUCTURE_FEATURES} (structure feature -> its configured structure in a superflat world), static: reads
     * as the live map the layer keeps for it, the one a direct read of the field gets ({@code Structures1165.flatStructureFeatures}). 1.18 superflat
     * settings list structure sets instead, so the map is read by nothing else. Never holds a value.
     */
    public static Object STRUCTURE_FEATURES;

    /** Forge 36's {@code AddReloadListenerEvent.dataPackRegistries} (1.16's {@code DataPackRegistries} of the load the event is posted for). Never holds a value. */
    public static Object dataPackRegistries;

    /** 1.16's to 1.20.1's {@code MobEffectsPredicate.effects} (effect -> what it must be like; 1.21.1's {@code effectMap} is keyed by holder). Never holds a value. */
    public static Object effects;

    /**
     * Any other game field 1.21.1 no longer has that a forward stage's access row answers ({@code FieldAccessRows1201}: {@code SpawnEggItem.color1},
     * {@code PotionBrewing.POTION_MIXES}, {@code ThrownTrident.tridentItem}...): each lookup gets its own copy of this field, which stands for the row's
     * helpers ({@link #ACCESSORS}). Never holds a value.
     */
    public static Object legacy$accessor;

    /** The accessor each handed-out copy of {@link #legacy$accessor} stands for (weak identity keys: Field copies are equal to each other). */
    private static final java.util.Map<Field, org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.Accessor> ACCESSORS =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Stand-ins of instance fields: a getter handle takes the object the mod read the field of. */
    private static final java.util.Set<String> INSTANCE_FIELDS = java.util.Set.of("legacy$serverResources", "capNBT", "tooltipFont", "locations", "toolClasses", "ister", "dataPackRegistries", "effects");

    private ReflectedFields1165() {}

    /** The stand-in for {@code owner.name}, or null when it is not one. */
    public static Field standIn(Class<?> owner, String name) {
        if (owner == null) return null;
        boolean server = "legacy$serverResources".equals(name) && MinecraftServer.class.isAssignableFrom(owner);
        boolean capNbt = "capNBT".equals(name) && net.minecraft.world.item.ItemStack.class.isAssignableFrom(owner);
        boolean toolClasses = "toolClasses".equals(name) && net.minecraft.world.item.Item.class.isAssignableFrom(owner);
        boolean ister = "ister".equals(name) && net.minecraft.world.item.Item.class.isAssignableFrom(owner);
        boolean tooltip = "tooltipFont".equals(name) && extendsClass(owner, "net.minecraft.client.gui.screens.Screen");
        boolean renderChecks = "blockRenderChecks".equals(name) && owner.getName().equals("net.minecraft.client.renderer.ItemBlockRenderTypes");
        boolean itemModels = "locations".equals(name) && (owner.getName().equals("net.minecraft.client.renderer.ItemModelShaper") || owner.getName().equals(REGISTRY_SHAPER));
        boolean flatStructures = "STRUCTURE_FEATURES".equals(name) && owner == net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings.class;
        boolean reload = "dataPackRegistries".equals(name) && owner == net.neoforged.neoforge.event.AddReloadListenerEvent.class;
        boolean effects = "effects".equals(name) && owner == net.minecraft.advancements.critereon.MobEffectsPredicate.class;
        if (!reload && !effects && !server && !capNbt && !toolClasses && !ister && !tooltip && !renderChecks && !itemModels && !flatStructures) return accessorField(owner, name);
        try {
            return ReflectedFields1165.class.getField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static final String REGISTRY_SHAPER = "net.neoforged.neoforge.client.model.RegistryAwareItemModelShaper";

    /**
     * A stand-in a legacy mod's lookup gets BEFORE the real field: Forge 1.19-1.20.1's {@code ForgeItemModelShaper} is NeoForge's
     * {@code RegistryAwareItemModelShaper} (class rename), which has a private {@code locations} of its own keyed by the item where Forge's was keyed by
     * the item's holder; a Forge mod asking for that field means Forge's map (connected textures' {@code ModelUtil} reads it through a getter handle).
     */
    public static Field forgeFieldFirst(Class<?> owner, String name) {
        if (owner == null || !"locations".equals(name) || !owner.getName().equals(REGISTRY_SHAPER)) return null;
        return standIn(owner, name);
    }

    /** A copy of {@link #legacy$accessor} standing for the access row of {@code owner.name}, or null when no row answers that field. */
    static Field accessorField(Class<?> owner, String name) {
        return accessorField(org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.find(owner, name));
    }

    /** The stand-in of a public field Forge's registry entries inherited ({@code Class.getField("delegate")}), or null. */
    public static Field ofRegistryEntry(Class<?> owner, String name) {
        return accessorField(org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.ofRegistryEntry(owner, name));
    }

    /**
     * What a mod's lookup that found {@code real} gets: the field itself, or, when 1.21.1 only kept its name and an access row answers it in the type
     * the mod was written for, a stand-in for that row, as a direct read of the field goes through the row's helper.
     */
    public static Field retyped(Field real) {
        Field standIn = accessorField(org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.retyped(real));
        return standIn != null ? standIn : real;
    }

    /**
     * The field of a game class that 1.21.1 renamed ({@code RenamedFields1201}) or moved up into a new super class of it
     * ({@code ChunkHolder.currentlyLoading} into {@code GenerationChunkHolder}), for a lookup of declared fields; null when no game super class declares one of that name. Methods are not looked for: a mod asks a class for a
     * method it declares to see whether it overrides one.
     */
    public static Field movedUp(Class<?> owner, String name) {
        // the layer's own stand-ins too: a class that extends the very game class it stands for (LegacyMeleeAttackGoal) has that class's fields above it
        if (owner == null || !owner.getName().startsWith("net.minecraft.") && !owner.getName().startsWith("org.kylebeep.legacyconnector.")
                && !owner.getName().startsWith("legacyconnector.")) return null;
        Field renamed = org.kylebeep.legacyconnector.v1_20_1.migrate.RenamedFields1201.find(owner, name);
        if (renamed != null) return org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.gameField(renamed) ? retyped(renamed) : renamed;
        for (Class<?> c = owner.getSuperclass(); c != null; c = c.getSuperclass()) {
            if (!c.getName().startsWith("net.minecraft.")) continue;   // a stand-in of a stand-in: the game class is further up
            try {
                Field field = c.getDeclaredField(name);
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) return null;
                field.setAccessible(true);
                return org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.gameField(field) ? retyped(field) : field;
            } catch (NoSuchFieldException e) {
                // the next one up
            }
        }
        return null;
    }

    private static Field accessorField(org.kylebeep.legacyconnector.v1_20_1.migrate.FieldAccessRows1201.Accessor accessor) {
        if (accessor == null) return null;
        try {
            Field field = ReflectedFields1165.class.getField("legacy$accessor");
            ACCESSORS.put(field, accessor);
            return field;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What stands at the place of an old field nothing answers ({@code OldFieldOrder1201}): it reads as null and takes no value. */
    public static Object legacy$absent;

    public static Field absent() {
        try {
            return ReflectedFields1165.class.getField("legacy$absent");
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code field.getType()} of a stand-in: the type of the field it stands for (mods find a field by its type). */
    public static Class<?> type(Field field) {
        var accessor = ACCESSORS.get(field);
        return accessor != null ? accessor.type() : field.getType();
    }

    /** {@code field.getName()} of a stand-in: the name of the field it stands for. */
    public static String name(Field field) {
        var accessor = ACCESSORS.get(field);
        return accessor != null ? accessor.name() : field.getName();
    }

    /** {@code field.getModifiers()} of a stand-in: a private field, static when the one it stands for was. */
    public static int modifiers(Field field) {
        var accessor = ACCESSORS.get(field);
        if (accessor == null) return field.getModifiers();
        return java.lang.reflect.Modifier.PRIVATE | (accessor.instance() ? 0 : java.lang.reflect.Modifier.STATIC);
    }

    /** Whether {@code type} is or extends the class named, without loading that class (client classes on a server). */
    static boolean extendsClass(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) if (c.getName().equals(name)) return true;
        return false;
    }

    public static Object get(Field field, Object target) {
        var accessor = ACCESSORS.get(field);
        if (accessor != null) return accessor.get(target);
        if (field.getName().equals("capNBT") || field.getName().equals("legacy$absent")) return null;
        if (field.getName().equals("toolClasses")) return Harvest1165.toolClasses(target instanceof net.minecraft.world.item.Item i ? i : null);
        if (field.getName().equals("ister")) return target instanceof net.minecraft.world.item.Item i ? Isters1165.fieldValue(i) : null;
        if (field.getName().equals("tooltipFont")) return ClientFont.font();
        if (field.getName().equals("blockRenderChecks")) return ClientRenderChecks.MAP;
        if (field.getName().equals("locations")) return ClientItemModels.MAP;
        if (field.getName().equals("effects")) {
            return target instanceof net.minecraft.advancements.critereon.MobEffectsPredicate p
                    ? org.kylebeep.legacyconnector.v1_20_1.migrate.AdvancementFields1201.effects(p) : null;
        }
        if (field.getName().equals("dataPackRegistries")) return target instanceof net.neoforged.neoforge.event.AddReloadListenerEvent e ? Misc1165.serverResources(e) : null;
        if (field.getName().equals("STRUCTURE_FEATURES")) return org.kylebeep.legacyconnector.v1_16_5.world.Structures1165.flatStructureFeatures();
        return target instanceof MinecraftServer server ? Misc1165.serverResourcesOf(server) : null;
    }

    /** The client's font; its own class so a server never loads client classes. */
    private static final class ClientFont {
        static Object font() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            return mc != null ? mc.font : null;
        }
    }

    /**
     * The read-only view behind {@link #blockRenderChecks}: a key is a block or its delegate (a supplier of the block); the value tests a render type
     * against the block's layers when it was read (as Forge 36's stored predicate). Iterating it yields nothing (NeoForge keeps no per-block predicates).
     */
    private static final class ClientRenderChecks extends java.util.AbstractMap<Object, java.util.function.Predicate<net.minecraft.client.renderer.RenderType>> {
        static final ClientRenderChecks MAP = new ClientRenderChecks();

        @Override
        public java.util.function.Predicate<net.minecraft.client.renderer.RenderType> get(Object key) {
            Object entry = key instanceof java.util.function.Supplier<?> supplier ? supplier.get() : key;
            if (!(entry instanceof net.minecraft.world.level.block.Block block)) return null;
            // the block's layers now, as Forge 36 handed out the predicate stored then: a mod keeps it as the block's "existing" check and sets a
            // new predicate that asks it, so a live view would answer the mod's own result back to it
            net.neoforged.neoforge.client.ChunkRenderTypeSet layers = net.minecraft.client.renderer.ItemBlockRenderTypes.getRenderLayers(block.defaultBlockState());
            return layers::contains;
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public java.util.Set<Entry<Object, java.util.function.Predicate<net.minecraft.client.renderer.RenderType>>> entrySet() {
            return java.util.Set.of();
        }
    }

    /** {@code lookup.unreflectGetter(field)}: for a stand-in, a handle of {@link #get} shaped like the getter of the field the mod asked for. */
    public static java.lang.invoke.MethodHandle unreflectGetter(java.lang.invoke.MethodHandles.Lookup lookup, Field field) throws IllegalAccessException {
        if (field.getDeclaringClass() != ReflectedFields1165.class) return lookup.unreflectGetter(field);
        try {
            java.lang.invoke.MethodHandle get = java.lang.invoke.MethodHandles.lookup().findStatic(ReflectedFields1165.class, "get",
                    java.lang.invoke.MethodType.methodType(Object.class, Field.class, Object.class));
            get = java.lang.invoke.MethodHandles.insertArguments(get, 0, field);
            var accessor = ACCESSORS.get(field);
            if (INSTANCE_FIELDS.contains(field.getName()) || accessor != null && accessor.instance()) return get;
            return java.lang.invoke.MethodHandles.insertArguments(get, 0, new Object[] {null});
        } catch (NoSuchMethodException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** {@code lookup.unreflectSetter(field)}: for a stand-in, a handle of {@link #set} shaped like the setter of the field the mod asked for. */
    public static java.lang.invoke.MethodHandle unreflectSetter(java.lang.invoke.MethodHandles.Lookup lookup, Field field) throws IllegalAccessException {
        if (field.getDeclaringClass() != ReflectedFields1165.class) return lookup.unreflectSetter(field);
        try {
            java.lang.invoke.MethodHandle set = java.lang.invoke.MethodHandles.lookup().findStatic(ReflectedFields1165.class, "set",
                    java.lang.invoke.MethodType.methodType(void.class, Field.class, Object.class, Object.class));
            set = java.lang.invoke.MethodHandles.insertArguments(set, 0, field);
            var accessor = ACCESSORS.get(field);
            if (INSTANCE_FIELDS.contains(field.getName()) || accessor != null && accessor.instance()) return set;
            return java.lang.invoke.MethodHandles.insertArguments(set, 0, new Object[] {null});
        } catch (NoSuchMethodException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** The read-only view behind {@link #locations}: an item (or its delegate) answers the model location of its item model. */
    private static final class ClientItemModels extends java.util.AbstractMap<Object, Object> {
        static final ClientItemModels MAP = new ClientItemModels();

        @Override
        public Object get(Object key) {
            // the item, its 1.16 delegate (a Supplier) or its 1.19 holder (Forge 43-47 keyed the map by Holder.Reference)
            Object entry = key instanceof java.util.function.Supplier<?> supplier ? supplier.get() : key instanceof net.minecraft.core.Holder<?> holder ? holder.value() : key;
            if (!(entry instanceof net.minecraft.world.item.Item item)) return null;
            net.minecraft.client.renderer.ItemModelShaper shaper = net.minecraft.client.Minecraft.getInstance().getItemRenderer().getItemModelShaper();
            net.minecraft.client.resources.model.ModelResourceLocation location = shaper.shapes.get(net.minecraft.world.item.Item.getId(item));
            if (location == null) location = net.minecraft.client.resources.model.ModelResourceLocation.inventory(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item));
            return org.kylebeep.legacyconnector.v1_20_1.migrate.ModelLocationCompat.legacyLocation(location);
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public java.util.Set<Entry<Object, Object>> entrySet() {
            return java.util.Set.of();
        }
    }

    /**
     * 1.16 mods only read these; a write has nothing to change (an access row's field: its setter, when the row has one), except {@code Item.ister}, which
     * gives the item its renderer.
     */
    public static void set(Field field, Object target, Object value) {
        var accessor = ACCESSORS.get(field);
        if (accessor != null) accessor.set(target, value);
        else if (field.getName().equals("ister") && target instanceof net.minecraft.world.item.Item item) Isters1165.fieldSet(item, value);
    }
}
