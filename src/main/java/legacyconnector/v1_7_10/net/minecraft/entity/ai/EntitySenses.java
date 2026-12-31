package legacyconnector.v1_7_10.net.minecraft.entity.ai;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;

/** Line-of-sight checks, cached per tick. */
public class EntitySenses {
    /** What was looked at since the last clearing, and the answers. */
    private final java.util.Map<net.minecraft.world.entity.Entity, Boolean> looked = new java.util.IdentityHashMap<>();
    private int lookedAt = -1;
    private final EntityLiving entity;
    private final EntityLivingBase looker;

    public EntitySenses(EntityLiving entity) {
        this.entity = entity;
        this.looker = entity;
    }

    /** Until 1.5.2 every living entity had one. */
    public EntitySenses(EntityLivingBase looker) {
        this.entity = looker instanceof EntityLiving mob ? mob : null;
        this.looker = looker;
    }

    /** Forgets what was seen this tick, so that the next question looks again. */
    public void clearSensingCache() {
        looked.clear();
    }

    /** {@code canEntityBeSeen}, a mod's own too, asked once a tick for each target. */
    public boolean canSee(Entity target) {
        if (target == null || target.mcc$entity == null || looker.mcc$entity == null) return false;
        // one of the game's mobs runs no old AI that would clear this
        if (lookedAt != looker.mcc$entity.tickCount) {
            looked.clear();
            lookedAt = looker.mcc$entity.tickCount;
        }
        Boolean known = looked.get(target.mcc$entity);
        if (known == null) {
            known = looker.canEntityBeSeen(target);
            looked.put(target.mcc$entity, known);
        }
        return known;
    }
}
