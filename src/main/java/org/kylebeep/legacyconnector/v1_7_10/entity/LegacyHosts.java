package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy entity classes as modern entity types. Each registered legacy class gets an {@link EntityType} whose
 * factory creates a host ({@link LegacyEntityHost}, {@link LegacyMobHost} or {@link LegacyMonsterHost}, chosen from
 * the legacy class hierarchy) that constructs the legacy object through its {@code (World)} constructor.
 *
 * <p>The host is bound to the legacy object before the legacy constructor runs (legacy constructors immediately
 * call entityInit, setSize, applyEntityAttributes and add AI tasks). Legacy objects that mods construct themselves
 * ({@code new EntityFoo(world)}) are adopted: a host is created for them on the spot.</p>
 */
public final class LegacyHosts {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");

    /**
     * {@code PROJECTILE}: a non-living legacy entity that is a projectile (an {@code IProjectile}, such as arrows and throwables, or a fireball).
     * Its host is a modern {@link net.minecraft.world.entity.projectile.Projectile}, so modern code that looks for projectiles (shields,
     * deflection, projectile protection) finds it. {@code ITEM}: a mod's subclass of {@code EntityItem}, on a modern item entity, so hoppers,
     * magnets and merging find it.
     */
    public enum Kind {
        ENTITY, PROJECTILE, ITEM, MOB, MONSTER;

        /** Living hosts (mobs, monsters): spawn eggs, spawn rules and attributes are theirs only. */
        public boolean living() {
            return this == MOB || this == MONSTER;
        }
    }

    /** {@code translationKey}: the legacy entity name key ("entity.Thaumcraft.Firebat.name"). */
    public record Info(Class<?> legacyClass, ResourceLocation id, EntityType<?> type, Kind kind, String translationKey, String fallbackName) {}

    private static final Map<Class<?>, Info> BY_CLASS = new ConcurrentHashMap<>();
    private static final Map<EntityType<?>, Info> BY_TYPE = new ConcurrentHashMap<>();
    private static final Map<Kind, EntityType<?>> FALLBACK = new ConcurrentHashMap<>();
    /** Classes of 1.7.10 itself whose own mobs are hosted (none of today's does the same), each with a type they are saved with. Not among {@link #all()}: no mod's. */
    private static final Map<Class<?>, Info> GAMES_OWN = new ConcurrentHashMap<>();
    private static final ThreadLocal<LegacyHost> BINDING = new ThreadLocal<>();
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();

    private LegacyHosts() {}

    private static final Set<Class<?>> NBT_FAILED = ConcurrentHashMap.newKeySet();

    /**
     * Legacy entity code throwing while its NBT is read or written (a rocket without its type, a projectile without its shooter)
     * must not take down the chunk save or the load: the entity keeps what it had, and the first failure per class is logged.
     */
    private static final ClassValue<Boolean> SAVE_OVERRIDE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                var m = Declared.publicMethod(type, "writeToNBTOptional", legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound.class);
                return !m.getDeclaringClass().getName().startsWith("legacyconnector.");
            } catch (ReflectiveOperationException | LinkageError e) {
                return Boolean.FALSE;
            }
        }
    };

    /**
     * Whether the legacy entity wants to be saved: the chunk saved an entity when {@code writeToNBTOptional} returned true (a mod entity
     * that is never saved returns false). Only a legacy class that overrides it is asked, with a scratch tag.
     */
    static boolean legacyKeeps(LegacyHost host) {
        var legacy = host.mcc$legacy();
        if (legacy == null || !SAVE_OVERRIDE.get(legacy.getClass())) return true;
        legacy.mcc$asksToSave = true;
        try {
            return legacy.writeToNBTOptional(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
        } catch (RuntimeException | LinkageError e) {
            nbtFailure((net.minecraft.world.entity.Entity) host, "asking whether to save", e);
            return true;
        } finally {
            legacy.mcc$asksToSave = false;
        }
    }

    static void nbtFailure(net.minecraft.world.entity.Entity host, String what, Throwable e) {
        if (NBT_FAILED.add(host.getClass())) {
            LOG.warn("A legacy entity threw while {} its NBT ({}); its saved data may be incomplete: {}", what, host.getType().getDescriptionId(), e.toString());
        }
    }

    /**
     * What the entity's own reader gets for a tag handed to its load. A tag without "Air" never came from a save: /summon or a spawner gave it. As
     * 1.7.10's spawner did, its keys go over what the entity itself writes, since a mod's reader may ask for a key it always wrote. Null for a tag that
     * names the entity and nothing else: there is nothing to read then, the entity keeps what its constructor set.
     */
    static net.minecraft.nbt.CompoundTag ownData(net.minecraft.nbt.CompoundTag tag, java.util.function.Consumer<net.minecraft.nbt.CompoundTag> writer) {
        if (tag.contains("Air")) return tag;
        if (tag.getAllKeys().stream().allMatch("id"::equals)) return null;
        var full = new net.minecraft.nbt.CompoundTag();
        try {
            writer.accept(full);
        } catch (RuntimeException | LinkageError e) {
            full = new net.minecraft.nbt.CompoundTag(); // the mod's writer failed: its reader gets the keys alone, as /summon gave them
        }
        for (String key : tag.getAllKeys()) full.put(key, tag.get(key));
        return full;
    }

    // ------------------------------------------------------------------ registration

    /** Legacy {@code EntityRegistry.registerModEntity}. Must run while registries are open (legacy loading). */
    public static synchronized Info register(Class<?> cls, String name, String modId, int trackingRange, int updateFrequency, boolean velocityUpdates) {
        return register(cls, name, modId, name, trackingRange, updateFrequency, velocityUpdates);
    }

    /** @param legacyName the entity's legacy name (FML prefixes mod entities with the legacy mod id: "Thaumcraft.Firebat") */
    public static synchronized Info register(Class<?> cls, String name, String modId, String legacyName, int trackingRange, int updateFrequency,
            boolean velocityUpdates) {
        Info existing = BY_CLASS.get(cls);
        if (existing != null) {
            // registerGlobalEntityID made the type with default tracker values; the mod's registerModEntity says the real ones
            if (DEFAULT_TRACKED.remove(cls) && trackingFor(cls) == null) {
                try {
                    patchInt(existing.type(), "clientTrackingRange", org.kylebeep.legacyconnector.core.host.TrackingRange.chunks(trackingRange));
                    patchInt(existing.type(), "updateInterval", Math.max(1, updateFrequency));
                    patchVelocity(existing.type(), velocityUpdates);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    LOG.warn("Could not apply the tracker settings of {}: {}", cls.getName(), e.toString());
                }
            }
            return existing;
        }
        int[] override = trackingFor(cls);
        if (override != null) {
            trackingRange = override[0];
            updateFrequency = override[1];
            velocityUpdates = true;
        }
        if (!Entity.class.isAssignableFrom(cls) || EntityPlayer.class.isAssignableFrom(cls)) {
            LOG.warn("Not registering {} ({}): not a legacy entity class", name, cls.getName());
            return null;
        }
        if (LegacyRegistrar.refuses(BuiltInRegistries.ENTITY_TYPE)) { // 1.7.10 took entities at any time
            LegacyRegistrar.lateEntity(cls, modId, name);
            return null;
        }
        registerFallbacks();
        Kind kind = kindOf(cls);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(modId, Ids.normalizePath(name).replace('/', '_'));
        if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            id = ResourceLocation.fromNamespaceAndPath(modId, id.getPath() + "_" + Integer.toHexString(cls.getName().hashCode()));
        }
        EntityType.Builder<?> builder = builder(kind, categoryOf(cls))
                .clientTrackingRange(org.kylebeep.legacyconnector.core.host.TrackingRange.chunks(trackingRange))
                .updateInterval(Math.max(1, updateFrequency))
                .setShouldReceiveVelocityUpdates(velocityUpdates);
        EntityType<?> type = builder.build(id.toString());
        Info info = new Info(cls, id, type, kind, "entity." + legacyName + ".name", name);
        // the modern type's description id (entity.mymod.foobar: vanilla code, other mods' lists) shows the mod's own name for it, unless it is one name for
        // many. Built from the id: the type caches its description id on first use and is not registered yet
        String key = net.minecraft.Util.makeDescriptionId("entity", id), plain = "entity." + name + ".name";
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.entityType(key, modId, kind.living(), () -> java.util.List.of(info.translationKey(), plain),
                org.kylebeep.legacyconnector.core.NameMappings.readableName(name));
        // Indexed before the registry callbacks so the type's factory can already resolve its class.
        BY_CLASS.put(cls, info);
        BY_TYPE.put(type, info);
        boolean taken = false;
        try {
            LegacyRegistrar.register(BuiltInRegistries.ENTITY_TYPE, id, type);
            taken = BuiltInRegistries.ENTITY_TYPE.getResourceKey(type).isPresent();
        } finally {
            if (!taken) { // a type the game does not know is saved under the registry's default name: minecraft:pig
                BY_CLASS.remove(cls, info);
                BY_TYPE.remove(type, info);
            }
        }
        if (!taken) {
            LegacyRegistrar.lateEntity(cls, modId, name);
            return null;
        }
        return info;
    }

    /** Every mob its mod gave no egg gets one no tab lists ({@link LegacySpawnEggs#registerMissing}). */
    public static void registerMissingEggs() {
        LegacySpawnEggs.registerMissing(all().stream().filter(i -> i.kind().living()).map(Info::type).toList(), LegacyHosts::displayName);
    }

    /** Mod classes put into {@code EntityList} directly, waiting for the end of loading (FML's registrations come with more detail). */
    private static final Map<Class<?>, String[]> MAPPED = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());

    /**
     * A mod called {@code EntityList.addMapping} itself (overhauls that take a vanilla name and id over for their subclass):
     * 1.7.10 saved and synced such an entity like any registered one.
     */
    public static void mapped(Class<?> cls, String name) {
        if (!hostable(cls)) return;
        String mod = modOf(cls);
        if (LegacyRegistrar.refuses(BuiltInRegistries.ENTITY_TYPE)) { // nothing reads the list any more
            if (info(cls) == null) LegacyRegistrar.lateEntity(cls, mod, name);
            return;
        }
        MAPPED.putIfAbsent(cls, new String[] {name, mod});
    }

    private static boolean hostable(Class<?> cls) {
        return cls != null && !cls.getName().startsWith("legacyconnector.") && Entity.class.isAssignableFrom(cls) && !EntityPlayer.class.isAssignableFrom(cls)
                && !java.lang.reflect.Modifier.isAbstract(cls.getModifiers());
    }

    /** The mod at work, else the one whose jar has the class (a thread of the mod's own, or a call from outside the mod's events). */
    private static String modOf(Class<?> cls) {
        var active = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        var record = active != null ? active.record() : ownerOf(cls);
        return record != null ? record.modernId : "legacyconnector";
    }

    /**
     * Registers the types of {@link #mapped} classes nothing else registered, and of those a mod named in {@code classToStringMapping} itself: that map
     * alone said what 1.7.10 saved, and under which name. Runs at the end of loading, registries still open.
     */
    public static void registerMapped() {
        Map<Class<?>, String[]> pending;
        synchronized (MAPPED) {
            pending = new java.util.LinkedHashMap<>(MAPPED);
            MAPPED.clear();
        }
        legacyconnector.v1_7_10.net.minecraft.entity.EntityList.classToStringMapping.forEach((cls, name) -> {
            if (name != null && hostable(cls) && info(cls) == null) pending.computeIfAbsent(cls, c -> new String[] {name, modOf(c)});
        });
        org.kylebeep.legacyconnector.core.LoadSteps.each(pending.keySet(), "the entity", cls -> cls, cls -> {
            if (info(cls) != null) return;
            String[] names = pending.get(cls);
            if (register(cls, names[0], names[1], 80, 3, true) != null) {
                legacyconnector.v1_7_10.net.minecraft.entity.EntityList.mcc$registered(cls);
            }
        });
    }

    /** Classes registered by {@code registerGlobalEntityID} only, with the default tracker values a later {@code registerModEntity} replaces. */
    private static final Set<Class<?>> DEFAULT_TRACKED = ConcurrentHashMap.newKeySet();

    public static void markDefaultTracking(Class<?> cls) {
        DEFAULT_TRACKED.add(cls);
    }

    private static final Map<Class<?>, int[]> TRACKING_OVERRIDES = new ConcurrentHashMap<>();

    /** The override of the class itself, else of the first registered class it is an instance of ({@code handleEntityTrackers} used {@code isInstance}). */
    private static int[] trackingFor(Class<?> cls) {
        int[] own = TRACKING_OVERRIDES.get(cls);
        if (own != null) return own;
        for (Map.Entry<Class<?>, int[]> e : TRACKING_OVERRIDES.entrySet()) {
            if (e.getKey().isAssignableFrom(cls)) return e.getValue();
        }
        return null;
    }

    /**
     * ModLoaderMP's {@code registerEntityTracker(class, updateRange, updateInterval)}: the tracker settings of an entity class and its subclasses (velocity
     * updates on), which may arrive before or after the classes are registered. A type that exists already has its tracking fields rewritten (they are
     * fixed at construction); a subclass with a setting of its own keeps it.
     */
    public static synchronized void setTracking(Class<?> cls, int trackingRange, int updateFrequency) {
        TRACKING_OVERRIDES.put(cls, new int[] {trackingRange, updateFrequency});
        for (Info info : BY_CLASS.values()) {
            Class<?> c = info.legacyClass();
            if (!cls.isAssignableFrom(c) || (c != cls && TRACKING_OVERRIDES.containsKey(c))) continue;
            try {
                patchInt(info.type(), "clientTrackingRange", org.kylebeep.legacyconnector.core.host.TrackingRange.chunks(trackingRange));
                patchInt(info.type(), "updateInterval", Math.max(1, updateFrequency));
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("Could not change the tracker settings of {} after its registration: {}", c.getName(), e.toString());
            }
        }
    }

    /** NeoForge's EntityType asks {@code trackDeltasSupplier} (a final field set by the builder) whether velocity updates are sent. */
    private static void patchVelocity(EntityType<?> type, boolean velocity) throws ReflectiveOperationException {
        java.lang.reflect.Field f = EntityType.class.getDeclaredField("trackDeltasSupplier");
        f.setAccessible(true);
        java.util.function.Predicate<EntityType<?>> p = t -> velocity;
        f.set(type, p);
    }

    private static void patchInt(EntityType<?> type, String field, int value) throws ReflectiveOperationException {
        java.lang.reflect.Field f = EntityType.class.getDeclaredField(field);
        f.setAccessible(true);
        f.setInt(type, value);
    }

    /** Untracked types for legacy entity classes no mod registered (not saved with the world). */
    public static synchronized void registerFallbacks() {
        if (!FALLBACK.isEmpty()) return;
        for (Kind kind : Kind.values()) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_" + kind.name().toLowerCase(java.util.Locale.ROOT));
            EntityType<?> type = builder(kind, kind == Kind.MONSTER ? MobCategory.MONSTER : MobCategory.MISC)
                    .noSave().clientTrackingRange(8).updateInterval(kind == Kind.ITEM ? 20 : kind == Kind.ENTITY ? 10 : 3).build(id.toString());
            FALLBACK.put(kind, type);
            LegacyRegistrar.register(BuiltInRegistries.ENTITY_TYPE, id, type);
        }
        gamesOwn(legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.class, "EnderDragon", "Ender Dragon", 160, 3); // EntityTracker's numbers
    }

    private static void gamesOwn(Class<?> cls, String legacyName, String shown, int trackingRange, int updateFrequency) {
        Kind kind = kindOf(cls);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_" + Ids.normalizePath(shown).replace(' ', '_'));
        EntityType<?> type = builder(kind, categoryOf(cls)).clientTrackingRange(org.kylebeep.legacyconnector.core.host.TrackingRange.chunks(trackingRange))
                .updateInterval(updateFrequency).setShouldReceiveVelocityUpdates(true).build(id.toString());
        Info info = new Info(cls, id, type, kind, "entity." + legacyName + ".name", shown);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.entityType(net.minecraft.Util.makeDescriptionId("entity", id), "legacyconnector", kind.living(),
                () -> java.util.List.of(info.translationKey()), shown);
        GAMES_OWN.put(cls, info);
        BY_TYPE.put(type, info);
        LegacyRegistrar.register(BuiltInRegistries.ENTITY_TYPE, id, type);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static EntityType.Builder<?> builder(Kind kind, MobCategory category) {
        return switch (kind) {
            case ENTITY -> EntityType.Builder.<LegacyEntityHost>of((t, l) -> new LegacyEntityHost((EntityType) t, l, null), category).sized(0.5F, 0.5F);
            case PROJECTILE -> EntityType.Builder.<LegacyProjectileHost>of((t, l) -> new LegacyProjectileHost((EntityType) t, l, null), category).sized(0.25F, 0.25F);
            case ITEM -> EntityType.Builder.<LegacyItemHost>of((t, l) -> new LegacyItemHost((EntityType) t, l, null), category).sized(0.25F, 0.25F);
            case MOB -> EntityType.Builder.<LegacyMobHost>of((t, l) -> new LegacyMobHost((EntityType) t, l, null), category).sized(0.6F, 1.8F);
            case MONSTER -> EntityType.Builder.<LegacyMonsterHost>of((t, l) -> new LegacyMonsterHost((EntityType) t, l, null), category).sized(0.6F, 1.8F);
        };
    }

    public static Kind kindOf(Class<?> cls) {
        if (!EntityLivingBase.class.isAssignableFrom(cls)) {
            if (isProjectile(cls)) return Kind.PROJECTILE;
            return legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class.isAssignableFrom(cls) ? Kind.ITEM : Kind.ENTITY;
        }
        return IMob.class.isAssignableFrom(cls) ? Kind.MONSTER : Kind.MOB;
    }

    /** Projectiles of 1.7.10: arrows, throwables and every other {@code IProjectile}, and fireballs (which do not implement it). */
    static boolean isProjectile(Class<?> cls) {
        return legacyconnector.v1_7_10.net.minecraft.entity.IProjectile.class.isAssignableFrom(cls)
                || legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball.class.isAssignableFrom(cls);
    }

    /** Spawn category from the legacy hierarchy (by name: most of these legacy classes are synthesized). */
    static MobCategory categoryOf(Class<?> cls) {
        if (IMob.class.isAssignableFrom(cls)) return MobCategory.MONSTER;
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            switch (c.getSimpleName()) {
                case "EntityWaterMob", "EntitySquid" -> {
                    return MobCategory.WATER_CREATURE;
                }
                case "EntityAmbientCreature", "EntityBat" -> {
                    return MobCategory.AMBIENT;
                }
                case "EntityAnimal", "EntityAgeable", "EntityTameable" -> {
                    return MobCategory.CREATURE;
                }
                default -> {
                }
            }
        }
        return MobCategory.MISC;
    }

    /** The legacy mod a class of a legacy mod's jar belongs to (same module, or same class loader outside modules), else null. */
    public static org.kylebeep.legacyconnector.core.LegacyModRecord ownerOf(Class<?> type) {
        if (type == null) return null;
        try {
            for (var record : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
                Class<?> main = record.mainClass;
                if (main == null) continue;
                boolean same = type.getModule().isNamed() ? main.getModule() == type.getModule() : main.getClassLoader() == type.getClassLoader();
                if (same) return record;
            }
        } catch (RuntimeException | LinkageError e) {
            // unknown
        }
        return null;
    }

    /**
     * For an entity hosted by a shared fallback type (a class no mod registered, such as a visual trail): the display name of the legacy mod its
     * class comes from, so tooltips (Jade) name that mod and not the layer the shared type is registered under. Null for every other entity.
     */
    public static String fallbackOwnerName(net.minecraft.world.entity.Entity entity) {
        if (entity == null || !FALLBACK.containsValue(entity.getType())) return null;
        Object legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(entity);
        var record = legacy == null ? null : ownerOf(legacy.getClass());
        if (record == null) return null;
        try {
            if (record.container != null) return record.container.getModInfo().getDisplayName();
        } catch (RuntimeException e) {
            // fall back to the id
        }
        return record.legacyId;
    }

    /** Display name of a legacy entity type: the mod's own translation of its legacy name. */
    public static net.minecraft.network.chat.Component displayName(EntityType<?> type) {
        Info i = BY_TYPE.get(type);
        if (i == null) return null;
        String translated = legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal(i.translationKey());
        return net.minecraft.network.chat.Component.literal(translated.equals(i.translationKey())
                ? org.kylebeep.legacyconnector.core.NameMappings.readableName(i.fallbackName()) : translated);
    }

    public static Info info(EntityType<?> type) {
        return BY_TYPE.get(type);
    }

    public static Info info(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            Info i = BY_CLASS.get(c);
            if (i != null) return c == cls ? i : null;
        }
        return null;
    }

    public static Collection<Info> all() {
        return List.copyOf(BY_CLASS.values());
    }

    public static Collection<EntityType<?>> allTypes() {
        java.util.List<EntityType<?>> out = new java.util.ArrayList<>(FALLBACK.values());
        for (Info i : BY_CLASS.values()) out.add(i.type());
        for (Info i : GAMES_OWN.values()) out.add(i.type());
        return out;
    }

    // ------------------------------------------------------------------ construction and binding

    /** Called by the legacy Entity constructor: the host being constructed for it, if any (read once). */
    public static LegacyHost takeBinding() {
        LegacyHost h = BINDING.get();
        if (h != null) BINDING.remove();
        return h;
    }

    /** Whether a host is constructing its legacy object right now ({@link #takeBinding} would answer it). */
    public static boolean binding() {
        return BINDING.get() != null;
    }

    /** Constructs the legacy object for a host through its {@code (World)} constructor. */
    static Entity construct(Class<?> cls, LegacyHost host, Level level) {
        LegacyHost previous = BINDING.get();
        BINDING.set(host);
        try {
            Constructor<?> c;
            try {
                c = Declared.constructor(cls, World.class);
            } catch (NoSuchMethodException none) {
                // weather effects (lightning bolts: Hardcore Ender Expansion's) were never made by EntityList and only have
                // (World, x, y, z); the host's position is set after construction, as for any spawn packet
                c = Declared.constructor(cls, World.class, double.class, double.class, double.class);
                c.setAccessible(true);
                return (Entity) c.newInstance(World.mcc$wrap(level), 0D, 0D, 0D);
            }
            c.setAccessible(true);
            return (Entity) c.newInstance(World.mcc$wrap(level));
        } catch (InvocationTargetException e) {
            failed(cls, "construction", e.getCause());
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed(cls, "construction", e);
            return null;
        } finally {
            if (previous != null) BINDING.set(previous);
            else BINDING.remove();
        }
    }

    /** A host for a legacy object a mod constructed itself; null when the world is not a real level. */
    public static LegacyHost adopt(Entity legacy, World world) {
        Level level = world == null ? null : world.mcc$homeLevel();
        if (level == null || isParticle(legacy.getClass())) return null;
        Info info = info(legacy.getClass());
        if (info == null) info = GAMES_OWN.get(legacy.getClass());
        Kind kind = info != null ? info.kind() : kindOf(legacy.getClass());
        EntityType<?> type = info != null ? info.type() : FALLBACK.get(kind);
        if (type == null) return null;
        return create(type, kind, level, legacy);
    }

    /** Legacy particles (EntityFX) are client-side effects, never world entities (checked by name: client class). */
    private static boolean isParticle(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().equals("legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX")) return true;
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static LegacyHost create(EntityType<?> type, Kind kind, Level level, Entity legacy) {
        return switch (kind) {
            case ENTITY -> new LegacyEntityHost((EntityType) type, level, legacy);
            case PROJECTILE -> new LegacyProjectileHost((EntityType) type, level, legacy);
            case ITEM -> new LegacyItemHost((EntityType) type, level, legacy);
            case MOB -> new LegacyMobHost((EntityType) type, level, legacy);
            case MONSTER -> new LegacyMonsterHost((EntityType) type, level, legacy);
        };
    }

    /** Legacy class for a host's type (null for the fallback types: the class comes with the spawn data). */
    static Class<?> classFor(EntityType<?> type) {
        Info i = BY_TYPE.get(type);
        return i == null ? null : i.legacyClass();
    }

    /**
     * The class a client builds for an unregistered legacy entity (a fallback type): the class itself, else its closest concrete
     * superclass with a {@code (World)} constructor, as 1.7.10 and older sent such a subclass of a vanilla entity as that vanilla
     * entity (an unregistered mod fireball arrived as a vanilla fireball and was drawn as one). Null when there is none (a mod's own
     * hook entity extending {@code Entity} directly, which was never sent).
     */
    static Class<?> clientClass(Class<?> cls) {
        return CLIENT_CLASS.get(cls).orElse(null);
    }

    private static final ClassValue<java.util.Optional<Class<?>>> CLIENT_CLASS = new ClassValue<>() {
        @Override
        protected java.util.Optional<Class<?>> computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class && Entity.class.isAssignableFrom(c); c = c.getSuperclass()) {
                if (java.lang.reflect.Modifier.isAbstract(c.getModifiers())) continue;
                try {
                    Declared.constructor(c, World.class);
                    return java.util.Optional.of(c);
                } catch (NoSuchMethodException | LinkageError e) {
                    // keep looking up the hierarchy
                }
            }
            return java.util.Optional.empty();
        }
    };

    /**
     * Whether 1.7.10 and older sent an entity of this unregistered class to clients at all: only registered mod entities (and their subclasses), the
     * vanilla entities and their subclasses, and animals had a tracker entry. A mod's own direct {@code Entity} subclass that nothing registered stayed on
     * the side that spawned it, and such mods spawn one on each side (BuildCraft's quarry arm and its parts): a copy sent by the server joined the
     * client's own entities with default fields, took the client arm's place and never moved.
     */
    static boolean sentToClients(Class<?> cls) {
        if (trackingFor(cls) != null || legacyconnector.v1_7_10.net.minecraft.entity.passive.IAnimals.class.isAssignableFrom(cls)) return true;
        for (Class<?> c = cls; c != null && c != Entity.class; c = c.getSuperclass()) {
            if (BY_CLASS.containsKey(c) || c.getName().startsWith("legacyconnector.")
                    || legacyconnector.v1_7_10.net.minecraft.entity.EntityList.classToStringMapping.containsKey(c)) return true;
        }
        return false;
    }

    public static boolean isFallback(EntityType<?> type) {
        return FALLBACK.containsValue(type);
    }

    static Class<?> loadLegacyClass(String name) {
        try {
            Class<?> c = Class.forName(name, false, Entity.class.getClassLoader());
            return Entity.class.isAssignableFrom(c) ? c : null;
        } catch (ClassNotFoundException | LinkageError e) {
            try {
                Class<?> c = Class.forName(name, false, Thread.currentThread().getContextClassLoader());
                return Entity.class.isAssignableFrom(c) ? c : null;
            } catch (ClassNotFoundException | LinkageError e2) {
                return null;
            }
        }
    }

    /** A mod's entity from the save joins the world: 1.7.10 told it so first ({@code onChunkLoad}); one that is new is not told. */
    public static void readWithItsChunk(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide() && event.getEntity() instanceof LegacyHost host && host.mcc$legacy() != null) host.mcc$legacy().onChunkLoad();
    }

    // ------------------------------------------------------------------ overrides

    private static final Map<Class<?>, Map<String, Boolean>> OVERRIDES = new ConcurrentHashMap<>();

    /**
     * Whether a mod class (not the shim's own legacy classes) declares the no-argument method {@code name} somewhere between
     * itself and the shim: hosts only hand a hook to the legacy object when a mod changed it, and keep the vanilla behaviour
     * otherwise.
     */
    public static boolean overrides(Class<?> cls, String name, Class<?>... params) {
        // perf.hookOverrideCache: asked every tick for some hooks; answered without building a key or a lambda
        if (org.kylebeep.legacyconnector.core.perf.Perf.HOOK_OVERRIDE_CACHE) return OVERRIDE_CACHE.get(cls, name, params, LEGACY_SCAN);
        String key = params.length == 0 ? name : name + java.util.Arrays.toString(params);
        return OVERRIDES.computeIfAbsent(cls, c -> new ConcurrentHashMap<>()).computeIfAbsent(key, k -> scanOverrides(cls, name, params));
    }

    private static final org.kylebeep.legacyconnector.core.perf.OverrideCache OVERRIDE_CACHE = new org.kylebeep.legacyconnector.core.perf.OverrideCache();
    private static final org.kylebeep.legacyconnector.core.perf.OverrideCache.Scan LEGACY_SCAN = LegacyHosts::scanOverrides;

    private static boolean scanOverrides(Class<?> cls, String name, Class<?>[] params) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            String cn = c.getName();
            if (cn.startsWith("legacyconnector.") || cn.startsWith("legacyconnector_synth.") || cn.startsWith("org.kylebeep.")) return false;
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, name, params)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ failures

    /** Construction failures (no legacy object can be made for this class). */
    public static boolean failed(Class<?> cls, String what, Throwable t) {
        if (FAILED.add(cls)) {
            LOG.error("Legacy entity {} failed during {}", cls.getName(), what, t);
            return true;
        }
        return false;
    }

    public static boolean hasFailed(Class<?> cls) {
        return FAILED.contains(cls);
    }

    private static final Set<String> LOGGED_TICK_FAILURES = ConcurrentHashMap.newKeySet();
    /** Whether entities of this class threw while ticking on the server (diagnostics). */
    public static boolean hadServerTickFailure(Class<?> cls) {
        String prefix = cls.getName() + "@server:";
        for (String k : LOGGED_TICK_FAILURES) if (k.startsWith(prefix)) return true;
        return false;
    }

    /** Consecutive failing server ticks after which an entity is removed (it would otherwise be stuck broken). */
    static final int MAX_FAILED_TICKS = 200;

    private static final java.util.Set<String> LOGGED_SET_DEAD_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * True when a host removed for {@code reason} should first run the mod's {@code setDead()} override: 1.7.10 ended a death
     * (EntityLivingBase.onDeathUpdate) and /kill (onKillCommand) in setDead(), which mods override as their last act; the modern
     * game removes a killed entity without it. Server only (the client's removal already calls it), and only for a class that
     * overrides the method (the shim's own setDead only removes the entity).
     */
    static boolean runsSetDeadOnRemoval(net.minecraft.world.entity.Entity host, legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy,
            net.minecraft.world.entity.Entity.RemovalReason reason) {
        return reason == net.minecraft.world.entity.Entity.RemovalReason.KILLED && legacy != null && !host.isRemoved() && host.level() != null
                && !host.level().isClientSide() && (overrides(legacy.getClass(), "setDead") || legacy.mcc$answers("setDead"));
    }

    /** The mod answers the middle click: its own Forge getPickedResult, or (Forge's minecarts pick their cart item) its own getCartItem. */
    static boolean customPick(legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy) {
        return legacy != null && (overrides(legacy.getClass(), "getPickedResult", legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class)
                || legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart && overrides(legacy.getClass(), "getCartItem"));
    }

    /** The stack a middle click on the mod's entity gives (asked only when {@link #customPick}), or null for none. */
    static net.minecraft.world.item.ItemStack pick(legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy) {
        try {
            var stack = legacy.getPickedResult(new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(legacy));
            return stack == null ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(stack);
        } catch (RuntimeException | LinkageError t) {
            LOG.warn("getPickedResult of legacy entity {} failed: {}", legacy.getClass().getName(), t.toString());
            return null;
        }
    }

    /** Runs the mod's setDead() override of a killed host, or of one the server took from the client; a failure is logged once per class and the removal goes on. */
    static void killedSetDead(legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy) {
        try {
            legacy.setDead();
        } catch (RuntimeException | LinkageError t) {
            if (LOGGED_SET_DEAD_FAILURES.add(legacy.getClass().getName())) {
                LOG.error("setDead() of legacy entity {} failed when it was killed (logged once)", legacy.getClass().getName(), t);
            }
        }
    }

    /**
     * A legacy entity threw while ticking. Logged once per class, side and exception type; never removes anything on
     * the client (where failures are usually particles or client-only effects), and on the server only removes an
     * entity that keeps failing.
     *
     * @return true when the entity should be removed
     */
    static boolean tickFailed(net.minecraft.world.entity.Entity host, Class<?> cls, Throwable t, int consecutive) {
        boolean client = host.level().isClientSide();
        org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 entity tick on the " + (client ? "client" : "server"), cls, t);
        if (LOGGED_TICK_FAILURES.add(cls.getName() + (client ? "@client:" : "@server:") + t.getClass().getName())) {
            LOG.error("Legacy entity {} failed while ticking on the {} (logged once)", cls.getName(), client ? "client" : "server", t);
        }
        if (!client && consecutive >= MAX_FAILED_TICKS) {
            LOG.warn("Removing {} at {}: it failed {} ticks in a row", cls.getName(), host.blockPosition().toShortString(), consecutive);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ spawn placements

    /**
     * Spawn placement of legacy mobs: what 1.7.10's natural spawner asked of the position (a block creatures can spawn on, and no
     * monsters in peaceful). Light and every other rule belong to the mob's own {@code getCanSpawnHere} (run from
     * {@code checkSpawnRules}): vanilla's darkness rule on top of it kept every monster that overrides that method from ever spawning in
     * light (mods' NPCs, glowing creatures, whole lit dimensions). Without a placement NeoForge lets them spawn inside blocks and in the air.
     */
    /**
     * Placement of the creature kinds: a mob on the spawn list of {@code waterCreature}, or of another type with the water material, spawned in water in 1.7.10
     * ({@code SpawnerAnimals.canCreatureTypeSpawnAtLocation}: water at the position, no solid block above), one on another list on the ground; one
     * on both (OreSpawn's frogs) accepts either. The lists are read when the first spawn is tried (the mods have registered them by then).
     */
    private static final net.minecraft.world.entity.SpawnPlacementType LEGACY_PLACEMENT = (level, pos, type) -> {
        Info i = BY_TYPE.get(type);
        boolean ground = net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(level, pos, type);
        if (i == null) return ground;
        Class<?> cls = i.legacyClass();
        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.listedInWater(cls)
                && !(type.getCategory() == MobCategory.WATER_CREATURE && !org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.listedOnGround(cls))) {
            return ground;
        }
        boolean inWater = level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
                && !level.getBlockState(pos.above()).isRedstoneConductor(level, pos.above());
        return inWater || (ground && org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.listedOnGround(cls));
    };

    /**
     * A water-creature position needs no block to stand on: {@code Mob.checkMobSpawnRules} asks the block below to be a valid spawn
     * floor, which is false for every water cell above the sea floor (the spawner draws its height over the whole column), so a fish
     * could only appear in the one layer touching the floor.
     */
    private static boolean inListedWater(EntityType<?> type, net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        Info i = BY_TYPE.get(type);
        return i != null && level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
                && org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.listedInWater(i.legacyClass());
    }

    public static void onSpawnPlacements(net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent event) {
        for (EntityType<?> type : allTypes()) {
            Info i = BY_TYPE.get(type);
            if (i == null || !i.kind().living()) continue;
            boolean monster = i.kind() == Kind.MONSTER;
            @SuppressWarnings({"unchecked", "rawtypes"})
            EntityType<? extends net.minecraft.world.entity.Mob> mobType = (EntityType) type;
            event.register(mobType, LEGACY_PLACEMENT, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (t, level, reason, pos, random) -> (!monster || level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL)
                            && (inListedWater(t, level, pos) || net.minecraft.world.entity.Mob.checkMobSpawnRules(t, level, reason, pos, random)),
                    net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
    }

    // ------------------------------------------------------------------ attributes

    public static void onAttributeCreation(EntityAttributeCreationEvent event) {
        AttributeSupplier supplier = Monster.createMonsterAttributes()
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE)
                .add(Attributes.JUMP_STRENGTH)
                .add(Attributes.FLYING_SPEED, 0.4)
                .add(Attributes.FOLLOW_RANGE, 16.0)
                .build();
        for (EntityType<?> type : allTypes()) {
            Info i = BY_TYPE.get(type);
            Kind kind = i != null ? i.kind() : FALLBACK.entrySet().stream().filter(e -> e.getValue() == type).map(Map.Entry::getKey).findFirst().orElse(Kind.ENTITY);
            if (!kind.living()) continue;
            @SuppressWarnings("unchecked")
            EntityType<? extends net.minecraft.world.entity.LivingEntity> living = (EntityType<? extends net.minecraft.world.entity.LivingEntity>) type;
            event.put(living, supplier);
        }
    }

    /** The hit boxes of a multi-part entity; a part the mod puts into the level as an entity of its own is left to it. */
    static java.util.List<org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face> parts(legacyconnector.v1_7_10.net.minecraft.entity.Entity owner) {
        java.util.List<org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face> out = new java.util.ArrayList<>();
        for (var part : owner.mcc$boundParts()) {
            out.add(new org.kylebeep.legacyconnector.core.host.LegacyPartEntity.Face() {
                @Override
                public Object legacy() {
                    return part;
                }

                @Override
                public net.minecraft.world.phys.AABB box() {
                    var box = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$boundingBox(part);
                    return box == null ? null : box.mcc$modern();
                }

                @Override
                public boolean stands() {
                    return part.mcc$entity == null || !part.mcc$entity.isAddedToLevel();
                }

                @Override
                public boolean pickable() {
                    return part.canBeCollidedWith();
                }

                @Override
                public float border() {
                    return part.getCollisionBorderSize();
                }

                @Override
                public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
                    return part.attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.mcc$wrap(source), amount);
                }

                @Override
                public net.minecraft.world.InteractionResult interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
                    if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) return net.minecraft.world.InteractionResult.PASS;
                    var p = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player);
                    return org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.run(part, player.level(), () -> part.interactFirst(p))
                            ? net.minecraft.world.InteractionResult.sidedSuccess(player.level().isClientSide()) : net.minecraft.world.InteractionResult.PASS;
                }

                @Override
                public void place(net.minecraft.world.entity.Entity rider) {
                    part.updateRiderPosition();
                }
            });
        }
        return out;
    }
}
