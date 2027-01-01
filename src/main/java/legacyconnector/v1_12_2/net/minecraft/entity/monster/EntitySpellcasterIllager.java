package legacyconnector.v1_12_2.net.minecraft.entity.monster;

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

/** 1.12.2 spell-casting illager (evokers, illusioners): the spell being cast, shown to clients. */
public abstract class EntitySpellcasterIllager extends AbstractIllager {
    private static final DataParameter<Byte> SPELL =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntitySpellcasterIllager.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.monster.SpellcasterIllager.class, "DATA_SPELL_CASTING_ID");
    protected int spellTicks;

    public EntitySpellcasterIllager(World world) {
        super(world);
    }

    protected EntitySpellcasterIllager(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(SPELL, (byte) 0);
    }

    @Override
    protected void updateAITasks() {
        super.updateAITasks();
        if (spellTicks > 0) --spellTicks;
    }

    /** The coloured swirls at both hands while casting (a modern illager draws its own). */
    @Override
    public void onUpdate() {
        super.onUpdate();
        var world = mcc$get$world(this);
        if (!mcc$hosted() || world == null || !world.isRemote || !isSpellcasting()) return;
        double[] colour = getSpellType().particleSpeed;
        float angle = mcc$get$renderYawOffset(this) * 0.017453292F
                + legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(mcc$get$ticksExisted(this) * 0.6662F) * 0.25F;
        float x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(angle), z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(angle);
        for (int side = 1; side >= -1; side -= 2) {
            world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SPELL_MOB, mcc$get$posX(this) + side * (double) x * 0.6D, mcc$get$posY(this) + 1.8D,
                    mcc$get$posZ(this) + side * (double) z * 0.6D, colour[0], colour[1], colour[2]);
        }
    }

    protected int getSpellTicks() {
        return spellTicks;
    }

    public boolean isSpellcasting() {
        if (mcc$illager() instanceof net.minecraft.world.entity.monster.SpellcasterIllager s) return s.isCastingSpell();
        var world = mcc$get$world(this);
        if (world != null && !world.isRemote) return spellTicks > 0;
        Byte b = dataManager.get(SPELL);
        return b != null && b > 0;
    }

    /** Starts (or with NONE ends) casting a spell: the modern illager's spell, which clients show as particles and the pose. */
    public void setSpellType(SpellType spellType) {
        SpellType t = spellType == null ? SpellType.NONE : spellType;
        if (mcc$illager() instanceof net.minecraft.world.entity.monster.SpellcasterIllager s) {
            org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setCastingSpell(s, t.id);
        }
        dataManager.set(SPELL, (byte) t.id);
    }

    protected SpellType getSpellType() {
        Byte b = dataManager.get(SPELL);
        return SpellType.getFromId(b == null ? 0 : b);
    }

    /** The spells and the colour of their particles. */
    public enum SpellType {
        NONE(0, 0.0D, 0.0D, 0.0D), SUMMON_VEX(1, 0.7D, 0.7D, 0.8D), FANGS(2, 0.4D, 0.3D, 0.35D), WOLOLO(3, 0.7D, 0.5D, 0.2D),
        DISAPPEAR(4, 0.3D, 0.3D, 0.8D), BLINDNESS(5, 0.1D, 0.1D, 0.2D);

        private final int id;
        private final double[] particleSpeed;

        SpellType(int idIn, double xParticleSpeed, double yParticleSpeed, double zParticleSpeed) {
            this.id = idIn;
            this.particleSpeed = new double[] {xParticleSpeed, yParticleSpeed, zParticleSpeed};
        }

        public static SpellType getFromId(int idIn) {
            for (SpellType t : values()) if (idIn == t.id) return t;
            return NONE;
        }
    }

    /** The sound of the cast itself (1.12 abstract hook of the illager's spells; evokers use the cast sound). */
    protected SoundEvent getSpellSound() {
        return legacy(SoundEvents.EVOKER_CAST_SPELL);
    }

    /** Casting: while the spell ticks run the illager stands still and looks at its target (1.12 task, mods start it by their own spell task). */
    public class AICastingApell extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        public AICastingApell() {
            setMutexBits(3);
        }

        @Override
        public boolean shouldExecute() {
            return spellTicks > 0;
        }

        @Override
        public void startExecuting() {
            super.startExecuting();
            getNavigator().clearPath();
        }

        @Override
        public void resetTask() {
            super.resetTask();
            setSpellType(SpellType.NONE);
        }

        @Override
        public void updateTask() {
            if (getAttackTarget() != null) {
                getLookHelper().setLookPositionWithEntity(getAttackTarget(), (float) getHorizontalFaceSpeed(), (float) getVerticalFaceSpeed());
            }
        }
    }

    /** A spell task: waits for the cooldown, warms up, casts ({@link #castSpell()}) and starts the cooldown again (verbatim 1.12). */
    public abstract class AIUseSpell extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        protected int spellWarmup;
        protected int spellCooldown;

        // no mutex bits: the task that stands and looks (AICastingApell) comes first in the list, and with bits of its own the spell would be stopped by it
        protected AIUseSpell() {
        }

        @Override
        public boolean shouldExecute() {
            if (getAttackTarget() == null || isSpellcasting()) return false;
            return legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$ticksExisted(EntitySpellcasterIllager.this) >= spellCooldown;
        }

        @Override
        public boolean shouldContinueExecuting() {
            return getAttackTarget() != null && spellWarmup > 0;
        }

        @Override
        public void startExecuting() {
            spellWarmup = getCastWarmupTime();
            spellTicks = getCastingTime();
            spellCooldown = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$ticksExisted(EntitySpellcasterIllager.this) + getCastingInterval();
            SoundEvent prepare = getSpellPrepareSound();
            if (prepare != null) playSound(prepare, 1.0F, 1.0F);
            setSpellType(getSpellType());
        }

        @Override
        public void updateTask() {
            --spellWarmup;
            if (spellWarmup == 0) {
                castSpell();
                playSound(getSpellSound(), 1.0F, 1.0F);
            }
        }

        protected abstract void castSpell();

        protected int getCastWarmupTime() {
            return 20;
        }

        protected abstract int getCastingTime();

        protected abstract int getCastingInterval();

        protected abstract SoundEvent getSpellPrepareSound();

        protected abstract SpellType getSpellType();
    }

    @Override
    public IllagerArmPose getArmPose() {
        return isSpellcasting() ? IllagerArmPose.SPELLCASTING : super.getArmPose();
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("SpellTicks", spellTicks);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        spellTicks = tag.getInteger("SpellTicks");
    }
}
