package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySheep;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityEvokerFangs;
import legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 evoker: summons vexes and fangs and turns blue sheep red (a mod's own by the tasks here, the game's by its own). */
public class EntityEvoker extends EntitySpellcasterIllager {
    public EntityEvoker(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.95F);
        experienceValue = 10;
    }

    /** Its vexes too, and illagers without a team. */
    @Override
    public boolean isOnSameTeam(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        if (entity == null) return false;
        if (entity == this || super.isOnSameTeam(entity)) return true;
        if (entity instanceof EntityVex vex) return isOnSameTeam(vex.getOwner());
        return entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && living.getCreatureAttribute() == legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.ILLAGER
                && getTeam() == null && entity.getTeam() == null;
    }

    protected EntityEvoker(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.illager.Evoker mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.illager.Evoker m ? m : null;
    }

    @Override
    protected void initEntityAI() {
        super.initEntityAI();
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new AICastingSpell());
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity(this, EntityPlayer.class, 8.0F, 0.6D, 1.0D));
        tasks.addTask(4, new AISummonSpell());
        tasks.addTask(5, new AIAttackSpell());
        tasks.addTask(6, new AIWololoSpell());
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander(this, 0.6D));
        tasks.addTask(9, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 3.0F, 1.0F));
        tasks.addTask(10, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class, 8.0F));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true, EntityEvoker.class));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true).setUnseenMemoryTicks(300));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, false).setUnseenMemoryTicks(300));
        targetTasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityIronGolem.class, false));
    }

    /** The blue sheep it is about to turn red. */
    private EntitySheep wololoTarget;

    @Override
    protected SoundEvent getSpellSound() {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.EVOCATION_ILLAGER_CAST_SPELL;
    }

    /** Stands and looks at its target, or at the sheep, while it casts. */
    class AICastingSpell extends AICastingApell {
        @Override
        public void updateTask() {
            var at = getAttackTarget() != null ? getAttackTarget() : wololoTarget;
            if (at != null) getLookHelper().setLookPositionWithEntity(at, (float) getHorizontalFaceSpeed(), (float) getVerticalFaceSpeed());
        }
    }

    /** Three vexes around it, the more of them are near the less often. */
    class AISummonSpell extends AIUseSpell {
        @Override
        public boolean shouldExecute() {
            if (!super.shouldExecute()) return false;
            return rand.nextInt(8) + 1 > mcc$world().getEntitiesWithinAABB(EntityVex.class, getEntityBoundingBox().grow(16.0D)).size();
        }

        @Override
        protected int getCastingTime() {
            return 100;
        }

        @Override
        protected int getCastingInterval() {
            return 340;
        }

        @Override
        protected void castSpell() {
            World world = mcc$world();
            for (int i = 0; i < 3; i++) {
                BlockPos at = new BlockPos(EntityEvoker.this).add(-2 + rand.nextInt(5), 1, -2 + rand.nextInt(5));
                EntityVex vex = new EntityVex(world);
                vex.moveToBlockPosAndAngles(at, 0.0F, 0.0F);
                vex.onInitialSpawn(world.getDifficultyForLocation(at), null);
                vex.setOwner(EntityEvoker.this);
                vex.setBoundOrigin(at);
                vex.setLimitedLife(20 * (30 + rand.nextInt(90)));
                world.spawnEntity(vex);
            }
        }

        @Override
        protected SoundEvent getSpellPrepareSound() {
            return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.EVOCATION_ILLAGER_PREPARE_SUMMON;
        }

        @Override
        protected SpellType getSpellType() {
            return SpellType.SUMMON_VEX;
        }
    }

    /** Fangs: two rings around it when the target is within three blocks, else a row of sixteen towards it. */
    class AIAttackSpell extends AIUseSpell {
        @Override
        protected int getCastingTime() {
            return 40;
        }

        @Override
        protected int getCastingInterval() {
            return 100;
        }

        @Override
        protected void castSpell() {
            var target = getAttackTarget();
            double x = mcc$x(), z = mcc$z();
            double low = Math.min(target.mcc$y(), mcc$y()), high = Math.max(target.mcc$y(), mcc$y()) + 1.0D;
            float towards = (float) MathHelper.atan2(target.mcc$z() - z, target.mcc$x() - x);
            if (getDistanceSq(target) < 9.0D) {
                for (int i = 0; i < 5; i++) {
                    float angle = towards + i * 3.1415927F * 0.4F;
                    spawnFangs(x + MathHelper.cos(angle) * 1.5D, z + MathHelper.sin(angle) * 1.5D, low, high, angle, 0);
                }
                for (int i = 0; i < 8; i++) {
                    float angle = towards + i * 3.1415927F * 2.0F / 8.0F + 1.2566371F;
                    spawnFangs(x + MathHelper.cos(angle) * 2.5D, z + MathHelper.sin(angle) * 2.5D, low, high, angle, 3);
                }
            } else {
                for (int i = 0; i < 16; i++) {
                    double far = 1.25D * (i + 1);
                    spawnFangs(x + MathHelper.cos(towards) * far, z + MathHelper.sin(towards) * far, low, high, towards, i);
                }
            }
        }

        /** On the first ground at or below the higher of the two, down to the lower one. */
        private void spawnFangs(double x, double z, double low, double high, float angle, int delay) {
            World world = mcc$world();
            BlockPos at = new BlockPos(x, high, z);
            do {
                if (!world.isBlockNormalCube(at, true) && world.isBlockNormalCube(at.down(), true)) {
                    double top = 0.0D;
                    if (!world.isAirBlock(at)) {
                        var box = world.getBlockState(at).getCollisionBoundingBox(world, at);
                        if (box != null) top = box.maxY;
                    }
                    world.spawnEntity(new EntityEvokerFangs(world, x, at.getY() + top, z, angle, delay, EntityEvoker.this));
                    return;
                }
                at = at.down();
            } while (at.getY() >= MathHelper.floor(low) - 1);
        }

        @Override
        protected SoundEvent getSpellPrepareSound() {
            return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.EVOCATION_ILLAGER_PREPARE_ATTACK;
        }

        @Override
        protected SpellType getSpellType() {
            return SpellType.FANGS;
        }
    }

    /** With nobody to fight it turns a blue sheep near it red, where mobs may change the world. */
    public class AIWololoSpell extends AIUseSpell {
        @Override
        @SuppressWarnings("unchecked")
        public boolean shouldExecute() {
            if (getAttackTarget() != null || isSpellcasting() || mcc$get$ticksExisted(EntityEvoker.this) < spellCooldown) return false;
            World world = mcc$world();
            if (!legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(world, EntityEvoker.this)) return false;
            java.util.List<EntitySheep> sheep = world.getEntitiesWithinAABB(EntitySheep.class, getEntityBoundingBox().grow(16.0D, 4.0D, 16.0D),
                    e -> ((EntitySheep) e).getFleeceColor() == EnumDyeColor.BLUE);
            if (sheep.isEmpty()) return false;
            wololoTarget = sheep.get(rand.nextInt(sheep.size()));
            return true;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return wololoTarget != null && spellWarmup > 0;
        }

        @Override
        public void resetTask() {
            super.resetTask();
            wololoTarget = null;
        }

        @Override
        protected void castSpell() {
            if (wololoTarget != null && wololoTarget.isEntityAlive()) wololoTarget.setFleeceColor(EnumDyeColor.RED);
        }

        @Override
        protected int getCastWarmupTime() {
            return 40;
        }

        @Override
        protected int getCastingTime() {
            return 60;
        }

        @Override
        protected int getCastingInterval() {
            return 140;
        }

        @Override
        protected SoundEvent getSpellPrepareSound() {
            return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.EVOCATION_ILLAGER_PREPARE_WOLOLO;
        }

        @Override
        protected SpellType getSpellType() {
            return SpellType.WOLOLO;
        }
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(24.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.5D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(12.0D);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.EVOKER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.EVOKER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.EVOKER_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/evocation_illager");
    }
}
