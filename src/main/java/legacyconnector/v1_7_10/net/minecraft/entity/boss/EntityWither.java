package legacyconnector.v1_7_10.net.minecraft.entity.boss;

import legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureAttribute;
import legacyconnector.v1_7_10.net.minecraft.entity.IRangedAttackMob;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.stats.AchievementList;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10 wither: three heads whose targets are watcher slots 17-19 and whose angles {@link #func_82207_a}/{@link #func_82210_r}
 * give the renderer; slot 20 is the spawn invulnerability timer. A plain wither is the modern boss; mods' withers (Botania's pink
 * wither) keep this state and run the behaviour below: they fly at their target, shoot skulls from all three heads, shrug off arrows once
 * armoured and break the blocks around them after a hit.
 */
public class EntityWither extends EntityMob implements IBossDisplayData, IRangedAttackMob {
    public float[] field_82220_d = new float[2];
    public float[] field_82221_e = new float[2];
    public float[] field_82217_f = new float[2];
    public float[] field_82218_g = new float[2];
    public int[] field_82223_h = new int[2];
    public int[] field_82224_i = new int[2];
    public int field_82222_j;
    /** Who the wither attacks: anything living that is not undead. */
    public static final IEntitySelector attackEntitySelector = e -> e instanceof EntityLivingBase l
            && l.getCreatureAttribute() != EnumCreatureAttribute.UNDEAD;

    /** View of a modern wither. */
    public EntityWither(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityWither(World world) {
        super(world);
        if (!mcc$existingNativeView()) setHealth(getMaxHealth());
        mcc$kindSize(0.9F, 4.0F);
        this.isImmuneToFire = true;
        getNavigator().setCanSwim(true);
        // 1.7.10's constructor: a mod's wither inherits this task list
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIArrowAttack(this, 1.0D, 40, 20.0F));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAINearestAttackableTarget(this, legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving.class, 0, false, false, attackEntitySelector));
        this.experienceValue = 50;
    }

    private net.minecraft.world.entity.boss.wither.WitherBoss mcc$wither() {
        return mcc$entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss w && !mcc$hosted() ? w : null;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(17, Integer.valueOf(0));
        dataWatcher.addObject(18, Integer.valueOf(0));
        dataWatcher.addObject(19, Integer.valueOf(0));
        dataWatcher.addObject(20, Integer.valueOf(0));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(300.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.6000000238418579D);
        getEntityAttribute(SharedMonsterAttributes.followRange).setBaseValue(40.0D);
    }

    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** Hosted: flies at the middle head's target (five blocks above it until armoured) and turns each side head towards its own for the renderer. */
    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) mcc$fly();
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        for (int i = 0; i < 2; i++) {
            field_82218_g[i] = field_82221_e[i];
            field_82217_f[i] = field_82220_d[i];
            Entity target = getWatchedTargetId(i + 1) > 0 ? mcc$world().getEntityByID(getWatchedTargetId(i + 1)) : null;
            if (target != null) {
                double hx = func_82214_u(i + 1), hy = func_82208_v(i + 1), hz = func_82213_w(i + 1);
                double dx = mcc$get$posX(target) - hx;
                double dy = mcc$get$posY(target) + target.getEyeHeight() - hy;
                double dz = mcc$get$posZ(target) - hz;
                double dist = Math.sqrt(dx * dx + dz * dz);
                float yaw = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
                float pitch = (float) -(Math.atan2(dy, dist) * 180.0D / Math.PI);
                field_82220_d[i] = mcc$turn(field_82220_d[i], pitch, 40.0F);
                field_82221_e[i] = mcc$turn(field_82221_e[i], yaw, 10.0F);
            } else {
                field_82221_e[i] = mcc$turn(field_82221_e[i], mcc$get$renderYawOffset(this), 10.0F);
            }
        }
        World world = mcc$world();
        boolean armored = isArmored();
        for (int head = 0; head < 3; ++head) {
            double x = func_82214_u(head), y = func_82208_v(head), z = func_82213_w(head);
            world.spawnParticle("smoke", x + mcc$spread(), y + mcc$spread(), z + mcc$spread(), 0.0D, 0.0D, 0.0D);
            if (armored && rand.nextInt(4) == 0) {
                world.spawnParticle("mobSpell", x + mcc$spread(), y + mcc$spread(), z + mcc$spread(), 0.699999988079071D, 0.699999988079071D, 0.5D);
            }
        }
        if (getInvulTime() > 0) {
            for (int i = 0; i < 3; ++i) {
                world.spawnParticle("mobSpell", mcc$get$posX(this) + rand.nextGaussian(), mcc$get$posY(this) + rand.nextFloat() * 3.3F,
                        mcc$get$posZ(this) + rand.nextGaussian(), 0.699999988079071D, 0.699999988079071D, 0.8999999761581421D);
            }
        }
    }

    private double mcc$spread() {
        return rand.nextGaussian() * 0.30000001192092896D;
    }

    private void mcc$fly() {
        World world = mcc$world();
        mcc$set$motionY(this, mcc$get$motionY(this) * 0.6000000238418579D);
        Entity target = world.isRemote || getWatchedTargetId(0) <= 0 ? null : world.getEntityByID(getWatchedTargetId(0));
        if (target != null) {
            double y = mcc$get$posY(this), targetY = mcc$get$posY(target);
            if (y < targetY || !isArmored() && y < targetY + 5.0D) {
                double up = Math.max(0.0D, mcc$get$motionY(this));
                mcc$set$motionY(this, up + (0.5D - up) * 0.6000000238418579D);
            }
            double dx = mcc$get$posX(target) - mcc$get$posX(this), dz = mcc$get$posZ(target) - mcc$get$posZ(this);
            double distSq = dx * dx + dz * dz;
            if (distSq > 9.0D) {
                double dist = MathHelper.sqrt_double(distSq);
                mcc$set$motionX(this, mcc$get$motionX(this) + (dx / dist * 0.5D - mcc$get$motionX(this)) * 0.6000000238418579D);
                mcc$set$motionZ(this, mcc$get$motionZ(this) + (dz / dist * 0.5D - mcc$get$motionZ(this)) * 0.6000000238418579D);
            }
        }
        double mx = mcc$get$motionX(this), mz = mcc$get$motionZ(this);
        if (mx * mx + mz * mz > 0.05000000074505806D) mcc$set$rotationYaw(this, (float) Math.atan2(mz, mx) * (180.0F / (float) Math.PI) - 90.0F);
    }

    /** The spawn countdown and its blast; after it the two side heads look for targets of their own and shoot, and blocks around break after a hit. */
    @Override
    protected void updateAITasks() {
        World world = mcc$world();
        boolean griefing = world.getGameRules().getGameRuleBooleanValue("mobGriefing");
        if (getInvulTime() > 0) {
            int left = getInvulTime() - 1;
            if (left <= 0) {
                world.newExplosion(this, mcc$get$posX(this), mcc$get$posY(this) + getEyeHeight(), mcc$get$posZ(this), 7.0F, false, griefing);
                world.playBroadcastSound(1013, (int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this), 0);
            }
            setInvulTime(left);
            if (mcc$get$ticksExisted(this) % 10 == 0) heal(10.0F);
            return;
        }
        super.updateAITasks();
        for (int head = 1; head < 3; ++head) mcc$sideHead(world, head);
        mcc$middleHead();
        if (field_82222_j > 0 && --field_82222_j == 0 && griefing) mcc$breakAround(world);
        if (mcc$get$ticksExisted(this) % 20 == 0) heal(1.0F);
    }

    private void mcc$middleHead() {
        EntityLivingBase target = getAttackTarget();
        func_82211_c(0, target == null ? 0 : target.getEntityId());
    }

    private void mcc$sideHead(World world, int head) {
        int side = head - 1, now = mcc$get$ticksExisted(this);
        if (now < field_82223_h[side]) return;
        field_82223_h[side] = now + 10 + rand.nextInt(10);
        EnumDifficulty difficulty = World.mcc$get$difficultySetting(world);
        if ((difficulty == EnumDifficulty.NORMAL || difficulty == EnumDifficulty.HARD) && field_82224_i[side]++ > 15) {
            double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
            launchWitherSkullToCoords(head + 1, MathHelper.getRandomDoubleInRange(rand, x - 10.0D, x + 10.0D),
                    MathHelper.getRandomDoubleInRange(rand, y - 5.0D, y + 5.0D), MathHelper.getRandomDoubleInRange(rand, z - 10.0D, z + 10.0D), true);
            field_82224_i[side] = 0;
        }
        int id = getWatchedTargetId(head);
        if (id > 0) {
            Entity target = world.getEntityByID(id);
            if (target instanceof EntityLivingBase living && living.isEntityAlive() && getDistanceSqToEntity(living) <= 900.0D && canEntityBeSeen(living)) {
                launchWitherSkullToEntity(head + 1, living);
                field_82223_h[side] = now + 40 + rand.nextInt(20);
                field_82224_i[side] = 0;
            } else {
                func_82211_c(head, 0);
            }
            return;
        }
        java.util.List<Object> near = new java.util.ArrayList<>(world.selectEntitiesWithinAABB(EntityLivingBase.class,
                mcc$get$boundingBox(this).expand(20.0D, 8.0D, 20.0D), attackEntitySelector));
        for (int tries = 0; tries < 10 && !near.isEmpty(); ++tries) {
            EntityLivingBase living = (EntityLivingBase) near.get(rand.nextInt(near.size()));
            if (living != this && living.isEntityAlive() && canEntityBeSeen(living)) {
                if (!(living instanceof EntityPlayer player) || !PlayerCapabilities.mcc$get$disableDamage(player.capabilities)) func_82211_c(head, living.getEntityId());
                return;
            }
            near.remove(living);
        }
    }

    /** What stands in the three by four by three blocks of its body. */
    private void mcc$breakAround(World world) {
        int x = MathHelper.floor_double(mcc$get$posX(this)), y = MathHelper.floor_double(mcc$get$posY(this)), z = MathHelper.floor_double(mcc$get$posZ(this));
        boolean broken = false;
        for (int dx = -1; dx <= 1; ++dx) {
            for (int dz = -1; dz <= 1; ++dz) {
                for (int dy = 0; dy <= 3; ++dy) {
                    var block = world.getBlock(x + dx, y + dy, z + dz);
                    if (!block.isAir(world, x + dx, y + dy, z + dz) && block.canEntityDestroy(world, x + dx, y + dy, z + dz, this)) {
                        broken = world.breakBlock(x + dx, y + dy, z + dz, true) || broken;
                    }
                }
            }
        }
        if (broken) world.playAuxSFXAtEntity(null, 1012, (int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this), 0);
    }

    private void launchWitherSkullToEntity(int head, EntityLivingBase target) {
        launchWitherSkullToCoords(head, mcc$get$posX(target), mcc$get$posY(target) + target.getEyeHeight() * 0.5D, mcc$get$posZ(target),
                head == 0 && rand.nextFloat() < 0.001F);
    }

    private void launchWitherSkullToCoords(int head, double x, double y, double z, boolean blue) {
        World world = mcc$world();
        world.playAuxSFXAtEntity(null, 1014, (int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this), 0);
        double hx = func_82214_u(head), hy = func_82208_v(head), hz = func_82213_w(head);
        EntityWitherSkull skull = new EntityWitherSkull(world, this, x - hx, y - hy, z - hz);
        if (blue) skull.setInvulnerable(true);
        mcc$set$posX(skull, hx);
        mcc$set$posY(skull, hy);
        mcc$set$posZ(skull, hz);
        world.spawnEntityInWorld(skull);
    }

    /** Nothing hurts it while it spawns, no arrow once it is armoured, and never water or another undead. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (!mcc$hosted()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable() || source == DamageSource.drown || getInvulTime() > 0) return false;
        if (isArmored() && source.getSourceOfDamage() instanceof EntityArrow) return false;
        Entity attacker = source.getEntity();
        if (attacker instanceof EntityLivingBase living && !(attacker instanceof EntityPlayer) && living.getCreatureAttribute() == getCreatureAttribute()) return false;
        if (field_82222_j <= 0) field_82222_j = 20;
        for (int i = 0; i < field_82224_i.length; ++i) field_82224_i[i] += 3;
        return super.attackEntityFrom(source, amount);
    }

    /** Its star, and the achievement for every player near. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        dropItem(Items.nether_star, 1);
        World world = mcc$world();
        if (world.isRemote) return;
        for (Object player : world.getEntitiesWithinAABB(EntityPlayer.class, mcc$get$boundingBox(this).expand(50.0D, 100.0D, 50.0D))) {
            ((EntityPlayer) player).triggerAchievement(AchievementList.killWither);
        }
    }

    @Override
    protected void despawnEntity() {
        if (mcc$hosted()) mcc$set$entityAge(this, 0);
        else super.despawnEntity();
    }

    private static float mcc$turn(float current, float target, float max) {
        float d = net.minecraft.util.Mth.wrapDegrees(target - current);
        return current + Math.max(-max, Math.min(max, d));
    }

    private double func_82214_u(int head) {
        if (head <= 0) return mcc$get$posX(this);
        float yaw = (mcc$get$renderYawOffset(this) + 180 * (head - 1)) / 180.0F * (float) Math.PI;
        return mcc$get$posX(this) + Math.cos(yaw) * 1.3D;
    }

    private double func_82208_v(int head) {
        return head <= 0 ? mcc$get$posY(this) + 3.0D : mcc$get$posY(this) + 2.2D;
    }

    private double func_82213_w(int head) {
        if (head <= 0) return mcc$get$posZ(this);
        float yaw = (mcc$get$renderYawOffset(this) + 180 * (head - 1)) / 180.0F * (float) Math.PI;
        return mcc$get$posZ(this) + Math.sin(yaw) * 1.3D;
    }

    /** Pitch of side head {@code head} (0 or 1). */
    public float func_82207_a(int head) {
        return field_82221_e[head];
    }

    /** Yaw of side head {@code head}. */
    public float func_82210_r(int head) {
        return field_82220_d[head];
    }

    public int getInvulTime() {
        var w = mcc$wither();
        if (w != null) return w.getInvulnerableTicks();
        return dataWatcher.getWatchableObjectInt(20);
    }

    public void setInvulTime(int ticks) {
        var w = mcc$wither();
        if (w != null) w.setInvulnerableTicks(ticks);
        else dataWatcher.updateObject(20, Integer.valueOf(ticks));
    }

    /** Id of the entity head {@code head} (0 middle, 1 and 2 the sides) looks at. */
    public int getWatchedTargetId(int head) {
        var w = mcc$wither();
        if (w != null) return w.getAlternativeTarget(head);
        return dataWatcher.getWatchableObjectInt(17 + head);
    }

    public void func_82211_c(int head, int entityId) {
        var w = mcc$wither();
        if (w != null) w.setAlternativeTarget(head, entityId);
        else dataWatcher.updateObject(17 + head, Integer.valueOf(entityId));
    }

    /** Below half health the wither has its armour (arrows bounce off). */
    public boolean isArmored() {
        var w = mcc$wither();
        if (w != null) return w.isPowered();
        return getHealth() <= getMaxHealth() / 2.0F;
    }

    /** The spawn sequence: invulnerable and growing for 220 ticks. */
    public void func_82206_m() {
        setInvulTime(220);
        setHealth(getMaxHealth() / 3.0F);
    }

    @Override
    public void attackEntityWithRangedAttack(EntityLivingBase target, float distanceFactor) {
        launchWitherSkullToEntity(0, target);
    }

    @Override
    public int getTotalArmorValue() {
        return 4;
    }

    @Override
    public EnumCreatureAttribute getCreatureAttribute() {
        return EnumCreatureAttribute.UNDEAD;
    }

    @Override
    protected void fall(float distance) {
    }

    @Override
    public void setInWeb() {
    }

    /** No effect takes hold of a wither. */
    @Override
    public void addPotionEffect(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect effect) {
    }

    @Override
    public void mountEntity(Entity vehicle) {
        if (!mcc$hosted()) super.mountEntity(vehicle);
    }

    @Override
    public float getShadowSize() {
        return mcc$get$height(this) / 8.0F;
    }

    @Override
    protected String getLivingSound() {
        return "mob.wither.idle";
    }

    @Override
    protected String getHurtSound() {
        return "mob.wither.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.wither.death";
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Invul", getInvulTime());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setInvulTime(tag.getInteger("Invul"));
    }

    /** It glows. */
    @Override
    public int getBrightnessForRender(float partial) {
        return 15728880;
    }
}
