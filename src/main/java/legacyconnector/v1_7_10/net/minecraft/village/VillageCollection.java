package legacyconnector.v1_7_10.net.minecraft.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDoor;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10's per-world village registry. Modern villages are points of interest: each meeting point (a bell) is a village centre and
 * the homes (beds) around it are its doors. Villages are found on demand on the server thread and kept per meeting point, so
 * reputations and aggressors last; elsewhere (clients, generation threads) no village is found. As in 1.7.10 the villagers of a mod that report
 * where they are ({@link #addVillagerPosition}) make villages of the wooden doors around them, or add those doors to the village next to them.
 */
public class VillageCollection extends legacyconnector.v1_7_10.net.minecraft.world.WorldSavedData {
    /** How far around a meeting point its homes count as the village's doors (1.7.10 villages reached 32 blocks). */
    private static final int MCC_REACH = 32;

    /** The layer's own key: the meeting point (packed) of a village that is one. */
    private static final String MCC_MEETING = "LCMeeting";

    private World worldObj;
    private final List<Village> villageList = new ArrayList<>();
    final Map<Long, Village> mcc$byMeetingPoint = new HashMap<>();
    /** Villages of meeting points read from the save, until their meeting point is found again (its homes are looked up anew then). */
    final Map<Long, Village> mcc$saved = new HashMap<>();
    private final List<ChunkCoordinates> villagerPositionsList = new ArrayList<>();
    private final List<VillageDoorInfo> newDoors = new ArrayList<>();
    private int tickCounter;

    public VillageCollection(String name) {
        super(name);
    }

    public VillageCollection(World world) {
        super("villages");
        this.worldObj = world;
        markDirty();
    }

    public VillageCollection() {
        this("villages");
    }

    public void func_82566_a(World world) {
        this.worldObj = world;
        for (Village v : villageList) v.func_82691_a(world);
    }

    public List<Village> getVillageList() {
        mcc$refresh(null, 0);
        return villageList;
    }

    /** The nearest village whose centre is within its radius plus {@code radius} of the point, or null. */
    public Village findNearestVillage(int x, int y, int z, int radius) {
        mcc$refresh(new net.minecraft.core.BlockPos(x, y, z), radius + MCC_REACH * 2);
        Village best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Village v : villageList) {
            float d = v.getCenter().getDistanceSquared(x, y, z);
            if (d < bestDistance) {
                float reach = radius + v.getVillageRadius();
                if (d <= reach * reach) {
                    best = v;
                    bestDistance = d;
                }
            }
        }
        return best;
    }

    /** Builds (or keeps) a village for every modern meeting point near the position (all loaded ones when {@code near} is null). */
    private void mcc$refresh(net.minecraft.core.BlockPos near, int range) {
        if (worldObj == null || !(worldObj.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) || !level.getServer().isSameThread()) return;
        try {
            var poi = level.getPoiManager();
            var occupancy = net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY;
            java.util.stream.Stream<net.minecraft.world.entity.ai.village.poi.PoiRecord> meetings;
            if (near != null) {
                meetings = poi.getInRange(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING), near, Math.min(range, 128), occupancy);
            } else {
                List<net.minecraft.world.entity.ai.village.poi.PoiRecord> all = new ArrayList<>();
                for (var player : level.players()) {
                    poi.getInRange(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING), player.blockPosition(), 128, occupancy).forEach(all::add);
                }
                meetings = all.stream();
            }
            meetings.forEach(record -> {
                var at = record.getPos();
                if (mcc$byMeetingPoint.containsKey(at.asLong())) return;
                Village village = new Village(worldObj);
                Village saved = mcc$saved.remove(at.asLong());
                if (saved != null) village.mcc$reputationOf(saved);
                int time = (int) worldObj.getTotalWorldTime();
                poi.getInRange(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME), at, MCC_REACH, occupancy)
                        .forEach(home -> village.addVillageDoorInfo(new VillageDoorInfo(home.getPos().getX(), home.getPos().getY(), home.getPos().getZ(), 0, 0, time)));
                if (village.isAnnihilated()) village.addVillageDoorInfo(new VillageDoorInfo(at.getX(), at.getY(), at.getZ(), 0, 0, time));
                mcc$byMeetingPoint.put(at.asLong(), village);
                villageList.add(village);
            });
        } catch (RuntimeException e) {
            // the point-of-interest store is not available here: the villages already known stay
        }
    }

    /** Looks whether the bells and beds the villages were made of are still there (loaded places only, on the server thread). */
    private void mcc$checkPoints() {
        if (mcc$byMeetingPoint.isEmpty() && mcc$saved.isEmpty()) return;
        if (worldObj == null || !(worldObj.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) || !level.getServer().isSameThread()) return;
        try {
            var poi = level.getPoiManager();
            mcc$forgetGone(level::hasChunkAt, at -> poi.exists(at, t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING)),
                    at -> poi.exists(at, t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME)));
            mcc$addHomes(level::hasChunkAt, at -> poi.getInRange(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME), at, MCC_REACH,
                    net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY).map(net.minecraft.world.entity.ai.village.poi.PoiRecord::getPos).toList());
        } catch (RuntimeException e) {
            // the point-of-interest store is not available here: the villages stay
        }
    }

    /**
     * 1.7.10's village ends with its last door. A village whose bell is gone loses its homes (wooden doors keep it going), one whose bell
     * stands loses the beds that are gone and, left without any door, counts the bell again. Places that are not loaded are not judged.
     */
    void mcc$forgetGone(java.util.function.Predicate<net.minecraft.core.BlockPos> loaded, java.util.function.Predicate<net.minecraft.core.BlockPos> meeting,
            java.util.function.Predicate<net.minecraft.core.BlockPos> home) {
        for (var it = mcc$byMeetingPoint.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var at = net.minecraft.core.BlockPos.of(entry.getKey());
            if (!loaded.test(at)) continue;
            boolean bell = meeting.test(at);
            Village village = entry.getValue();
            boolean changed = village.mcc$removeModernHomes(door -> {
                if (!bell) return true;
                var p = new net.minecraft.core.BlockPos(door.posX, door.posY, door.posZ);
                return !p.equals(at) && loaded.test(p) && !home.test(p);
            });
            if (!bell) {
                it.remove();
                changed = true;
            } else if (village.isAnnihilated()) {
                village.addVillageDoorInfo(new VillageDoorInfo(at.getX(), at.getY(), at.getZ(), 0, 0, tickCounter));
            }
            if (changed) markDirty();
        }
        if (mcc$saved.keySet().removeIf(key -> {
            var at = net.minecraft.core.BlockPos.of(key);
            return loaded.test(at) && !meeting.test(at);
        })) markDirty();
    }

    /** Beds put down since the village was made count for it; the bell that stood in for them no longer does. */
    void mcc$addHomes(java.util.function.Predicate<net.minecraft.core.BlockPos> loaded,
            java.util.function.Function<net.minecraft.core.BlockPos, List<net.minecraft.core.BlockPos>> homes) {
        for (var entry : mcc$byMeetingPoint.entrySet()) {
            var at = net.minecraft.core.BlockPos.of(entry.getKey());
            if (!loaded.test(at)) continue;
            Village village = entry.getValue();
            java.util.Set<net.minecraft.core.BlockPos> known = new java.util.HashSet<>();
            for (VillageDoorInfo door : village.getVillageDoorInfoList()) known.add(new net.minecraft.core.BlockPos(door.posX, door.posY, door.posZ));
            boolean added = false;
            for (var home : homes.apply(at)) {
                if (!known.add(home.immutable())) continue;
                village.addVillageDoorInfo(new VillageDoorInfo(home.getX(), home.getY(), home.getZ(), 0, 0, tickCounter));
                added = true;
            }
            if (!added) continue;
            village.mcc$removeModernHomes(door -> door.posX == at.getX() && door.posY == at.getY() && door.posZ == at.getZ());
            markDirty();
        }
    }

    /** A villager is here: the wooden doors around it are looked at on a later tick, one position a tick (at most 65 wait). */
    public void addVillagerPosition(int x, int y, int z) {
        if (worldObj != null && worldObj.mcc$liveLevel() == null && worldObj.mcc$fullLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            // a structure that is being generated: the world itself looks later
            level.getServer().execute(() -> World.mcc$wrap(level).getVillageCollection().addVillagerPosition(x, y, z));
            return;
        }
        synchronized (villagerPositionsList) { // mods' structures report from generation threads
            if (villagerPositionsList.size() > 64) return;
            for (ChunkCoordinates c : villagerPositionsList) if (c.posX == x && c.posY == y && c.posZ == z) return;
            villagerPositionsList.add(new ChunkCoordinates(x, y, z));
        }
    }

    /** Once a tick of the world. The clock is the world's own, which the villages use as well. */
    public void tick() {
        tickCounter = worldObj == null ? tickCounter + 1 : (int) worldObj.getTotalWorldTime();
        for (Village v : villageList) v.tick(tickCounter);
        if (tickCounter % 100 == 0) mcc$checkPoints();
        if (villageList.removeIf(Village::isAnnihilated)) markDirty();
        dropOldestVillagerPosition();
        addNewDoorsToVillageOrCreateVillage();
        if (tickCounter % 400 == 0) markDirty();
    }

    private void dropOldestVillagerPosition() {
        ChunkCoordinates at;
        synchronized (villagerPositionsList) {
            if (villagerPositionsList.isEmpty()) return;
            at = villagerPositionsList.remove(0);
        }
        for (int x = at.posX - 16; x < at.posX + 16; ++x) {
            for (int y = at.posY - 4; y < at.posY + 4; ++y) {
                for (int z = at.posZ - 16; z < at.posZ + 16; ++z) {
                    if (!mcc$woodenDoor(worldObj, x, y, z, false)) continue;
                    VillageDoorInfo known = getVillageDoorAt(x, y, z);
                    if (known == null) addDoorToNewListIfAppropriate(x, y, z);
                    else known.lastActivityTimestamp = tickCounter;
                }
            }
        }
    }

    private void addNewDoorsToVillageOrCreateVillage() {
        for (VillageDoorInfo door : newDoors) {
            Village home = null;
            for (Village v : villageList) {
                float reach = 32.0F + v.getVillageRadius();
                if ((int) v.getCenter().getDistanceSquared(door.posX, door.posY, door.posZ) <= reach * reach) {
                    home = v;
                    break;
                }
            }
            if (home == null) {
                home = new Village(worldObj);
                villageList.add(home);
                markDirty();
            }
            home.addVillageDoorInfo(door);
        }
        newDoors.clear();
    }

    private VillageDoorInfo getVillageDoorAt(int x, int y, int z) {
        for (VillageDoorInfo door : newDoors) if (door.posX == x && door.posZ == z && Math.abs(door.posY - y) <= 1) return door;
        for (Village v : villageList) {
            VillageDoorInfo door = v.getVillageDoorAt(x, y, z);
            if (door != null) return door;
        }
        return null;
    }

    /** A door counts when more of the five blocks on one side of it see the sky than on the other; the other side is the inside. */
    private void addDoorToNewListIfAppropriate(int x, int y, int z) {
        boolean alongX = mcc$leadsAlongX(worldObj, x, y, z);
        int open = 0;
        for (int i = -5; i <= 5; ++i) {
            if (i != 0 && worldObj.canBlockSeeTheSky(alongX ? x + i : x, y, alongX ? z : z + i)) open += i < 0 ? -1 : 1;
        }
        if (open == 0) return;
        int inside = open > 0 ? -2 : 2;
        newDoors.add(new VillageDoorInfo(x, y, z, alongX ? inside : 0, alongX ? 0 : inside, tickCounter));
    }

    /** 1.7.10 had one wooden door; the modern game's other woods count too. A place that is not loaded gives {@code unloaded}, and is not loaded for this. */
    static boolean mcc$woodenDoor(World world, int x, int y, int z, boolean unloaded) {
        if (world.mcc$liveLevel() != null) {
            var at = new net.minecraft.core.BlockPos(x, y, z);
            if (!world.mcc$liveLevel().hasChunkAt(at)) return unloaded;
            var state = world.mcc$liveLevel().getBlockState(at);
            return state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock && state.is(net.minecraft.tags.BlockTags.WOODEN_DOORS);
        }
        return world.getBlock(x, y, z) == Blocks.wooden_door;
    }

    /** Whether one walks through the door along the x axis (directions 0 and 2 of 1.7.10's door). */
    private static boolean mcc$leadsAlongX(World world, int x, int y, int z) {
        if (world.mcc$liveLevel() != null) {
            return world.mcc$liveLevel().getBlockState(new net.minecraft.core.BlockPos(x, y, z)).getValue(net.minecraft.world.level.block.DoorBlock.FACING).getAxis()
                    == net.minecraft.core.Direction.Axis.X;
        }
        return (((BlockDoor) Blocks.wooden_door).func_150013_e(world, x, y, z) & 1) == 0;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        tickCounter = tag.getInteger("Tick");
        var list = tag.getTagList("Villages", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            Village v = new Village();
            NBTTagCompound t = list.getCompoundTagAt(i);
            v.readVillageDataFromNBT(t);
            if (t.hasKey(MCC_MEETING)) mcc$saved.put(t.getLong(MCC_MEETING), v);
            else villageList.add(v);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setInteger("Tick", tickCounter);
        var list = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        Map<Village, Long> meetings = new java.util.IdentityHashMap<>();
        mcc$byMeetingPoint.forEach((at, v) -> meetings.put(v, at));
        mcc$saved.forEach((at, v) -> meetings.put(v, at));
        List<Village> all = new ArrayList<>(villageList);
        all.addAll(mcc$saved.values());
        for (Village v : all) {
            NBTTagCompound t = new NBTTagCompound();
            v.writeVillageDataToNBT(t);
            Long at = meetings.get(v);
            if (at != null) t.setLong(MCC_MEETING, at);
            list.appendTag(t);
        }
        tag.setTag("Villages", list);
    }
}
