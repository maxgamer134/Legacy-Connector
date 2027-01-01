package legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;

public class EntityRegistry {
    /** 1.8's numeric global entity ids: {@code findGlobalUniqueEntityId} hands them out, {@code registerGlobalEntityID} gives them a class and a name. */
    private static final java.util.Map<Integer, Class<?>> MCC_GLOBAL_CLASSES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Integer, ResourceLocation> MCC_GLOBAL_GUESS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<String> MCC_GLOBAL_NAMES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** 1.8's vanilla ids end at 200 (the ender crystal); Forge handed out the free ones of 0-255. */
    private static final java.util.concurrent.atomic.AtomicInteger MCC_NEXT_GLOBAL = new java.util.concurrent.atomic.AtomicInteger(201);

    /** 1.8: a free global entity id. */
    public static int findGlobalUniqueEntityId() {
        int id;
        do id = MCC_NEXT_GLOBAL.getAndIncrement(); while (MCC_GLOBAL_CLASSES.containsKey(id));
        return id;
    }

    /**
     * 1.8: the class's numeric global id and name. Only the link is kept (the id keys a 1.8 mod's spawn egg in {@code EntityList.entityEggs});
     * the entity itself is registered by the mod's registerModEntity, as 1.8 mods did alongside (an entity registered only this way stays
     * unregistered).
     */
    public static void registerGlobalEntityID(Class<? extends Entity> entityClass, String entityName, int id) {
        if (entityClass == null) return;
        MCC_GLOBAL_CLASSES.put(id, entityClass);
        if (entityName != null) MCC_GLOBAL_NAMES.add(entityName);
        String name = entityName == null ? "entity_" + id : entityName.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        MCC_GLOBAL_GUESS.put(id, new ResourceLocation(legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), name));
    }

    /** 1.8: the same with spawn egg colours. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void registerGlobalEntityID(Class<? extends Entity> entityClass, String entityName, int id, int backgroundEggColour, int foregroundEggColour) {
        registerGlobalEntityID(entityClass, entityName, id);
        ((java.util.Map) legacyconnector.v1_12_2.net.minecraft.entity.EntityList.ENTITY_EGGS).put(id,
                new legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo(id, backgroundEggColour, foregroundEggColour));
    }

    /** The class a mod gave the 1.8 global id, or null. */
    public static Class<?> mcc$globalClass(int id) {
        return MCC_GLOBAL_CLASSES.get(id);
    }

    /** Links a class to a 1.8 global id without a name. */
    public static void mcc$globalClass(int id, Class<? extends Entity> entityClass) {
        registerGlobalEntityID(entityClass, null, id);
    }

    /** Whether a mod gave a 1.8 global id under this name. */
    public static boolean mcc$globalName(String name) {
        return name != null && MCC_GLOBAL_NAMES.contains(name);
    }

    /** The registry name of the class a 1.8 global id stands for, or null while it has none. */
    public static ResourceLocation mcc$globalKey(int id) {
        Class<?> c = MCC_GLOBAL_CLASSES.get(id);
        if (c == null) return null;
        try {
            // the registered entry only
            @SuppressWarnings("unchecked")
            EntityEntry e = getEntry((Class<? extends Entity>) c);
            return e == null ? null : e.getRegistryName();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** {@link #mcc$globalKey}, else the name the mod gave registerGlobalEntityID (in its namespace), else {@code entity_<id>}. */
    public static ResourceLocation mcc$globalGuess(int id) {
        ResourceLocation key = mcc$globalKey(id);
        if (key != null) return key;
        key = MCC_GLOBAL_GUESS.get(id);
        return key != null ? key : new ResourceLocation(legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), "entity_" + id);
    }

    /** Test hook: forgets the 1.8 global ids. */
    static void mcc$resetGlobalIds() {
        MCC_GLOBAL_CLASSES.clear();
        MCC_GLOBAL_GUESS.clear();
        MCC_GLOBAL_NAMES.clear();
        MCC_NEXT_GLOBAL.set(201);
    }

    public static void registerModEntity(ResourceLocation registryName, Class<? extends Entity> entityClass, String entityName, int id, Object mod, int trackingRange,
            int updateFrequency, boolean sendsVelocityUpdates) {
        EntityEntry entry = EntityEntryBuilder.create().entity(entityClass).id(registryName, id).name(entityName)
                .tracker(trackingRange, updateFrequency, sendsVelocityUpdates).build();
        ForgeRegistries.ENTITIES.register(entry);
        legacyconnector.v1_12_2.net.minecraft.entity.EntityList.mcc$entityRegistered();
    }

    public static void registerModEntity(ResourceLocation registryName, Class<? extends Entity> entityClass, String entityName, int id, Object mod, int trackingRange,
            int updateFrequency, boolean sendsVelocityUpdates, int eggPrimary, int eggSecondary) {
        EntityEntry entry = EntityEntryBuilder.create().entity(entityClass).id(registryName, id).name(entityName)
                .tracker(trackingRange, updateFrequency, sendsVelocityUpdates).egg(eggPrimary, eggSecondary).build();
        ForgeRegistries.ENTITIES.register(entry);
        legacyconnector.v1_12_2.net.minecraft.entity.EntityList.mcc$entityRegistered();
    }

    /** 1.8 to 1.10's form, by class. */
    public static void registerEgg(Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> entityClass, int primary, int secondary) {
        ResourceLocation name = legacyconnector.v1_12_2.net.minecraft.entity.EntityList.getKey(entityClass);
        if (name != null) registerEgg(name, primary, secondary);
        else org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Attempted to register a spawn egg for the unregistered {}", entityClass);
    }

    public static void registerEgg(ResourceLocation name, int primary, int secondary) {
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(name);
        if (entry == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Attempted to register a spawn egg for the unknown entity {}", name);
            return;
        }
        entry.setEgg(new legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo(name, primary, secondary));
    }

    /**
     * Adds the mob to the biomes' spawn lists, replacing an entry it already has there (as Forge did). The spawn lists become
     * modern biome modifiers when the server's data is generated ({@code Spawns1122}).
     */
    @SuppressWarnings("unchecked")
    public static void addSpawn(Class<? extends Entity> entityClass, int weightedProb, int min, int max, EnumCreatureType typeOfCreature, Biome... biomes) {
        if (entityClass == null || typeOfCreature == null || biomes == null) return;
        for (Biome biome : biomes) {
            if (biome == null) continue;
            var spawns = biome.getSpawnableList(typeOfCreature);
            boolean found = false;
            for (Biome.SpawnListEntry entry : spawns) {
                if (entry.entityClass == entityClass) {
                    entry.itemWeight = weightedProb;
                    entry.minGroupCount = min;
                    entry.maxGroupCount = max;
                    found = true;
                    break;
                }
            }
            if (!found) spawns.add(new Biome.SpawnListEntry(entityClass, weightedProb, min, max));
        }
    }

    /** By the entity's registered name (or legacy name). */
    @SuppressWarnings("unchecked")
    public static void addSpawn(String entityName, int weightedProb, int min, int max, EnumCreatureType spawnList, Biome... biomes) {
        Class<? extends Entity> cls = mcc$classByName(entityName);
        if (cls != null) addSpawn(cls, weightedProb, min, max, spawnList, biomes);
    }

    public static void removeSpawn(Class<? extends Entity> entityClass, EnumCreatureType typeOfCreature, Biome... biomes) {
        if (entityClass == null || typeOfCreature == null || biomes == null) return;
        for (Biome biome : biomes) {
            if (biome != null) biome.getSpawnableList(typeOfCreature).removeIf(entry -> entry.entityClass == entityClass);
        }
    }

    public static void removeSpawn(String entityName, EnumCreatureType spawnList, Biome... biomes) {
        Class<? extends Entity> cls = mcc$classByName(entityName);
        if (cls != null) removeSpawn(cls, spawnList, biomes);
    }

    private static Class<? extends Entity> mcc$classByName(String name) {
        if (name == null) return null;
        for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
            if (name.equals(e.getName()) || e.getRegistryName() != null && (name.equals(e.getRegistryName().toString())
                    || "minecraft".equals(e.getRegistryName().getNamespace()) && name.equals(e.getRegistryName().getPath()))) return e.getEntityClass();
        }
        return null;
    }

    /**
     * Forge kept one entry per class, so EntityLiving itself has none: a mod then goes through the mobs that extend it. A mob of today that only
     * borrows such a class must not answer for it.
     */
    public static EntityEntry getEntry(Class<? extends Entity> entityClass) {
        return mcc$entry(entityClass, ForgeRegistries.ENTITIES.getValues());
    }

    static EntityEntry mcc$entry(Class<? extends Entity> entityClass, Iterable<EntityEntry> values) {
        for (EntityEntry e : values) {
            if (e.getEntityClass() == entityClass && !e.mcc$hasStandInClass()) return e;
        }
        return null;
    }

    /** Resolve calls made as getEntry(entity.getClass()) with the entity's actual native type. */
    @SuppressWarnings("unchecked")
    public static EntityEntry mcc$getEntryForInstance(Object object) {
        java.util.Objects.requireNonNull(object);
        if (!(object instanceof Entity entity)) return null;
        var modern = entity.mcc$entity;
        if (modern != null && !(modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122)) {
            var name = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.legacyEntityKey(modern.getType());
            if (name != null) {
                EntityEntry entry = ForgeRegistries.ENTITIES.getValue(name);
                if (entry != null) return entry;
            }
        }
        return getEntry((Class<? extends Entity>) entity.getClass());
    }

    public static ResourceLocation getEntityString(Entity entity) {
        EntityEntry e = mcc$getEntryForInstance(entity); // a view of a vanilla or modern entity has a class of the layer's
        return e == null ? null : e.getRegistryName();
    }

    // ---- area F: FML's registration records

    private static final EntityRegistry INSTANCE = new EntityRegistry();

    /** Phantom: registrations by entity class (Forge's table, read by reflection). */
    @Deprecated private com.google.common.collect.BiMap<Class<? extends Entity>, EntityRegistration> entityClassRegistrations;
    /** Phantom: registrations by mod. */
    @Deprecated private com.google.common.collect.ListMultimap<legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer, EntityRegistration> entityRegistrations;
    /** Phantom: registry entries by entity class. */
    @Deprecated private java.util.Map<Class<? extends Entity>, EntityEntry> entityClassEntries;

    private static void mcc$removeEntry(Class<?> cls) {
        for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
            if (e.getEntityClass() == cls && e.getRegistryName() != null) {
                if (ForgeRegistries.ENTITIES instanceof legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryModifiable<EntityEntry> m) m.remove(e.getRegistryName());
                return;
            }
        }
    }

    // Live views over the entity registry: a put registers the entry, a remove takes the entity's entry out of the registry
    public static com.google.common.collect.BiMap<Class<? extends Entity>, EntityRegistration> mcc$get$entityClassRegistrations(EntityRegistry r) {
        return org.kylebeep.legacyconnector.core.LiveMaps.biMap(() -> {
            com.google.common.collect.BiMap<Class<? extends Entity>, EntityRegistration> out = com.google.common.collect.HashBiMap.create();
            for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) if (e.getEntityClass() != null && !out.containsKey(e.getEntityClass())) out.put(e.getEntityClass(), new EntityRegistration(e));
            return out;
        }, (cls, reg) -> { if (reg != null && !ForgeRegistries.ENTITIES.containsValue(reg.entry)) ForgeRegistries.ENTITIES.register(reg.entry); },
                EntityRegistry::mcc$removeEntry);
    }

    public static com.google.common.collect.ListMultimap<legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer, EntityRegistration> mcc$get$entityRegistrations(EntityRegistry r) {
        return new com.google.common.collect.ForwardingListMultimap<>() {
            @Override
            protected com.google.common.collect.ListMultimap<legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer, EntityRegistration> delegate() {
                com.google.common.collect.ListMultimap<legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer, EntityRegistration> out = com.google.common.collect.ArrayListMultimap.create();
                for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
                    EntityRegistration reg = new EntityRegistration(e);
                    if (reg.getContainer() != null) out.put(reg.getContainer(), reg);
                }
                return out;
            }

            @Override
            public boolean put(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mod, EntityRegistration reg) {
                if (reg == null || ForgeRegistries.ENTITIES.containsValue(reg.entry)) return false;
                ForgeRegistries.ENTITIES.register(reg.entry);
                return true;
            }

            @Override
            public boolean remove(Object mod, Object reg) {
                if (!(reg instanceof EntityRegistration er)) return false;
                mcc$removeEntry(er.getEntityClass());
                return true;
            }
        };
    }

    public static java.util.Map<Class<? extends Entity>, EntityEntry> mcc$get$entityClassEntries(EntityRegistry r) {
        return org.kylebeep.legacyconnector.core.LiveMaps.map(() -> {
            java.util.Map<Class<? extends Entity>, EntityEntry> out = new java.util.HashMap<>();
            for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) if (e.getEntityClass() != null) out.putIfAbsent(e.getEntityClass(), e);
            return out;
        }, (cls, entry) -> { if (entry != null && !ForgeRegistries.ENTITIES.containsValue(entry)) ForgeRegistries.ENTITIES.register(entry); },
                EntityRegistry::mcc$removeEntry);
    }

    public static EntityRegistry instance() {
        return INSTANCE;
    }

    /** The registration of a mod entity class (its registry entry); null when none. */
    public EntityRegistration lookupModSpawn(Class<? extends Entity> clazz, boolean keepLooking) {
        for (Class<?> c = clazz; c != null && Entity.class.isAssignableFrom(c); c = keepLooking ? c.getSuperclass() : null) {
            for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
                if (e.getEntityClass() == c) return new EntityRegistration(e);
            }
        }
        return null;
    }

    /** The registration a mod made under its own network id. */
    public EntityRegistration lookupModSpawn(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer mc, int modEntityId) {
        String modId = mc == null ? null : mc.getModId();
        for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
            if (e.mcc$networkId == modEntityId && e.getRegistryName() != null && (modId == null || modId.equals(e.getRegistryName().getNamespace()))) {
                return new EntityRegistration(e);
            }
        }
        return null;
    }

    public static class EntityRegistration {
        final EntityEntry entry;

        EntityRegistration(EntityEntry entry) {
            this.entry = entry;
        }

        public ResourceLocation getRegistryName() {
            return entry.getRegistryName();
        }

        public Class<? extends Entity> getEntityClass() {
            return entry.getEntityClass();
        }

        public legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer getContainer() {
            var name = entry.getRegistryName();
            return name == null ? null : legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().getIndexedModList().get(name.getNamespace());
        }

        public String getEntityName() {
            return entry.getName();
        }

        public int getModEntityId() {
            return entry.mcc$networkId;
        }

        public int getTrackingRange() {
            return entry.trackingRange;
        }

        public int getUpdateFrequency() {
            return entry.updateFrequency;
        }

        public boolean sendsVelocityUpdates() {
            return entry.sendsVelocityUpdates;
        }

        private java.util.function.Function<legacyconnector.v1_12_2.net.minecraft.entity.Entity, Object> customSpawnCallback;
        private boolean usesVanillaSpawning;

        public boolean usesVanillaSpawning() {
            return usesVanillaSpawning;
        }

        /**
         * Forge let a mod build the client-side entity from its spawn packet itself; the modern game spawns entities from their own
         * spawn data, so the callback is kept (and reported by {@link #hasCustomSpawning}) but the modern spawn is used.
         */
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void setCustomSpawning(java.util.function.Function callback, boolean usesVanillaSpawning) {
            this.customSpawnCallback = callback;
            this.usesVanillaSpawning = usesVanillaSpawning;
        }

        public boolean hasCustomSpawning() {
            return customSpawnCallback != null;
        }
    }
}
