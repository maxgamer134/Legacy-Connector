package legacyconnector.v1_7_10.net.minecraft.entity.projectile;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.EnumDifficulty;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** The wither's skull: hurts and withers what it hits, heals its shooter by a kill, and blows up. */
public class EntityWitherSkull extends EntityFireball {
    public EntityWitherSkull(World world) {
        super(world);
        mcc$kindSize(0.3125F, 0.3125F);
    }

    public EntityWitherSkull(World world, EntityLivingBase shooter, double ax, double ay, double az) {
        super(world, shooter, ax, ay, az);
        mcc$kindSize(0.3125F, 0.3125F);
    }

    public EntityWitherSkull(World world, double x, double y, double z, double ax, double ay, double az) {
        super(world, x, y, z, ax, ay, az);
        mcc$kindSize(0.3125F, 0.3125F);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(10, (byte) 0);
    }

    /** Whether this is the blue skull (the wither's charged shot, which breaks any block and is stronger). */
    public boolean isInvulnerable() {
        if (mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull skull) return skull.isDangerous();
        return dataWatcher.getWatchableObjectByte(10) == 1;
    }

    public void setInvulnerable(boolean invulnerable) {
        if (mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull skull) skull.setDangerous(invulnerable);
        dataWatcher.updateObject(10, (byte) (invulnerable ? 1 : 0));
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("isBurning") || method.equals("getExplosionResistance") || super.mcc$answers(method);
    }

    /** The blue skull is the slower one. */
    @Override
    protected float getMotionFactor() {
        return isInvulnerable() ? 0.73F : super.getMotionFactor();
    }

    @Override
    public boolean isBurning() {
        return false;
    }

    /** To the blue skull every block is as soft as dirt but the four nobody can break. */
    @Override
    public float getExplosionResistance(legacyconnector.v1_7_10.net.minecraft.world.Explosion explosion, World world, int x, int y, int z, Block block) {
        float resistance = super.getExplosionResistance(explosion, world, x, y, z, block);
        if (isInvulnerable() && block != Blocks.bedrock && block != Blocks.end_portal && block != Blocks.end_portal_frame && block != Blocks.command_block) {
            resistance = Math.min(0.8F, resistance);
        }
        return resistance;
    }

    @Override
    protected void onImpact(MovingObjectPosition position) {
        World world = mcc$world();
        if (world.isRemote) return;
        if (position.entityHit != null) {
            if (mcc$get$shootingEntity(this) != null) {
                if (position.entityHit.attackEntityFrom(DamageSource.causeMobDamage(mcc$get$shootingEntity(this)), 8.0F) && !position.entityHit.isEntityAlive()) {
                    mcc$get$shootingEntity(this).heal(5.0F);
                }
            } else {
                position.entityHit.attackEntityFrom(DamageSource.magic, 5.0F);
            }
            if (position.entityHit instanceof EntityLivingBase living) {
                EnumDifficulty difficulty = World.mcc$get$difficultySetting(world);
                int seconds = difficulty == EnumDifficulty.NORMAL ? 10 : difficulty == EnumDifficulty.HARD ? 40 : 0;
                if (seconds > 0) living.addPotionEffect(new PotionEffect(Potion.wither.id, 20 * seconds, 1));
            }
        }
        world.newExplosion(this, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), 1.0F, false, world.getGameRules().getGameRuleBooleanValue("mobGriefing"));
        setDead();
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    /** Nobody hits a skull back. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }
}
