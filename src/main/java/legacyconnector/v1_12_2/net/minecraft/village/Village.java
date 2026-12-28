package legacyconnector.v1_12_2.net.minecraft.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 village, mapped onto the modern village structure of points of interest: its center is a meeting point (village bell), its
 * doors are the beds (homes) around it, its villagers and iron golems the ones within its radius. Player reputation and the time villagers last
 * stopped breeding are kept here and saved with the world. As in 1.12.2 a village can also be made of wooden doors alone: the ones around a mod's
 * villagers and the ones mods add themselves ({@link #addVillageDoorInfo}); its center and radius are those of its doors.
 */
public class Village implements legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable<legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound> {
    @Deprecated
    public World world;
    private World mcc$world;
    private BlockPos center = BlockPos.ORIGIN;
    private int villageRadius;
    private BlockPos centerHelper = BlockPos.ORIGIN;
    private int lastAddDoorTimestamp;
    /** The doors the game's points of interest do not know. */
    private final List<VillageDoorInfo> villageDoorInfoList = new ArrayList<>();
    /** Whether the village is a meeting point, whose center stays where it is and whose homes are doors too. */
    private boolean mcc$bell;
    private int mcc$golems;
    @Deprecated
    public int numIronGolems;
    private final Map<java.util.UUID, Integer> playerReputation = new HashMap<>();
    private int tickCounter;
    private int noBreedTicks;

    public Village() {
    }

    public Village(World world) {
        this.mcc$world = world;
    }

    public static Village mcc$at(World world, BlockPos center) {
        Village v = new Village(world);
        v.center = center;
        v.villageRadius = 32;
        v.mcc$bell = true;
        return v;
    }

    public static World mcc$get$world(Village v) {
        return v.mcc$world;
    }

    public static void mcc$set$world(Village v, World w) {
        v.mcc$world = w;
    }

    public static int mcc$get$numIronGolems(Village v) {
        return v.mcc$count(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityIronGolem.class);
    }

    public static void mcc$set$numIronGolems(Village v, int n) {
    }

    public void setWorld(World world) {
        this.mcc$world = world;
    }

    private net.minecraft.server.level.ServerLevel mcc$level() {
        return mcc$world != null && mcc$world.mcc$level() instanceof net.minecraft.server.level.ServerLevel s ? s : null;
    }

    /** Mods' own villagers and golems included. */
    private int mcc$count(Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity> type) {
        if (mcc$level() == null) return 0;
        return mcc$world.getEntitiesWithinAABB(type, new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(center.getX() - villageRadius, center.getY() - 4,
                center.getZ() - villageRadius, center.getX() + villageRadius, center.getY() + 4, center.getZ() + villageRadius)).size();
    }

    private List<net.minecraft.core.BlockPos> mcc$homes() {
        var level = mcc$level();
        if (level == null || !mcc$bell) return List.of();
        return level.getPoiManager().findAll(h -> h.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME), p -> true, center.mcc$modern(),
                villageRadius, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY).toList();
    }

    /**
     * One village tick: forgets aggressors that are dead or older than 300 ticks, and every 20 ticks what it thinks of the players once no villager
     * is left. Doors that are gone or that no villager was near for 1200 ticks are forgotten, and a village of more than 20 doors alone gets an iron
     * golem now and then, one for every ten villagers; around a meeting point the modern villagers call the golems.
     */
    public void tick(int tickCounter) {
        this.tickCounter = tickCounter;
        if (mcc$world != null) removeDeadAndOutOfRangeDoors();
        if (!mcc$bell && mcc$level() != null && villageDoorInfoList.size() > 20) {
            if (tickCounter % 30 == 0) mcc$golems = mcc$count(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityIronGolem.class);
            if (mcc$world.rand.nextInt(7000) == 0 && mcc$golems < getNumVillagers() / 10) {
                var at = findRandomSpawnPos(center, 2, 4, 2);
                if (at != null) {
                    var golem = new legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityIronGolem(mcc$world);
                    golem.setPosition(at.x, at.y, at.z);
                    mcc$world.spawnEntity(golem);
                    ++mcc$golems;
                }
            }
        }
        mcc$forgetAggressors();
        if (tickCounter % 20 == 0 && !playerReputation.isEmpty() && getNumVillagers() == 0) {
            var level = mcc$level();
            if (level == null || !org.kylebeep.legacyconnector.core.PendingEntities.around(level, center.getX(), center.getZ(), villageRadius)) playerReputation.clear();
        }
    }

    private void removeDeadAndOutOfRangeDoors() {
        boolean reset = mcc$world.rand.nextInt(50) == 0;
        boolean changed = false;
        for (var it = villageDoorInfoList.iterator(); it.hasNext();) {
            VillageDoorInfo door = it.next();
            if (reset) door.resetDoorOpeningRestrictionCounter();
            if (!mcc$world.isBlockLoaded(door.getDoorBlockPos())) continue;
            if (VillageCollection.mcc$woodenDoor(mcc$world, door.getDoorBlockPos()) && Math.abs(tickCounter - door.getLastActivityTimestamp()) <= 1200) continue;
            centerHelper = centerHelper.subtract(door.getDoorBlockPos());
            changed = true;
            door.setIsDetachedFromVillageFlag(true);
            it.remove();
        }
        if (changed) updateVillageRadiusAndCenter();
    }

    public void addVillageDoorInfo(VillageDoorInfo doorInfo) {
        villageDoorInfoList.add(doorInfo);
        centerHelper = centerHelper.add(doorInfo.getDoorBlockPos());
        updateVillageRadiusAndCenter();
        lastAddDoorTimestamp = doorInfo.getLastActivityTimestamp();
    }

    /** The center is the average of the doors, the radius reaches the farthest door (at least 32); a meeting point keeps its own. */
    private void updateVillageRadiusAndCenter() {
        if (mcc$bell) return;
        int n = villageDoorInfoList.size();
        if (n == 0) {
            center = BlockPos.ORIGIN;
            villageRadius = 0;
            return;
        }
        center = new BlockPos(centerHelper.getX() / n, centerHelper.getY() / n, centerHelper.getZ() / n);
        int farthest = 0;
        for (VillageDoorInfo door : villageDoorInfoList) farthest = Math.max(door.getDistanceToDoorBlockSq(center), farthest);
        villageRadius = Math.max(32, (int) Math.sqrt(farthest) + 1);
    }

    boolean mcc$isBell() {
        return mcc$bell;
    }

    private void mcc$forgetAggressors() {
        if (mcc$aggressors.isEmpty()) return;
        var level = mcc$level();
        long now = level == null ? 0L : level.getGameTime();
        mcc$aggressors.removeIf(rec -> now - (Long) rec[1] > 300L || !((legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) rec[0]).isEntityAlive());
    }

    public BlockPos getCenter() {
        return center;
    }

    public int getVillageRadius() {
        return villageRadius;
    }

    public int getNumVillageDoors() {
        return mcc$homes().size() + villageDoorInfoList.size();
    }

    public int getTicksSinceLastDoorAdding() {
        return tickCounter - lastAddDoorTimestamp;
    }

    public int getNumVillagers() {
        return mcc$count(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class);
    }

    public boolean isBlockPosWithinSqVillageRadius(BlockPos pos) {
        return center.distanceSq(pos) < (double) (villageRadius * villageRadius);
    }

    public List<VillageDoorInfo> getVillageDoorInfoList() {
        if (!mcc$bell) return villageDoorInfoList;
        List<VillageDoorInfo> out = new ArrayList<>(villageDoorInfoList);
        for (var p : mcc$homes()) out.add(new VillageDoorInfo(BlockPos.mcc$of(p), legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.NORTH, tickCounter));
        return out;
    }

    public VillageDoorInfo getNearestDoor(BlockPos pos) {
        VillageDoorInfo best = null;
        int bestDist = Integer.MAX_VALUE;
        for (VillageDoorInfo d : getVillageDoorInfoList()) {
            int dist = d.getDistanceToDoorBlockSq(pos);
            if (dist < bestDist) {
                best = d;
                bestDist = dist;
            }
        }
        return best;
    }

    /** The door to go to: the least crowded one within 16 blocks, else the nearest; not one whose way is blocked. */
    public VillageDoorInfo getDoorInfo(BlockPos pos) {
        VillageDoorInfo best = null;
        int bestScore = Integer.MAX_VALUE;
        for (VillageDoorInfo door : getVillageDoorInfoList()) {
            int distance = door.getDistanceToDoorBlockSq(pos);
            int score = distance > 256 ? distance * 1000 : door.getDoorOpeningRestrictionCounter();
            if (score < bestScore && (!villageDoorInfoList.contains(door) || mcc$open(door))) {
                best = door;
                bestScore = score;
            }
        }
        return best;
    }

    /** Whether one can walk through the door: the two blocks before and behind it are free. */
    private boolean mcc$open(VillageDoorInfo door) {
        var inside = door.getInsideDirection();
        BlockPos at = door.getDoorBlockPos();
        return mcc$passable(at.offset(inside, 1)) && mcc$passable(at.offset(inside, -1)) && mcc$passable(at.up().offset(inside, 1)) && mcc$passable(at.up().offset(inside, -1));
    }

    private boolean mcc$passable(BlockPos pos) {
        return mcc$world.getBlockState(pos).getBlock().isPassable(mcc$world, pos);
    }

    public VillageDoorInfo getExistedDoor(BlockPos pos) {
        if (center.distanceSq(pos) > (double) (villageRadius * villageRadius)) return null;
        for (VillageDoorInfo d : getVillageDoorInfoList()) {
            if (d.getDoorBlockPos().getX() == pos.getX() && d.getDoorBlockPos().getZ() == pos.getZ() && Math.abs(d.getDoorBlockPos().getY() - pos.getY()) <= 1) return d;
        }
        return null;
    }

    /** A random spot in the village where an entity of that size fits (1.12: ten tries). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d findRandomSpawnPos(BlockPos pos, int x, int y, int z) {
        var level = mcc$level();
        java.util.Random rand = new java.util.Random();
        for (int i = 0; i < 10; ++i) {
            BlockPos p = pos.add(rand.nextInt(16) - 8, rand.nextInt(6) - 3, rand.nextInt(16) - 8);
            if (isBlockPosWithinSqVillageRadius(p) && level != null && level.noCollision(new net.minecraft.world.phys.AABB(p.getX(), p.getY(), p.getZ(),
                    p.getX() + x, p.getY() + y, p.getZ() + z)) && level.getBlockState(p.mcc$modern().below()).isSolid()) {
                return new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(p.getX(), p.getY(), p.getZ());
            }
        }
        return null;
    }

    /** Entities that attacked the village or its villagers and when (game time); they are forgotten after 300 ticks (1.12). */
    private final java.util.List<Object[]> mcc$aggressors = new java.util.ArrayList<>();

    /** The aggressor of the village nearest to the defender (1.12: the village's recorded attackers that are still alive and recent), or null. */
    public legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase findNearestVillageAggressor(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase defender) {
        mcc$forgetAggressors();
        double best = Double.MAX_VALUE;
        legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase found = null;
        for (var rec : mcc$aggressors) {
            var who = (legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) rec[0];
            double d = who.getDistanceSq(defender);
            if (d <= best) {
                found = who;
                best = d;
            }
        }
        return found;
    }

    /** The nearest player whose reputation in the village is low enough to be attacked on sight by the village's defender, or null. */
    public legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer getNearestTargetPlayer(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase defender) {
        World w = mcc$world;
        if (w == null || defender == null) return null;
        double best = Double.MAX_VALUE;
        legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer found = null;
        for (var p : World.mcc$get$playerEntities(w)) {
            if (p == null || !isPlayerReputationTooLow(p.getName()) && !isPlayerReputationTooLow(p.getUniqueID())) continue;
            double d = p.getDistanceSq(defender);
            if (d <= best) {
                found = p;
                best = d;
            }
        }
        return found;
    }

    public boolean isPlayerReputationTooLow(java.util.UUID id) {
        return getPlayerReputation(id) <= -15;
    }

    public void addOrRenewAgressor(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        var m = entity == null ? null : entity.mcc$entity;
        var level = mcc$level();
        if (entity != null && level != null) {
            mcc$aggressors.removeIf(rec -> rec[0] == entity);
            mcc$aggressors.add(new Object[] {entity, level.getGameTime()});
        }
        if (m instanceof net.minecraft.world.entity.LivingEntity l && level != null) {
            var c = center.mcc$modern();
            for (var golem : level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, new net.minecraft.world.phys.AABB(c).inflate(villageRadius))) {
                if (golem.getTarget() == null) golem.setTarget(l);
            }
        }
    }

    /** The player's id by the server's name list, or the id an offline player of that name has. */
    private java.util.UUID findUUID(String name) {
        var server = mcc$world == null ? null : mcc$world.getMinecraftServer();
        var profile = server == null ? null : server.getPlayerProfileCache().getGameProfileForUsername(name);
        return profile == null ? legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.getOfflineUUID(name) : profile.getId();
    }

    public int getPlayerReputation(String name) {
        return getPlayerReputation(findUUID(name));
    }

    public int getPlayerReputation(java.util.UUID id) {
        Integer r = playerReputation.get(id);
        return r == null ? 0 : r;
    }

    public int modifyPlayerReputation(String name, int amount) {
        return modifyPlayerReputation(findUUID(name), amount);
    }

    public int modifyPlayerReputation(java.util.UUID id, int amount) {
        int r = net.minecraft.util.Mth.clamp(getPlayerReputation(id) + amount, -30, 10);
        playerReputation.put(id, r);
        return r;
    }

    public boolean isPlayerReputationTooLow(String name) {
        return isPlayerReputationTooLow(findUUID(name));
    }

    public void setDefaultPlayerReputation(int reputation) {
        for (java.util.UUID id : playerReputation.keySet()) modifyPlayerReputation(id, reputation);
    }

    /** Villagers breed, except in the 3600 ticks after {@link #endMatingSeason} (a villager was killed by a monster). */
    public boolean isMatingSeason() {
        return noBreedTicks == 0 || tickCounter - noBreedTicks >= 3600;
    }

    public void endMatingSeason() {
        noBreedTicks = tickCounter;
    }

    /** The layer's own key: the village is a meeting point. */
    private static final String MCC_BELL = "LCMeeting";

    /** Whether the village holds something the world's points of interest do not know. */
    boolean mcc$hasState() {
        return noBreedTicks != 0 || !playerReputation.isEmpty() || !villageDoorInfoList.isEmpty();
    }

    /** 1.12.2's keys, without the counts and a meeting point's homes, which are taken from the world each time. */
    public void writeVillageDataToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        compound.setInteger("Radius", villageRadius);
        compound.setInteger("Tick", tickCounter);
        compound.setInteger("MTick", noBreedTicks);
        compound.setInteger("CX", center.getX());
        compound.setInteger("CY", center.getY());
        compound.setInteger("CZ", center.getZ());
        if (mcc$bell) compound.setBoolean(MCC_BELL, true);
        compound.setInteger("Stable", lastAddDoorTimestamp);
        compound.setInteger("ACX", centerHelper.getX());
        compound.setInteger("ACY", centerHelper.getY());
        compound.setInteger("ACZ", centerHelper.getZ());
        var doors = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (VillageDoorInfo info : villageDoorInfoList) {
            var door = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            door.setInteger("X", info.getDoorBlockPos().getX());
            door.setInteger("Y", info.getDoorBlockPos().getY());
            door.setInteger("Z", info.getDoorBlockPos().getZ());
            door.setInteger("IDX", info.getInsideOffsetX());
            door.setInteger("IDZ", info.getInsideOffsetZ());
            door.setInteger("TS", info.getLastActivityTimestamp());
            doors.appendTag(door);
        }
        compound.setTag("Doors", doors);
        var players = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        playerReputation.forEach((id, reputation) -> {
            var player = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            player.setString("UUID", id.toString());
            player.setInteger("S", reputation);
            players.appendTag(player);
        });
        compound.setTag("Players", players);
    }

    public void readVillageDataFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        villageRadius = compound.getInteger("Radius");
        tickCounter = compound.getInteger("Tick");
        noBreedTicks = compound.getInteger("MTick");
        center = new BlockPos(compound.getInteger("CX"), compound.getInteger("CY"), compound.getInteger("CZ"));
        lastAddDoorTimestamp = compound.getInteger("Stable");
        centerHelper = new BlockPos(compound.getInteger("ACX"), compound.getInteger("ACY"), compound.getInteger("ACZ"));
        // the layer's older saves held meeting points only, without a list of doors
        mcc$bell = compound.getBoolean(MCC_BELL) || !compound.hasKey("Doors");
        var doors = compound.getTagList("Doors", 10);
        for (int i = 0; i < doors.tagCount(); ++i) {
            var door = doors.getCompoundTagAt(i);
            villageDoorInfoList.add(new VillageDoorInfo(new BlockPos(door.getInteger("X"), door.getInteger("Y"), door.getInteger("Z")), door.getInteger("IDX"),
                    door.getInteger("IDZ"), door.getInteger("TS")));
        }
        var players = compound.getTagList("Players", 10);
        for (int i = 0; i < players.tagCount(); ++i) {
            var player = players.getCompoundTagAt(i);
            playerReputation.put(player.hasKey("UUID") ? java.util.UUID.fromString(player.getString("UUID")) : findUUID(player.getString("Name")), player.getInteger("S"));
        }
    }

    public boolean isAnnihilated() {
        return getNumVillageDoors() == 0;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound serializeNBT() {
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        writeVillageDataToNBT(tag);
        return tag;
    }

    @Override
    public void deserializeNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound nbt) {
        readVillageDataFromNBT(nbt);
    }

    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        return null;
    }

    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        return false;
    }
}
