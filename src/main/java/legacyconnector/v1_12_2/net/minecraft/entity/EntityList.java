package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.kylebeep.legacyconnector.util.Declared;

/** Entity names: registered entries by class, vanilla entity classes by their class name ("EntityCow" is "minecraft:cow"). */
public class EntityList {
    /**
     * Spawn egg colours by entity name (filled when an entry gets its egg). Mods of older versions write it with their own keys: 1.8 by the
     * numeric global entity id ({@code entityEggs.put(id, new EntityEggInfo(id, a, b))}, right after {@code registerGlobalEntityID} and before
     * {@code registerModEntity}), 1.9 and 1.10 by the entity's string name. Such a key becomes the entity's registry name (see {@link EggMap}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final java.util.Map<ResourceLocation, EntityEggInfo> ENTITY_EGGS = (java.util.Map) new EggMap();

    /**
     * The egg map. A ResourceLocation key is used as is. An Integer key (1.8) is the id {@code EntityRegistry.registerGlobalEntityID} gave a class:
     * the entry waits until that class has a registry name (registerModEntity usually comes after the egg) and is moved under it on the next
     * read or registration. A String key (1.9, 1.10) is {@code modid:name}, {@code modid.name} or a name of the active mod. 1.12 code reading
     * the map only ever sees ResourceLocation keys.
     */
    @SuppressWarnings({"unchecked", "rawtypes", "serial"})
    static final class EggMap extends java.util.concurrent.ConcurrentHashMap {
        /** Name, shell and spots of the eggs {@code EntityList.init} made. */
        private static final String GAME = "bat 4996656 986895,blaze 16167425 16775294,cave_spider 803406 11013646,chicken 10592673 16711680,cow 4470310 10592673"
                + ",creeper 894731 0,donkey 5457209 8811878,elder_guardian 13552826 7632531,enderman 1447446 0,endermite 1447446 7237230"
                + ",evocation_illager 9804699 1973274,ghast 16382457 12369084,guardian 5931634 15826224,horse 12623485 15656192"
                + ",husk 7958625 15125652,llama 12623485 10051392,magma_cube 3407872 16579584,mooshroom 10489616 12040119"
                + ",mule 1769984 5321501,ocelot 15720061 5653556,parrot 894731 16711680,pig 15771042 14377823,polar_bear 15921906 9803152"
                + ",rabbit 10051392 7555121,sheep 15198183 16758197,shulker 9725844 5060690,silverfish 7237230 3158064"
                + ",skeleton 12698049 4802889,skeleton_horse 6842447 15066584,slime 5349438 8306542,spider 3419431 11013646"
                + ",squid 2243405 7375001,stray 6387319 14543594,vex 8032420 15265265,villager 5651507 12422002"
                + ",vindication_illager 9804699 2580065,witch 3407872 5349438,wither_skeleton 1315860 4672845,wolf 14144467 13545366"
                + ",zombie 44975 7969893,zombie_horse 3232308 9945732,zombie_pigman 15373203 5009705,zombie_villager 5651507 7969893";
        private final java.util.Map<Integer, EntityEggInfo> pending = new java.util.concurrent.ConcurrentHashMap<>();
        private volatile boolean filled;

        /** The eggs of the game's own mobs, as {@code EntityList.init} put them in; on first use, because an egg asks the entity registry for its statistics. */
        private void fill() {
            if (filled) return;
            // no lock: the registry asked for the statistics has its own, and may ask for an entry's egg
            var made = new java.util.LinkedHashMap<ResourceLocation, EntityEggInfo>();
            for (String egg : GAME.split(",")) {
                String[] part = egg.split(" ");
                var id = new ResourceLocation("minecraft", part[0]);
                made.put(id, new EntityEggInfo(id, Integer.parseInt(part[1]), Integer.parseInt(part[2])));
            }
            if (filled) return;
            made.forEach(super::putIfAbsent);
            filled = true;
        }

        /** Moves the waiting 1.8 entries whose class has a registry name now. */
        void resolvePending() {
            fill();
            if (pending.isEmpty()) return;
            for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                ResourceLocation key = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry.mcc$globalKey(e.getKey());
                if (key == null) continue;
                it.remove();
                EntityEggInfo info = e.getValue();
                if (!key.equals(info.spawnedID)) info = new EntityEggInfo(key, info.primaryColor, info.secondaryColor);
                putEgg(key, info);
            }
        }

        private static ResourceLocation stringKey(String name) {
            ResourceLocation game = org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.gameKey(name);
            if (game != null) return game;
            if (name.indexOf(':') >= 0) return new ResourceLocation(name.toLowerCase(java.util.Locale.ROOT));
            int dot = name.indexOf('.');
            String ns = dot > 0 ? name.substring(0, dot) : legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
            String path = dot > 0 ? name.substring(dot + 1) : name;
            return new ResourceLocation(ns.toLowerCase(java.util.Locale.ROOT), path.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_"));
        }

        /** The ResourceLocation a key stands for, or null for a 1.8 id whose class has no name yet. */
        private ResourceLocation key(Object key) {
            if (key instanceof Integer id) {
                // a number a mod took for itself, else one of 1.8's own
                return legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry.mcc$globalClass(id) == null
                        ? org.kylebeep.legacyconnector.v1_8_9.bridge.EntityIds189.gameKey(id)
                        : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry.mcc$globalKey(id);
            }
            if (key instanceof String name) return stringKey(name);
            return key instanceof ResourceLocation r ? r : null;
        }

        private EntityEggInfo putEgg(ResourceLocation key, EntityEggInfo value) {
            EntityEggInfo old = (EntityEggInfo) super.put(key, value);
            // mods that add an egg straight to the map (not through EntityRegistry) still get a modern spawn egg item
            try {
                org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.eggAdded(key, value);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Could not make the spawn egg of {}: {}", key, e.toString());
            }
            return old;
        }

        @Override
        public Object put(Object rawKey, Object rawValue) {
            fill();
            EntityEggInfo value = (EntityEggInfo) rawValue;
            ResourceLocation key = key(rawKey);
            if (key == null) {
                if (rawKey instanceof Integer id) return pending.put(id, value);
                return null;
            }
            if (rawKey instanceof Integer && !key.equals(value.spawnedID)) value = new EntityEggInfo(key, value.primaryColor, value.secondaryColor);
            return putEgg(key, value);
        }

        @Override
        public Object get(Object key) {
            resolvePending();
            if (key instanceof Integer id && pending.containsKey(id)) return pending.get(id);
            ResourceLocation k = key(key);
            return k == null ? null : super.get(k);
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        @Override
        public Object remove(Object key) {
            fill();
            if (key instanceof Integer id && pending.containsKey(id)) return pending.remove(id);
            ResourceLocation k = key(key);
            return k == null ? null : super.remove(k);
        }

        @Override
        public int size() {
            resolvePending();
            return super.size() + pending.size();
        }

        @Override
        public boolean isEmpty() {
            return size() == 0;
        }

        @Override
        public java.util.Set entrySet() {
            resolvePending();
            return super.entrySet();
        }

        @Override
        public KeySetView keySet() {
            resolvePending();
            return super.keySet();
        }

        @Override
        public java.util.Collection values() {
            resolvePending();
            return super.values();
        }

        @Override
        public void forEach(java.util.function.BiConsumer action) {
            resolvePending();
            super.forEach(action);
        }
    }

    /**
     * Whether {@link #ENTITY_EGGS} has an egg of the name, under the name 1.12.2 had for the mob when it is today's ({@code zombified_piglin}, {@code evoker}).
     * A mob without an egg in 1.12.2 has one when today's game does; an egg a mod took out of the map is gone.
     */
    public static boolean mcc$hasEgg(ResourceLocation name) {
        if (ENTITY_EGGS.containsKey(name)) return true;
        var id = net.minecraft.resources.ResourceLocation.tryBuild(name.getNamespace(), name.getPath());
        var type = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) return false;
        ResourceLocation old = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.legacyEntityKey(type);
        if (!old.equals(name) && ENTITY_EGGS.containsKey(old)) return true;
        boolean had = "minecraft".equals(old.getNamespace()) && ("," + EggMap.GAME).contains("," + old.getPath() + " ");
        return !had && net.minecraft.world.item.SpawnEggItem.byId(type) != null;
    }

    /** Registration of an entity: 1.8 eggs keyed by its global id move under its name now (see {@link EggMap}). */
    public static void mcc$entityRegistered() {
        ((EggMap) (Object) ENTITY_EGGS).resolvePending();
    }

    /** A spawn egg's entity and colours. */
    public static class EntityEggInfo {
        public final ResourceLocation spawnedID;
        /** 1.8 Forge: the entity's name, whether it was given by name or by id (null when nothing has the id). */
        public final String name;
        public final int primaryColor;
        public final int secondaryColor;
        /** The statistics of killing this kind of entity and of being killed by it. */
        public final legacyconnector.v1_12_2.net.minecraft.stats.StatBase killEntityStat;
        public final legacyconnector.v1_12_2.net.minecraft.stats.StatBase entityKilledByStat;

        /** The 1.9 and 1.10 constructor: the entity's registered string name (the active mod's namespace when it has none). */
        public EntityEggInfo(String id, int primaryColor, int secondaryColor) {
            this(id != null && id.indexOf(':') >= 0 ? new ResourceLocation(id)
                    : new ResourceLocation(legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId(), String.valueOf(id).toLowerCase(java.util.Locale.ROOT)), primaryColor, secondaryColor);
        }

        /** The 1.8 constructor: the numeric id {@code EntityRegistry.registerGlobalEntityID} gave the entity (its name, or a guess from it until registered). */
        public EntityEggInfo(int id, int primaryColor, int secondaryColor) {
            this(legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry.mcc$globalGuess(id), primaryColor, secondaryColor);
        }

        public EntityEggInfo(ResourceLocation id, int primaryColor, int secondaryColor) {
            this.spawnedID = id;
            this.name = id == null ? null : mcc$eggName(id);
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            var kill = legacyconnector.v1_12_2.net.minecraft.stats.StatList.getStatKillEntity(this);
            var killedBy = legacyconnector.v1_12_2.net.minecraft.stats.StatList.getStatEntityKilledBy(this);
            // an egg made before its entity is registered had none; here it goes by the id
            String path = id == null ? "unknown" : id.getPath();
            this.killEntityStat = kill != null ? kill : legacyconnector.v1_12_2.net.minecraft.stats.StatList.mcc$kills(id, path, false);
            this.entityKilledByStat = killedBy != null ? killedBy : legacyconnector.v1_12_2.net.minecraft.stats.StatList.mcc$kills(id, path, true);
        }

        /** Forge's: with the statistics given. */
        public EntityEggInfo(ResourceLocation id, int primaryColor, int secondaryColor, legacyconnector.v1_12_2.net.minecraft.stats.StatBase killEntityStatistic,
                legacyconnector.v1_12_2.net.minecraft.stats.StatBase entityKilledByStatistic) {
            this.spawnedID = id;
            this.name = id == null ? null : mcc$eggName(id);
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.killEntityStat = killEntityStatistic;
            this.entityKilledByStat = entityKilledByStatistic;
        }
    }

    private static String mcc$eggName(ResourceLocation id) {
        String old = null;
        try {
            Class<? extends Entity> cls = getClass(id);
            old = cls == null ? null : org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.CLASS_TO_NAME.get(cls);
        } catch (RuntimeException | LinkageError e) {
            // eggs are made while the registry still fills
        }
        return old != null ? old : id.getPath();
    }

    /** 1.8's {@code idToClassMapping}: the entity classes by numeric id ({@code EntityIds189}); putting a class links it to the id. */
    @Deprecated
    public static java.util.Map<Integer, Class<?>> ID_TO_CLASS;

    public static java.util.Map<Integer, Class<?>> mcc$get$ID_TO_CLASS() {
        return org.kylebeep.legacyconnector.v1_8_9.bridge.EntityIds189.ID_TO_CLASS;
    }

    /** 1.8: links the class to the numeric id and the name, with the colours of its spawn egg; refuses what is taken, as 1.8 did. */
    public static void addMapping(Class<? extends Entity> cls, String name, int id, int primary, int secondary) {
        addMapping(cls, name, id);
        ((java.util.Map) ENTITY_EGGS).put(id, new EntityEggInfo(id, primary, secondary));
    }

    public static void addMapping(Class<? extends Entity> cls, String name, int id) {
        org.kylebeep.legacyconnector.v1_8_9.bridge.EntityIds189.add(cls, name, id);
    }

    /** Answers of {@link #getKey(Class)} for the registry state they were computed from (its snapshot list changes with every registration). */
    private static final java.util.concurrent.ConcurrentHashMap<Class<?>, java.util.Optional<ResourceLocation>> KEYS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile java.util.List<?> keysFor;

    public static ResourceLocation getKey(Class<? extends Entity> cls) {
        var values = ForgeRegistries.ENTITIES.getValues();
        if (values != keysFor) { // the registry changed (or first use)
            KEYS.clear();
            keysFor = values;
        }
        var hit = KEYS.get(cls);
        if (hit == null) {
            hit = java.util.Optional.ofNullable(computeKey(cls, values));
            KEYS.put(cls, hit);
        }
        return hit.orElse(null);
    }

    static EntityEntry findClassEntry(Class<? extends Entity> cls, java.util.List<EntityEntry> values) {
        // Prefer a mod's explicit registration if it uses the same class as a vanilla entry.
        for (EntityEntry e : values) {
            if (e.getEntityClass() == cls && e.mcc$ofMod()) return e;
        }
        for (EntityEntry e : values) {
            // Several vanilla entries without concrete shims share EntityLiving or Entity. Those
            // are not unique reverse keys and must not pick the first arbitrary vanilla id.
            if (e.getEntityClass() == cls && e.mcc$hasConcreteVanillaClass()
                    && "minecraft".equals(e.getRegistryName().getNamespace()) && !mcc$neverRegistered(e.getRegistryName().getPath())) return e;
        }
        return null;
    }

    /** What 1.12.2 had a class for and did not register: lightning and the hook of a fishing rod. */
    private static boolean mcc$neverRegistered(String path) {
        return "lightning_bolt".equals(path) || "fishing_bobber".equals(path);
    }

    /** The name the class is registered by; null for one nobody registered, as the original answered. */
    static ResourceLocation computeKey(Class<? extends Entity> cls, java.util.List<EntityEntry> values) {
        EntityEntry registered = findClassEntry(cls, values);
        return registered == null ? null : registered.getRegistryName();
    }

    /** A view of an entity the old game had no class for goes by its type: such views share a class, which names none of them. */
    public static ResourceLocation getKey(Entity entity) {
        ResourceLocation viewed = mcc$viewedKey(entity);
        return viewed != null ? viewed : getKey(entity.getClass());
    }

    /** Calls made as getKey(entity.getClass()): a view of a mob the old game had no class for shares its class with others, and has its name all the same. */
    public static ResourceLocation mcc$getKeyForInstance(Object object) {
        return java.util.Objects.requireNonNull(object) instanceof Entity entity ? getKey(entity) : null;
    }

    private static ResourceLocation mcc$viewedKey(Entity entity) {
        var modern = entity.mcc$entity;
        if (modern == null || modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122
                || entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) return null;
        ResourceLocation key = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.legacyEntityKey(modern.getType());
        return key != null && "minecraft".equals(key.getNamespace()) && mcc$neverRegistered(key.getPath()) ? null : key;
    }

    /** The type of an entity of another mod that is in no old registry (a mod of today's game), or null. */
    private static net.minecraft.world.entity.EntityType<?> mcc$foreign(ResourceLocation name) {
        return name == null || "minecraft".equals(name.getNamespace()) ? null : mcc$modernType(name);
    }

    /** The name of the entity's registry entry ("Zombie", a mod's own), not its id; null for a player and what is not registered. */
    public static String getEntityString(Entity entity) {
        if (entity == null || entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) return null;
        ResourceLocation key = getKey(entity);
        return key == null ? null : getTranslationName(key);
    }

    /** A copy of a saved entity whose ids, its passengers' too, are the ones its types have today: what 1.12.2's code wrote has the old names. */
    public static net.minecraft.nbt.CompoundTag mcc$presentIds(net.minecraft.nbt.CompoundTag saved) {
        var out = saved.copy();
        String id = out.getString("id");
        // a name of up to 1.10 ("PigZombie"), with what a mod of then saved beside it
        String old = org.kylebeep.legacyconnector.core.entity.SavedKind.id(out, id);
        var type = id.isEmpty() ? null : mcc$modernType(new ResourceLocation(old != null ? old : id));
        if (type == null && !id.isEmpty() && (old = org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.presentId(out)) != null) type = mcc$modernType(new ResourceLocation(old));
        if (type != null) out.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
        var riders = out.getList("Passengers", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < riders.size(); i++) riders.set(i, mcc$presentIds(riders.getCompound(i)));
        return out;
    }

    public static Class<? extends Entity> getClass(ResourceLocation name) {
        EntityEntry e = ForgeRegistries.ENTITIES.getValue(name);
        if (e != null) return e.getEntityClass();
        var foreign = mcc$foreign(name);
        return foreign == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.viewClass(foreign);
    }

    public static java.util.Set<ResourceLocation> getEntityNameList() {
        return ForgeRegistries.ENTITIES.getKeys();
    }

    public static boolean isRegistered(ResourceLocation name) {
        return name != null && (ForgeRegistries.ENTITIES.containsKey(name) || mcc$foreign(name) != null);
    }

    public static String getTranslationName(ResourceLocation name) {
        EntityEntry e = name == null ? null : ForgeRegistries.ENTITIES.getValue(name);
        if (e != null) return e.getName();
        var foreign = mcc$foreign(name);
        return foreign == null ? null : org.kylebeep.legacyconnector.core.entity.MobNames.of(foreign);
    }

    // ------------------------------------------------------------------ creating entities by name, id and NBT (area E, 1.12.2)

    /** 1.12 vanilla entity names the 1.13+ renames changed (legacy -> modern). */
    private static final java.util.Map<String, String> RENAMES = java.util.Map.ofEntries(java.util.Map.entry("zombie_pigman", "zombified_piglin"),
            java.util.Map.entry("snowman", "snow_golem"), java.util.Map.entry("villager_golem", "iron_golem"),
            java.util.Map.entry("commandblock_minecart", "command_block_minecart"), java.util.Map.entry("xp_orb", "experience_orb"),
            java.util.Map.entry("xp_bottle", "experience_bottle"), java.util.Map.entry("ender_crystal", "end_crystal"),
            java.util.Map.entry("evocation_illager", "evoker"), java.util.Map.entry("vindication_illager", "vindicator"),
            java.util.Map.entry("illusion_illager", "illusioner"), java.util.Map.entry("evocation_fangs", "evoker_fangs"),
            java.util.Map.entry("fireworks_rocket", "firework_rocket"), java.util.Map.entry("eye_of_ender_signal", "eye_of_ender"));

    /** The modern path of a 1.12 vanilla entity name ({@code zombie_pigman} is {@code zombified_piglin}); the name itself when it was not renamed. */
    public static String modernVanillaPath(String path) {
        return RENAMES.getOrDefault(path, path);
    }

    /**
     * A new entity of a registered name, not yet spawned: a mod entity through its modern type (its host constructs the legacy object),
     * a vanilla one as a view of a new modern entity. Null for unknown names or without a real world.
     */
    public static Entity createEntityByIDFromName(ResourceLocation name, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        if (name == null || world == null || world.mcc$levelObject() == null) return null;
        var level = world.mcc$levelObject();
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(name);
        if (entry != null && (!"minecraft".equals(name.getNamespace())
                || org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(entry.getEntityClass()) != null)) {
            var info = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(entry.getEntityClass());
            if (info != null) {
                var modern = info.type().create(level);
                return modern == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
            }
            try {
                return entry.newInstance(world);
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        }
        var type = mcc$modernType(name);
        var modern = type == null ? null : type.create(level);
        return modern == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
    }

    /**
     * A new entity of a class (not yet spawned): through its registered name when it has one (mod entities get their modern host),
     * otherwise its {@code (World)} constructor. Null when neither works.
     */
    public static Entity newEntity(Class<? extends Entity> clazz, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        if (clazz == null) return null;
        for (EntityEntry e : ForgeRegistries.ENTITIES.getValues()) {
            if (e.getEntityClass() == clazz && (!"minecraft".equals(e.getRegistryName().getNamespace())
                    || org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(clazz) != null)) return createEntityByIDFromName(e.getRegistryName(), world);
        }
        try {
            var ctor = Declared.publicConstructor(clazz, legacyconnector.v1_12_2.net.minecraft.world.World.class);
            return ctor.newInstance(world);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The modern type of a 1.12 entity name, or null: a hosted mob's own, whatever id it got; the game's renamed ones included. */
    public static net.minecraft.world.entity.EntityType<?> mcc$modernType(ResourceLocation name) {
        if (name == null) return null;
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(name);
        var hosted = entry == null ? null : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(entry.getEntityClass());
        if (hosted != null) return hosted.type();
        String path = "minecraft".equals(name.getNamespace()) ? modernVanillaPath(name.getPath()) : name.getPath();
        var id = net.minecraft.resources.ResourceLocation.tryBuild(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(name.getNamespace()), path);
        return id == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }

    /** An entity made from its saved NBT ({@code id} names the type), with the rest of the tag read into it. */
    public static Entity createEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        if (tag == null) return null;
        Entity entity = createEntityByIDFromName(new ResourceLocation(tag.getString("id")), world);
        if (entity == null) return null;
        try {
            entity.readFromNBT(tag);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Entity {} failed to read its NBT: {}", tag.getString("id"), e.toString());
            return null;
        }
        return entity;
    }

    /** By the numeric id of its registry entry. */
    public static Entity createEntityByID(int id, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        EntityEntry e = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ENTITIES.getValue(id);
        return e == null ? null : createEntityByIDFromName(e.getRegistryName(), world);
    }

    /** The numeric id of the class's registry entry, or -1. */
    public static int getID(Class<? extends Entity> cls) {
        EntityEntry entry = findClassEntry(cls, ForgeRegistries.ENTITIES.getValues());
        return entry == null ? -1 : org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ENTITIES.getID(entry);
    }

    public static Class<? extends Entity> getClassFromID(int id) {
        EntityEntry e = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ENTITIES.getValue(id);
        return e == null ? null : e.getEntityClass();
    }

    /** The class of a name ("minecraft:pig" or an old bare name such as "Pig"). */
    public static Class<? extends Entity> getClassFromName(String name) {
        if (name == null || name.isEmpty()) return null;
        String n = name.indexOf(':') < 0 && !name.equals(name.toLowerCase(java.util.Locale.ROOT))
                ? name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT) : name;
        return getClass(new ResourceLocation(n));
    }

    /** Forge: whether the entity is registered under that name. */
    public static boolean isMatchingName(Entity entity, ResourceLocation name) {
        if (entity == null || name == null) return false;
        ResourceLocation key = getKey(entity);
        if (key != null) return key.equals(name);
        // 1.12.2 registered no player and no lightning, and answered for them by these names
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) {
            return "minecraft".equals(name.getNamespace()) && "player".equals(name.getPath());
        }
        return entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt
                && "minecraft".equals(name.getNamespace()) && "lightning_bolt".equals(name.getPath());
    }

    /** 1.8: the name of a numeric entity id. */
    public static String getStringFromID(int id) {
        Class<? extends Entity> cls = getClassFromID(id);
        ResourceLocation key = cls == null ? null : getKey(cls);
        return key == null ? null : getTranslationName(key);
    }

    // ------------------------------------------------------------------ by old name (1.8 to 1.10)

    /** The numeric id of an old name; an unknown one gave the pig's. */
    public static int getIDFromString(String name) {
        Class<?> cls = org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.NAME_TO_CLASS.get(name);
        int id = cls == null ? -1 : getID(cls.asSubclass(Entity.class));
        return id < 0 ? 90 : id;
    }

    public static int getEntityID(Entity entity) {
        return entity == null ? 0 : Math.max(0, getID(entity.getClass()));
    }

    public static boolean isRegistered(String name) {
        return "LightningBolt".equals(name) || org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.NAME_TO_CLASS.containsKey(name);
    }

    public static Entity createEntityByIDFromName(String name, legacyconnector.v1_12_2.net.minecraft.world.World world) {
        return org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.createEntityByName(name, world);
    }

    /** Every entity's name and the player's, for a command's error message. */
    public static String getValidTypeNames() {
        StringBuilder names = new StringBuilder();
        for (ResourceLocation name : getEntityNameList()) names.append(name).append(", ");
        return names.append("minecraft:player").toString();
    }

    /** Gives an entity a spawn egg; what the name had before. */
    protected static EntityEggInfo addSpawnInfo(String id, int primary, int secondary) {
        ResourceLocation name = new ResourceLocation(id);
        EntityEggInfo info = new EntityEggInfo(name, primary, secondary);
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(name);
        if (entry != null) entry.setEgg(info);
        return ENTITY_EGGS.put(name, info);
    }
}
