package legacyconnector.v1_7_10.cpw.mods.fml.common.registry;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/** Legacy entity registration: each registered class becomes a modern entity type run by a host. */
public class EntityRegistry {
    private static final EntityRegistry INSTANCE = new EntityRegistry();
    /** One entry a mod added for its mob with {@code addSpawn}; {@code listed}: it was put into the biome's own list and counts while it is there. */
    private record Added(int call, Class<?> cls, EnumCreatureType type, BiomeGenBase biome, BiomeGenBase.SpawnListEntry entry, boolean listed) {
        boolean is(Class<?> cls, EnumCreatureType type, BiomeGenBase biome) {
            return this.cls == cls && this.type == type && this.biome == biome;
        }

        boolean counts() {
            if (!listed) return true;
            try {
                var entries = biome.getSpawnableList(type);
                if (entries != null) for (var e : entries) if (e == entry) return true;
                return false;
            } catch (RuntimeException | LinkageError e) {
                return true; // a list that cannot be read now says nothing about it
            }
        }
    }

    private static final List<Added> SPAWNS = new ArrayList<>();
    private static int calls;
    private static int nextGlobalId = 300;

    /** A natural spawn entry ({@code addSpawn}). */
    public record Spawn(Class<?> entityClass, int weight, int min, int max, EnumCreatureType type, List<BiomeGenBase> biomes) {}

    public static EntityRegistry instance() {
        return INSTANCE;
    }

    /**
     * The mod registering: the one whose lifecycle runs now, else the mod the entity class comes from (a registration from a static initializer,
     * another thread or a late callback), so the type is named after that mod and not the layer. Found as
     * earlier builds found it: saved entities hold the type's name.
     */
    private static org.kylebeep.legacyconnector.core.LegacyModRecord registering(Class<?> entityClass) {
        var c = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
        return c != null ? c.record() : org.kylebeep.legacyconnector.core.degraded.DegradedOwners.formerRecordOf(entityClass);
    }

    private static String activeModId(Class<?> entityClass) {
        var r = registering(entityClass);
        return r == null ? "legacyconnector" : r.modernId;
    }

    private static String activeLegacyModId(Class<?> entityClass) {
        var r = registering(entityClass);
        return r == null ? null : r.legacyId;
    }

    public static void registerModEntity(Class<?> entityClass, String entityName, int id, Object mod, int trackingRange,
            int updateFrequency, boolean sendsVelocityUpdates) {
        String legacyMod = activeLegacyModId(entityClass);
        // FML names mod entities "<legacy mod id>.<name>" (their translation key is entity.<that>.name).
        String legacyName = legacyMod == null ? entityName : legacyMod + "." + entityName;
        LegacyHosts.register(entityClass, entityName, activeModId(entityClass), legacyName, trackingRange, updateFrequency, sendsVelocityUpdates);
        // FML recorded mod entities in EntityList's name tables (not its id tables), but refused a class the tables already named
        // (a vanilla class, or one registered before): renaming it left the vanilla name without its id, and code that maps
        // getStringFromID back through stringToIDMapping got null (spawner lists sorted by entity id).
        if (!legacyconnector.v1_7_10.net.minecraft.entity.EntityList.classToStringMapping.containsKey(entityClass)) {
            legacyconnector.v1_7_10.net.minecraft.entity.EntityList.stringToClassMapping.put(legacyName, entityClass);
            legacyconnector.v1_7_10.net.minecraft.entity.EntityList.classToStringMapping.put(entityClass, legacyName);
        }
        legacyconnector.v1_7_10.net.minecraft.entity.EntityList.mcc$registered(entityClass);
        REGISTRATIONS.put(entityClass, new EntityRegistration(entityClass, entityName, id, mod, trackingRange, updateFrequency, sendsVelocityUpdates));
    }

    private static final java.util.Map<Class<?>, EntityRegistration> REGISTRATIONS = new java.util.concurrent.ConcurrentHashMap<>();

    // FML's registration tables, as phantom fields of the singleton (mods read and edit them by reflection): live views of REGISTRATIONS
    @Deprecated private com.google.common.collect.BiMap<Class<?>, EntityRegistration> entityClassRegistrations;
    @Deprecated private com.google.common.collect.ListMultimap<legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer, EntityRegistration> entityRegistrations;
    @Deprecated private java.util.Map<String, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> entityNames;

    /** Names reserved through the entityNames table without a registration (FML used the table to refuse duplicate names). */
    private static final java.util.Map<String, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> MCC$RESERVED_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    public static com.google.common.collect.BiMap<Class<?>, EntityRegistration> mcc$get$entityClassRegistrations(EntityRegistry r) {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(() -> com.google.common.collect.HashBiMap.create(REGISTRATIONS), (cls, reg) -> {
            if (cls != null && reg != null) REGISTRATIONS.put(cls, reg);
        }, REGISTRATIONS::remove);
    }

    public static com.google.common.collect.ListMultimap<legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer, EntityRegistration> mcc$get$entityRegistrations(EntityRegistry r) {
        return new com.google.common.collect.ForwardingListMultimap<>() {
            @Override
            protected com.google.common.collect.ListMultimap<legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer, EntityRegistration> delegate() {
                com.google.common.collect.ListMultimap<legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer, EntityRegistration> out = com.google.common.collect.ArrayListMultimap.create();
                for (EntityRegistration reg : REGISTRATIONS.values()) if (reg.getContainer() != null) out.put(reg.getContainer(), reg);
                return out;
            }

            @Override
            public boolean put(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer mod, EntityRegistration reg) {
                if (reg == null || reg.getEntityClass() == null) return false;
                return REGISTRATIONS.put(reg.getEntityClass(), reg) != reg;
            }

            @Override
            public boolean remove(Object mod, Object reg) {
                return reg instanceof EntityRegistration er && er.getEntityClass() != null && REGISTRATIONS.remove(er.getEntityClass(), er);
            }
        };
    }

    public static java.util.Map<String, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> mcc$get$entityNames(EntityRegistry r) {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> {
            java.util.Map<String, legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer> out = new java.util.HashMap<>(MCC$RESERVED_NAMES);
            for (EntityRegistration reg : REGISTRATIONS.values()) if (reg.getEntityName() != null) out.put(reg.getEntityName(), reg.getContainer());
            return out;
        }, (name, mod) -> {
            if (name != null && mod != null) MCC$RESERVED_NAMES.put(name, mod);
        }, name -> {
            MCC$RESERVED_NAMES.remove(name);
            REGISTRATIONS.values().removeIf(reg -> name.equals(reg.getEntityName()));
        });
    }

    /** What a mod passed to {@link #registerModEntity}. */
    public static class EntityRegistration {
        private final Class<?> entityClass;
        private final String entityName;
        private final int modEntityId;
        private final Object mod;
        private final int trackingRange;
        private final int updateFrequency;
        private final boolean sendsVelocityUpdates;

        EntityRegistration(Class<?> entityClass, String entityName, int id, Object mod, int trackingRange, int updateFrequency, boolean velocity) {
            this.entityClass = entityClass;
            this.entityName = entityName;
            this.modEntityId = id;
            this.mod = mod;
            this.trackingRange = trackingRange;
            this.updateFrequency = updateFrequency;
            this.sendsVelocityUpdates = velocity;
        }

        public Class<?> getEntityClass() {
            return entityClass;
        }

        public String getEntityName() {
            return entityName;
        }

        public int getModEntityId() {
            return modEntityId;
        }

        /** The mod that registered the entity (1.7.10 kept its container; the registration remembers the mod object it was given). */
        public legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer getContainer() {
            return mod instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer c ? c
                    : legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler.instance().findContainerFor(mod);
        }

        public int getTrackingRange() {
            return trackingRange;
        }

        public int getUpdateFrequency() {
            return updateFrequency;
        }

        private com.google.common.base.Function<legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLMessage.EntitySpawnMessage,
                legacyconnector.v1_7_10.net.minecraft.entity.Entity> customSpawnCallback;
        private boolean usesVanillaSpawning;

        /** Whether the mod said ({@link #setCustomSpawning}) that the game's own spawn packets are to be used for the entity. */
        public boolean usesVanillaSpawning() {
            return usesVanillaSpawning;
        }

        public boolean hasCustomSpawning() {
            return customSpawnCallback != null;
        }

        public legacyconnector.v1_7_10.net.minecraft.entity.Entity doCustomSpawning(
                legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLMessage.EntitySpawnMessage spawnMsg) throws Exception {
            return customSpawnCallback.apply(spawnMsg);
        }

        /** The mod makes the client's entity from the spawn message itself. The game spawns entities from their own data, so only a spawn message a mod sends asks it. */
        public void setCustomSpawning(com.google.common.base.Function<legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLMessage.EntitySpawnMessage,
                legacyconnector.v1_7_10.net.minecraft.entity.Entity> callable, boolean usesVanillaSpawning) {
            this.customSpawnCallback = callable;
            this.usesVanillaSpawning = usesVanillaSpawning;
        }

        public boolean sendsVelocityUpdates() {
            return sendsVelocityUpdates;
        }
    }

    /** The registration of an entity class or of the nearest class above it that has one; 1.7.10's FML looked further up whatever the flag said. */
    public EntityRegistration lookupModSpawn(Class<?> entityClass, boolean keepLooking) {
        for (Class<?> c = entityClass; c != null && c != Object.class; c = c.getSuperclass()) {
            EntityRegistration own = REGISTRATIONS.get(c);
            if (own != null) return own;
        }
        return null;
    }

    /** The registration made for exactly this class. */
    public static EntityRegistration mcc$registered(Class<?> entityClass) {
        return REGISTRATIONS.get(entityClass);
    }

    /** The registration a mod made with the given mod entity id. */
    public EntityRegistration lookupModSpawn(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer mod, int modEntityId) {
        for (EntityRegistration r : REGISTRATIONS.values()) {
            if (r.getModEntityId() == modEntityId && (mod == null || r.mod == null || r.mod == mod || r.mod.equals(mod.getMod()))) {
                return r;
            }
        }
        return null;
    }

    public static void registerGlobalEntityID(Class<?> entityClass, String entityName, int id) {
        boolean fresh = LegacyHosts.info(entityClass) == null;
        LegacyHosts.register(entityClass, entityName, activeModId(entityClass), 80, 3, true);
        if (fresh) LegacyHosts.markDefaultTracking(entityClass);
        legacyconnector.v1_7_10.net.minecraft.entity.EntityList.addMapping(entityClass, entityName, id);
    }

    public static void registerGlobalEntityID(Class<?> entityClass, String entityName, int id, int backgroundEggColour, int foregroundEggColour) {
        boolean fresh = LegacyHosts.info(entityClass) == null;
        LegacyHosts.register(entityClass, entityName, activeModId(entityClass), 80, 3, true);
        if (fresh) LegacyHosts.markDefaultTracking(entityClass);
        // The egg is created by EntityList when the egg info is recorded.
        legacyconnector.v1_7_10.net.minecraft.entity.EntityList.addMapping(entityClass, entityName, id, backgroundEggColour, foregroundEggColour);
    }

    public static synchronized int findGlobalUniqueEntityId() {
        return nextGlobalId++;
    }

    /**
     * As in FML up to 1.7.10: the mob's first entry in each biome's list takes the new numbers, and another entry is added all the same. What a mod adds
     * for its own mob is remembered as well ({@link #mcc$spawns}): it spawns through a biome modifier, and the list is what mods read.
     */
    public static void addSpawn(Class<?> entityClass, int weightedProb, int min, int max, EnumCreatureType typeOfCreature, BiomeGenBase... biomes) {
        if (entityClass == null || typeOfCreature == null || biomes == null) return;
        boolean ofGame = entityClass.getName().startsWith("legacyconnector.v1_7_10.net.minecraft.entity.");
        synchronized (SPAWNS) {
            int call = calls++;
            for (BiomeGenBase b : biomes) {
                if (b == null) continue;
                var entries = b.getSpawnableList(typeOfCreature);
                int weight = entries != null && ofGame
                        ? org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.gameMobWeight(registering(entityClass), weightedProb, typeOfCreature, b) : weightedProb;
                var first = mcc$first(entries, entityClass, typeOfCreature, b);
                if (first != null) {
                    first.itemWeight = weight;
                    first.minGroupCount = min;
                    first.maxGroupCount = max;
                }
                var entry = new BiomeGenBase.SpawnListEntry(entityClass, weight, min, max);
                if (entries != null) entries.add(entry);
                if (entries != null && ofGame) continue; // read from the list, where the game's others are
                if (entries != null) entry.mcc$registered = b;
                SPAWNS.add(new Added(call, entityClass, typeOfCreature, b, entry, entries != null));
            }
        }
    }

    /** The mob's first entry for the biome: in its list, or for a type the biome has no list of (a mod's own) among those added here. */
    private static BiomeGenBase.SpawnListEntry mcc$first(List<BiomeGenBase.SpawnListEntry> entries, Class<?> entityClass, EnumCreatureType type, BiomeGenBase biome) {
        if (entries != null) {
            for (var e : entries) if (e != null && e.entityClass == entityClass) return e;
            return null;
        }
        for (Added a : SPAWNS) if (a.is(entityClass, type, biome) && !a.listed()) return a.entry();
        return null;
    }

    /** {@code addSpawn} by the entity's registered name. */
    public static void addSpawn(String entityName, int weightedProb, int min, int max, EnumCreatureType typeOfCreature, BiomeGenBase... biomes) {
        Class<?> cls = legacyconnector.v1_7_10.net.minecraft.entity.EntityList.stringToClassMapping.get(entityName);
        if (cls != null) addSpawn(cls, weightedProb, min, max, typeOfCreature, biomes);
    }

    public static void removeSpawn(String entityName, EnumCreatureType typeOfCreature, BiomeGenBase... biomes) {
        Class<?> cls = legacyconnector.v1_7_10.net.minecraft.entity.EntityList.stringToClassMapping.get(entityName);
        if (cls != null) removeSpawn(cls, typeOfCreature, biomes);
    }

    /** FML's hook that lets the tracker decide for a mod entity: the modern tracker handles every entity, so mods never get to take over. */
    public boolean tryTrackingEntity(legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker tracker,
            legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        return false;
    }

    public static void removeSpawn(Class<?> entityClass, EnumCreatureType typeOfCreature, BiomeGenBase... biomes) {
        if (entityClass == null || typeOfCreature == null || biomes == null) return;
        synchronized (SPAWNS) {
            for (BiomeGenBase b : biomes) {
                if (b == null) continue;
                var entries = b.getSpawnableList(typeOfCreature);
                if (entries != null) entries.removeIf(e -> e != null && e.entityClass == entityClass);
                SPAWNS.removeIf(a -> {
                    if (!a.is(entityClass, typeOfCreature, b)) return false;
                    a.entry().mcc$registered = null;
                    return true;
                });
            }
        }
    }

    /**
     * What mods added for their mobs, as it stands now: with the numbers the entries have, without those a mod took out of the biome's list again. The
     * biomes of one call are together while their numbers are the same.
     */
    public static List<Spawn> mcc$spawns() {
        record Group(int call, Class<?> cls, EnumCreatureType type, int weight, int min, int max) {}
        java.util.Map<Group, List<BiomeGenBase>> groups = new java.util.LinkedHashMap<>();
        synchronized (SPAWNS) {
            for (Added a : SPAWNS) {
                if (!a.counts()) continue;
                var e = a.entry();
                var biomes = groups.computeIfAbsent(new Group(a.call(), a.cls(), a.type(), e.itemWeight, e.minGroupCount, e.maxGroupCount), g -> new ArrayList<>());
                if (!biomes.contains(a.biome())) biomes.add(a.biome());
            }
        }
        List<Spawn> out = new ArrayList<>();
        groups.forEach((g, biomes) -> out.add(new Spawn(g.cls(), g.weight(), g.min(), g.max(), g.type(), List.copyOf(biomes))));
        return out;
    }
}
