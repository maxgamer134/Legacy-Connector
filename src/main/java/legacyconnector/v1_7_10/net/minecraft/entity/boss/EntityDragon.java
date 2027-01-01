package legacyconnector.v1_7_10.net.minecraft.entity.boss;

import legacyconnector.v1_7_10.net.minecraft.block.BlockEndPortal;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityMultiPart;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * 1.7.10 ender dragon, the base of mods' dragon bosses (Draconic Evolution's), which usually replace its flight AI with
 * their own copy: the body parts, the 64-tick position ring buffer their models read and the part-damage rules. The parts
 * are not entities of the world; the dragon itself takes the hits (a modern player cannot target a part), counted as body
 * hits.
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

    /** Records this tick's yaw and height (what vanilla's flight AI did first each tick; mods' copies do it themselves). */
    @Override
    public void onLivingUpdate() {
        mcc$local_prevAnimTime = mcc$local_animTime;
        mcc$local_animTime += 0.1F;
        float yaw = MathHelper.wrapAngleTo180_float(mcc$get$rotationYaw(this));
        mcc$set$rotationYaw(this, yaw);
        double y = mcc$get$posY(this);
        if (ringBufferIndex < 0) {
            for (double[] entry : ringBuffer) {
                entry[0] = yaw;
                entry[1] = y;
            }
        }
        if (++ringBufferIndex == ringBuffer.length) ringBufferIndex = 0;
        ringBuffer[ringBufferIndex][0] = yaw;
        ringBuffer[ringBufferIndex][1] = y;
        super.onLivingUpdate();
    }

    @Override
    public Entity[] getParts() {
        return dragonPartArray;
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
        return attackEntityFromPart(dragonPartBody, source, damage);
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

    private legacyconnector.v1_7_10.net.minecraft.entity.Entity target;

    /** Where it flies next: half of the time at a player, else at a place of the island more than ten blocks away. */
    private void setNewTarget() {
        forceNewTarget = false;
        java.util.List<?> players = World.mcc$get$playerEntities(mcc$world());
        if (rand.nextInt(2) == 0 && !players.isEmpty()) {
            target = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) players.get(rand.nextInt(players.size()));
            return;
        }
        double dx, dy, dz;
        do {
            targetX = rand.nextFloat() * 120.0F - 60.0F;
            targetY = 70.0F + rand.nextFloat() * 50.0F;
            targetZ = rand.nextFloat() * 120.0F - 60.0F;
            dx = mcc$get$posX(this) - targetX;
            dy = mcc$get$posY(this) - targetY;
            dz = mcc$get$posZ(this) - targetZ;
        } while (!(dx * dx + dy * dy + dz * dz > 100.0D));
        target = null;
    }
}
