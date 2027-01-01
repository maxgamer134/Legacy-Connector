package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs;

/**
 * 1.7.10's entity id tables. Mods register through FML ({@code EntityRegistry}) or write these maps directly; an
 * {@link EntityEggInfo} put in {@link #entityEggs} for an id whose class is known becomes a modern spawn egg (in
 * either order), which is how mods such as Biomes O' Plenty gave their mobs eggs.
 */
public class EntityList {
    public static Map<String, Class<?>> stringToClassMapping = new HashMap<>();
    public static Map<Class<?>, String> classToStringMapping = new HashMap<>();
    public static Map<Integer, Class<?>> IDtoClassMapping = new HashMap<>() {
        @Override
        public Class<?> put(Integer id, Class<?> cls) {
            Class<?> old = super.put(id, cls);
            if (id != null && cls != null && entityEggs != null && entityEggs.get(id) instanceof EntityEggInfo egg) mcc$egg(cls, egg);
            return old;
        }
    };
    public static Map<Class<?>, Integer> classToIDMapping = new HashMap<>();
    public static Map<String, Integer> stringToIDMapping = new HashMap<>();

    /** Vanilla's 1.7.10 entity classes, which have no behaviour here (they are not created through these maps). */
    private static final java.util.Set<Class<?>> VANILLA = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Name, id and class (relative to net.minecraft.entity) of every entity vanilla 1.7.10 registered. */
    private static final String[][] VANILLA_ENTITIES = {
            {"Item", "1", "item.EntityItem"}, {"XPOrb", "2", "item.EntityXPOrb"}, {"LeashKnot", "8", "EntityLeashKnot"},
            {"Painting", "9", "item.EntityPainting"}, {"Arrow", "10", "projectile.EntityArrow"}, {"Snowball", "11", "projectile.EntitySnowball"},
            {"Fireball", "12", "projectile.EntityLargeFireball"}, {"SmallFireball", "13", "projectile.EntitySmallFireball"},
            {"ThrownEnderpearl", "14", "item.EntityEnderPearl"}, {"EyeOfEnderSignal", "15", "item.EntityEnderEye"},
            {"ThrownPotion", "16", "projectile.EntityPotion"}, {"ThrownExpBottle", "17", "item.EntityExpBottle"},
            {"ItemFrame", "18", "item.EntityItemFrame"}, {"WitherSkull", "19", "projectile.EntityWitherSkull"},
            {"PrimedTnt", "20", "item.EntityTNTPrimed"}, {"FallingSand", "21", "item.EntityFallingBlock"},
            {"FireworksRocketEntity", "22", "item.EntityFireworkRocket"}, {"Boat", "41", "item.EntityBoat"},
            {"MinecartRideable", "42", "item.EntityMinecartEmpty"}, {"MinecartChest", "43", "item.EntityMinecartChest"},
            {"MinecartFurnace", "44", "item.EntityMinecartFurnace"}, {"MinecartTNT", "45", "item.EntityMinecartTNT"},
            {"MinecartHopper", "46", "item.EntityMinecartHopper"}, {"MinecartSpawner", "47", "item.EntityMinecartMobSpawner"},
            {"MinecartCommandBlock", "40", "item.EntityMinecartCommandBlock"},
            {"Creeper", "50", "monster.EntityCreeper"}, {"Skeleton", "51", "monster.EntitySkeleton"}, {"Spider", "52", "monster.EntitySpider"},
            {"Giant", "53", "monster.EntityGiantZombie"}, {"Zombie", "54", "monster.EntityZombie"}, {"Slime", "55", "monster.EntitySlime"},
            {"Ghast", "56", "monster.EntityGhast"}, {"PigZombie", "57", "monster.EntityPigZombie"}, {"Enderman", "58", "monster.EntityEnderman"},
            {"CaveSpider", "59", "monster.EntityCaveSpider"}, {"Silverfish", "60", "monster.EntitySilverfish"}, {"Blaze", "61", "monster.EntityBlaze"},
            {"LavaSlime", "62", "monster.EntityMagmaCube"}, {"EnderDragon", "63", "boss.EntityDragon"}, {"WitherBoss", "64", "boss.EntityWither"},
            {"Bat", "65", "passive.EntityBat"}, {"Witch", "66", "monster.EntityWitch"}, {"Pig", "90", "passive.EntityPig"},
            {"Sheep", "91", "passive.EntitySheep"}, {"Cow", "92", "passive.EntityCow"}, {"Chicken", "93", "passive.EntityChicken"},
            {"Squid", "94", "passive.EntitySquid"}, {"Wolf", "95", "passive.EntityWolf"}, {"MushroomCow", "96", "passive.EntityMooshroom"},
            {"SnowMan", "97", "monster.EntitySnowman"}, {"Ozelot", "98", "passive.EntityOcelot"}, {"VillagerGolem", "99", "monster.EntityIronGolem"},
            {"EntityHorse", "100", "passive.EntityHorse"}, {"Villager", "120", "passive.EntityVillager"}, {"EnderCrystal", "200", "item.EntityEnderCrystal"},
    };

    static {
        // Mods read the vanilla names from these maps (Botania's shedding patterns, Thaumcraft, Mystcraft). Classes that cannot be
        // loaded here are left out.
        for (String[] e : VANILLA_ENTITIES) {
            Class<?> cls = vanillaClass(e[2]);
            if (cls == null) continue;
            int id = Integer.parseInt(e[1]);
            stringToClassMapping.put(e[0], cls);
            classToStringMapping.put(cls, e[0]);
            IDtoClassMapping.put(id, cls);
            classToIDMapping.put(cls, id);
            stringToIDMapping.put(e[0], id);
            VANILLA.add(cls);
        }
    }

    private static Class<?> vanillaClass(String relative) {
        for (String prefix : org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.api1710("net.minecraft.entity.")) {
            for (ClassLoader loader : new ClassLoader[] {EntityList.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
                if (loader == null) continue;
                try {
                    return Class.forName(prefix + relative, false, loader);
                } catch (ClassNotFoundException | LinkageError e) {
                    // try the next place
                }
            }
        }
        return null;
    }
    public static HashMap<Integer, Object> entityEggs = new LinkedHashMap<>() {
        @Override
        public Object put(Integer id, Object value) {
            Object old = super.put(id, value);
            if (!mcc$filling && id != null && value instanceof EntityEggInfo egg) {
                Class<?> cls = IDtoClassMapping.get(id);
                if (cls != null) mcc$egg(cls, egg);
            }
            return old;
        }
    };

    /** The game's own eggs go into the table; the modern game has the items. */
    private static boolean mcc$filling;

    static {
        mcc$filling = true;
        for (int[] egg : new int[][] {{50, 894731, 0}, {51, 12698049, 4802889}, {52, 3419431, 11013646}, {54, 44975, 7969893}, {55, 5349438, 8306542},
                {56, 16382457, 12369084}, {57, 15373203, 5009705}, {58, 1447446, 0}, {59, 803406, 11013646}, {60, 7237230, 3158064},
                {61, 16167425, 16775294}, {62, 3407872, 16579584}, {65, 4996656, 986895}, {66, 3407872, 5349438}, {90, 15771042, 14377823},
                {91, 15198183, 16758197}, {92, 4470310, 10592673}, {93, 10592673, 16711680}, {94, 2243405, 7375001}, {95, 14144467, 13545366},
                {96, 10489616, 12040119}, {98, 15720061, 5653556}, {100, 12623485, 15656192}, {120, 5651507, 12422002}}) {
            entityEggs.put(egg[0], new EntityEggInfo(egg[0], egg[1], egg[2]));
        }
        mcc$filling = false;
    }

    /** Called when FML registered a mod entity: an egg recorded earlier (the mod wrote the maps first) is created now. */
    public static void mcc$registered(Class<?> cls) {
        for (var e : IDtoClassMapping.entrySet()) {
            if (e.getValue() == cls && entityEggs.get(e.getKey()) instanceof EntityEggInfo egg) mcc$egg(cls, egg);
        }
    }

    private static void mcc$egg(Class<?> cls, EntityEggInfo egg) {
        if (VANILLA.contains(cls)) {
            // an egg for a vanilla mob (coremods gave the bosses, golems and the giant eggs): 1.21's own egg where it has one, else one of ours
            LegacySpawnEggs.registerVanilla(legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(classToStringMapping.get(cls)),
                    egg.primaryColor, egg.secondaryColor);
            return;
        }
        LegacySpawnEggs.register(LegacyHosts.info(cls), egg.primaryColor, egg.secondaryColor);
    }

    public static void addMapping(Class<?> cls, String name, int id) {
        org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.mapped(cls, name);
        stringToClassMapping.put(name, cls);
        classToStringMapping.put(cls, name);
        IDtoClassMapping.put(id, cls);
        classToIDMapping.put(cls, id);
        stringToIDMapping.put(name, id);
    }

    public static void addMapping(Class<?> cls, String name, int id, int primaryColor, int secondaryColor) {
        addMapping(cls, name, id);
        entityEggs.put(id, new EntityEggInfo(id, primaryColor, secondaryColor));
    }

    public static Entity createEntityByName(String name, World world) {
        Class<?> type = stringToClassMapping.get(name);
        String id = type == null ? mcc$presentId(name) : null;
        if (id != null) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("id", id);
            return mcc$createModern(tag, world);
        }
        if (type == null) org.kylebeep.legacyconnector.core.degraded.Ledgers.missName("entity", String.valueOf(name));
        return mcc$create(type, world);
    }

    public static Entity createEntityByID(int id, World world) {
        return mcc$create(getClassFromID(id), world);
    }

    public static Entity createEntityFromNBT(NBTTagCompound tag, World world) {
        if ("Minecart".equals(tag.getString("id"))) { // of 1.6 and older, one id for three
            switch (tag.getInteger("Type")) {
                case 0 -> tag.setString("id", "MinecartRideable");
                case 1 -> tag.setString("id", "MinecartChest");
                case 2 -> tag.setString("id", "MinecartFurnace");
                default -> {}
            }
            tag.removeTag("Type");
        }
        String id = tag.getString("id");
        if (world != null && world.mcc$ownWorld()) { // nothing of today's game is made there: today's ids stand for the old classes
            Entity own = mcc$create(stringToClassMapping.get(mcc$oldName(tag, id)), world);
            if (own != null) own.readFromNBT(tag);
            return own;
        }
        // Entity.writeToNBTOptional/writeMountToNBT store the modern type id ("minecraft:zombie"), which is not a 1.7.10 name:
        // recreate the modern entity from the tag and hand out its legacy view (Morph copies mobs this way and got null).
        if (id.indexOf(':') >= 0) {
            Entity modern = mcc$createModern(tag, world);
            if (modern != null) return modern;
        }
        String present = stringToClassMapping.containsKey(id) ? org.kylebeep.legacyconnector.core.entity.SavedKind.id(tag.mcc$modern(), id) : mcc$presentId(id);
        if (present == null && mcc$onlyModern(stringToClassMapping.get(id))) present = mcc$modernId(stringToClassMapping.get(id));
        if (present != null) { // the name getEntityString gave a mob the old game did not have (soul vials put it in the tag as the id), or a husk named "Zombie"
            NBTTagCompound named = (NBTTagCompound) tag.copy();
            named.setString("id", present);
            Entity modern = mcc$createModern(named, world);
            if (modern != null) return modern;
        }
        Entity e = createEntityByName(id, world);
        if (e != null) e.readFromNBT(tag);
        return e;
    }

    /** The name 1.7.10 had for what is saved under {@code id}: that one itself, the one noted with the tag, or that of the class today's entity is. */
    private static String mcc$oldName(NBTTagCompound tag, String id) {
        if (stringToClassMapping.containsKey(id)) return id;
        String noted = org.kylebeep.legacyconnector.core.entity.SavedKind.name(tag.mcc$modern(), id);
        if (noted != null) return noted;
        var type = org.kylebeep.legacyconnector.core.entity.MobNames.type(id);
        if (type != null) for (Class<?> cls : VANILLA) {
            String name = classToStringMapping.get(cls);
            if (legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(name) == type) return name;
        }
        return id;
    }

    /** The name of the entity's class; a view of one of the game's may be of a class below the game's own (a villager's). Null for none. */
    private static String mcc$name(Entity entity) {
        String name = classToStringMapping.get(entity.getClass());
        if (name != null || entity.mcc$entity == null || entity.mcc$hosted()) return name;
        for (Class<?> cls = entity.getClass().getSuperclass(); cls != null && cls != Entity.class; cls = cls.getSuperclass()) {
            if (!VANILLA.contains(cls)) continue;
            name = classToStringMapping.get(cls);
            return legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(name) == entity.mcc$entity.getType() ? name : null;
        }
        return null;
    }

    /** Notes in the tag of a saved mob what it is, where its old name says less (a husk, a stray, another mod's zombie). */
    static void mcc$noteKind(Entity entity, NBTTagCompound tag) {
        String name = mcc$name(entity);
        org.kylebeep.legacyconnector.core.entity.SavedKind.note(tag.mcc$modern(), name,
                name == null ? null : legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(name), entity.mcc$entity.getType());
    }

    /** The id of the present entity a name 1.7.10 had no class for stands for, or null. */
    private static String mcc$presentId(String name) {
        net.minecraft.world.entity.EntityType<?> type = org.kylebeep.legacyconnector.core.entity.MobNames.type(name);
        return type == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static Entity mcc$createModern(NBTTagCompound tag, World world) {
        try (var reading = new org.kylebeep.legacyconnector.core.EntityLegacyData.Reading(null,
                org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.EXTENDED_KEY, tag.mcc$modern())) {
            net.minecraft.world.level.Level level = world == null ? null : world.mcc$fullLevel();
            if (level == null) return null;
            boolean old = org.kylebeep.legacyconnector.core.entity.SavedKind.inOldWords(tag.mcc$modern());
            var from = tag.mcc$modern();
            if (old) (from = new net.minecraft.nbt.CompoundTag()).putString("id", tag.getString("id")); // the view reads the rest
            Entity made = net.minecraft.world.entity.EntityType.create(org.kylebeep.legacyconnector.core.SavedName.present(Entity.mcc$present(from, null), level.registryAccess()), level)
                    .map(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge::wrap).orElse(null);
            if (made != null && org.kylebeep.legacyconnector.core.OldKeys.changed(tag.mcc$modern())) made.readFromNBT(tag); // the present game does not know those
            else if (made != null && old) made.readFromNBT(tag);
            return made;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** One of the game's classes whose constructor makes no present entity (a boat, a dropped item, the dragon). */
    private static boolean mcc$onlyModern(Class<?> cls) {
        return cls != null && VANILLA.contains(cls) && !org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities.isVanilla(cls) && mcc$modernId(cls) != null;
    }

    private static String mcc$modernId(Class<?> cls) {
        var type = legacyconnector.v1_7_10.net.minecraft.tileentity.MobSpawnerBaseLogic.typeFor(classToStringMapping.get(cls));
        return type == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    private static Entity mcc$create(Class<?> cls, World world) {
        // the game's classes that are views of a modern entity can be created (MFR's safari nets, spawners); for the others the present entity is made
        if (cls == null) return null;
        if (mcc$onlyModern(cls) && (world == null || !world.mcc$ownWorld())) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("id", mcc$modernId(cls));
            return mcc$createModern(tag, world);
        }
        try {
            return (Entity) Declared.publicConstructor(cls, World.class).newInstance(world);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // the original printed the exception each time; once per class here: a spawner asks every few ticks
            if (mcc$failed.add(cls.getName())) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entity").warn("Cannot create the entity {}", cls.getName(),
                        e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e);
            }
            return null;
        }
    }

    private static final java.util.Set<String> mcc$failed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static int getEntityID(Entity entity) {
        Integer id = entity == null ? null : classToIDMapping.get(entity.getClass());
        if (id == null && entity != null && entity.mcc$entity != null && !(entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer)) {
            // a view of a modern mob without a class of its own (squid, mobs 1.7.10 never had): the id of its type, if it has one
            int legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.SpawnEggIds.legacyIdOf(entity.mcc$entity.getType());
            if (legacy >= 0) return legacy;
        }
        return id == null ? 0 : id;
    }

    public static Class<?> getClassFromID(int id) {
        return IDtoClassMapping.get(id);
    }

    public static String getEntityString(Entity entity) {
        if (entity == null) return null;
        String name = mcc$name(entity);
        if (name == null && entity.mcc$entity != null && !(entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer)) {
            // views of modern entities 1.7.10 had no class for
            name = org.kylebeep.legacyconnector.core.entity.MobNames.of(entity.mcc$entity.getType());
        }
        return name;
    }

    /** Names of every registered entity (the live key set, as in 1.7.10). */
    public static java.util.Set<String> func_151515_b() {
        return stringToClassMapping.keySet();
    }

    /** {@link #func_151515_b} under the name later mappings gave it (mods built against them call this). */
    public static java.util.Set<String> getEntityNameList() {
        return func_151515_b();
    }

    public static String getStringFromID(int id) {
        Class<?> cls = getClassFromID(id);
        return cls == null ? null : classToStringMapping.get(cls);
    }

    public static class EntityEggInfo {
        public final int spawnedID;
        public final int primaryColor;
        public final int secondaryColor;

        public EntityEggInfo(int id, int primaryColor, int secondaryColor) {
            this.spawnedID = id;
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
        }
    }
}
