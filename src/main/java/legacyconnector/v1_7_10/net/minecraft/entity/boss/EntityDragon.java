package legacyconnector.v1_7_10.net.minecraft.entity.boss;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockEndPortal;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityMultiPart;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10's ender dragon, the base of mods' dragon bosses and what a mod makes with {@code new EntityDragon(world)}: its flight, attacks, body parts, the 64-tick
 * position ring buffer the models read and its death. Today's dragon is not used for them: it circles points around the middle of the world and looks for
 * players only there. One of today's dragons seen by old code is a view and does nothing of this itself.
 */
public class EntityDragon extends EntityLiving implements IBossDisplayData, IEntityMultiPart, IMob {
    public double targetX;
    public double targetY;
    public double targetZ;
    public double[][] ringBuffer = new double[64][3];
    public int ringBufferIndex = -1;
    public EntityDragonPart[] dragonPartArray;
    public EntityDragonPart dragonPartHead;
    public EntityDragonPart dragonPartBody;
    public EntityDragonPart dragonPartTail1;
    public EntityDragonPart dragonPartTail2;
    public EntityDragonPart dragonPartTail3;
    public EntityDragonPart dragonPartWing1;
    public EntityDragonPart dragonPartWing2;
    public boolean forceNewTarget;
    public boolean slowed;

    private net.minecraft.world.entity.boss.enderdragon.EnderDragon mcc$games() {
        return mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon d ? d : null;
    }

    /** Phantom: the beat of the wings a tick ago. */
    @Deprecated
    public float prevAnimTime;
    private float mcc$local_prevAnimTime;

    public static float mcc$get$prevAnimTime(EntityDragon e) {
        var m = e.mcc$games();
        return m != null ? m.oFlapTime : e.mcc$local_prevAnimTime;
    }

    public static void mcc$set$prevAnimTime(EntityDragon e, float v) {
        var m = e.mcc$games();
        if (m != null) m.oFlapTime = v;
        else e.mcc$local_prevAnimTime = v;
    }

    /** Phantom: the beat of the wings. */
    @Deprecated
    public float animTime;
    private float mcc$local_animTime;

    public static float mcc$get$animTime(EntityDragon e) {
        var m = e.mcc$games();
        return m != null ? m.flapTime : e.mcc$local_animTime;
    }

    public static void mcc$set$animTime(EntityDragon e, float v) {
        var m = e.mcc$games();
        if (m != null) m.flapTime = v;
        else e.mcc$local_animTime = v;
    }

    /** Phantom: for how long it has been dying. */
    @Deprecated
    public int deathTicks;
    private int mcc$local_deathTicks;

    public static int mcc$get$deathTicks(EntityDragon e) {
        var m = e.mcc$games();
        return m != null ? m.dragonDeathTime : e.mcc$local_deathTicks;
    }

    public static void mcc$set$deathTicks(EntityDragon e, int v) {
        var m = e.mcc$games();
        if (m != null) m.dragonDeathTime = v;
        else e.mcc$local_deathTicks = v;
    }

    /** Phantom: the crystal healing the dragon (redirected to {@code mcc$get$healingEnderCrystal}). */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal healingEnderCrystal;
    private legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal mcc$local_healingEnderCrystal;

    /** A modern dragon's nearest crystal; a mod's dragon keeps its own. */
    public static legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal mcc$get$healingEnderCrystal(EntityDragon d) {
        if (d.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon && !d.mcc$hosted()) {
            return dragon.nearestCrystal == null ? null
                    : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(dragon.nearestCrystal) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal c ? c : null;
        }
        return d.mcc$local_healingEnderCrystal;
    }

    public static void mcc$set$healingEnderCrystal(EntityDragon d, legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal crystal) {
        if (d.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon && !d.mcc$hosted()) {
            dragon.nearestCrystal = crystal != null && crystal.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal c ? c : null;
            return;
        }
        d.mcc$local_healingEnderCrystal = crystal;
    }

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityDragon(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
        createParts();
    }

    public EntityDragon(World world) {
        super(world);
        createParts();
        if (!mcc$existingNativeView()) setHealth(getMaxHealth());
        mcc$kindSize(16.0F, 8.0F);
        mcc$set$noClip(this, true);
        this.isImmuneToFire = true;
        this.targetY = 100.0D;
        mcc$set$ignoreFrustumCheck(this, true); // its boss bar is set by its renderer, so it is asked for also when the player looks away
    }

    /** The hit box that stands for this one of the game's dragon, or null. Its neck is not among 1.7.10's seven. */
    public EntityDragonPart mcc$part(net.minecraft.world.entity.boss.EnderDragonPart part) {
        if (mcc$neck != null && mcc$neck.mcc$entity == part) return mcc$neck;
        if (dragonPartArray != null) for (EntityDragonPart known : dragonPartArray) if (known.mcc$entity == part) return known;
        return null;
    }

    private EntityDragonPart mcc$neck;

    private void createParts() {
        var games = mcc$games();
        if (games != null) {
            // the game's own order: head, neck, body, three of the tail, two wings
            var parts = games.getSubEntities();
            mcc$neck = new EntityDragonPart(this, parts[1]);
            dragonPartArray = new EntityDragonPart[] {
                    dragonPartHead = new EntityDragonPart(this, parts[0]),
                    dragonPartBody = new EntityDragonPart(this, parts[2]),
                    dragonPartTail1 = new EntityDragonPart(this, parts[3]),
                    dragonPartTail2 = new EntityDragonPart(this, parts[4]),
                    dragonPartTail3 = new EntityDragonPart(this, parts[5]),
                    dragonPartWing1 = new EntityDragonPart(this, parts[6]),
                    dragonPartWing2 = new EntityDragonPart(this, parts[7])};
            return;
        }
        dragonPartArray = new EntityDragonPart[] {
                dragonPartHead = new EntityDragonPart(this, "head", 6.0F, 6.0F),
                dragonPartBody = new EntityDragonPart(this, "body", 8.0F, 8.0F),
                dragonPartTail1 = new EntityDragonPart(this, "tail", 4.0F, 4.0F),
                dragonPartTail2 = new EntityDragonPart(this, "tail", 4.0F, 4.0F),
                dragonPartTail3 = new EntityDragonPart(this, "tail", 4.0F, 4.0F),
                dragonPartWing1 = new EntityDragonPart(this, "wing", 4.0F, 4.0F),
                dragonPartWing2 = new EntityDragonPart(this, "wing", 4.0F, 4.0F)};
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(200.0D);
    }

    /** Yaw, height and pitch {@code ticksAgo} ticks back (the body segments trail the head), interpolated by {@code partialTicks}. */
    public double[] getMovementOffsets(int ticksAgo, float partialTicks) {
        if (mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon modern) return modern.getLatencyPos(ticksAgo, partialTicks); // the game's own keeps the same record
        if (getHealth() <= 0.0F) partialTicks = 0.0F;
        partialTicks = 1.0F - partialTicks;
        int j = ringBufferIndex - ticksAgo & 63;
        int k = ringBufferIndex - ticksAgo - 1 & 63;
        double[] out = new double[3];
        double yaw = ringBuffer[j][0];
        out[0] = yaw + MathHelper.wrapAngleTo180_double(ringBuffer[k][0] - yaw) * partialTicks;
        out[1] = ringBuffer[j][1] + (ringBuffer[k][1] - ringBuffer[j][1]) * partialTicks;
        out[2] = ringBuffer[j][2] + (ringBuffer[k][2] - ringBuffer[j][2]) * partialTicks;
        return out;
    }

    private Entity target;

    /**
     * 1.7.10's flight and attacks, read from its bytecode: to a point within 60 blocks of the middle of the world or to a player, the wings push, the head bites, and what
     * the head and the body touch is gone. It never ran the walking and AI of other mobs.
     */
    @Override
    public void onLivingUpdate() {
        World world = mcc$world();
        if (!mcc$hosted() || world == null) {
            super.onLivingUpdate();
            return;
        }
        if (world.isRemote) {
            float beat = MathHelper.cos(mcc$get$animTime(this) * (float) Math.PI * 2.0F);
            float before = MathHelper.cos(mcc$get$prevAnimTime(this) * (float) Math.PI * 2.0F);
            if (before <= -0.3F && beat >= -0.3F) {
                world.playSound(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), "mob.enderdragon.wings", 5.0F, 0.8F + rand.nextFloat() * 0.3F, false);
            }
        }
        mcc$set$prevAnimTime(this, mcc$get$animTime(this));
        if (getHealth() <= 0.0F) {
            float i = (rand.nextFloat() - 0.5F) * 8.0F;
            float j = (rand.nextFloat() - 0.5F) * 4.0F;
            float k = (rand.nextFloat() - 0.5F) * 8.0F;
            world.spawnParticle("largeexplode", mcc$get$posX(this) + i, mcc$get$posY(this) + 2.0D + j, mcc$get$posZ(this) + k, 0.0D, 0.0D, 0.0D);
            return;
        }
        updateDragonEnderCrystal();
        float beat = 0.2F / (mcc$speed() * 10.0F + 1.0F);
        beat *= (float) Math.pow(2.0D, mcc$get$motionY(this));
        mcc$set$animTime(this, mcc$get$animTime(this) + (slowed ? beat * 0.5F : beat));
        mcc$set$rotationYaw(this, MathHelper.wrapAngleTo180_float(mcc$get$rotationYaw(this)));
        if (ringBufferIndex < 0) {
            for (double[] entry : ringBuffer) {
                entry[0] = mcc$get$rotationYaw(this);
                entry[1] = mcc$get$posY(this);
            }
        }
        if (++ringBufferIndex == ringBuffer.length) ringBufferIndex = 0;
        ringBuffer[ringBufferIndex][0] = mcc$get$rotationYaw(this);
        ringBuffer[ringBufferIndex][1] = mcc$get$posY(this);
        if (world.isRemote) mcc$followServer();
        else mcc$fly();
        mcc$set$renderYawOffset(this, mcc$get$rotationYaw(this));
        mcc$moveParts(world);
        if (!world.isRemote) slowed = destroyBlocksInAABB(mcc$get$boundingBox(dragonPartHead)) | destroyBlocksInAABB(mcc$get$boundingBox(dragonPartBody));
    }

    /** How fast it goes over the ground. */
    private float mcc$speed() {
        return MathHelper.sqrt_double(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionZ(this) * mcc$get$motionZ(this));
    }

    private void mcc$followServer() {
        if (newPosRotationIncrements <= 0) return;
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        x += (newPosX - x) / newPosRotationIncrements;
        y += (newPosY - y) / newPosRotationIncrements;
        z += (newPosZ - z) / newPosRotationIncrements;
        float yaw = mcc$get$rotationYaw(this), pitch = mcc$get$rotationPitch(this);
        double turn = MathHelper.wrapAngleTo180_double(newRotationYaw - yaw);
        yaw = (float) (yaw + turn / newPosRotationIncrements);
        pitch = (float) (pitch + (newRotationPitch - pitch) / newPosRotationIncrements);
        --newPosRotationIncrements;
        setPosition(x, y, z);
        setRotation(yaw, pitch);
    }

    private void mcc$fly() {
        double dx = targetX - mcc$get$posX(this);
        double dy = targetY - mcc$get$posY(this);
        double dz = targetZ - mcc$get$posZ(this);
        double far = dx * dx + dy * dy + dz * dz;
        if (target != null) {
            targetX = mcc$get$posX(target);
            targetZ = mcc$get$posZ(target);
            double x = targetX - mcc$get$posX(this), z = targetZ - mcc$get$posZ(this);
            double above = Math.min(0.4000000059604645D + Math.sqrt(x * x + z * z) / 80.0D - 1.0D, 10.0D);
            targetY = mcc$get$boundingBox(target).minY + above;
        } else {
            targetX += rand.nextGaussian() * 2.0D;
            targetZ += rand.nextGaussian() * 2.0D;
        }
        if (forceNewTarget || far < 100.0D || far > 22500.0D || mcc$get$isCollidedHorizontally(this) || mcc$get$isCollidedVertically(this)) setNewTarget();
        // (the way to the target of before, as the original: the new one counts from the next tick)
        dy /= MathHelper.sqrt_double(dx * dx + dz * dz);
        float climb = 0.6F;
        if (dy < -climb) dy = -climb;
        if (dy > climb) dy = climb;
        mcc$set$motionY(this, mcc$get$motionY(this) + dy * 0.10000000149011612D);
        mcc$set$rotationYaw(this, MathHelper.wrapAngleTo180_float(mcc$get$rotationYaw(this)));
        double wanted = 180.0D - Math.atan2(dx, dz) * 180.0D / Math.PI;
        double turn = MathHelper.wrapAngleTo180_double(wanted - mcc$get$rotationYaw(this));
        if (turn > 50.0D) turn = 50.0D;
        if (turn < -50.0D) turn = -50.0D;
        Vec3 way = Vec3.createVectorHelper(targetX - mcc$get$posX(this), targetY - mcc$get$posY(this), targetZ - mcc$get$posZ(this)).normalize();
        float facing = mcc$get$rotationYaw(this) * (float) Math.PI / 180.0F;
        Vec3 nose = Vec3.createVectorHelper(MathHelper.sin(facing), mcc$get$motionY(this), -MathHelper.cos(facing)).normalize();
        float straight = (float) (nose.dotProduct(way) + 0.5D) / 1.5F;
        if (straight < 0.0F) straight = 0.0F;
        randomYawVelocity *= 0.8F;
        float fast = mcc$speed() + 1.0F;
        double faster = Math.sqrt(mcc$get$motionX(this) * mcc$get$motionX(this) + mcc$get$motionZ(this) * mcc$get$motionZ(this)) + 1.0D;
        if (faster > 40.0D) faster = 40.0D;
        randomYawVelocity = (float) (randomYawVelocity + turn * (0.699999988079071D / faster / fast));
        mcc$set$rotationYaw(this, mcc$get$rotationYaw(this) + randomYawVelocity * 0.1F);
        float part = (float) (2.0D / (faster + 1.0D));
        moveFlying(0.0F, -1.0F, 0.06F * (straight * part + (1.0F - part)));
        double mx = mcc$get$motionX(this), my = mcc$get$motionY(this), mz = mcc$get$motionZ(this);
        if (slowed) moveEntity(mx * 0.800000011920929D, my * 0.800000011920929D, mz * 0.800000011920929D);
        else moveEntity(mx, my, mz);
        Vec3 going = Vec3.createVectorHelper(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this)).normalize();
        float kept = 0.8F + 0.15F * ((float) (going.dotProduct(nose) + 1.0D) / 2.0F);
        mcc$set$motionX(this, mcc$get$motionX(this) * kept);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * kept);
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.9100000262260437D);
    }

    private static void mcc$partSize(EntityDragonPart part, float width, float height) {
        mcc$set$width(part, width);
        mcc$set$height(part, height);
    }

    /** Head, body, wings and tail where its flight of the last ticks has them; in between the wings push and the head bites. */
    private void mcc$moveParts(World world) {
        mcc$partSize(dragonPartHead, 3.0F, 3.0F);
        mcc$partSize(dragonPartTail1, 2.0F, 2.0F);
        mcc$partSize(dragonPartTail2, 2.0F, 2.0F);
        mcc$partSize(dragonPartTail3, 2.0F, 2.0F);
        mcc$partSize(dragonPartBody, 5.0F, 3.0F);
        mcc$partSize(dragonPartWing1, 4.0F, 2.0F);
        mcc$partSize(dragonPartWing2, 4.0F, 3.0F);
        float tilt = (float) (getMovementOffsets(5, 1.0F)[1] - getMovementOffsets(10, 1.0F)[1]) * 10.0F / 180.0F * (float) Math.PI;
        float level = MathHelper.cos(tilt);
        float drop = -MathHelper.sin(tilt);
        float yaw = mcc$get$rotationYaw(this) * (float) Math.PI / 180.0F;
        float sin = MathHelper.sin(yaw);
        float cos = MathHelper.cos(yaw);
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        dragonPartBody.onUpdate();
        dragonPartBody.setLocationAndAngles(x + sin * 0.5F, y, z - cos * 0.5F, 0.0F, 0.0F);
        dragonPartWing1.onUpdate();
        dragonPartWing1.setLocationAndAngles(x + cos * 4.5F, y + 2.0D, z + sin * 4.5F, 0.0F, 0.0F);
        dragonPartWing2.onUpdate();
        dragonPartWing2.setLocationAndAngles(x - cos * 4.5F, y + 2.0D, z - sin * 4.5F, 0.0F, 0.0F);
        if (!world.isRemote && mcc$get$hurtTime(this) == 0) {
            collideWithEntities(world.getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(dragonPartWing1).expand(4.0D, 2.0D, 4.0D).offset(0.0D, -2.0D, 0.0D)));
            collideWithEntities(world.getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(dragonPartWing2).expand(4.0D, 2.0D, 4.0D).offset(0.0D, -2.0D, 0.0D)));
            attackEntitiesInList(world.getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(dragonPartHead).expand(1.0D, 1.0D, 1.0D)));
        }
        double[] shoulders = getMovementOffsets(5, 1.0F);
        double[] now = getMovementOffsets(0, 1.0F);
        float ahead = mcc$get$rotationYaw(this) * (float) Math.PI / 180.0F - randomYawVelocity * 0.01F;
        float headSin = MathHelper.sin(ahead);
        float headCos = MathHelper.cos(ahead);
        x = mcc$get$posX(this);
        y = mcc$get$posY(this);
        z = mcc$get$posZ(this);
        dragonPartHead.onUpdate();
        dragonPartHead.setLocationAndAngles(x + headSin * 5.5F * level, y + (now[1] - shoulders[1]) + drop * 5.5F, z - headCos * 5.5F * level, 0.0F, 0.0F);
        for (int i = 0; i < 3; ++i) {
            EntityDragonPart tail = i == 0 ? dragonPartTail1 : i == 1 ? dragonPartTail2 : dragonPartTail3;
            double[] then = getMovementOffsets(12 + i * 2, 1.0F);
            float bend = mcc$get$rotationYaw(this) * (float) Math.PI / 180.0F + simplifyAngle(then[0] - shoulders[0]) * (float) Math.PI / 180.0F;
            float tailSin = MathHelper.sin(bend);
            float tailCos = MathHelper.cos(bend);
            float root = 1.5F;
            float along = (i + 1) * 2.0F;
            tail.onUpdate();
            tail.setLocationAndAngles(x - (sin * root + tailSin * along) * level, y + (then[1] - shoulders[1]) - (along + root) * drop + 1.5D,
                    z + (cos * root + tailCos * along) * level, 0.0F, 0.0F);
        }
    }

    /** The nearest crystal within 32 blocks gives a point of health every half second; one that is destroyed meanwhile costs ten. */
    private void updateDragonEnderCrystal() {
        World world = mcc$world();
        var crystal = mcc$get$healingEnderCrystal(this);
        if (crystal != null) {
            if (mcc$get$isDead(crystal)) {
                if (!world.isRemote) attackEntityFromPart(dragonPartHead, DamageSource.setExplosionSource(null), 10.0F);
                mcc$set$healingEnderCrystal(this, null);
            } else if (mcc$get$ticksExisted(this) % 10 == 0 && getHealth() < getMaxHealth()) {
                setHealth(getHealth() + 1.0F);
            }
        }
        if (rand.nextInt(10) != 0) return;
        EntityEnderCrystal nearest = null;
        double best = Double.MAX_VALUE;
        for (Object found : world.getEntitiesWithinAABB(EntityEnderCrystal.class, mcc$get$boundingBox(this).expand(32.0D, 32.0D, 32.0D))) {
            EntityEnderCrystal one = (EntityEnderCrystal) found;
            double far = one.getDistanceSqToEntity(this);
            if (far < best) {
                best = far;
                nearest = one;
            }
        }
        mcc$set$healingEnderCrystal(this, nearest);
    }

    /** The wings throw what lives away from the body. */
    private void collideWithEntities(List entities) {
        var body = mcc$get$boundingBox(dragonPartBody);
        double x = (body.minX + body.maxX) / 2.0D;
        double z = (body.minZ + body.maxZ) / 2.0D;
        for (Object o : entities) {
            if (!(o instanceof EntityLivingBase)) continue;
            Entity entity = (Entity) o;
            double dx = mcc$get$posX(entity) - x;
            double dz = mcc$get$posZ(entity) - z;
            double far = dx * dx + dz * dz;
            entity.addVelocity(dx / far * 4.0D, 0.20000000298023224D, dz / far * 4.0D);
        }
    }

    /** The head bites what lives. */
    private void attackEntitiesInList(List entities) {
        for (int i = 0; i < entities.size(); ++i) {
            if (entities.get(i) instanceof EntityLivingBase entity) entity.attackEntityFrom(DamageSource.causeMobDamage(this), 10.0F);
        }
    }

    /** One of the players, or a point around the middle of the world. */
    private void setNewTarget() {
        forceNewTarget = false;
        List players = World.mcc$get$playerEntities(mcc$world());
        if (rand.nextInt(2) == 0 && !players.isEmpty()) {
            target = (Entity) players.get(rand.nextInt(players.size()));
            return;
        }
        boolean far;
        do {
            targetX = 0.0D;
            targetY = 70.0F + rand.nextFloat() * 50.0F;
            targetZ = 0.0D;
            targetX += rand.nextFloat() * 120.0F - 60.0F;
            targetZ += rand.nextFloat() * 120.0F - 60.0F;
            double dx = mcc$get$posX(this) - targetX;
            double dy = mcc$get$posY(this) - targetY;
            double dz = mcc$get$posZ(this) - targetZ;
            far = dx * dx + dy * dy + dz * dz > 100.0D;
        } while (!far);
        target = null;
    }

    private float simplifyAngle(double angle) {
        return (float) MathHelper.wrapAngleTo180_double(angle);
    }

    /** Takes away what the box touches; whether something in it stays, which slows the dragon. */
    private boolean destroyBlocksInAABB(AxisAlignedBB box) {
        World world = mcc$world();
        int minX = MathHelper.floor_double(box.minX), minY = MathHelper.floor_double(box.minY), minZ = MathHelper.floor_double(box.minZ);
        int maxX = MathHelper.floor_double(box.maxX), maxY = MathHelper.floor_double(box.maxY), maxZ = MathHelper.floor_double(box.maxZ);
        boolean stays = false, gone = false;
        for (int x = minX; x <= maxX; ++x) {
            for (int y = minY; y <= maxY; ++y) {
                for (int z = minZ; z <= maxZ; ++z) {
                    Block block = world.getBlock(x, y, z);
                    if (block.isAir(world, x, y, z)) continue;
                    if (block.canEntityDestroy(world, x, y, z, this) && world.getGameRules().getGameRuleBooleanValue("mobGriefing")) gone = world.setBlockToAir(x, y, z) || gone;
                    else stays = true;
                }
            }
        }
        if (gone) {
            double x = box.minX + (box.maxX - box.minX) * rand.nextFloat();
            double y = box.minY + (box.maxY - box.minY) * rand.nextFloat();
            double z = box.minZ + (box.maxZ - box.minZ) * rand.nextFloat();
            world.spawnParticle("largeexplode", x, y, z, 0.0D, 0.0D, 0.0D);
        }
        return stays;
    }

    @Override
    public Entity[] getParts() {
        return dragonPartArray;
    }

    /** Nothing hits the dragon itself, only its parts. */
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public World func_82194_d() {
        return mcc$world();
    }

    /** Hits off the head do a quarter; only players and explosions hurt the dragon; it veers off when hit. */
    @Override
    public boolean attackEntityFromPart(EntityDragonPart part, DamageSource source, float damage) {
        var games = mcc$games();
        if (games != null) return part != null && part.mcc$entity instanceof net.minecraft.world.entity.boss.EnderDragonPart hit && source != null && games.hurt(hit, source.mcc$modern(games.level()), damage);
        if (part != dragonPartHead) damage = damage / 4.0F + 1.0F;
        float yaw = mcc$get$rotationYaw(this) * (float) Math.PI / 180.0F;
        targetX = mcc$get$posX(this) + MathHelper.sin(yaw) * 5.0F + (rand.nextFloat() - 0.5F) * 2.0F;
        targetY = mcc$get$posY(this) + rand.nextFloat() * 3.0F + 1.0D;
        targetZ = mcc$get$posZ(this) - MathHelper.cos(yaw) * 5.0F + (rand.nextFloat() - 0.5F) * 2.0F;
        if (source.getEntity() instanceof EntityPlayer || source.isExplosion()) func_82195_e(source, damage);
        return true;
    }

    @Override
    public boolean attackEntityFrom(DamageSource source, float damage) {
        if (mcc$games() != null) return super.attackEntityFrom(source, damage); // it takes the hit on its body itself
        return false; // only its parts are hit
    }

    /** The plain living-entity damage (what the parts' hits end in). */
    protected boolean func_82195_e(DamageSource source, float damage) {
        return super.attackEntityFrom(source, damage);
    }

    /**
     * It rises and turns for ten seconds, breaks up in explosions, gives 1000 points of experience in every fifth tick of the last ones and 2000 at the end,
     * and leaves the way out of the End behind.
     */
    @Override
    protected void onDeathUpdate() {
        if (!mcc$hosted()) {
            super.onDeathUpdate();
            return;
        }
        ++mcc$local_deathTicks;
        World world = mcc$world();
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        if (mcc$local_deathTicks >= 180 && mcc$local_deathTicks <= 200) {
            float i = (rand.nextFloat() - 0.5F) * 8.0F;
            float j = (rand.nextFloat() - 0.5F) * 4.0F;
            float k = (rand.nextFloat() - 0.5F) * 8.0F;
            world.spawnParticle("hugeexplosion", x + i, y + 2.0D + j, z + k, 0.0D, 0.0D, 0.0D);
        }
        if (!world.isRemote) {
            if (mcc$local_deathTicks > 150 && mcc$local_deathTicks % 5 == 0) mcc$experience(world, 1000);
            if (mcc$local_deathTicks == 1) world.playBroadcastSound(1018, (int) x, (int) y, (int) z, 0);
        }
        moveEntity(0.0D, 0.10000000149011612D, 0.0D);
        float yaw = mcc$get$rotationYaw(this) + 20.0F;
        mcc$set$rotationYaw(this, yaw);
        mcc$set$renderYawOffset(this, yaw);
        if (mcc$local_deathTicks == 200 && !world.isRemote) {
            mcc$experience(world, 2000);
            createEnderPortal(MathHelper.floor_double(mcc$get$posX(this)), MathHelper.floor_double(mcc$get$posZ(this)));
            setDead();
        }
    }

    private void mcc$experience(World world, int points) {
        while (points > 0) {
            int orb = legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb.getXPSplit(points);
            points -= orb;
            world.spawnEntityInWorld(new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb(world, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), orb));
        }
    }

    /** The bowl of bedrock with the portal in it at height 64, 32 blocks of air above, the pillar with four torches and the egg. */
    private void createEnderPortal(int x, int z) {
        World world = mcc$world();
        int floor = 64;
        BlockEndPortal.field_149948_a = true;
        try {
            for (int y = floor - 1; y <= floor + 32; ++y) {
                for (int i = x - 4; i <= x + 4; ++i) {
                    for (int k = z - 4; k <= z + 4; ++k) {
                        double far = (double) (i - x) * (i - x) + (double) (k - z) * (k - z);
                        if (far > 12.25D) continue;
                        boolean rim = far > 6.25D;
                        if (y < floor) {
                            if (!rim) world.setBlock(i, y, k, Blocks.bedrock);
                        } else if (y > floor) {
                            world.setBlock(i, y, k, Blocks.air);
                        } else {
                            world.setBlock(i, y, k, rim ? Blocks.bedrock : Blocks.end_portal);
                        }
                    }
                }
            }
            for (int up = 0; up < 3; ++up) world.setBlock(x, floor + up, z, Blocks.bedrock);
            world.setBlock(x - 1, floor + 2, z, Blocks.torch);
            world.setBlock(x + 1, floor + 2, z, Blocks.torch);
            world.setBlock(x, floor + 2, z - 1, Blocks.torch);
            world.setBlock(x, floor + 2, z + 1, Blocks.torch);
            world.setBlock(x, floor + 3, z, Blocks.bedrock);
            world.setBlock(x, floor + 4, z, Blocks.dragon_egg);
        } finally {
            BlockEndPortal.field_149948_a = false;
        }
    }

    @Override
    public boolean mcc$answers(String method) {
        return "onDeathUpdate".equals(method) || super.mcc$answers(method);
    }

    @Override
    protected void despawnEntity() {
    }

    @Override
    protected String getLivingSound() {
        return "mob.enderdragon.growl";
    }

    @Override
    protected String getHurtSound() {
        return "mob.enderdragon.hit";
    }

    @Override
    protected float getSoundVolume() {
        return 5.0F;
    }

    @Override
    public IChatComponent func_145748_c_() {
        return getFormattedCommandSenderName();
    }

    // Members125 batch 1

    /** 1.2.5 {@code EntityDragon.getDisplayHealth()}: the health shown on the boss bar (200 at most). */
    public int mcc125$getDisplayHealth() {
        return (int) getHealth();
    }
}
