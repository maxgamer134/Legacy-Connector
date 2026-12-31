package legacyconnector.v1_7_10.net.minecraft.entity.monster;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 slime: size in watcher slot 16. It hops, hurts the players it touches and falls apart into smaller ones when it is killed. */
public class EntitySlime extends EntityLiving implements IMob {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntitySlime(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntitySlime(World world) {
        super(world);
        int size = 1 << rand.nextInt(3);
        slimeJumpDelay = rand.nextInt(20) + 10;
        if (!mcc$existingNativeView()) setSlimeSize(size);
    }

    /** Ticks on the ground until the next jump. */
    private int slimeJumpDelay;

    /** A slime of the game, seen through this class: it splits by itself. */
    private boolean mcc$games() {
        return mcc$entity != null && !mcc$hosted();
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("setDead") || super.mcc$answers(method);
    }

    /** The slime's own movement: it turns to the nearest player and hops, further the bigger it is. */
    @Override
    protected void updateEntityActionState() {
        // despawnEntity() came first here; the host asks it each tick
        EntityPlayer player = mcc$get$worldObj(this).getClosestVulnerablePlayerToEntity(this, 16.0D);
        if (player != null) faceEntity(player, 10.0F, 20.0F);
        if (mcc$get$onGround(this) && slimeJumpDelay-- <= 0) {
            slimeJumpDelay = getJumpDelay();
            if (player != null) slimeJumpDelay /= 3;
            mcc$set$isJumping(this, true);
            if (makesSoundOnJump()) playSound(getJumpSound(), getSoundVolume(), ((rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F) * 0.8F);
            mcc$set$moveStrafing(this, 1.0F - rand.nextFloat() * 2.0F);
            mcc$set$moveForward(this, 1 * getSlimeSize());
        } else {
            mcc$set$isJumping(this, false);
            if (mcc$get$onGround(this)) {
                mcc$set$moveForward(this, 0.0F);
                mcc$set$moveStrafing(this, 0.0F);
            }
        }
    }

    /** What a killed slime falls apart into; a mod's slime answers one of its own. */
    protected EntitySlime createInstance() {
        return new EntitySlime(mcc$get$worldObj(this));
    }

    /** A killed slime of more than the smallest size leaves two to four of half its size. */
    @Override
    public void setDead() {
        int size = getSlimeSize();
        World world = mcc$get$worldObj(this);
        if (!mcc$games() && !world.isRemote && size > 1 && getHealth() <= 0.0F) {
            int count = 2 + rand.nextInt(3);
            for (int i = 0; i < count; i++) {
                float dx = ((float) (i % 2) - 0.5F) * size / 4.0F;
                float dz = ((float) (i / 2) - 0.5F) * size / 4.0F;
                EntitySlime part = createInstance();
                part.setSlimeSize(size / 2);
                part.setLocationAndAngles(mcc$get$posX(this) + dx, mcc$get$posY(this) + 0.5D, mcc$get$posZ(this) + dz, rand.nextFloat() * 360.0F, 0.0F);
                world.spawnEntityInWorld(part);
            }
        }
        super.setDead();
    }

    /** Hurts a player it touches and sees. */
    @Override
    public void onCollideWithPlayer(EntityPlayer player) {
        if (!canDamagePlayer()) return;
        int size = getSlimeSize();
        if (canEntityBeSeen(player) && getDistanceSqToEntity(player) < 0.6D * size * 0.6D * size
                && player.attackEntityFrom(DamageSource.causeMobDamage(this), getAttackStrength())) {
            playSound("mob.attack", 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
        }
    }

    /** Whether touching it hurts: not the smallest. */
    protected boolean canDamagePlayer() {
        return getSlimeSize() > 1;
    }

    @Override
    protected String getHurtSound() {
        return "mob.slime." + (getSlimeSize() > 1 ? "big" : "small");
    }

    @Override
    protected String getDeathSound() {
        return "mob.slime." + (getSlimeSize() > 1 ? "big" : "small");
    }

    @Override
    protected Item getDropItem() {
        return getSlimeSize() == 1 ? Items.slime_ball : Item.getItemById(0);
    }

    @Override
    public int getVerticalFaceSpeed() {
        return 0;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Size", getSlimeSize() - 1);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        int size = tag.getInteger("Size");
        if (size < 0) size = 0;
        setSlimeSize(size + 1);
    }

    /** 1.7.10's slime rule: at night in swamps, or deep down in slime chunks (never merely because it is dark). */
    @Override
    public boolean getCanSpawnHere() {
        // during chunk generation (a region) the live level is not read off its thread: the generic rules answer, as on 1.12.2
        if (mcc$entity == null || mcc$region() != null || !(mcc$entity.level() instanceof net.minecraft.server.level.ServerLevel level)) return super.getCanSpawnHere();
        World world = mcc$get$worldObj(this);
        if (world.getWorldInfo().getTerrainType().handleSlimeSpawnReduction(rand, world)) return false; // a flat world has a quarter of them
        if (getSlimeSize() != 1 && level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return false;
        var pos = mcc$entity.blockPosition();
        double y = mcc$get$posY(this);
        if (level.getBiome(pos).is(net.minecraft.tags.BiomeTags.ALLOWS_SURFACE_SLIME_SPAWNS) && y > 50.0D && y < 70.0D
                && rand.nextFloat() < 0.5F && rand.nextFloat() < level.getMoonBrightness()
                && level.getMaxLocalRawBrightness(pos) <= rand.nextInt(8)) {
            return super.getCanSpawnHere();
        }
        if (rand.nextInt(10) != 0) return false;
        var chunk = new net.minecraft.world.level.ChunkPos(pos);
        boolean slimeChunk = net.minecraft.world.level.levelgen.WorldgenRandom.seedSlimeChunk(chunk.x, chunk.z, level.getSeed(), 987234911L).nextInt(10) == 0;
        return slimeChunk && y < 40.0D && super.getCanSpawnHere();
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 1);
    }

    public int getSlimeSize() {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Slime s && !mcc$hosted()) return s.getSize();
        return dataWatcher.getWatchableObjectByte(16);
    }

    /** The sound of a jump: the big or the small squish. */
    protected String getJumpSound() {
        return "mob.slime." + (getSlimeSize() > 1 ? "big" : "small");
    }

    /** Whether the slime squishes when it jumps (every size above 0, so none of the tiniest ones in 1.7.10 terms). */
    protected boolean makesSoundOnJump() {
        return getSlimeSize() > 0;
    }

    private net.minecraft.world.entity.monster.Slime mcc$modern() {
        return mcc$games() && mcc$entity instanceof net.minecraft.world.entity.monster.Slime s ? s : null;
    }

    /** Phantom: the squash of the body after a landing, shown by the renderer and eased back to zero by {@link #alterSquishAmount}. */
    @Deprecated
    public float squishAmount;
    private float mcc$local_squishAmount;

    public static float mcc$get$squishAmount(EntitySlime e) {
        var m = e.mcc$modern();
        return m != null ? m.targetSquish : e.mcc$local_squishAmount;
    }

    public static void mcc$set$squishAmount(EntitySlime e, float v) {
        var m = e.mcc$modern();
        if (m != null) m.targetSquish = v;
        else e.mcc$local_squishAmount = v;
    }

    /** Phantom: the squash shown now. */
    @Deprecated
    public float squishFactor;
    private float mcc$local_squishFactor;

    public static float mcc$get$squishFactor(EntitySlime e) {
        var m = e.mcc$modern();
        return m != null ? m.squish : e.mcc$local_squishFactor;
    }

    public static void mcc$set$squishFactor(EntitySlime e, float v) {
        var m = e.mcc$modern();
        if (m != null) m.squish = v;
        else e.mcc$local_squishFactor = v;
    }

    /** Phantom: the squash shown a tick ago. */
    @Deprecated
    public float prevSquishFactor;
    private float mcc$local_prevSquishFactor;

    public static float mcc$get$prevSquishFactor(EntitySlime e) {
        var m = e.mcc$modern();
        return m != null ? m.oSquish : e.mcc$local_prevSquishFactor;
    }

    public static void mcc$set$prevSquishFactor(EntitySlime e, float v) {
        var m = e.mcc$modern();
        if (m != null) m.oSquish = v;
        else e.mcc$local_prevSquishFactor = v;
    }

    /** Eases the squash of the body (each tick it keeps 60% of it). */
    protected void alterSquishAmount() {
        mcc$set$squishAmount(this, mcc$get$squishAmount(this) * 0.6F);
    }

    /** What a slime does besides living: it leaves in a peaceful world, and squashes, splashes and squishes where it lands. */
    @Override
    public void onUpdate() {
        World world = mcc$get$worldObj(this);
        if (!world.isRemote && World.mcc$get$difficultySetting(world) == legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty.PEACEFUL && getSlimeSize() > 0) {
            mcc$set$isDead(this, true);
        }
        if (!mcc$standsForGames()) {
            mcc$local_squishFactor += (mcc$local_squishAmount - mcc$local_squishFactor) * 0.5F;
            mcc$local_prevSquishFactor = mcc$local_squishFactor;
        }
        boolean stood = mcc$get$onGround(this);
        super.onUpdate();
        mcc$moved(world, stood, mcc$get$onGround(this));
    }

    /** The part of {@link #onUpdate} after the slime has moved: it left the ground, or came back to it. */
    final void mcc$moved(World world, boolean stood, boolean stands) {
        if (stands && !stood) {
            int size = getSlimeSize();
            for (int i = 0; i < size * 8; i++) {
                float angle = rand.nextFloat() * (float) Math.PI * 2.0F;
                float far = rand.nextFloat() * 0.5F + 0.5F;
                float dx = MathHelper.sin(angle) * size * 0.5F * far;
                float dz = MathHelper.cos(angle) * size * 0.5F * far;
                world.spawnParticle(getSlimeParticle(), mcc$get$posX(this) + dx, mcc$get$boundingBox(this).minY, mcc$get$posZ(this) + dz, 0.0D, 0.0D, 0.0D);
            }
            if (makesSoundOnLand()) playSound(getJumpSound(), getSoundVolume(), ((rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F) / 0.8F);
            mcc$set$squishAmount(this, -0.5F);
        } else if (!stands && stood) {
            mcc$set$squishAmount(this, 1.0F);
        }
        alterSquishAmount();
        if (world.isRemote) setSize(0.6F * getSlimeSize(), 0.6F * getSlimeSize());
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F * getSlimeSize();
    }

    /** Whether landing makes the squish sound: the bigger slimes only. */
    protected boolean makesSoundOnLand() {
        return getSlimeSize() > 2;
    }

    /** Ticks between two jumps (10 to 29); subclasses shorten or lengthen it. */
    protected int getJumpDelay() {
        return rand.nextInt(20) + 10;
    }

    /** Damage it does to a player it touches: its size. */
    protected int getAttackStrength() {
        return getSlimeSize();
    }

    public void setSlimeSize(int size) {
        if (mcc$entity instanceof net.minecraft.world.entity.monster.Slime s && !mcc$hosted()) {
            s.setSize(size, true);
            return;
        }
        dataWatcher.updateObject(16, (byte) size);
        setSize(0.6F * size, 0.6F * size);
        setPosition(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(size * size);
        setHealth(getMaxHealth());
        experienceValue = size;
    }

    /** The particle the slime leaves where it lands. */
    protected String getSlimeParticle() {
        return "slime";
    }
}
