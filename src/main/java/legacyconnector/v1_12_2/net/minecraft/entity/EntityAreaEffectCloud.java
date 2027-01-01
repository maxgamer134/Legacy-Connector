package legacyconnector.v1_12_2.net.minecraft.entity;

import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 lingering potion cloud: {@code new EntityAreaEffectCloud(world, x, y, z)} is a modern cloud, and its setters (radius, duration,
 * wait time, growth, particle, potion, effects, colour, owner) configure the modern one. A mod's own cloud has no modern one: it keeps
 * everything itself and does what EntityAreaEffectCloud did.
 */
public class EntityAreaEffectCloud extends Entity {
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Float> RADIUS =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityAreaEffectCloud.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.FLOAT, net.minecraft.world.entity.AreaEffectCloud.class, "DATA_RADIUS");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> COLOR =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityAreaEffectCloud.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.AreaEffectCloud.class,
                    (v, m) -> v.getColor(),
                    (v, m, value) -> v.setColor(value));
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> IGNORE_RADIUS =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityAreaEffectCloud.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.AreaEffectCloud.class, "DATA_WAITING");
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> PARTICLE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityAreaEffectCloud.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.AreaEffectCloud.class,
                    (v, m) -> v.getParticle().getParticleID(),
                    (v, m, value) -> v.setParticle(EnumParticleTypes.getParticleFromId(value)));
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> PARTICLE_PARAM_1 =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityAreaEffectCloud.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.AreaEffectCloud.class,
                    (v, m) -> v.mcc$param1,
                    (v, m, value) -> v.mcc$param1 = value);
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> PARTICLE_PARAM_2 =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(EntityAreaEffectCloud.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.AreaEffectCloud.class,
                    (v, m) -> v.mcc$param2,
                    (v, m, value) -> v.mcc$param2 = value);

    private int mcc$duration = 600;
    private int mcc$color;
    private boolean mcc$colorExplicit;
    private PotionType mcc$potionType;

    /** Phantom: 1.12.2's potion of the cloud, read and written through {@link #setPotion}. */
    @Deprecated
    private PotionType potion;

    public static PotionType mcc$get$potion(EntityAreaEffectCloud cloud) {
        return cloud.mcc$potionType;
    }

    public static void mcc$set$potion(EntityAreaEffectCloud cloud, PotionType value) {
        cloud.setPotion(value);
    }
    private final java.util.List<PotionEffect> mcc$added = new java.util.ArrayList<>();

    public EntityAreaEffectCloud(World world) {
        super(world);
        // a view of a cloud already in the world keeps its physics flag
        if (!mcc$existingNativeView()) mcc$set$noClip(this, true);
        mcc$set$isImmuneToFire(this, true);
        // a view of a cloud already in the world keeps its radius
        if (!mcc$existingNativeView()) setRadius(3.0F);
    }

    public EntityAreaEffectCloud(World world, double x, double y, double z) {
        this(world);
        setPosition(x, y, z);
    }

    protected EntityAreaEffectCloud(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private net.minecraft.world.entity.AreaEffectCloud mcc$cloud() {
        return mcc$entity instanceof net.minecraft.world.entity.AreaEffectCloud c ? c : null;
    }

    @Override
    protected void entityInit() {
        dataManager.register(COLOR, 0);
        dataManager.register(RADIUS, 0.5F);
        dataManager.register(IGNORE_RADIUS, false);
        dataManager.register(PARTICLE, EnumParticleTypes.SPELL_MOB.getParticleID());
        dataManager.register(PARTICLE_PARAM_1, 0);
        dataManager.register(PARTICLE_PARAM_2, 0);
    }

    public void setRadius(float radius) {
        var c = mcc$cloud();
        if (c != null) {
            c.setRadius(radius);
            return;
        }
        double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
        setSize(radius * 2.0F, 0.5F);
        setPosition(x, y, z);
        World world = mcc$get$world(this);
        if (world == null || !world.isRemote) dataManager.set(RADIUS, radius);
    }

    @Override
    public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> key) {
        if (RADIUS.equals(key) && mcc$cloud() == null) setRadius(getRadius());
        super.notifyDataManagerChange(key);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction getPushReaction() {
        return legacyconnector.v1_12_2.net.minecraft.block.material.EnumPushReaction.IGNORE;
    }

    /** While it waits it is only a dot. */
    protected void setIgnoreRadius(boolean ignoreRadius) {
        var c = mcc$cloud();
        if (c == null) dataManager.set(IGNORE_RADIUS, ignoreRadius);
        else org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.setWaiting(c, ignoreRadius);
    }

    public boolean shouldIgnoreRadius() {
        var c = mcc$cloud();
        return c != null ? c.isWaiting() : dataManager.get(IGNORE_RADIUS);
    }

    private final java.util.Map<Entity, Integer> reapplicationDelayMap = new java.util.HashMap<>();

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted()) return;
        World world = mcc$get$world(this);
        boolean waits = shouldIgnoreRadius();
        float radius = getRadius();
        if (world.isRemote) {
            mcc$swirl(world, waits, radius);
            return;
        }
        int age = mcc$get$ticksExisted(this);
        if (age >= waitTime + mcc$duration) {
            setDead();
            return;
        }
        boolean wait = age < waitTime;
        if (waits != wait) setIgnoreRadius(wait);
        if (wait) return;
        if (radiusPerTick != 0.0F) {
            radius += radiusPerTick;
            if (radius < 0.5F) {
                setDead();
                return;
            }
            setRadius(radius);
        }
        if (age % 5 != 0) return;
        reapplicationDelayMap.values().removeIf(again -> age >= again);
        java.util.List<PotionEffect> all = new java.util.ArrayList<>();
        if (mcc$potionType != null) {
            for (PotionEffect e : mcc$potionType.getEffects()) {
                all.add(new PotionEffect(e.getPotion(), e.getDuration() / 4, e.getAmplifier(), e.getIsAmbient(), e.doesShowParticles()));
            }
        }
        all.addAll(mcc$localEffects);
        if (all.isEmpty()) {
            reapplicationDelayMap.clear();
            return;
        }
        for (Object o : world.getEntitiesWithinAABB(EntityLivingBase.class, getEntityBoundingBox())) {
            var in = (EntityLivingBase) o;
            if (reapplicationDelayMap.containsKey(in) || !in.canBeHitWithPotion()) continue;
            double x = mcc$get$posX(in) - mcc$get$posX(this), z = mcc$get$posZ(in) - mcc$get$posZ(this);
            if (x * x + z * z > radius * radius) continue;
            reapplicationDelayMap.put(in, age + reapplicationDelay);
            for (PotionEffect e : all) {
                if (e.getPotion().isInstant()) e.getPotion().affectEntity(this, getOwner(), in, e.getAmplifier(), 0.5D);
                else in.addPotionEffect(new PotionEffect(e));
            }
            if (radiusOnUse != 0.0F) {
                radius += radiusOnUse;
                if (radius < 0.5F) {
                    setDead();
                    return;
                }
                setRadius(radius);
            }
            if (durationOnUse != 0) {
                mcc$duration += durationOnUse;
                if (mcc$duration <= 0) {
                    setDead();
                    return;
                }
            }
        }
    }

    /** The client's particles: two in the middle now and then while it waits, else as many as its area. */
    private void mcc$swirl(World world, boolean waits, float radius) {
        EnumParticleTypes particle = getParticle();
        int[] args = new int[particle.getArgumentCount()];
        if (args.length > 0) args[0] = getParticleParam1();
        if (args.length > 1) args[1] = getParticleParam2();
        if (waits && !rand.nextBoolean()) return;
        float count = waits ? 2.0F : (float) Math.PI * radius * radius;
        for (int i = 0; i < count; ++i) {
            float angle = rand.nextFloat() * ((float) Math.PI * 2.0F);
            float far = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(rand.nextFloat()) * (waits ? 0.2F : radius);
            double x = mcc$get$posX(this) + legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(angle) * far;
            double y = mcc$get$posY(this);
            double z = mcc$get$posZ(this) + legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(angle) * far;
            if (particle == EnumParticleTypes.SPELL_MOB) {
                int color = waits && rand.nextBoolean() ? 16777215 : getColor();
                world.spawnAlwaysVisibleParticle(particle.getParticleID(), x, y, z, (color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            } else if (waits) {
                world.spawnAlwaysVisibleParticle(particle.getParticleID(), x, y, z, 0.0D, 0.0D, 0.0D, args);
            } else {
                world.spawnAlwaysVisibleParticle(particle.getParticleID(), x, y, z, (0.5D - rand.nextDouble()) * 0.15D, 0.009999999776482582D,
                        (0.5D - rand.nextDouble()) * 0.15D, args);
            }
        }
    }

    public float getRadius() {
        var c = mcc$cloud();
        return c != null ? c.getRadius() : dataManager.get(RADIUS);
    }

    public void setDuration(int duration) {
        mcc$duration = duration;
        var c = mcc$cloud();
        if (c != null) c.setDuration(duration);
    }

    public int getDuration() {
        var c = mcc$cloud();
        return c != null ? c.getDuration() : mcc$duration;
    }

    public void setWaitTime(int ticks) {
        var c = mcc$cloud();
        waitTime = ticks;
        if (c != null) c.setWaitTime(ticks);
    }

    public void setRadiusOnUse(float radius) {
        var c = mcc$cloud();
        radiusOnUse = radius;
        if (c != null) c.setRadiusOnUse(radius);
    }

    public void setRadiusPerTick(float radius) {
        var c = mcc$cloud();
        radiusPerTick = radius;
        if (c != null) c.setRadiusPerTick(radius);
    }

    public void setDurationOnUse(int duration) {
        var c = mcc$cloud();
        durationOnUse = duration;
        if (c != null) c.setDurationOnUse(duration);
    }

    public void setParticle(EnumParticleTypes particle) {
        if (particle != null) mcc$particle = particle;
        var c = mcc$cloud();
        if (c == null && particle != null) dataManager.set(PARTICLE, particle.getParticleID());
        if (c == null || particle == null) return;
        var options = particle.mcc$modern(0.0D, 0.0D, 0.0D);
        if (options != null) c.setParticle(options);
    }

    public EnumParticleTypes getParticle() {
        if (mcc$cloud() != null) return mcc$particle;
        var particle = EnumParticleTypes.getParticleFromId(dataManager.get(PARTICLE));
        return particle == null ? EnumParticleTypes.SPELL_MOB : particle;
    }

    public void setPotion(PotionType potion) {
        var c = mcc$cloud();
        var modern = potion == null ? null : potion.mcc$modern();
        if (c != null && modern != null) c.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(modern));
        mcc$potionType = potion;
        mcc$refreshColor();
    }

    /**
     * 1.12 mixed the cloud's colour from its potion's and its own effects (those that show particles) whenever they changed, unless a
     * colour was set. The modern cloud mixes it itself, but from the converted effects, and drops to the default water blue when
     * none converted (Scape and Run Parasites' Call of the Hive clouds, whose effect hides its particles: blue swirls instead of the
     * 1.12 colour, #110).
     */
    private void mcc$refreshColor() {
        if (mcc$colorExplicit) return;
        java.util.List<PotionEffect> all = new java.util.ArrayList<>();
        if (mcc$potionType != null) all.addAll(mcc$potionType.getEffects());
        all.addAll(mcc$added);
        if (all.isEmpty()) {
            if (mcc$cloud() == null) mcc$applyColor(0);
            return;
        }
        mcc$applyColor(legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionColorFromEffectList(all));
    }

    /** Phantom field: {@link #mcc$get$effects}. */
    @Deprecated
    private java.util.List<PotionEffect> effects;
    private final java.util.List<PotionEffect> mcc$localEffects = new java.util.ArrayList<>();

    /** effects: the cloud's own effects besides its potion's (the modern cloud's custom effects). */
    public static java.util.List<PotionEffect> mcc$get$effects(EntityAreaEffectCloud e) {
        var c = e.mcc$cloud();
        if (c == null) return e.mcc$localEffects;
        java.util.List<PotionEffect> out = new java.util.ArrayList<>();
        var tag = new net.minecraft.nbt.CompoundTag();
        c.saveWithoutId(tag);
        var contents = net.minecraft.world.item.alchemy.PotionContents.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("potion_contents")).result().orElse(null);
        if (contents != null) for (var m : contents.customEffects()) out.add(PotionEffect.mcc$fromModern(m));
        return out;
    }

    public static void mcc$set$effects(EntityAreaEffectCloud e, java.util.List<PotionEffect> v) {
        e.mcc$localEffects.clear();
        if (v != null) e.mcc$localEffects.addAll(v);
        var c = e.mcc$cloud();
        if (c == null) return;
        var tag = new net.minecraft.nbt.CompoundTag();
        c.saveWithoutId(tag);
        var contents = net.minecraft.world.item.alchemy.PotionContents.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("potion_contents")).result()
                .orElse(net.minecraft.world.item.alchemy.PotionContents.EMPTY);
        java.util.List<net.minecraft.world.effect.MobEffectInstance> modern = new java.util.ArrayList<>();
        if (v != null) for (PotionEffect p : v) if (p != null && p.mcc$toModern() != null) modern.add(p.mcc$toModern());
        c.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(contents.potion(), contents.customColor(), modern));
        e.mcc$added.clear();
        if (v != null) e.mcc$added.addAll(v);
        e.mcc$refreshColor();
    }

    public void addEffect(PotionEffect effect) {
        var c = mcc$cloud();
        var modern = effect == null ? null : effect.mcc$toModern();
        if (c != null && modern != null) c.addEffect(modern);
        else if (c == null && effect != null) mcc$localEffects.add(effect);
        if (effect != null) mcc$added.add(effect);
        mcc$refreshColor();
    }

    /** A custom cloud colour (the modern cloud keeps the colour with its potion contents). */
    public void setColor(int color) {
        mcc$colorExplicit = true;
        mcc$applyColor(color);
    }

    private void mcc$applyColor(int color) {
        mcc$color = color;
        var c = mcc$cloud();
        if (c == null) {
            dataManager.set(COLOR, color);
            return;
        }
        var tag = new net.minecraft.nbt.CompoundTag();
        c.saveWithoutId(tag);
        var contents = tag.getCompound("potion_contents");
        contents.putInt("custom_color", color);
        tag.put("potion_contents", contents);
        c.load(tag);
    }

    public int getColor() {
        return mcc$cloud() == null ? dataManager.get(COLOR) : mcc$color;
    }

    public void setOwner(EntityLivingBase owner) {
        this.owner = owner;
        ownerUniqueId = owner == null ? null : owner.getUniqueID();
        var c = mcc$cloud();
        if (c != null) c.setOwner(owner != null && owner.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l ? l : null);
    }

    public EntityLivingBase getOwner() {
        var c = mcc$cloud();
        if (c == null) {
            if (owner == null && ownerUniqueId != null && mcc$get$world(this) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer world
                    && world.getEntityFromUuid(ownerUniqueId) instanceof EntityLivingBase found) owner = found;
            return owner;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(c.getOwner()) instanceof EntityLivingBase l ? l : null;
    }

    private int waitTime = 20;
    private int reapplicationDelay = 20;
    private int durationOnUse;
    private float radiusOnUse;
    private float radiusPerTick;
    private java.util.UUID ownerUniqueId;
    /** A mod's own cloud's owner (the modern cloud knows its own). */
    private EntityLivingBase owner;
    private EnumParticleTypes mcc$particle = EnumParticleTypes.SPELL_MOB;
    private int mcc$param1;
    private int mcc$param2;

    public int getParticleParam1() {
        return mcc$cloud() == null ? dataManager.get(PARTICLE_PARAM_1) : mcc$param1;
    }

    public void setParticleParam1(int value) {
        mcc$param1 = value;
        if (mcc$cloud() == null) dataManager.set(PARTICLE_PARAM_1, value);
    }

    public int getParticleParam2() {
        return mcc$cloud() == null ? dataManager.get(PARTICLE_PARAM_2) : mcc$param2;
    }

    public void setParticleParam2(int value) {
        mcc$param2 = value;
        if (mcc$cloud() == null) dataManager.set(PARTICLE_PARAM_2, value);
    }

    private net.minecraft.world.item.alchemy.PotionContents mcc$contents() {
        return net.minecraft.world.item.alchemy.PotionContents.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, mcc$saved().get("potion_contents")).result()
                .orElse(net.minecraft.world.item.alchemy.PotionContents.EMPTY);
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$cloud() != null && mcc$ownTag(tag)) return;
        if (mcc$cloud() != null) {
            var saved = mcc$saved();
            mcc$writeKept(tag, "Age", "Duration", "WaitTime", "ReapplicationDelay", "DurationOnUse", "RadiusOnUse", "RadiusPerTick", "Radius");
            ownerUniqueId = saved.hasUUID("Owner") ? saved.getUUID("Owner") : null;
            if (mcc$potionType == null) mcc$potionType = PotionType.mcc$of(mcc$contents().potion().orElse(null));
        } else {
            tag.setInteger("Age", mcc$get$ticksExisted(this));
            tag.setInteger("Duration", mcc$duration);
            tag.setInteger("WaitTime", waitTime);
            tag.setInteger("ReapplicationDelay", reapplicationDelay);
            tag.setInteger("DurationOnUse", durationOnUse);
            tag.setFloat("RadiusOnUse", radiusOnUse);
            tag.setFloat("RadiusPerTick", radiusPerTick);
            tag.setFloat("Radius", getRadius());
        }
        tag.setString("Particle", getParticle().getParticleName());
        tag.setInteger("ParticleParam1", getParticleParam1());
        tag.setInteger("ParticleParam2", getParticleParam2());
        if (ownerUniqueId != null) tag.setUniqueId("OwnerUUID", ownerUniqueId);
        if (mcc$colorExplicit) tag.setInteger("Color", getColor());
        var id = mcc$potionType == null || mcc$potionType == legacyconnector.v1_12_2.net.minecraft.init.PotionTypes.EMPTY ? null : PotionType.REGISTRY.getNameForObject(mcc$potionType);
        if (id != null) tag.setString("Potion", id.toString());
        var own = mcc$get$effects(this);
        if (own.isEmpty()) return;
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (PotionEffect e : own) list.appendTag(e.writeCustomPotionEffectToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
        tag.setTag("Effects", list);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        if (mcc$cloud() != null && mcc$ownTag(tag)) return;
        // a save of the layer's own from before had none of this
        if (mcc$ownTag(tag) && !tag.hasKey("Duration")) return;
        ownerUniqueId = tag.hasUniqueId("OwnerUUID") ? tag.getUniqueId("OwnerUUID") : null;
        if (mcc$cloud() != null) {
            mcc$reload(saved -> {
                for (String key : new String[] {"Age", "Duration", "WaitTime", "ReapplicationDelay", "DurationOnUse"}) saved.putInt(key, tag.getInteger(key));
                for (String key : new String[] {"RadiusOnUse", "RadiusPerTick", "Radius"}) saved.putFloat(key, tag.getFloat(key));
                if (ownerUniqueId == null) saved.remove("Owner");
                else saved.putUUID("Owner", ownerUniqueId);
            });
        } else {
            mcc$set$ticksExisted(this, tag.getInteger("Age"));
            waitTime = tag.getInteger("WaitTime");
            reapplicationDelay = tag.getInteger("ReapplicationDelay");
            durationOnUse = tag.getInteger("DurationOnUse");
            radiusOnUse = tag.getFloat("RadiusOnUse");
            radiusPerTick = tag.getFloat("RadiusPerTick");
        }
        mcc$duration = tag.getInteger("Duration");
        if (mcc$cloud() == null) setRadius(tag.getFloat("Radius"));
        if (tag.hasKey("Particle", 8)) {
            var particle = EnumParticleTypes.getByName(tag.getString("Particle"));
            if (particle != null) {
                setParticle(particle);
                setParticleParam1(tag.getInteger("ParticleParam1"));
                setParticleParam2(tag.getInteger("ParticleParam2"));
            }
        }
        if (tag.hasKey("Color", 99)) setColor(tag.getInteger("Color"));
        if (tag.hasKey("Potion", 8)) setPotion(legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils.getPotionTypeFromNBT(tag));
        if (!tag.hasKey("Effects", 9)) return;
        var list = tag.getTagList("Effects", 10);
        java.util.List<PotionEffect> own = new java.util.ArrayList<>();
        for (int i = 0; i < list.tagCount(); i++) {
            var e = PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
            if (e != null) own.add(e);
        }
        mcc$set$effects(this, own);
    }
}
