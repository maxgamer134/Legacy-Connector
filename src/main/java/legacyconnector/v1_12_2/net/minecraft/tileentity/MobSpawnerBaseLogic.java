package legacyconnector.v1_12_2.net.minecraft.tileentity;

import java.lang.reflect.Field;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.WeightedSpawnerEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.BaseSpawner;

/**
 * 1.12.2's spawner logic. The spawning itself is the modern game's {@link BaseSpawner} (same rules, same saved keys): mods' subclasses
 * (spawner tile entities, spawner minecarts) get one of their own, a view of a game spawner uses the spawner's. The 1.12 fields hold the
 * settings; they are written to the modern spawner before it runs and read back after.
 */
public abstract class MobSpawnerBaseLogic {
    private int spawnDelay = 20;
    private WeightedSpawnerEntity spawnData = new WeightedSpawnerEntity();
    /** The weighted entities the spawner may make (its {@code SpawnPotentials}, 1.12 entry format; read on load). */
    protected java.util.List<WeightedSpawnerEntity> potentialSpawns = new java.util.ArrayList<>();
    private double mobRotation;
    private double prevMobRotation;
    private int minSpawnDelay = 200;
    private int maxSpawnDelay = 800;
    private int spawnCount = 4;
    private Entity cachedEntity;
    private int maxNearbyEntities = 6;
    private int activatingRangeFromPlayer = 16;
    private int spawnRange = 4;
    private BaseSpawner mcc$spawner;
    private boolean mcc$view;

    public MobSpawnerBaseLogic() {
        this.mcc$spawner = new Own(this);
        this.mcc$view = false;
    }

    /** The spawner of a mod's own logic. */
    public static final class Own extends BaseSpawner {
        private final MobSpawnerBaseLogic logic;

        private Own(MobSpawnerBaseLogic logic) {
            this.logic = logic;
        }

        public MobSpawnerBaseLogic logic() {
            return logic;
        }

        @Override
        public void broadcastEvent(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int eventId) {
            logic.broadcastEvent(eventId);
        }
    }

    /** The logic of a game spawner (its settings are the modern spawner's). */
    protected MobSpawnerBaseLogic(BaseSpawner modern) {
        this.mcc$spawner = modern;
        this.mcc$view = true;
        mcc$pull();
    }

    /** Its tile entity shows this spawner of the game from here on; a mod that holds the logic keeps it. */
    final void mcc$show(BaseSpawner modern) {
        mcc$spawner = modern;
        mcc$view = true;
        mcc$pull();
    }

    public BaseSpawner mcc$modern() {
        return mcc$spawner;
    }

    private static final String[] FIELDS = {"spawnDelay", "minSpawnDelay", "maxSpawnDelay", "spawnCount", "maxNearbyEntities", "requiredPlayerRange", "spawnRange"};
    private static Field[] fields;

    private static synchronized Field[] fields() {
        if (fields == null) {
            Field[] out = new Field[FIELDS.length];
            for (int i = 0; i < FIELDS.length; i++) {
                try {
                    out[i] = BaseSpawner.class.getDeclaredField(FIELDS[i]);
                    out[i].setAccessible(true);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    out[i] = null;
                }
            }
            fields = out;
        }
        return fields;
    }

    private int[] mcc$values() {
        return new int[] {spawnDelay, minSpawnDelay, maxSpawnDelay, spawnCount, maxNearbyEntities, activatingRangeFromPlayer, spawnRange};
    }

    /** Writes the 1.12 settings into the modern spawner. */
    public void mcc$push() {
        Field[] f = fields();
        int[] v = mcc$values();
        for (int i = 0; i < f.length; i++) {
            try {
                if (f[i] != null) f[i].setInt(mcc$spawner, v[i]);
            } catch (IllegalAccessException e) {
                // left as the modern spawner has it
            }
        }
    }

    /** Reads the settings and the rotation of the mob in the cage from the modern spawner. */
    public void mcc$pull() {
        Field[] f = fields();
        int[] v = new int[f.length];
        for (int i = 0; i < f.length; i++) {
            try {
                v[i] = f[i] == null ? mcc$values()[i] : f[i].getInt(mcc$spawner);
            } catch (IllegalAccessException e) {
                v[i] = mcc$values()[i];
            }
        }
        spawnDelay = v[0];
        minSpawnDelay = v[1];
        maxSpawnDelay = v[2];
        spawnCount = v[3];
        maxNearbyEntities = v[4];
        activatingRangeFromPlayer = v[5];
        spawnRange = v[6];
        mobRotation = mcc$spawner.getSpin();
        prevMobRotation = mcc$spawner.getoSpin();
    }

    private net.minecraft.world.level.Level mcc$level() {
        World w = getSpawnerWorld();
        return w == null ? null : w.mcc$level();
    }

    /**
     * The level handed to the modern spawner when its data changes: none off the server thread (a structure placed during chunk
     * generation), because the spawner's block update then asks the real level for the chunk that is still being generated and the
     * generator waits for itself (Atum's tombs, Dungeon Tactics' waggons: world creation stopped for good). A world that reaches its blocks
     * through a generation region is recognised by that, without asking for the real level at all.
     */
    private net.minecraft.world.level.Level mcc$spawnerLevel() {
        World w = getSpawnerWorld();
        if (w == null || !(w.mcc$access() instanceof net.minecraft.world.level.Level)) return null;
        var level = w.mcc$levelObject();
        return level instanceof net.minecraft.server.level.ServerLevel server && !server.getServer().isSameThread() ? null : level;
    }

    private net.minecraft.core.BlockPos mcc$pos() {
        BlockPos p = getSpawnerPosition();
        return p == null ? net.minecraft.core.BlockPos.ZERO : new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ());
    }

    /** The entity this spawner makes (its id). */
    public ResourceLocation getEntityId() {
        String id = spawnData.getNbt().getString("id");
        return id == null || id.isEmpty() ? null : new ResourceLocation(id);
    }

    /** 1.8 to 1.10: the old name of the entity ("Pig"). */
    public String getEntityNameToSpawn() {
        ResourceLocation id = getEntityId();
        String old = id == null ? null : org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.oldNameOf(id);
        return old == null ? "Pig" : old;
    }

    public void setEntityId(ResourceLocation id) {
        if (id == null) return;
        spawnData.getNbt().setString("id", id.toString());
        var modernId = net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.modernEntityId(id.toString())));
        var type = modernId == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(modernId).orElse(null);
        if (type != null) {
            // off the server thread (a structure placed during generation) the level's random is not used: it throws when two threads share it
            var level = mcc$spawnerLevel();
            mcc$spawner.setEntityId(type, level, level == null ? net.minecraft.util.RandomSource.create() : level.getRandom(), mcc$pos());
        } else {
            org.kylebeep.legacyconnector.core.PlacedSpawner.nobody(mcc$spawner);
        }
        cachedEntity = null;
    }

    /** True when a player is close enough for the spawner to work. */
    public boolean isActivated() {
        var level = mcc$level();
        BlockPos p = getSpawnerPosition();
        return level != null && p != null && level.hasNearbyAlivePlayer(p.getX() + 0.5D, p.getY() + 0.5D, p.getZ() + 0.5D, activatingRangeFromPlayer);
    }

    /** A spawner of a mod that was told nothing makes what its settings say, a pig unless changed, as in 1.12.2 (the modern one makes nothing). */
    private void mcc$default() {
        if (!mcc$view && mcc$spawner.nextSpawnData == null && potentialSpawns.isEmpty()) setEntityId(getEntityId());
    }

    /** One tick of the spawner: the modern spawner's client spin or server spawning. */
    public void updateSpawner() {
        var level = mcc$level();
        if (level == null) return;
        mcc$default();
        mcc$push();
        if (level instanceof net.minecraft.server.level.ServerLevel server) mcc$spawner.serverTick(server, mcc$pos());
        else mcc$spawner.clientTick(level, mcc$pos());
        mcc$pull();
    }

    /** Waits a new random delay before the next spawn. */
    public void resetTimer() {
        if (maxSpawnDelay <= minSpawnDelay) {
            spawnDelay = minSpawnDelay;
        } else {
            var level = mcc$spawnerLevel(); // the level's random numbers belong to its own thread
            java.util.Random r = new java.util.Random();
            spawnDelay = minSpawnDelay + (level == null ? r.nextInt(maxSpawnDelay - minSpawnDelay) : level.getRandom().nextInt(maxSpawnDelay - minSpawnDelay));
        }
        mcc$push();
        broadcastEvent(1);
    }

    /**
     * 1.8.9 saved the mob's name beside its data ({@code EntityId}, {@code SpawnData}) and {@code {Type, Properties, Weight}} entries; since 1.9 the data
     * holds the id. Only for the mods of 1.8: this method of 1.9 and later did not know the old keys.
     */
    private NBTTagCompound mcc$since19(NBTTagCompound tag) {
        if (!tag.hasKey("EntityId", 8) || !org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor().startsWith("1.8")) return tag;
        NBTTagCompound out = tag.copy();
        out.removeTag("EntityId");
        out.setTag("SpawnData", new WeightedRandomMinecart(tag.getCompoundTag("SpawnData"), tag.getString("EntityId")).mcc$entry().getNbt());
        if (tag.hasKey("SpawnPotentials", 9)) {
            var from = tag.getTagList("SpawnPotentials", 10);
            var to = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
            for (int i = 0; i < from.tagCount(); i++) {
                var entry = from.getCompoundTagAt(i);
                to.appendTag(entry.hasKey("Type", 8) ? new WeightedRandomMinecart(entry).mcc$entry().toCompoundTag() : entry.copy());
            }
            out.setTag("SpawnPotentials", to);
        }
        return out;
    }

    public void readFromNBT(NBTTagCompound saved) {
        NBTTagCompound compound = mcc$since19(saved);
        var modern = org.kylebeep.legacyconnector.v1_12_2.bridge.SpawnerNbt1122.toModern(compound.mcc$modern());
        var nbt = new NBTTagCompound(org.kylebeep.legacyconnector.v1_12_2.bridge.SpawnerNbt1122.toLegacy(compound.mcc$modern()));
        mcc$spawner.load(mcc$spawnerLevel(), mcc$pos(), modern);
        if (nbt.hasKey("SpawnData", 10)) spawnData = new WeightedSpawnerEntity(1, nbt.getCompoundTag("SpawnData"));
        potentialSpawns.clear();
        if (nbt.hasKey("SpawnPotentials", 9)) {
            var list = nbt.getTagList("SpawnPotentials", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                var entry = list.getCompoundTagAt(i);
                if (entry.hasKey("Entity", 10)) potentialSpawns.add(new WeightedSpawnerEntity(entry));
            }
        }
        if (!nbt.hasKey("SpawnData", 10) && legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.getTotalWeight(potentialSpawns) > 0) {
            // 1.12.2 took one of the list at once. A new entry: the one there may be an entry of the list itself
            mcc$spawner.nextSpawnData = new net.minecraft.world.level.SpawnData();
            setNextSpawnData(legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.getRandomItem(new java.util.Random(), potentialSpawns));
        }
        mcc$pull();
        cachedEntity = null;
    }

    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        if (getEntityId() == null) return compound;
        mcc$default();
        mcc$push();
        var tag = org.kylebeep.legacyconnector.v1_12_2.bridge.SpawnerNbt1122.toLegacy(mcc$spawner.save(new net.minecraft.nbt.CompoundTag()));
        for (String key : tag.getAllKeys()) compound.mcc$modern().put(key, tag.get(key).copy());
        return compound;
    }

    /** The entity drawn spinning inside the cage. */
    public Entity getCachedEntity() {
        var level = mcc$level();
        if (cachedEntity == null && level != null) {
            mcc$default();
            var modern = mcc$spawner.getOrCreateDisplayEntity(level, mcc$pos());
            cachedEntity = modern == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
        }
        return cachedEntity;
    }

    /** A block event of the spawner: 1 resets the delay to the minimum on the client. */
    public boolean setDelayToMin(int delay) {
        World world = getSpawnerWorld(); // its side only: a structure may be laid out on a thread that must not ask for the level
        if (delay == 1 && world != null && world.isRemote) {
            spawnDelay = minSpawnDelay;
            mcc$push();
            return true;
        }
        return false;
    }

    public void setNextSpawnData(WeightedSpawnerEntity p_184993_1_) {
        if (p_184993_1_ == null) return;
        spawnData = p_184993_1_;
        String id = p_184993_1_.getNbt().getString("id");
        if (id == null || id.isEmpty()) {
            org.kylebeep.legacyconnector.core.PlacedSpawner.nobody(mcc$spawner);
            return;
        }
        setEntityId(new ResourceLocation(id));
        // the entry is the whole entity (equipment, name, a mod's own keys), not only its id
        var next = mcc$spawner.nextSpawnData;
        if (next == null) return;
        var target = next.getEntityToSpawn();
        for (String key : java.util.List.copyOf(target.getAllKeys())) if (!"id".equals(key)) target.remove(key);
        var data = org.kylebeep.legacyconnector.v1_12_2.bridge.SpawnerNbt1122.entity(p_184993_1_.getNbt().mcc$modern());
        for (String key : data.getAllKeys()) if (!"id".equals(key)) target.put(key, data.get(key).copy());
    }

    /** 1.8's entry of a spawner's list: the entity's old name and its data ({@link WeightedSpawnerEntity} since 1.9). */
    public class WeightedRandomMinecart extends legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.Item {
        private final NBTTagCompound nbtData;
        private final String entityType;

        public WeightedRandomMinecart(NBTTagCompound tagCompoundIn) {
            this(tagCompoundIn.getCompoundTag("Properties"), tagCompoundIn.getString("Type"), tagCompoundIn.getInteger("Weight"));
        }

        public WeightedRandomMinecart(NBTTagCompound tagCompoundIn, String type) {
            this(tagCompoundIn, type, 1);
        }

        private WeightedRandomMinecart(NBTTagCompound data, String type, int weight) {
            super(weight);
            this.nbtData = data;
            this.entityType = type;
        }

        public NBTTagCompound toNBT() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("Properties", nbtData);
            tag.setString("Type", entityType);
            tag.setInteger("Weight", itemWeight);
            return tag;
        }

        private WeightedSpawnerEntity mcc$entry() {
            var data = nbtData == null ? new NBTTagCompound() : nbtData.copy();
            ResourceLocation id = org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194.keyOfName(entityType);
            data.setString("id", id != null ? id.toString() : entityType);
            return new WeightedSpawnerEntity(itemWeight, data);
        }
    }

    private WeightedRandomMinecart mcc$randomEntity;

    /** 1.8: the entry the spawner spawns next, null when it only has a name. */
    private WeightedRandomMinecart getRandomEntity() {
        return mcc$randomEntity;
    }

    /** 1.8: what the spawner spawns next, with its data. */
    public void setRandomEntity(WeightedRandomMinecart entry) {
        mcc$randomEntity = entry;
        if (entry != null) setNextSpawnData(entry.mcc$entry());
    }

    public abstract void broadcastEvent(int id);

    public abstract World getSpawnerWorld();

    public abstract BlockPos getSpawnerPosition();

    public double getMobRotation() {
        return mobRotation;
    }

    public double getPrevMobRotation() {
        return prevMobRotation;
    }

    /** Forge: the entity a spawner minecart spawns from (null for block spawners). */
    public Entity getSpawnerEntity() {
        return null;
    }
}
