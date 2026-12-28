package legacyconnector.vb1_7_3.net.minecraft.entity.mob;

import legacyconnector.vb1_7_3.net.minecraft.entity.Entity;
import legacyconnector.vb1_7_3.net.minecraft.entity.FlyingEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.Monster;
import legacyconnector.vb1_7_3.net.minecraft.world.World;

/**
 * Beta 1.7.3 {@code EntityGhast}: drifts between random points and shoots a fireball at a player it has seen for a second. A ghast of the
 * game is seen through it and keeps its own behaviour; the behaviour below is for a mod's subclass, which runs its own code.
 */
public class GhastEntity extends FlyingEntity implements Monster {
    public int floatDuration;
    public double targetX;
    public double targetY;
    public double targetZ;
    private Entity target;
    private int angerCooldown;
    public int lastChargeTime;
    public int chargeTime;

    public GhastEntity(World world) {
        super(world);
        texture = "/mob/ghast.png";
        setBoundingBoxSpacing(4.0F, 4.0F);
        fireImmune = true;
    }

    /** Slot 16: 1 while it shows its open mouth. */
    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(16, (byte) 0);
    }

    @Override
    public void tick() {
        super.tick();
        texture = dataTracker.getByte(16) == 1 ? "/mob/ghast_fire.png" : "/mob/ghast.png";
    }

    @Override
    protected void tickLiving() {
        if (!world.isRemote && world.difficulty == 0) markDead();
        mcc$tryDespawn();
        lastChargeTime = chargeTime;
        mcc$drift();

        if (target != null && target.dead) target = null;
        if (target == null || angerCooldown-- <= 0) {
            target = world.getClosestPlayer(this, 100.0);
            if (target != null) angerCooldown = 20;
        }
        if (target != null && target.getSquaredDistance(this) < 64.0 * 64.0) {
            double dx = target.x - x, dy = target.boundingBox.minY + target.height / 2.0F - (y + height / 2.0F), dz = target.z - z;
            bodyYaw = yaw = mcc$heading(dx, dz);
            if (canSee(target)) {
                if (chargeTime == 10) world.playSound(this, "mob.ghast.charge", getSoundVolume(), mcc$pitch());
                if (++chargeTime == 20) {
                    world.playSound(this, "mob.ghast.fireball", getSoundVolume(), mcc$pitch());
                    mcc$shoot(dx, dy, dz);
                    chargeTime = -40;
                }
            } else if (chargeTime > 0) chargeTime--;
        } else {
            bodyYaw = yaw = mcc$heading(velocityX, velocityZ);
            if (chargeTime > 0) chargeTime--;
        }
        if (!world.isRemote) {
            byte open = (byte) (chargeTime > 10 ? 1 : 0);
            if (dataTracker.getByte(16) != open) dataTracker.set(16, open);
        }
    }

    /** Accelerates towards its point every few ticks while the way is free, and picks another when it is there, too far or blocked. */
    private void mcc$drift() {
        double dx = targetX - x, dy = targetY - y, dz = targetZ - z;
        double distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance < 1.0 || distance > 60.0) {
            targetX = x + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            targetY = y + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
            targetZ = z + (random.nextFloat() * 2.0F - 1.0F) * 16.0F;
        }
        if (floatDuration-- > 0) return;
        floatDuration += random.nextInt(5) + 2;
        if (mcc$free(distance)) {
            velocityX += dx / distance * 0.1;
            velocityY += dy / distance * 0.1;
            velocityZ += dz / distance * 0.1;
        } else {
            targetX = x;
            targetY = y;
            targetZ = z;
        }
    }

    private boolean mcc$free(double distance) {
        double dx = (targetX - x) / distance, dy = (targetY - y) / distance, dz = (targetZ - z) / distance;
        var box = boundingBox.copy();
        for (int i = 1; i < distance; i++) {
            box.translate(dx, dy, dz);
            if (!world.getEntityCollisions(this, box).isEmpty()) return false;
        }
        return true;
    }

    /** Beta's fireball did not fly straight at its target: its own random moved each part of the way before the length was taken out. */
    public static net.minecraft.world.phys.Vec3 mcc$aim(java.util.Random random, double dx, double dy, double dz) {
        dx += random.nextGaussian() * 0.4;
        dy += random.nextGaussian() * 0.4;
        dz += random.nextGaussian() * 0.4;
        return new net.minecraft.world.phys.Vec3(dx, dy, dz).normalize();
    }

    /** The game's own ghast fireball, four blocks ahead: Beta's, which it is the successor of, exploded with the same power of 1. */
    private void mcc$shoot(double dx, double dy, double dz) {
        if (!(mcc$modern instanceof net.minecraft.world.entity.LivingEntity shooter) || shooter.level().isClientSide()) return;
        var look = getLookVector(1.0F);
        var ball = new net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball(shooter.level(), shooter, mcc$aim(new java.util.Random(), dx, dy, dz), 1);
        ball.setPos(x + look.x * 4.0, y + height / 2.0F + 0.5, z + look.z * 4.0);
        shooter.level().addFreshEntity(ball);
    }

    private static float mcc$heading(double dx, double dz) {
        return -((float) Math.atan2(dx, dz)) * 180.0F / (float) Math.PI;
    }

    private float mcc$pitch() {
        return (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F;
    }

    @Override
    protected String getRandomSound() {
        return "mob.ghast.moan";
    }

    @Override
    protected String getHurtSound() {
        return "mob.ghast.scream";
    }

    @Override
    protected String getDeathSound() {
        return "mob.ghast.death";
    }

    /** Gunpowder. */
    @Override
    protected int getDroppedItemId() {
        return 289;
    }

    @Override
    protected float getSoundVolume() {
        return 10.0F;
    }

    @Override
    public boolean canSpawn() {
        return random.nextInt(20) == 0 && super.canSpawn() && world.difficulty > 0;
    }

    @Override
    public int getLimitPerChunk() {
        return 1;
    }
}
