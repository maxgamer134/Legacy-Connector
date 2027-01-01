package org.kylebeep.legacyconnector.v1_20_1;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.core.StaticFields;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.StructureFeature1182;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.20.1's {@code @ObjectHolder} injection (the annotation is the facade {@code ObjectHolder}; NeoForge 1.21.1 has none). Forge filled the holders
 * after each registry's event; so does this: {@link #inject} runs after every {@code RegisterEvent} and at load complete, filling each field whose entry
 * exists by now (a field is filled once). Holders of a mod's own registry (Cyclops' ingredient components, read by Common Capabilities) work because the
 * layer's registry builder registers the registry with the game ({@code BuiltInRegistries.REGISTRY}).
 */
public final class ObjectHolders1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static final String DESC = "Llegacyconnector/v1_20_1/net/minecraftforge/registries/ObjectHolder;";

    /** A field to fill: where, which registry (name, or the guess from the field type), which entry, and the Minecraft version its mod was made for. */
    private record Holder(Field field, String registry, ResourceLocation key, String source) {}

    private static List<Holder> pending;
    private static int filled;

    private ObjectHolders1201() {}

    public static synchronized void inject() {
        try {
            if (pending == null) pending = scan();
            if (pending.isEmpty()) return;
            List<Holder> left = new ArrayList<>(pending.size());
            for (Holder h : pending) {
                if (!fill(h)) left.add(h);
            }
            pending = left;
        } catch (RuntimeException | LinkageError e) {
            // holders must never stop the start (FML would report only "uncaught parallel processing error" without the stack)
            LOG.warn("Object holder injection failed", e);
            if (pending == null) pending = List.of();
        }
    }

    /** Called at load complete: what is still unfilled stays null (as in Forge), logged once. */
    public static synchronized void finish() {
        biomesPosted = true;
        inject();
        legacyconnector.v1_20_1.net.minecraftforge.registries.ObjectHolderRegistry.applyObjectHolders();   // handlers libraries added (Forge ran them after each refresh)
        for (Holder h : pending) {
            LOG.debug("Object holder {}.{} ({}): nothing registered as {}", h.field.getDeclaringClass().getSimpleName(), h.field.getName(),
                    h.registry.isEmpty() ? "by type" : h.registry, h.key);
        }
        if (filled > 0 || !pending.isEmpty()) LOG.info("1.20.1 object holders: {} filled, {} without an entry", filled, pending.size());
    }

    private static List<Holder> scan() {
        List<Holder> out = new ArrayList<>();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        java.util.Set<Object> seen = new java.util.HashSet<>();
        for (String id : Forge1201Runtime.modIds()) {
            var container = ModList.get().getModContainerById(id).orElse(null);
            if (container == null) continue;
            var file = container.getModInfo().getOwningFile().getFile();
            if (!seen.add(file)) continue;
            var scan = file.getScanResult();
            if (scan == null) continue;
            String source = Forge1201Runtime.sourceVersion(id);
            // a class-level holder's value is the namespace of its fields' own holders that name no namespace (Forge 36; a class of mod
            // thermal_expansion annotated @ObjectHolder("thermal") holds thermal:machine_furnace in a field marked @ObjectHolder("machine_furnace"))
            Map<String, String> classNamespace = new java.util.HashMap<>();
            for (var a : scan.getAnnotations()) {
                if (!a.annotationType().getDescriptor().equals(DESC)) continue;
                String className = a.clazz().getClassName();
                String value = str(a.annotationData().get("value"));
                if ((a.memberName().equals(className) || a.memberName().isEmpty()) && !value.isEmpty()) classNamespace.put(className, value);
            }
            for (var a : scan.getAnnotations()) {
                if (!a.annotationType().getDescriptor().equals(DESC)) continue;
                String className = a.clazz().getClassName();
                try {
                    Class<?> owner = Class.forName(className, false, loader);
                    String registry = str(a.annotationData().get("registryName"));
                    String value = str(a.annotationData().get("value"));
                    if (a.memberName().equals(className) || a.memberName().isEmpty()) {
                        // class level: public static fields (without an annotation of their own) are entries of the namespace in `value`
                        for (Field f : Declared.fields(owner)) {
                            int m = f.getModifiers();
                            if (!Modifier.isStatic(m) || !Modifier.isPublic(m) || f.getType().isPrimitive()) continue;
                            if (hasOwnHolder(f)) continue;
                            String ns = value.isEmpty() ? id : value;
                            out.add(new Holder(f, registry, ResourceLocation.fromNamespaceAndPath(ns, f.getName().toLowerCase(Locale.ROOT)), source));
                        }
                    } else {
                        Field f = owner.getDeclaredField(a.memberName());
                        if (!Modifier.isStatic(f.getModifiers())) continue;
                        ResourceLocation key = ResourceLocation.tryParse(value.contains(":") ? value : classNamespace.getOrDefault(className, id) + ":" + value);
                        if (key != null) out.add(new Holder(f, registry, key, source));
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.warn("{}: cannot read the object holder {}.{}: {}", id, className, a.memberName(), e.toString());
                }
            }
        }
        return out;
    }

    private static boolean hasOwnHolder(Field f) {
        for (var an : f.getAnnotations()) if (an.annotationType().getName().endsWith("registries.ObjectHolder")) return true;
        return false;
    }

    private static String str(Object o) {
        return o instanceof String s ? s : "";
    }

    /** For tests: whether the field got its entry, as a holder of a mod made for {@code source}. */
    static boolean fill(Field field, String registry, ResourceLocation key, String source) {
        return fill(new Holder(field, registry, key, source));
    }

    private static boolean fill(Holder h) {
        Object value;
        if (enchantment(h)) {
            // enchantments are data on 1.21.1 (no built-in registry): a 1.20.1 mod's comes from the layer's legacy registry, a vanilla one is the id
            // stand-in the rest of the layer resolves against the running registries
            value = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantments.REGISTRY.get(h.key);
            if (value == null && "minecraft".equals(h.key.getNamespace())) value = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment.ofId(h.key);
            if (value == null) return false;
        } else if (isBiome(h.registry, h.field.getType())) {
            value = biome(h.key, h.source);
        } else if (isPainting(h.registry, h.field.getType())) {
            value = painting(h.key);
        } else if (h.registry.isEmpty() && org.kylebeep.legacyconnector.v1_16_5.migrate.SurfaceBuilder1165.class.isAssignableFrom(h.field.getType())) {
            // Forge 36's surface builders: a biome made at the biome event names its builder from such a field; the game's own were in that registry too
            value = org.kylebeep.legacyconnector.v1_16_5.world.SurfaceBuilders1165.get(h.key.toString());
        } else {
            value = entry(registryOf(h), h.key);
            // up to Forge 31 a structure was an entry of the feature registry, and a holder of one was filled after that registry's event
            if (value == null && h.registry.isEmpty() && StructureFeature1182.class.isAssignableFrom(h.field.getType())) value = entry(BuiltInRegistries.FEATURE, h.key);
        }
        if (value == null || !h.field.getType().isInstance(value)) return false;
        try {
            StaticFields.set(h.field, value);
            filled++;
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Cannot inject {} into {}: {}", h.key, h.field, e.toString());
            return true;
        }
    }

    /** What a mod registered as {@code key}, or null; a structure filed as a feature is the structure itself, not the entry that stands for it. */
    private static Object entry(Registry<?> registry, ResourceLocation key) {
        if (registry == null || !org.kylebeep.legacyconnector.core.host.HostRegistries.has(registry, key)) return null;
        return org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyStructures1152.unwrap(registry.get(key));
    }

    /** Biomes are data on 1.21.1 (no built-in registry): a holder of Forge's biome registry, named or picked by the field's type (a mod's own biome class too). */
    public static boolean isBiome(String registry, Class<?> type) {
        if (registry.isEmpty()) return net.minecraft.world.level.biome.Biome.class.isAssignableFrom(type);
        return net.minecraft.core.registries.Registries.BIOME.location().equals(ResourceLocation.tryParse(registry));
    }

    /** Paintings are data too: Forge's painting registry, named ({@code minecraft:motive} before 1.19) or picked by the field's type. */
    static boolean isPainting(String registry, Class<?> type) {
        if (registry.isEmpty()) return net.minecraft.world.entity.decoration.PaintingVariant.class.isAssignableFrom(type);
        ResourceLocation name = ResourceLocation.tryParse(registry);
        return net.minecraft.core.registries.Registries.PAINTING_VARIANT.location().equals(name) || ResourceLocation.withDefaultNamespace("motive").equals(name);
    }

    /**
     * The painting a mod registered as {@code id}, or null: at Forge 40's registry event (kept with the data files made from it), or, once the biome event
     * is over, through a deferred register or 1.19's register event ({@code DataDrivenEntries1201}), or one of the game's own.
     */
    private static Object painting(ResourceLocation id) {
        Object own = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.recordedValue(net.minecraft.core.registries.Registries.PAINTING_VARIANT, id);
        if (own != null || !biomesPosted) return own;
        try {
            return org.kylebeep.legacyconnector.v1_20_1.migrate.DataDrivenEntries1201.beforeWorld(net.minecraft.core.registries.Registries.PAINTING_VARIANT, id);
        } catch (RuntimeException | LinkageError e) {
            // a mod's supplier that fails leaves its own field empty, not the other mods'
            LOG.warn("The painting {} could not be made for an object holder: {}", id, e.toString());
            return null;
        }
    }

    private static volatile boolean biomesPosted;

    /** Forge filled the holders after the biome event too: a mod adds its biomes to the biome lists from these fields at common setup. */
    public static void afterBiomes() {
        biomesPosted = true;
        inject();
        registered(net.minecraft.core.registries.Registries.BIOME.location());
    }

    /**
     * Every mod has had the event of the registry {@code name}: the handlers mods added ({@code ObjectHolderRegistry.addHandler}) run for it, as Forge's
     * {@code applyObjectHolders(name::equals)} after each registry's event. A mod fills what a later registry's event reads there (Dynamic Trees: the
     * block of a soil that stands in for another, read by its block entity types).
     */
    public static void registered(ResourceLocation name) {
        legacyconnector.v1_20_1.net.minecraftforge.registries.ObjectHolderRegistry.applyObjectHolders(name::equals);
    }

    /**
     * The biome a mod registered as {@code id}, or null. The game's own, also under the name it had before 1.18, only once the biome event is over: asking
     * for one builds the game's world data, too early while blocks and features still register. Not for a mod made for 1.19.3 or later ({@link #biomesInRegistry}).
     */
    public static Object biome(ResourceLocation id, String source) {
        var key = net.minecraft.core.registries.Registries.BIOME;
        if (org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registeredIds(key).contains(id)) {
            return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.getBeforeWorld(key, id);
        }
        if (!biomesPosted || !biomesInRegistry(source)) return null;
        ResourceLocation now = org.kylebeep.legacyconnector.v1_16_5.world.BiomeNames1165.currentName(id);
        return org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.vanillaValue(key, now == null ? id : now);
    }

    /**
     * Whether Forge's biome registry held the game's own biomes while mods loaded, in the version a mod was made for: up to 1.19.2 the game made them in
     * code; since 1.19.3 they are the world's data, and only what mods registered was there.
     */
    public static boolean biomesInRegistry(String source) {
        return !source.startsWith("1.19.3") && !source.startsWith("1.19.4") && !source.startsWith("1.20");
    }

    private static boolean enchantment(Holder h) {
        Class<?> t = h.field.getType();
        // a field typed with the mod's own enchantment class (Apotheosis 1.16.5's HELL_INFUSION is a HellInfusionEnchantment) is an enchantment
        // holder too: Forge 36 picked the registry by the field type's supertypes
        boolean own = org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment.class.isAssignableFrom(t);
        if (!own && !t.isAssignableFrom(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment.class)) return false;
        if (h.registry.isEmpty()) return own;
        ResourceLocation name = ResourceLocation.tryParse(h.registry);
        return name != null && name.equals(net.minecraft.core.registries.Registries.ENCHANTMENT.location());
    }

    private static Registry<?> registryOf(Holder h) {
        if (!h.registry.isEmpty()) {
            ResourceLocation name = ResourceLocation.tryParse(h.registry);
            return name == null ? null : BuiltInRegistries.REGISTRY.getOptional(name).orElse(null);
        }
        return registryForType(h.field.getType());
    }

    /**
     * The registry a holder without a registry name fills from, by the field's type (Forge until 1.18.2 named none: the type picked the registry among
     * all of Forge's, the worldgen types included); null for a type without a built-in registry in 1.21.1.
     */
    public static Registry<?> registryForType(Class<?> t) {
        for (Map.Entry<Class<?>, Registry<?>> e : byType().entrySet()) {
            if (e.getKey().isAssignableFrom(t)) return e.getValue();
        }
        for (Map.Entry<Class<?>, Registry<?>> e : MOD_TYPES.entrySet()) {
            if (e.getKey().isAssignableFrom(t)) return e.getValue();
        }
        return null;
    }

    /** Mod registries by entry type ({@code RegistryBuilder.setType} of Forge 1.16-1.18), for holders that name no registry. */
    private static final Map<Class<?>, Registry<?>> MOD_TYPES = new java.util.concurrent.ConcurrentHashMap<>();

    public static void registryType(Class<?> type, Registry<?> registry) {
        MOD_TYPES.put(type, registry);
    }

    private static Map<Class<?>, Registry<?>> byType;

    /** Adds the layer's registry {@code legacyconnector:<path>} for entries of {@code type} when both exist (spelled out: no class initialized). */
    private static void layerRegistry(Map<Class<?>, Registry<?>> m, String type, String path) {
        Registry<?> r = BuiltInRegistries.REGISTRY.get(ResourceLocation.fromNamespaceAndPath("legacyconnector", path));
        if (r == null) return;
        try {
            m.put(Class.forName(type, false, ObjectHolders1201.class.getClassLoader()), r);
        } catch (ClassNotFoundException e) {
            // not in this build
        }
    }

    private static Map<Class<?>, Registry<?>> byType() {
        if (byType == null) {
            Map<Class<?>, Registry<?>> m = new LinkedHashMap<>();
            m.put(net.minecraft.world.level.block.Block.class, BuiltInRegistries.BLOCK);
            m.put(net.minecraft.world.item.Item.class, BuiltInRegistries.ITEM);
            m.put(net.minecraft.world.level.material.Fluid.class, BuiltInRegistries.FLUID);
            m.put(net.minecraft.world.entity.EntityType.class, BuiltInRegistries.ENTITY_TYPE);
            m.put(net.minecraft.world.level.block.entity.BlockEntityType.class, BuiltInRegistries.BLOCK_ENTITY_TYPE);
            m.put(net.minecraft.world.effect.MobEffect.class, BuiltInRegistries.MOB_EFFECT);
            m.put(net.minecraft.sounds.SoundEvent.class, BuiltInRegistries.SOUND_EVENT);
            m.put(net.minecraft.world.item.alchemy.Potion.class, BuiltInRegistries.POTION);
            m.put(net.minecraft.core.particles.ParticleType.class, BuiltInRegistries.PARTICLE_TYPE);
            m.put(net.minecraft.world.inventory.MenuType.class, BuiltInRegistries.MENU);
            m.put(net.minecraft.world.item.crafting.RecipeSerializer.class, BuiltInRegistries.RECIPE_SERIALIZER);
            m.put(net.minecraft.world.item.crafting.RecipeType.class, BuiltInRegistries.RECIPE_TYPE);
            m.put(net.minecraft.world.entity.npc.VillagerProfession.class, BuiltInRegistries.VILLAGER_PROFESSION);
            m.put(net.minecraft.world.entity.ai.village.poi.PoiType.class, BuiltInRegistries.POINT_OF_INTEREST_TYPE);
            m.put(net.minecraft.world.entity.ai.attributes.Attribute.class, BuiltInRegistries.ATTRIBUTE);
            // the rest of Forge 40's registries that 1.21.1 still has built in (Cyclops' foliage placer holder: a null type fails its tree's encoding)
            m.put(net.minecraft.stats.StatType.class, BuiltInRegistries.STAT_TYPE);
            m.put(net.minecraft.world.entity.ai.memory.MemoryModuleType.class, BuiltInRegistries.MEMORY_MODULE_TYPE);
            m.put(net.minecraft.world.entity.ai.sensing.SensorType.class, BuiltInRegistries.SENSOR_TYPE);
            m.put(net.minecraft.world.entity.schedule.Schedule.class, BuiltInRegistries.SCHEDULE);
            m.put(net.minecraft.world.entity.schedule.Activity.class, BuiltInRegistries.ACTIVITY);
            m.put(net.minecraft.world.level.levelgen.carver.WorldCarver.class, BuiltInRegistries.CARVER);
            // before the features, whose class it extends: Forge 36 to 40 had a registry of structures, the structure types of 1.21.1 (Registry1182)
            m.put(StructureFeature1182.class, BuiltInRegistries.STRUCTURE_TYPE);
            m.put(net.minecraft.world.level.levelgen.feature.Feature.class, BuiltInRegistries.FEATURE);
            m.put(net.minecraft.world.level.chunk.status.ChunkStatus.class, BuiltInRegistries.CHUNK_STATUS);
            m.put(net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType.class, BuiltInRegistries.BLOCKSTATE_PROVIDER_TYPE);
            m.put(net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType.class, BuiltInRegistries.FOLIAGE_PLACER_TYPE);
            m.put(net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType.class, BuiltInRegistries.TREE_DECORATOR_TYPE);
            m.put(net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType.class, BuiltInRegistries.TRUNK_PLACER_TYPE);
            // Forge's DataSerializerEntry up to 1.19.2 (its class is the serializer's own here): an entity class reads its serializer from such a field
            // when it is first used, and an empty one fails the class for good
            m.put(net.minecraft.network.syncher.EntityDataSerializer.class, net.neoforged.neoforge.registries.NeoForgeRegistries.ENTITY_DATA_SERIALIZERS);
            // the layer's registries for Forge 36/37's decorators and block placer types (no 1.21.1 registry): a 1.16 mod's holder of its own
            // decorator ({@code @ObjectHolder("mod:name") Placement}) names no registry either
            layerRegistry(m, "org.kylebeep.legacyconnector.v1_17_1.world.FeatureDecorator1171", "decorator_1171");
            layerRegistry(m, "org.kylebeep.legacyconnector.v1_17_1.world.BlockPlacerType1171", "block_placer_type_1171");
            // Forge 31's dimension and generator makers (Registries1152): MCreator's code keeps a mod's ModDimension in an {@code @ObjectHolder} field and
            // registers its dimensions from that field, so an unfilled one is a dimension without a maker (and the vanilla generator)
            layerRegistry(m, "org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152", "mod_dimension_1152");
            layerRegistry(m, "org.kylebeep.legacyconnector.v1_15_2.world.LegacyGeneratorType1152", "chunk_generator_type_1152");
            layerRegistry(m, "org.kylebeep.legacyconnector.v1_15_2.world.LegacyBiomeSourceType1152", "biome_source_type_1152");
            byType = m;
        }
        return byType;
    }
}
