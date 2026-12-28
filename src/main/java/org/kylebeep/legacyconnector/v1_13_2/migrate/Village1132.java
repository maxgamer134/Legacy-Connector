package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/**
 * 1.13's {@code Village}, which 1.14 replaced by points of interest: its center is a meeting point (the bell), its doors are the homes (beds) around
 * it. Read-only: the game keeps its villages itself. The members keep their 1.13 ids (no later name exists).
 */
public class Village1132 {
    /** The least radius a 1.13 village had. */
    static final int RADIUS = 32;

    private final java.lang.ref.WeakReference<ServerLevel> level;
    private final BlockPos center;
    /** {@code numIronGolems}, counted when the village is asked for. */
    public int field_75587_j;

    Village1132(ServerLevel level, BlockPos center) {
        this.level = new java.lang.ref.WeakReference<>(level);
        this.center = center;
    }

    Village1132 counted() {
        field_75587_j = count(IronGolem.class);
        return this;
    }

    private int count(Class<? extends Entity> type) {
        ServerLevel here = level.get();
        if (here == null) return 0;
        return here.getEntitiesOfClass(type, new AABB(center.getX() - RADIUS, center.getY() - 4, center.getZ() - RADIUS,
                center.getX() + RADIUS, center.getY() + 4, center.getZ() + RADIUS)).size();
    }

    /** {@code getCenter()}. */
    public BlockPos func_180608_a() {
        return center;
    }

    /** {@code getVillageRadius()}. */
    public int func_75568_b() {
        return RADIUS;
    }

    /** {@code getNumVillageDoors()}. */
    public int func_75567_c() {
        ServerLevel here = level.get();
        return here == null ? 0 : (int) here.getPoiManager().getCountInRange(type -> type.is(PoiTypes.HOME), center, RADIUS, PoiManager.Occupancy.ANY);
    }

    /** {@code getTicksSinceLastDoorAdding()}: the game does not note when a home came, so it counts as there from the start. */
    public int func_75561_d() {
        ServerLevel here = level.get();
        return here == null ? 0 : (int) Math.min(Integer.MAX_VALUE, here.getGameTime());
    }

    /** {@code getNumVillagers()}. */
    public int func_75562_e() {
        return count(Villager.class);
    }

    /** {@code isBlockPosWithinSqVillageRadius(pos)}. */
    public boolean func_179866_a(BlockPos pos) {
        return center.distSqr(pos) < RADIUS * RADIUS;
    }
}
