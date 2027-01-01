package legacyconnector.v1_12_2.net.minecraft.entity.ai;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/** Walks to random spots now and then. The place comes from {@link #getPosition} and the way there from the mob's own navigator, both of which mods override. */
public class EntityAIWander extends EntityAIBase {
    protected final EntityCreature entity;
    protected double x;
    protected double y;
    protected double z;
    protected final double speed;
    protected int executionChance;
    protected boolean mustUpdate;

    public EntityAIWander(EntityCreature creature, double speed) {
        this(creature, speed, 120);
    }

    public EntityAIWander(EntityCreature creature, double speed, int chance) {
        this.entity = creature;
        this.speed = speed;
        this.executionChance = chance;
        setMutexBits(1);
    }

    @Override
    public boolean shouldExecute() {
        if (!mustUpdate) {
            if (entity.getIdleTime() >= 100) return false;
            if (entity.getRNG().nextInt(executionChance) != 0) return false;
        }
        Vec3d to = getPosition();
        if (to == null) return false;
        x = to.x;
        y = to.y;
        z = to.z;
        mustUpdate = false;
        return true;
    }

    protected Vec3d getPosition() {
        return RandomPositionGenerator.findRandomTarget(entity, 10, 7);
    }

    @Override
    public boolean shouldContinueExecuting() {
        return !entity.getNavigator().noPath();
    }

    @Override
    public void startExecuting() {
        entity.getNavigator().tryMoveToXYZ(x, y, z, speed);
    }

    /** The next time it is asked it goes, without the dice. */
    public void makeUpdate() {
        mustUpdate = true;
    }

    public void setExecutionChance(int chance) {
        executionChance = chance;
    }
}
