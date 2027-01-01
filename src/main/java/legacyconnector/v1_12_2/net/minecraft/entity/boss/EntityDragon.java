package legacyconnector.v1_12_2.net.minecraft.entity.boss;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase.PhaseList;
import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 ender dragon. A view reads the modern dragon (death ticks, body part); its fight and phase managers are the modern
 * game's (not modelled as legacy objects). */
public class EntityDragon extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityMultiPart, legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob {
    public EntityDragon(World world) {
        super(world);
        mcc$makeParts();
        if (!mcc$existingNativeView()) setHealth(getMaxHealth()); // a view of the game's own dragon keeps its health
        mcc$kindSize(16.0F, 8.0F);
        mcc$set$noClip(this, true);
        mcc$set$isImmuneToFire(this, true);
        ignoreFrustumCheck = true;
    }

    protected EntityDragon(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
        mcc$makeParts();
    }

    protected net.minecraft.world.entity.boss.enderdragon.EnderDragon mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon m ? m : null;
    }

    /** Phantom: the ticks until the next growl, the newest entry of the flight path buffer (-1 before the first tick) and the damage taken while sitting. */
    @Deprecated
    public int growlTime;
    private int mcc$local_growlTime = 100;
    @Deprecated
    public int ringBufferIndex;
    private int mcc$local_ringBufferIndex = -1;
    @Deprecated
    public int sittingDamageReceived;
    private int mcc$local_sittingDamageReceived;

    public static int mcc$get$growlTime(EntityDragon e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.DRAGON_GROWL_TIME.getInt(m) : e.mcc$local_growlTime;
    }

    public static void mcc$set$growlTime(EntityDragon e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.DRAGON_GROWL_TIME.set(m, v);
        else e.mcc$local_growlTime = v;
    }

    public static int mcc$get$ringBufferIndex(EntityDragon e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.DRAGON_RING_BUFFER_INDEX.getInt(m) : e.mcc$local_ringBufferIndex;
    }

    public static void mcc$set$ringBufferIndex(EntityDragon e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.DRAGON_RING_BUFFER_INDEX.set(m, v);
        else e.mcc$local_ringBufferIndex = v;
    }

    public static int mcc$get$sittingDamageReceived(EntityDragon e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.DRAGON_SITTING_DAMAGE_RECEIVED.getInt(m) : e.mcc$local_sittingDamageReceived;
    }

    public static void mcc$set$sittingDamageReceived(EntityDragon e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.DRAGON_SITTING_DAMAGE_RECEIVED.set(m, v);
        else e.mcc$local_sittingDamageReceived = v;
    }

    /** The phases of the fight (the modern dragon's). */
    public legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase.PhaseManager getPhaseManager() {
        return new legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase.PhaseManager(this);
    }

    public static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> PHASE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityDragon.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.boss.enderdragon.EnderDragon.class, "DATA_PHASE");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(PHASE, PhaseList.HOVER.getId());
    }

    /** The phase of a mod's own dragon, which has no modern one to ask; the client is told. */
    public PhaseList<?> mcc$ownPhase() {
        Integer id = dataManager.get(PHASE);
        return id == null ? PhaseList.HOVER : PhaseList.getById(id);
    }

    public void mcc$ownPhase(PhaseList<?> phase) {
        dataManager.set(PHASE, phase.getId());
    }

    /** The dragon fight of the end this dragon belongs to, or null. */
    public legacyconnector.v1_12_2.net.minecraft.world.end.DragonFightManager getFightManager() {
        var m = mcc$self();
        var fight = m == null ? null : m.getDragonFight();
        return fight == null ? null : new legacyconnector.v1_12_2.net.minecraft.world.end.DragonFightManager(fight);
    }

    /**
     * 1.8's private {@code target}, the entity the dragon flew at (null: a point of its round). Phantom: the modern dragon follows an entity only in its strafing
     * phase, so that phase's target is read, and setting one puts the dragon into the phase (null sends it back to its round). It fires a
     * fireball at its target there, where 1.8's flew into it.
     */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity target;
    private legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$target;

    public static legacyconnector.v1_12_2.net.minecraft.entity.Entity mcc$get$target(EntityDragon e) {
        var m = e.mcc$self();
        if (m == null || e.mcc$hosted()) return e.mcc$target;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.dragonTarget(m));
    }

    public static void mcc$set$target(EntityDragon e, legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        e.mcc$target = target;
        var m = e.mcc$self();
        if (m == null || e.mcc$hosted() || m.level().isClientSide) return;
        var strafe = net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase.STRAFE_PLAYER;
        if (target != null && target.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity living) {
            m.getPhaseManager().setPhase(strafe);
            m.getPhaseManager().getPhase(strafe).setTarget(living);
        } else if (m.getPhaseManager().getCurrentPhase().getPhase() == strafe) {
            m.getPhaseManager().setPhase(net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase.HOLDING_PATTERN);
        }
    }

    @Deprecated
    public int deathTicks;
    private int mcc$deathTicks;

    public static int mcc$get$deathTicks(EntityDragon e) {
        var m = e.mcc$self();
        return m != null && !e.mcc$hosted() ? m.dragonDeathTime : e.mcc$deathTicks;
    }

    public static void mcc$set$deathTicks(EntityDragon e, int v) {
        var m = e.mcc$self();
        if (m != null && !e.mcc$hosted()) m.dragonDeathTime = v;
        e.mcc$deathTicks = v;
    }

    /** Phantom: the crystal healing the dragon (redirected to {@code mcc$get$healingEnderCrystal}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal healingEnderCrystal;
    private legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal mcc$healingCrystal;

    /** A modern dragon's nearest crystal; a mod's dragon keeps its own. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal mcc$get$healingEnderCrystal(EntityDragon e) {
        var m = e.mcc$self();
        if (m == null || e.mcc$hosted()) return e.mcc$healingCrystal;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(m.nearestCrystal)
                instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal crystal ? crystal : null;
    }

    public static void mcc$set$healingEnderCrystal(EntityDragon e, legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal crystal) {
        var m = e.mcc$self();
        if (m == null || e.mcc$hosted()) e.mcc$healingCrystal = crystal;
        else m.nearestCrystal = crystal != null && crystal.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal c ? c : null;
    }

    /** Its hit boxes, in the game's order (the game's own dragon has the same eight). */
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart[] dragonPartArray;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartHead;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartNeck;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartBody;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartTail1;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartTail2;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartTail3;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartWing1;
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart dragonPartWing2;

    private void mcc$makeParts() {
        var games = mcc$hosted() ? null : mcc$self();
        String[] names = {"head", "neck", "body", "tail", "tail", "tail", "wing", "wing"};
        float[] sizes = {6.0F, 6.0F, 8.0F, 4.0F, 4.0F, 4.0F, 4.0F, 4.0F};
        var parts = new legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart[names.length];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = games != null ? new legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart(this, games.getSubEntities()[i])
                    : new legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart(this, names[i], sizes[i], sizes[i]);
        }
        dragonPartArray = parts;
        dragonPartHead = parts[0];
        dragonPartNeck = parts[1];
        dragonPartBody = parts[2];
        dragonPartTail1 = parts[3];
        dragonPartTail2 = parts[4];
        dragonPartTail3 = parts[5];
        dragonPartWing1 = parts[6];
        dragonPartWing2 = parts[7];
    }

    /** The hit box that stands for this one of the game's dragon, or null. */
    public legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart mcc$part(net.minecraft.world.entity.boss.EnderDragonPart part) {
        if (dragonPartArray != null) for (var known : dragonPartArray) if (known.mcc$entity == part) return known;
        return null;
    }

    /** Phantom: the wing-flap animation phase ({@link #mcc$get$animTime}; the modern dragon's {@code flapTime}). */
    @Deprecated
    public float animTime;
    /** Phantom: the animation phase of the previous tick ({@link #mcc$get$prevAnimTime}; the modern {@code oFlapTime}). */
    @Deprecated
    public float prevAnimTime;
    private float mcc$animTime;
    private float mcc$prevAnimTime;

    public static float mcc$get$animTime(EntityDragon e) {
        var m = e.mcc$self();
        return m != null && !e.mcc$hosted() ? m.flapTime : e.mcc$animTime;
    }

    public static void mcc$set$animTime(EntityDragon e, float v) {
        var m = e.mcc$self();
        if (m != null && !e.mcc$hosted()) m.flapTime = v;
        e.mcc$animTime = v;
    }

    public static float mcc$get$prevAnimTime(EntityDragon e) {
        var m = e.mcc$self();
        return m != null && !e.mcc$hosted() ? m.oFlapTime : e.mcc$prevAnimTime;
    }

    public static void mcc$set$prevAnimTime(EntityDragon e, float v) {
        var m = e.mcc$self();
        if (m != null && !e.mcc$hosted()) m.oFlapTime = v;
        e.mcc$prevAnimTime = v;
    }

    /** The recorded movement of the body at {@code index} ticks ago, smoothed to the partial tick: {yaw, y, z-wobble} as the parts follow it. */
    public double[] getMovementOffsets(int index, float partialTicks) {
        var m = mcc$self();
        if (m != null) return m.getLatencyPos(index, partialTicks);
        return new double[] {0.0D, mcc$y(), 0.0D};
    }

    /**
     * The height of a head or neck part above the body (1.12): landing and take-off scale with the distance to the podium, a
     * stationary phase spaces the parts evenly, otherwise the part follows the recorded height difference.
     */
    public float getHeadPartYOffset(int part, double[] spineStart, double[] partPos) {
        var m = mcc$self();
        double offset;
        if (m != null) {
            var phase = m.getPhaseManager().getCurrentPhase();
            var type = phase.getPhase();
            if (type == net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase.LANDING
                    || type == net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase.TAKEOFF) {
                var podium = m.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        net.minecraft.world.level.levelgen.feature.EndPodiumFeature.getLocation(net.minecraft.core.BlockPos.ZERO));
                float f = Math.max((float) Math.sqrt(m.distanceToSqr(podium.getCenter())) / 4.0F, 1.0F);
                offset = (double) ((float) part / f);
                return (float) offset;
            }
            if (phase.isSitting()) return (float) part;
        } else {
            // a mod's own dragon: it hovers until something puts it into another phase
            var phase = mcc$ownPhase();
            if (phase == PhaseList.LANDING || phase == PhaseList.TAKEOFF) {
                if (mcc$entity == null) return (float) part;
                var podium = mcc$entity.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        net.minecraft.world.level.levelgen.feature.EndPodiumFeature.getLocation(net.minecraft.core.BlockPos.ZERO));
                return (float) part / Math.max((float) Math.sqrt(mcc$entity.distanceToSqr(podium.getCenter())) / 4.0F, 1.0F);
            }
            if (phase == PhaseList.HOVER || phase == PhaseList.SITTING_FLAMING || phase == PhaseList.SITTING_SCANNING || phase == PhaseList.SITTING_ATTACKING) return (float) part;
        }
        offset = part == 6 ? 0.0D : partPos[1] - spineStart[1];
        return (float) offset;
    }

    /** A crystal was destroyed: it hurts the dragon it healed, and the phase may turn on whoever did it (a mod's own dragon has no phases). */
    public void onCrystalDestroyed(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal crystal, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            DamageSource source) {
        var m = mcc$self();
        if (m == null || pos == null || crystal == null || !(crystal.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal c)) return;
        m.onCrystalDestroyed(c, pos.mcc$modern(), source == null ? m.level().damageSources().generic() : source.mcc$modern(m.level()));
    }

    /** Where the head looks (up while it lands, starts or sits). */
    public legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d getHeadLookVec(float partialTicks) {
        var m = mcc$self();
        return m == null ? getLook(partialTicks) : legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(m.getHeadLookVector(partialTicks));
    }

    /** Damage to one of its parts: the head takes all of it, the others a quarter and up to one point; only players and explosions hurt it. */
    public boolean attackEntityFromPart(legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart part, DamageSource source, float damage) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) {
            return part != null && part.mcc$entity instanceof net.minecraft.world.entity.boss.EnderDragonPart hit && source != null && m.hurt(hit, source.mcc$modern(m.level()), damage);
        }
        if (part != dragonPartHead) damage = damage / 4.0F + Math.min(damage, 1.0F);
        if (damage < 0.01F) return false;
        if (source.getTrueSource() instanceof EntityPlayer || source.isExplosion()) attackEntityFrom(source, damage);
        return true;
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(200.0D);
    }

    @Override
    public boolean isNonBoss() {
        return false;
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity[] getParts() {
        var m = mcc$self();
        if (m == null) return null; // a mod's own dragon moves no boxes here: none of them would be where it is
        return dragonPartArray;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.ENDER_DRAGON_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.ENDER_DRAGON_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        // 1.12's dragon had a living thing's death sound; its roar is the broadcast of onDeathUpdate
        return mcc$hosted() ? super.getDeathSound() : legacy(SoundEvents.ENDER_DRAGON_DEATH);
    }

    /**
     * 1.12.2's dying dragon: ten seconds of rising and turning, the explosions and the experience. The fight of an End is only asked whether
     * its dragon was ever killed: what else 1.12 told it did nothing for a dragon that is not the fight's own, so it is not told here.
     */
    @Override
    protected void onDeathUpdate() {
        if (!mcc$hosted()) {
            super.onDeathUpdate();
            return;
        }
        int ticks = ++mcc$deathTicks;
        World world = mcc$world();
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        // the large explosions were onLivingUpdate's, which did nothing else for a dead dragon
        mcc$explosion(world, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.EXPLOSION_LARGE, x, y, z);
        if (ticks >= 180 && ticks <= 200) mcc$explosion(world, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.EXPLOSION_HUGE, x, y, z);
        boolean server = !world.isRemote;
        boolean loot = world.getGameRules().getBoolean("doMobLoot");
        int experience = 500;
        if (server && legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(world)
                instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldProviderEnd end) {
            var fight = end.getDragonFightManager();
            if (fight != null && !fight.hasPreviouslyKilledDragon()) experience = 12000;
        }
        if (server) {
            if (ticks > 150 && ticks % 5 == 0 && loot) mcc$experience(world, (int) (experience * 0.08F));
            if (ticks == 1) world.playBroadcastSound(1028, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this), 0);
        }
        // a dead 1.12 dragon did not travel: nothing but this move, through walls
        if (mcc$entity != null) {
            mcc$entity.setNoGravity(true);
            mcc$entity.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }
        mcc$set$noClip(this, true);
        move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, 0.0D, 0.1F, 0.0D);
        float yaw = mcc$get$rotationYaw(this) + 20.0F;
        mcc$set$rotationYaw(this, yaw);
        mcc$set$renderYawOffset(this, yaw);
        if (ticks == 200 && server) {
            if (loot) mcc$experience(world, (int) (experience * 0.2F));
            setDead();
        }
    }

    private void mcc$explosion(World world, legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes type, double x, double y, double z) {
        float dx = (rand.nextFloat() - 0.5F) * 8.0F;
        float dy = (rand.nextFloat() - 0.5F) * 4.0F;
        float dz = (rand.nextFloat() - 0.5F) * 8.0F;
        world.spawnParticle(type, x + dx, y + 2.0D + dy, z + dz, 0.0D, 0.0D, 0.0D);
    }

    private void mcc$experience(World world, int points) {
        while (points > 0) {
            int orb = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb.getXPSplit(points);
            points -= orb;
            world.spawnEntity(new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb(world, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), orb));
        }
    }

    @Override
    public World getWorld() {
        return mcc$get$world(this);
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        var phase = getPhaseManager().getCurrentPhase();
        if (phase != null) tag.setInteger("DragonPhase", phase.getType().getId());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        if (tag.hasKey("DragonPhase")) getPhaseManager().setPhase(legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase.PhaseList.getById(tag.getInteger("DragonPhase")));
    }

    /** It rides nothing. */
    @Override
    protected boolean canBeRidden(legacyconnector.v1_12_2.net.minecraft.entity.Entity vehicle) {
        return false;
    }
}
