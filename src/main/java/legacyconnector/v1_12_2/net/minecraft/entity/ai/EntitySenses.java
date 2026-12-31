package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;

/** Line-of-sight checks, cached per tick. */
public class EntitySenses {
    /** What was looked at since the last clearing, and the answers. */
    private final java.util.Map<net.minecraft.world.entity.Entity, Boolean> looked = new java.util.IdentityHashMap<>();
    private int lookedAt = -1;
    private final EntityLiving entity;

    public EntitySenses(EntityLiving entity) {
        this.entity = entity;
    }

    /** Forgets what was seen this tick, so that the next question looks again. */
    public void clearSensingCache() {
        looked.clear();
    }

    /** {@code canEntityBeSeen}, a mod's own too, asked once a tick for each target. */
    public boolean canSee(Entity target) {
        if (target == null || target.mcc$entity == null || entity.mcc$entity == null) return false;
        // one of the game's mobs runs no old AI that would clear this
        if (lookedAt != entity.mcc$entity.tickCount) {
            looked.clear();
            lookedAt = entity.mcc$entity.tickCount;
        }
        Boolean known = looked.get(target.mcc$entity);
        if (known == null) {
            known = entity.canEntityBeSeen(target);
            looked.put(target.mcc$entity, known);
        }
        return known;
    }
}
