package legacyconnector.v1_7_10.net.minecraft.tileentity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts;

/**
 * 1.7.10's spawner logic. Mods subclass it for their own spawners ({@link #getSpawnerWorld} and the coordinates, {@link #func_98267_a}
 * to signal the client) and get 1.7.10's spawning ({@link #updateSpawner}). A view of a vanilla spawner block ({@code host}) drives
 * the modern spawner instead: the entity it spawns, its settings and its ticking are the modern block entity's.
 */
public class MobSpawnerBaseLogic {
    private static final Map<String, String> VANILLA = Map.ofEntries(
            Map.entry("Zombie", "zombie"), Map.entry("Skeleton", "skeleton"), Map.entry("Spider", "spider"), Map.entry("CaveSpider", "cave_spider"),
            Map.entry("Creeper", "creeper"), Map.entry("Blaze", "blaze"), Map.entry("Silverfish", "silverfish"), Map.entry("Enderman", "enderman"),
            Map.entry("Slime", "slime"), Map.entry("PigZombie", "zombified_piglin"), Map.entry("Ghast", "ghast"), Map.entry("LavaSlime", "magma_cube"),
            Map.entry("Witch", "witch"), Map.entry("Villager", "villager"), Map.entry("Pig", "pig"), Map.entry("Cow", "cow"),
            Map.entry("Chicken", "chicken"), Map.entry("Sheep", "sheep"), Map.entry("Wolf", "wolf"), Map.entry("Bat", "bat"),
            Map.entry("Squid", "squid"), Map.entry("Ozelot", "ocelot"), Map.entry("EntityHorse", "horse"), Map.entry("Giant", "giant"),
            Map.entry("MushroomCow", "mooshroom"), Map.entry("VillagerGolem", "iron_golem"), Map.entry("SnowMan", "snow_golem"),
            Map.entry("WitherBoss", "wither"), Map.entry("EnderDragon", "ender_dragon"), Map.entry("PrimedTnt", "tnt"),
            Map.entry("XPOrb", "experience_orb"), Map.entry("Item", "item"), Map.entry("Arrow", "arrow"), Map.entry("Fireball", "fireball"),
            Map.entry("SmallFireball", "small_fireball"), Map.entry("FallingSand", "falling_block"), Map.entry("MinecartRideable", "minecart"),
            Map.entry("MinecartChest", "chest_minecart"), Map.entry("MinecartFurnace", "furnace_minecart"), Map.entry("MinecartTNT", "tnt_minecart"),
            Map.entry("MinecartHopper", "hopper_minecart"), Map.entry("MinecartSpawner", "spawner_minecart"), Map.entry("EnderCrystal", "end_crystal"),
            Map.entry("MinecartCommandBlock", "command_block_minecart"), Map.entry("Boat", "boat"), Map.entry("ItemFrame", "item_frame"),
            Map.entry("Painting", "painting"), Map.entry("WitherSkull", "wither_skull"), Map.entry("Snowball", "snowball"), Map.entry("ThrownEgg", "egg"),
            Map.entry("ThrownEnderpearl", "ender_pearl"), Map.entry("ThrownExpBottle", "experience_bottle"), Map.entry("ThrownPotion", "potion"),
            Map.entry("EyeOfEnderSignal", "eye_of_ender"), Map.entry("FireworksRocketEntity", "firework_rocket"), Map.entry("LeashKnot", "leash_knot"),
            Map.entry("LightningBolt", "lightning_bolt"), Map.entry("Minecart", "minecart"));

    private static final java.util.Set<String> UNRESOLVED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private SpawnerBlockEntity host;

    /**
     * Phantom fields: the spawner's settings. A view of a vanilla spawner block reads and writes the modern spawner's own (mods hold a spawner's
     * delay or retune it through these each tick); a mod's own spawner keeps them here.
     */
    @Deprecated
    public int spawnDelay;
    @Deprecated
    public int minSpawnDelay;
    @Deprecated
    public int maxSpawnDelay;
    @Deprecated
    public int spawnCount;
    @Deprecated
    public int maxNearbyEntities;
    @Deprecated
    public int activatingRangeFromPlayer;
    @Deprecated
    public int spawnRange;
    private final int[] mcc$settings = {20, 200, 800, 4, 6, 16, 4};
    private static final java.lang.reflect.Field[] SETTINGS = settings("spawnDelay", "minSpawnDelay", "maxSpawnDelay", "spawnCount", "maxNearbyEntities",
            "requiredPlayerRange", "spawnRange");

    private static java.lang.reflect.Field[] settings(String... names) {
        var out = new java.lang.reflect.Field[names.length];
        for (int i = 0; i < names.length; i++) {
            try {
                out[i] = net.neoforged.fml.util.ObfuscationReflectionHelper.findField(net.minecraft.world.level.BaseSpawner.class, names[i]);
            } catch (RuntimeException e) {
                // kept in the view only
            }
        }
        return out;
    }

    private int mcc$setting(int i) {
        if (host != null && SETTINGS[i] != null) {
            try {
                return SETTINGS[i].getInt(host.getSpawner());
            } catch (IllegalAccessException e) {
                // the view's value
            }
        }
        return mcc$settings[i];
    }

    private void mcc$setting(int i, int value) {
        mcc$settings[i] = value;
        if (host == null || SETTINGS[i] == null) return;
        try {
            if (SETTINGS[i].getInt(host.getSpawner()) == value) return;
            SETTINGS[i].setInt(host.getSpawner(), value);
            if (i > 0) org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(host); // the delay counts down by itself
        } catch (IllegalAccessException e) {
            // the modern spawner keeps its value
        }
    }

    public static int mcc$get$spawnDelay(MobSpawnerBaseLogic l) {
        return l.mcc$setting(0);
    }

    public static void mcc$set$spawnDelay(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(0, v);
    }

    public static int mcc$get$minSpawnDelay(MobSpawnerBaseLogic l) {
        return l.mcc$setting(1);
    }

    public static void mcc$set$minSpawnDelay(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(1, v);
    }

    public static int mcc$get$maxSpawnDelay(MobSpawnerBaseLogic l) {
        return l.mcc$setting(2);
    }

    public static void mcc$set$maxSpawnDelay(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(2, v);
    }

    public static int mcc$get$spawnCount(MobSpawnerBaseLogic l) {
        return l.mcc$setting(3);
    }

    public static void mcc$set$spawnCount(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(3, v);
    }

    public static int mcc$get$maxNearbyEntities(MobSpawnerBaseLogic l) {
        return l.mcc$setting(4);
    }

    public static void mcc$set$maxNearbyEntities(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(4, v);
    }

    public static int mcc$get$activatingRangeFromPlayer(MobSpawnerBaseLogic l) {
        return l.mcc$setting(5);
    }

    public static void mcc$set$activatingRangeFromPlayer(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(5, v);
    }

    public static int mcc$get$spawnRange(MobSpawnerBaseLogic l) {
        return l.mcc$setting(6);
    }

    public static void mcc$set$spawnRange(MobSpawnerBaseLogic l, int v) {
        l.mcc$setting(6, v);
    }

    private String entityTypeName = "Pig";
    private List potentialEntitySpawns;
    private WeightedRandomMinecart randomEntity;
    /** Rotation of the mob drawn inside the cage, this and the previous frame. */
    public double field_98287_c;
    public double field_98284_d;
    private Entity cachedEntity;

    public MobSpawnerBaseLogic() {
        this(null);
    }

    public MobSpawnerBaseLogic(SpawnerBlockEntity host) {
        this.host = host;
    }

    /** Its tile entity shows this spawner of the game from here on; a mod that holds the logic keeps it. */
    void mcc$show(SpawnerBlockEntity host) {
        this.host = host;
        cachedEntity = null;
    }

    // ------------------------------------------------------------------ what it spawns

    public void setEntityName(String name) {
        this.entityTypeName = name == null ? "" : name;
        EntityType<?> type = typeFor(entityTypeName);
        if (host == null || getRandomEntity() != null) return; // an entry goes before the name
        if (type != null) host.setEntityId(type, RandomSource.create());
        else mcc$nobody();
    }

    private void mcc$nobody() {
        org.kylebeep.legacyconnector.core.PlacedSpawner.nobody(host.getSpawner());
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(host);
    }

    /** The legacy name of the mob a vanilla spawner block (a view's host) is set to; null when it names none. */
    private String hostEntityName() {
        return legacyName(host.getSpawner().save(new net.minecraft.nbt.CompoundTag()).getCompound("SpawnData").getCompound("entity").getString("id"));
    }

    /** The 1.7.10 name of an entity's id of today; the id itself when it had none, null for no id. */
    public static String legacyName(String id) {
        ResourceLocation rl = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        if (rl == null) return null;
        if ("minecraft".equals(rl.getNamespace())) {
            for (var e : VANILLA.entrySet()) if (e.getValue().equals(rl.getPath()) && !e.getKey().equals("Minecart")) return e.getKey();
        }
        for (var e : EntityList.stringToClassMapping.entrySet()) {
            var info = LegacyHosts.info(e.getValue());
            if (info != null && rl.equals(BuiltInRegistries.ENTITY_TYPE.getKey(info.type()))) return e.getKey();
        }
        return id;
    }

    public String getEntityNameToSpawn() {
        if (getRandomEntity() == null && host != null) {
            // a vanilla spawner block: the mob is the block entity's (the view answered the default "Pig" for every spawner it was not told
            // about, so a portable spawner picked any spawner up as a pig spawner)
            String name = hostEntityName();
            if (name != null) return name;
        }
        if (getRandomEntity() == null) {
            if ("Minecart".equals(entityTypeName)) entityTypeName = "MinecartRideable";
            return entityTypeName;
        }
        return getRandomEntity().entityTypeName;
    }

    /** The modern type of a 1.7.10 entity name (vanilla names, mods' EntityList names, modern ids); null if none. */
    public static EntityType<?> typeFor(String name) {
        if (name == null || name.isEmpty()) return null;
        // never BuiltInRegistries.ENTITY_TYPE.get(id): the registry is defaulted and answers a pig for any id it does not know
        String vanilla = VANILLA.get(name);
        if (vanilla != null) {
            var found = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.withDefaultNamespace(vanilla));
            if (found.isPresent()) return found.get();
        }
        Class<?> cls = EntityList.stringToClassMapping.get(name);
        if (cls != null) {
            var info = LegacyHosts.info(cls);
            if (info != null) return info.type();
        }
        // a modern id (mods that write "minecraft:zombie" or "modid:name") or a differently cased legacy name
        ResourceLocation id = name.indexOf(':') >= 0 ? ResourceLocation.tryParse(name) : null;
        if (id != null) {
            var found = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            if (found.isPresent()) return found.get();
        }
        for (var e : VANILLA.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) return BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.withDefaultNamespace(e.getValue())).orElse(null);
        }
        for (var e : EntityList.stringToClassMapping.entrySet()) {
            if (e.getKey().equalsIgnoreCase(name)) {
                var info = LegacyHosts.info(e.getValue());
                if (info != null) return info.type();
            }
        }
        EntityType<?> present = org.kylebeep.legacyconnector.core.entity.MobNames.type(name); // a mob 1.7.10 did not have
        if (present != null) return present;
        if (UNRESOLVED.add(name)) {
            org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/Spawner")
                    .warn("Spawner entity name '{}' is not a known legacy or modern entity: the spawner keeps no mob", name);
        }
        return null;
    }

    public WeightedRandomMinecart getRandomEntity() {
        return randomEntity;
    }

    public void setRandomEntity(WeightedRandomMinecart entity) {
        boolean hadOne = randomEntity != null;
        this.randomEntity = entity;
        if (entity == null && hadOne) setEntityName(entityTypeName);
        // the modern spawner holds the mob in its own spawn data; a legacy spawn entry (Roguelike Dungeons sets one right after the name) must leave it with an id
        if (entity != null && host != null) {
            EntityType<?> type = typeFor(entity.entityTypeName);
            if (type == null) {
                mcc$nobody();
                return;
            }
            host.setEntityId(type, RandomSource.create());
            // the entry is the whole mob (equipment, name, a mod's own keys), not only its id
            var next = host.getSpawner().nextSpawnData;
            if (next == null) return;
            var spawned = next.getEntityToSpawn();
            for (String key : List.copyOf(spawned.getAllKeys())) spawned.remove(key);
            spawned.merge(mcc$data(entity, type));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(host);
        }
    }

    private static net.minecraft.nbt.CompoundTag mcc$data(WeightedRandomMinecart entry, EntityType<?> type) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.SpawnerEntities1710.entity(type, entry.field_98222_b == null ? null : entry.field_98222_b.mcc$modern());
    }

    // ------------------------------------------------------------------ where it is (mods' subclasses override these)

    public World getSpawnerWorld() {
        if (host == null || host.getLevel() == null) return null;
        return World.mcc$wrap(host.getLevel());
    }

    public int getSpawnerX() {
        return host == null ? 0 : host.getBlockPos().getX();
    }

    public int getSpawnerY() {
        return host == null ? 0 : host.getBlockPos().getY();
    }

    public int getSpawnerZ() {
        return host == null ? 0 : host.getBlockPos().getZ();
    }

    /** Signals an event to the spawner's clients (1: the spawn delay was reset); a vanilla spawner sends its block event. */
    public void func_98267_a(int id) {
        if (host != null && host.getLevel() != null) {
            host.getLevel().blockEvent(host.getBlockPos(), host.getBlockState().getBlock(), id, 0);
        }
    }

    // ------------------------------------------------------------------ spawning

    /** Whether a player is within the activation range (16 blocks by default). */
    public boolean isActivated() {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits.SPAWNER_ACTIVE.listed()) { // coremod place at its head
            Boolean answer = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.spawnerAnswer(this);
            if (answer != null) return answer;
        }
        if (host != null) {
            var level = host.getLevel();
            BlockPos p = host.getBlockPos();
            return level != null && level.hasNearbyAlivePlayer(p.getX() + 0.5D, p.getY() + 0.5D, p.getZ() + 0.5D, mcc$get$activatingRangeFromPlayer(this));
        }
        World world = getSpawnerWorld();
        return world != null && world.getClosestPlayer(getSpawnerX() + 0.5D, getSpawnerY() + 0.5D, getSpawnerZ() + 0.5D, mcc$get$activatingRangeFromPlayer(this)) != null;
    }

    /** One spawner tick: counts down, then spawns up to {@code spawnCount} mobs around the spawner (a vanilla spawner ticks its modern logic). */
    public void updateSpawner() {
        if (host != null) {
            var level = host.getLevel();
            if (level instanceof net.minecraft.server.level.ServerLevel server) host.getSpawner().serverTick(server, host.getBlockPos());
            else if (level != null) host.getSpawner().clientTick(level, host.getBlockPos());
            return;
        }
        if (!isActivated()) return;
        World world = getSpawnerWorld();
        int x = getSpawnerX(), y = getSpawnerY(), z = getSpawnerZ();
        if (world.isRemote) {
            world.spawnParticle("smoke", x + world.rand.nextFloat(), y + world.rand.nextFloat(), z + world.rand.nextFloat(), 0.0D, 0.0D, 0.0D);
            world.spawnParticle("flame", x + world.rand.nextFloat(), y + world.rand.nextFloat(), z + world.rand.nextFloat(), 0.0D, 0.0D, 0.0D);
            if (mcc$get$spawnDelay(this) > 0) mcc$set$spawnDelay(this, mcc$get$spawnDelay(this) - 1);
            field_98284_d = field_98287_c;
            field_98287_c = (field_98287_c + 1000.0F / (mcc$get$spawnDelay(this) + 200.0F)) % 360.0D;
            return;
        }
        if (mcc$get$spawnDelay(this) == -1) resetTimer();
        if (mcc$get$spawnDelay(this) > 0) {
            mcc$set$spawnDelay(this, mcc$get$spawnDelay(this) - 1);
            return;
        }
        boolean spawned = false;
        for (int i = 0; i < mcc$get$spawnCount(this); ++i) {
            Entity entity = EntityList.createEntityByName(getEntityNameToSpawn(), world);
            if (entity == null) return;
            int nearby = world.getEntitiesWithinAABB(entity.getClass(),
                    AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1).expand(mcc$get$spawnRange(this) * 2, 4.0D, mcc$get$spawnRange(this) * 2)).size();
            if (nearby >= mcc$get$maxNearbyEntities(this)) {
                resetTimer();
                return;
            }
            double ex = x + (world.rand.nextDouble() - world.rand.nextDouble()) * mcc$get$spawnRange(this);
            double ey = y + world.rand.nextInt(3) - 1;
            double ez = z + (world.rand.nextDouble() - world.rand.nextDouble()) * mcc$get$spawnRange(this);
            EntityLiving living = entity instanceof EntityLiving l ? l : null;
            entity.setLocationAndAngles(ex, ey, ez, world.rand.nextFloat() * 360.0F, 0.0F);
            if (living == null || living.getCanSpawnHere()) {
                spawnEntity(entity);
                world.playAuxSFX(2004, x, y, z, 0);
                if (living != null) living.spawnExplosionParticle();
                spawned = true;
            }
        }
        if (spawned) resetTimer();
    }

    /** {@code func_98265_a}: spawns the entity with the spawn data's NBT (or as if from an egg) and returns it. */
    public Entity spawnEntity(Entity entity) {
        return entity == null ? null : prepare(entity, Entity.mcc$get$worldObj(entity));
    }

    /** Gives the entity its data and its mounts and adds them to {@code world}; to none when that is null, for a mob that is only shown. */
    private Entity prepare(Entity entity, World world) {
        if (getRandomEntity() != null) {
            NBTTagCompound tag = new NBTTagCompound();
            entity.writeToNBTOptional(tag);
            NBTTagCompound properties = getRandomEntity().field_98222_b;
            for (String key : properties.getKeySet()) {
                NBTBase value = properties.getTag(key);
                if (value != null) tag.setTag(key, value.copy());
            }
            entity.readFromNBT(tag);
            if (world != null) world.spawnEntityInWorld(entity);
            spawnMounts(entity, tag, world);
        } else if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase && world != null) {
            if (entity instanceof EntityLiving living) living.onSpawnWithEgg(null);
            world.spawnEntityInWorld(entity);
        }
        return entity;
    }

    /** An entity to be shown. 1.7.10 made it without a world; today it needs one to be drawn and to hold things: the spawner's, which is not told of it. */
    private Entity shown(String name) {
        return EntityList.createEntityByName(name, getSpawnerWorld());
    }

    /** What the spawn data's {@code Riding} names, one below the other. */
    private void spawnMounts(Entity rider, NBTTagCompound tag, World world) {
        while (tag.hasKey("Riding", 10)) {
            NBTTagCompound below = (NBTTagCompound) tag.getCompoundTag("Riding");
            Entity mount = world == null ? shown(below.getString("id")) : EntityList.createEntityByName(below.getString("id"), world);
            if (mount != null) {
                NBTTagCompound merged = new NBTTagCompound();
                mount.writeToNBTOptional(merged);
                for (String key : below.getKeySet()) merged.setTag(key, below.getTag(key).copy());
                mount.readFromNBT(merged);
                mount.setLocationAndAngles(Entity.mcc$get$posX(rider), Entity.mcc$get$posY(rider), Entity.mcc$get$posZ(rider),
                        Entity.mcc$get$rotationYaw(rider), Entity.mcc$get$rotationPitch(rider));
                if (world != null) world.spawnEntityInWorld(mount);
                rider.mountEntity(mount);
            }
            rider = mount;
            tag = below;
            if (rider == null) return; // the original failed at the next one here
        }
    }

    private void resetTimer() {
        World world = getSpawnerWorld();
        java.util.Random rand = world != null ? world.rand : new java.util.Random();
        mcc$set$spawnDelay(this, mcc$get$maxSpawnDelay(this) <= mcc$get$minSpawnDelay(this) ? mcc$get$minSpawnDelay(this) : mcc$get$minSpawnDelay(this) + rand.nextInt(mcc$get$maxSpawnDelay(this) - mcc$get$minSpawnDelay(this)));
        if (potentialEntitySpawns != null && !potentialEntitySpawns.isEmpty()) {
            setRandomEntity((WeightedRandomMinecart) legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom.getRandomItem(rand, potentialEntitySpawns));
        }
        func_98267_a(1);
    }

    /** Client: resets the delay when the server signals a spawn (event 1). */
    public boolean setDelayToMin(int id) {
        World world = getSpawnerWorld();
        if (id == 1 && world != null && world.isRemote) {
            mcc$set$spawnDelay(this, mcc$get$minSpawnDelay(this));
            return true;
        }
        return false;
    }

    /** The mob drawn inside the cage. */
    public Entity getEntityToRender() {
        if (cachedEntity == null) {
            Entity entity = shown(getEntityNameToSpawn());
            if (entity != null) cachedEntity = prepare(entity, null);
        }
        return cachedEntity;
    }

    // ------------------------------------------------------------------ saving

    public void readFromNBT(NBTTagCompound tag) {
        if (host != null && !tag.hasKey("EntityId", 8) && tag.getCompoundTag("SpawnData").hasKey("entity", 10)) {
            // a spawner saved by the game itself
            randomEntity = null;
            potentialEntitySpawns = null;
            cachedEntity = null;
            host.getSpawner().load(host.getLevel(), host.getBlockPos(), tag.mcc$modern());
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(host);
            return;
        }
        entityTypeName = tag.getString("EntityId");
        mcc$set$spawnDelay(this, tag.getShort("Delay"));
        if (tag.hasKey("SpawnPotentials", 9)) {
            potentialEntitySpawns = new ArrayList();
            NBTTagList list = tag.getTagList("SpawnPotentials", 10);
            for (int i = 0; i < list.tagCount(); ++i) potentialEntitySpawns.add(new WeightedRandomMinecart(list.getCompoundTagAt(i)));
        } else {
            potentialEntitySpawns = null;
        }
        if (tag.hasKey("SpawnData", 10)) setRandomEntity(new WeightedRandomMinecart(tag.getCompoundTag("SpawnData"), entityTypeName));
        else setRandomEntity(null);
        if (tag.hasKey("MinSpawnDelay", 99)) {
            mcc$set$minSpawnDelay(this, tag.getShort("MinSpawnDelay"));
            mcc$set$maxSpawnDelay(this, tag.getShort("MaxSpawnDelay"));
            mcc$set$spawnCount(this, tag.getShort("SpawnCount"));
        }
        if (tag.hasKey("MaxNearbyEntities", 99)) {
            mcc$set$maxNearbyEntities(this, tag.getShort("MaxNearbyEntities"));
            mcc$set$activatingRangeFromPlayer(this, tag.getShort("RequiredPlayerRange"));
        }
        if (tag.hasKey("SpawnRange", 99)) mcc$set$spawnRange(this, tag.getShort("SpawnRange"));
        cachedEntity = null;
        if (host != null) {
            // the settings have the same names in the modern format; the mob is set by name
            var modern = tag.mcc$modern().copy();
            modern.remove("EntityId");
            modern.remove("SpawnData");
            modern.remove("SpawnPotentials");
            if (potentialEntitySpawns != null) {
                var entries = new net.minecraft.nbt.ListTag();
                for (Object o : potentialEntitySpawns) {
                    WeightedRandomMinecart entry = (WeightedRandomMinecart) o;
                    EntityType<?> type = typeFor(entry.entityTypeName);
                    if (type == null) continue;
                    var data = new net.minecraft.nbt.CompoundTag();
                    data.put("entity", mcc$data(entry, type));
                    var made = new net.minecraft.nbt.CompoundTag();
                    made.putInt("weight", Math.max(1, entry.itemWeight));
                    made.put("data", data);
                    entries.add(made);
                }
                if (!entries.isEmpty()) modern.put("SpawnPotentials", entries);
            }
            host.getSpawner().load(host.getLevel(), host.getBlockPos(), modern);
            if (getRandomEntity() != null) setRandomEntity(getRandomEntity());
            else setEntityName(entityTypeName);
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(host);
        }
    }

    public void writeToNBT(NBTTagCompound tag) {
        tag.setString("EntityId", getEntityNameToSpawn());
        tag.setShort("Delay", (short) mcc$get$spawnDelay(this));
        tag.setShort("MinSpawnDelay", (short) mcc$get$minSpawnDelay(this));
        tag.setShort("MaxSpawnDelay", (short) mcc$get$maxSpawnDelay(this));
        tag.setShort("SpawnCount", (short) mcc$get$spawnCount(this));
        tag.setShort("MaxNearbyEntities", (short) mcc$get$maxNearbyEntities(this));
        tag.setShort("RequiredPlayerRange", (short) mcc$get$activatingRangeFromPlayer(this));
        tag.setShort("SpawnRange", (short) mcc$get$spawnRange(this));
        if (getRandomEntity() != null) tag.setTag("SpawnData", getRandomEntity().field_98222_b.copy());
        if (getRandomEntity() != null || potentialEntitySpawns != null && !potentialEntitySpawns.isEmpty()) {
            NBTTagList list = new NBTTagList();
            if (potentialEntitySpawns != null && !potentialEntitySpawns.isEmpty()) {
                for (Object o : potentialEntitySpawns) list.appendTag(((WeightedRandomMinecart) o).func_98220_a());
            } else {
                list.appendTag(getRandomEntity().func_98220_a());
            }
            tag.setTag("SpawnPotentials", list);
        }
    }

    /** One weighted entry of a spawner's spawn list: an entity name and the NBT ("Properties") it spawns with. */
    public class WeightedRandomMinecart extends legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom.Item {
        public final NBTTagCompound field_98222_b;
        public final String entityTypeName;

        public WeightedRandomMinecart(NBTTagCompound tag) {
            super(tag.getInteger("Weight"));
            NBTTagCompound properties = tag.getCompoundTag("Properties");
            String type = tag.getString("Type");
            if ("Minecart".equals(type)) type = mcc$minecartName(properties);
            this.field_98222_b = properties;
            this.entityTypeName = type;
        }

        public WeightedRandomMinecart(NBTTagCompound properties, String type) {
            super(1);
            if ("Minecart".equals(type) && properties != null) type = mcc$minecartName(properties);
            this.field_98222_b = properties;
            this.entityTypeName = type;
        }

        private static String mcc$minecartName(NBTTagCompound properties) {
            if (properties == null) return "MinecartRideable";
            return switch (properties.getInteger("Type")) {
                case 1 -> "MinecartChest";
                case 2 -> "MinecartFurnace";
                default -> "MinecartRideable";
            };
        }

        public NBTTagCompound func_98220_a() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("Properties", field_98222_b);
            tag.setString("Type", entityTypeName);
            tag.setInteger("Weight", itemWeight);
            return tag;
        }
    }
}
