package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityOwnable;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.LivingEntity;

/** 1.7.10 EntityTameable: tamed/sitting flags in watcher slot 16, owner UUID string in slot 17. */
public abstract class EntityTameable extends EntityAnimal implements IEntityOwnable {
    /** As 1.7.10: created with the entity; mods add it to their task list and stand it up when hurt (Blood Magic demons). */
    protected legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISit aiSit = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISit(this);

    public EntityTameable(World world) {
        super(world);
    }

    protected EntityTameable(LivingEntity modern) {
        super(modern);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, Byte.valueOf((byte) 0));
        dataWatcher.addObject(17, "");
    }

    private byte flags() {
        if (mcc$entity instanceof net.minecraft.world.entity.TamableAnimal t && !mcc$hosted()) {
            return (byte) ((t.isTame() ? 4 : 0) | (org.kylebeep.legacyconnector.v1_7_10.entity.GameSlots1710.sits(t) ? 1 : 0));
        }
        return dataWatcher.getWatchableObjectByte(16);
    }

    public boolean isTamed() {
        return (flags() & 4) != 0;
    }

    /** A view of a modern tamable mob (a cat, a wolf): writes go to the mob itself, which keeps its own tame state. */
    private net.minecraft.world.entity.TamableAnimal mcc$tamable() {
        return mcc$entity instanceof net.minecraft.world.entity.TamableAnimal t && !mcc$hosted() ? t : null;
    }

    public void setTamed(boolean tamed) {
        var t = mcc$tamable();
        if (t != null) {
            t.setTame(tamed, true);
            return;
        }
        byte f = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, Byte.valueOf((byte) (tamed ? f | 4 : f & ~4)));
    }

    public boolean isSitting() {
        return (flags() & 1) != 0;
    }

    public void setSitting(boolean sitting) {
        var t = mcc$tamable();
        if (t != null) {
            t.setOrderedToSit(sitting);
            t.setInSittingPose(sitting);
            return;
        }
        byte f = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, Byte.valueOf((byte) (sitting ? f | 1 : f & ~1)));
    }

    @Override
    public String func_152113_b() {
        if (mcc$entity instanceof net.minecraft.world.entity.TamableAnimal t && !mcc$hosted()) {
            return t.getOwnerUUID() == null ? "" : t.getOwnerUUID().toString();
        }
        return dataWatcher.getWatchableObjectString(17);
    }

    /** Minecraft 1.7.2 {@code getOwnerName()}: the owner's player name ("" when untamed or not online; 1.7.6 stores the UUID, {@link #func_152113_b}). */
    public String getOwnerName() {
        EntityLivingBase owner = getOwner();
        return owner instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer p ? p.getCommandSenderName() : "";
    }

    /** Minecraft 1.7.2 {@code setOwner(name)}: tames for the online player of that name (an unknown name leaves the owner as it was, an empty one clears it). */
    public void setOwner(String name) {
        if (name == null || name.isEmpty()) {
            func_152115_b("");
            return;
        }
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var player = server == null ? null : server.getPlayerList().getPlayerByName(name);
        if (player != null) func_152115_b(player.getUUID().toString());
    }

    public void func_152115_b(String owner) {
        var t = mcc$tamable();
        if (t != null) {
            try {
                t.setOwnerUUID(owner == null || owner.isEmpty() ? null : UUID.fromString(owner));
            } catch (IllegalArgumentException e) {
                // 1.7.10 worlds stored owner names; a name is no UUID and leaves the mob as it was
            }
            return;
        }
        dataWatcher.updateObject(17, owner == null ? "" : owner);
    }

    @Override
    public EntityLivingBase getOwner() {
        String id = func_152113_b();
        if (id == null || id.isEmpty() || mcc$world() == null) return null;
        try {
            return mcc$world().func_152378_a(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public boolean func_152114_e(EntityLivingBase entity) {
        return entity != null && entity == getOwner();
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISit getAISit() {
        return aiSit;
    }

    /** Hearts (tamed) or smoke (failed) around the animal; the client plays it for entity events 7 and 6. */
    protected void playTameEffect(boolean success) {
        if (mcc$world() == null) return;
        String particle = success ? "heart" : "smoke";
        for (int i = 0; i < 7; i++) {
            mcc$world().spawnParticle(particle, mcc$x() + rand.nextFloat() * mcc$get$width(this) * 2.0F - mcc$get$width(this), mcc$y() + 0.5D + rand.nextFloat() * mcc$get$height(this),
                    mcc$z() + rand.nextFloat() * mcc$get$width(this) * 2.0F - mcc$get$width(this), rand.nextGaussian() * 0.02D, rand.nextGaussian() * 0.02D, rand.nextGaussian() * 0.02D);
        }
    }

    @Override
    public void handleHealthUpdate(byte state) {
        if (state == 7) playTameEffect(true);
        else if (state == 6) playTameEffect(false);
        else super.handleHealthUpdate(state);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("OwnerUUID", func_152113_b() == null ? "" : func_152113_b());
        tag.setBoolean("Sitting", isSitting());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        String owner = tag.hasKey("OwnerUUID") ? tag.getString("OwnerUUID") : tag.getString("Owner");
        if (owner != null && !owner.isEmpty()) {
            func_152115_b(owner);
            setTamed(true);
        }
        if (aiSit != null) aiSit.setSitting(tag.getBoolean("Sitting"));
        setSitting(tag.getBoolean("Sitting"));
    }

    public boolean func_142018_a(EntityLivingBase target, EntityLivingBase owner) {
        return true;
    }

    // the wolf's own members in Minecraft 1.0 and 1.1 (1.2 moved them up to this class; the loader names them mcc125$<Feather name>)

    public boolean mcc125$isTame() {
        return isTamed();
    }

    public void mcc125$setTame(boolean tame) {
        setTamed(tame);
    }

    public boolean mcc125$isSitting() {
        return isSitting();
    }

    public void mcc125$setSitting(boolean sitting) {
        setSitting(sitting);
    }

    public String mcc125$getOwner() {
        return getOwnerName();
    }

    public void mcc125$setOwner(String name) {
        setOwner(name);
    }

    /** A tamed one is of its owner's team (since 1.6). */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.scoreboard.Team getTeam() {
        if (mcc$hosted() && isTamed() && !legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) {
            EntityLivingBase owner = getOwner();
            if (owner != null) return owner.getTeam();
        }
        return super.getTeam();
    }

    @Override
    public boolean isOnSameTeam(EntityLivingBase other) {
        if (mcc$hosted() && isTamed() && !legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) {
            EntityLivingBase owner = getOwner();
            if (other == owner) return true;
            if (owner != null) return owner.isOnSameTeam(other);
        }
        return super.isOnSameTeam(other);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("getTeam") || super.mcc$answers(method);
    }
}
