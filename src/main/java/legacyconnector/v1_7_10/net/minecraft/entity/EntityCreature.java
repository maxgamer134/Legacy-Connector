package legacyconnector.v1_7_10.net.minecraft.entity;

import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;

/**
 * 1.7.10 EntityCreature: the old AI (find a target, path to it and attack it, otherwise wander to the best nearby
 * spot by getBlockPathWeight) on the host's navigation, and the home area (the host's restriction).
 */
public abstract class EntityCreature extends EntityLiving {
    /** The id of the speed modifier a fleeing creature gets (vanilla's). */
    public static final java.util.UUID field_110179_h = java.util.UUID.fromString("E199AD21-BA8A-4C53-8D13-6182D5C69D3A");
    /** Three times the speed; an animal without the task AI gets it when it is hurt. */
    public static final legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier field_110181_i =
            new legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier(field_110179_h, "Fleeing speed bonus", 2.0D, 2).setSaved(false);
    private PathEntity pathToEntity;
    protected Entity entityToAttack;
    protected boolean hasAttacked;
    protected int fleeingTick;

    public EntityCreature(World world) {
        super(world);
    }

    protected EntityCreature(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    private PathfinderMob mcc$creature() {
        return mcc$entity instanceof PathfinderMob m ? m : null;
    }

    protected boolean isMovementCeased() {
        return false;
    }

    @Override
    protected void updateEntityActionState() {
        if (fleeingTick > 0 && --fleeingTick == 0) getEntityAttribute(SharedMonsterAttributes.movementSpeed).removeModifier(field_110181_i);
        hasAttacked = isMovementCeased();
        if (entityToAttack == null) {
            entityToAttack = findPlayerToAttack();
            if (entityToAttack != null) pathToEntity = getNavigator().getPathToEntityLiving(entityToAttack);
        } else if (entityToAttack.isEntityAlive()) {
            float dist = entityToAttack.getDistanceToEntity(this);
            if (canEntityBeSeen(entityToAttack)) attackEntity(entityToAttack, dist);
        } else {
            entityToAttack = null;
        }
        // since 1.7: not a creative player
        if (entityToAttack instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player && legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$theItemInWorldManager(player).isCreative()
                && !legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass())) {
            entityToAttack = null;
        }
        if (hasAttacked) {
            getNavigator().clearPathEntity();
        } else if (entityToAttack != null && (getNavigator().noPath() || getRNG().nextInt(20) == 0)) {
            getNavigator().tryMoveToEntityLiving(entityToAttack, mcc$fleeingFactor());
        } else if (entityToAttack == null && (getNavigator().noPath() && getRNG().nextInt(180) == 0 || getRNG().nextInt(120) == 0 || fleeingTick > 0)
                && mcc$get$entityAge(this) < 100) {
            updateWanderPath();
        }
        // with nowhere to go, and now and then on the way, it idles: only that counts its idle time and looks around
        if (getNavigator().noPath() || getRNG().nextInt(100) == 0) {
            super.updateEntityActionState();
            getNavigator().clearPathEntity();
            return;
        }
        if (entityToAttack != null) faceEntity(entityToAttack, 30.0F, 30.0F);
        if ((isInWater() || handleLavaMovement()) && getRNG().nextFloat() < 0.8F) mcc$pulseJump();
    }

    /** 1.5.2 and older had no speed attribute: a fleeing creature walked twice as fast. Later the modifier does it. */
    private double mcc$fleeingFactor() {
        return fleeingTick > 0 && legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass()) ? 2.0D : 1.0D;
    }

    /** Picks the best of ten random nearby spots (by getBlockPathWeight) and walks there. */
    protected void updateWanderPath() {
        boolean found = false;
        int bx = -1, by = -1, bz = -1;
        float best = -99999.0F;
        for (int i = 0; i < 10; i++) {
            int x = (int) Math.floor(mcc$x() + getRNG().nextInt(13) - 6);
            int y = (int) Math.floor(mcc$y() + getRNG().nextInt(7) - 3);
            int z = (int) Math.floor(mcc$z() + getRNG().nextInt(13) - 6);
            float w = getBlockPathWeight(x, y, z);
            if (w > best) {
                best = w;
                bx = x;
                by = y;
                bz = z;
                found = true;
            }
        }
        if (found) getNavigator().tryMoveToXYZ(bx, by, bz, mcc$fleeingFactor());
    }

    protected void attackEntity(Entity target, float distance) {
    }

    public float getBlockPathWeight(int x, int y, int z) {
        return 0.0F;
    }

    protected Entity findPlayerToAttack() {
        return null;
    }

    @Override
    public boolean getCanSpawnHere() {
        return super.getCanSpawnHere() && getBlockPathWeight((int) Math.floor(mcc$x()), (int) Math.floor(mcc$y()), (int) Math.floor(mcc$z())) >= 0.0F;
    }

    public boolean hasPath() {
        return !getNavigator().noPath();
    }

    public void setPathToEntity(PathEntity path) {
        this.pathToEntity = path;
        getNavigator().setPath(path, 1.0);
    }

    public Entity getEntityToAttack() {
        return entityToAttack;
    }

    public void setTarget(Entity target) {
        this.entityToAttack = target;
    }

    public boolean isWithinHomeDistanceCurrentPosition() {
        PathfinderMob m = mcc$creature();
        return m == null || m.isWithinHome();
    }

    public boolean isWithinHomeDistance(int x, int y, int z) {
        PathfinderMob m = mcc$creature();
        return m == null || m.isWithinRestriction(new BlockPos(x, y, z));
    }

    public void setHomeArea(int x, int y, int z, int distance) {
        PathfinderMob m = mcc$creature();
        if (m != null) m.restrictTo(new BlockPos(x, y, z), distance);
    }

    public ChunkCoordinates getHomePosition() {
        PathfinderMob m = mcc$creature();
        BlockPos p = m == null ? BlockPos.ZERO : m.getRestrictCenter();
        return new ChunkCoordinates(p.getX(), p.getY(), p.getZ());
    }

    public float getMaximumHomeDistance() {
        PathfinderMob m = mcc$creature();
        return m == null ? -1.0F : m.getRestrictRadius();
    }

    public void detachHome() {
        PathfinderMob m = mcc$creature();
        if (m != null) m.clearRestriction();
    }

    public boolean hasHome() {
        PathfinderMob m = mcc$creature();
        return m != null && m.hasRestriction();
    }

    /** Keeps the creature near the holder of its lead. */
    private final legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBase aiBase =
            new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 1.0D);
    private boolean field_110180_bt;

    /** {@code func_142017_o}: asked each tick on a lead, with the distance to the holder. */
    protected void func_142017_o(float distance) {
    }

    /** A mod's own creature on a lead: it stays within 5 blocks of the holder, walks after it from 4 blocks on, is pulled from 6 and breaks free at 10. */
    @Override
    protected void updateLeashedState() {
        super.updateLeashedState();
        if (!mcc$hosted()) return;
        Entity holder = getLeashed() ? getLeashedToEntity() : null;
        if (holder != null && mcc$get$worldObj(holder) == mcc$get$worldObj(this)) {
            setHomeArea((int) mcc$get$posX(holder), (int) mcc$get$posY(holder), (int) mcc$get$posZ(holder), 5);
            float distance = getDistanceToEntity(holder);
            if (this instanceof legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityTameable pet && pet.isSitting()) {
                if (distance > 10.0F) clearLeashed(true, true);
                return;
            }
            if (!field_110180_bt) {
                tasks.addTask(2, aiBase);
                getNavigator().setAvoidsWater(false);
                field_110180_bt = true;
            }
            func_142017_o(distance);
            if (distance > 4.0F) getNavigator().tryMoveToEntityLiving(holder, 1.0D);
            if (distance > 6.0F) {
                double x = (mcc$get$posX(holder) - mcc$get$posX(this)) / distance;
                double y = (mcc$get$posY(holder) - mcc$get$posY(this)) / distance;
                double z = (mcc$get$posZ(holder) - mcc$get$posZ(this)) / distance;
                mcc$set$motionX(this, mcc$get$motionX(this) + x * Math.abs(x) * 0.4D);
                mcc$set$motionY(this, mcc$get$motionY(this) + y * Math.abs(y) * 0.4D);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + z * Math.abs(z) * 0.4D);
            }
            if (distance > 10.0F) clearLeashed(true, true);
        } else if (!getLeashed() && field_110180_bt) {
            field_110180_bt = false;
            tasks.removeTask(aiBase);
            getNavigator().setAvoidsWater(true);
            detachHome();
        }
    }
}
