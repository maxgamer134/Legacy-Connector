package legacyconnector.v1_12_2.net.minecraft.potion;

/** A potion with a duration and amplifier (brews, food effects, mob effects). */
public class PotionEffect implements Comparable<PotionEffect> {
    private final Potion potion;
    private int duration;
    private int amplifier;
    private boolean isAmbient;
    private boolean showParticles;
    private boolean isPotionDurationMax;
    /** The number this effect reads as while it has no end ({@link org.kylebeep.legacyconnector.core.EndlessEffects}); 0 when it has one, or was never told. */
    private int mcc$endlessAt;
    /** 1.12.2 kept this flag on the effect without reading it; mods set and read it by reflection. */
    private boolean isSplashPotion;

    public PotionEffect(Potion potion) {
        this(potion, 0, 0);
    }

    public PotionEffect(Potion potion, int duration) {
        this(potion, duration, 0);
    }

    public PotionEffect(Potion potion, int duration, int amplifier) {
        this(potion, duration, amplifier, false, true);
    }

    public PotionEffect(Potion potion, int duration, int amplifier, boolean ambient, boolean showParticles) {
        this.potion = potion;
        this.duration = duration;
        this.amplifier = amplifier;
        this.isAmbient = ambient;
        this.showParticles = showParticles;
    }

    public PotionEffect(PotionEffect other) {
        this(other.potion, other.duration, other.amplifier, other.isAmbient, other.showParticles);
        this.mcc$endlessAt = other.mcc$endlessAt;
        this.mcc$curativeItems = other.mcc$curativeItems == null ? null : new java.util.ArrayList<>(other.mcc$curativeItems);
    }

    /** 1.8: the numeric id of the potion. */
    public int getPotionID() {
        return Potion.getIdFromPotion(getPotion());
    }

    public Potion getPotion() {
        return potion;
    }

    public int getDuration() {
        return duration;
    }

    public int getAmplifier() {
        return amplifier;
    }

    public boolean getIsAmbient() {
        return isAmbient;
    }

    public boolean doesShowParticles() {
        return showParticles;
    }

    public boolean getIsPotionDurationMax() {
        return isPotionDurationMax;
    }

    public void setPotionDurationMax(boolean max) {
        this.isPotionDurationMax = max;
    }

    public String getEffectName() {
        return potion == null ? "" : potion.getName();
    }

    /** Merges a reapplied effect: the stronger amplifier wins, then the longer duration, else a non-ambient source; particles follow it. */
    public void combine(PotionEffect other) {
        if (other.amplifier > amplifier) {
            amplifier = other.amplifier;
            duration = other.duration;
            mcc$endlessAt = other.mcc$endlessAt;
        } else if (other.amplifier == amplifier && duration < other.duration) {
            duration = other.duration;
            mcc$endlessAt = other.mcc$endlessAt;
        } else if (!other.isAmbient && isAmbient) {
            isAmbient = other.isAmbient;
        }
        showParticles = other.showParticles;
    }

    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeCustomPotionEffectToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        tag.setByte("Id", (byte) org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.POTIONS.getID(potion));
        tag.setByte("Amplifier", (byte) amplifier);
        tag.setInteger("Duration", duration);
        tag.setBoolean("Ambient", isAmbient);
        tag.setBoolean("ShowParticles", showParticles);
        var cures = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (var stack : getCurativeItems()) cures.appendTag(stack.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
        tag.setTag("CurativeItems", cures);
        return tag;
    }

    public static PotionEffect readCustomPotionEffectFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        Potion potion = Potion.getPotionById(tag.getByte("Id") & 0xFF); // registers vanilla's first
        if (potion == null) return null;
        int amplifier = Math.max(tag.getByte("Amplifier"), 0);
        boolean particles = !tag.hasKey("ShowParticles", 1) || tag.getBoolean("ShowParticles");
        var effect = new PotionEffect(potion, tag.getInteger("Duration"), amplifier, tag.getBoolean("Ambient"), particles);
        if (tag.hasKey("CurativeItems", 9)) {
            var items = new java.util.ArrayList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>();
            var cures = tag.getTagList("CurativeItems", 10);
            for (int i = 0; i < cures.tagCount(); i++) items.add(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(cures.getCompoundTagAt(i)));
            effect.setCurativeItems(items);
        }
        return effect;
    }

    /** The legacy effect of a modern one (vanilla effects by their shared names), or null when its potion has no legacy object. */
    public static PotionEffect mcc$fromModern(net.minecraft.world.effect.MobEffectInstance e) {
        if (org.kylebeep.legacyconnector.core.OwnEffectInstance.effectOf(e) instanceof PotionEffect own) return own;
        var id = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value());
        if (id == null) return null;
        Potion potion = Potion.getPotionFromResourceLocation(id.toString());
        if (potion == null) return null;
        var effect = new PotionEffect(potion, org.kylebeep.legacyconnector.core.EndlessEffects.toOld(e), e.getAmplifier(), e.isAmbient(), e.isVisible());
        effect.mcc$endlessAt = org.kylebeep.legacyconnector.core.EndlessEffects.endlessAt(e);
        effect.isPotionDurationMax = effect.duration >= org.kylebeep.legacyconnector.core.EndlessEffects.OLD_LONGEST_SHOWN;
        effect.mcc$curativeItems = org.kylebeep.legacyconnector.v1_12_2.entity.Cures1122.own(e.getCures());
        return effect;
    }

    /** The modern effect, or null when the potion has no modern counterpart (one never registered). */
    public net.minecraft.world.effect.MobEffectInstance mcc$toModern() {
        var modern = potion == null ? null : potion.mcc$modern();
        if (modern == null) return null;
        // an object of a mod's own class stays on the entity and is asked itself
        var instance = getClass() == PotionEffect.class
                ? new net.minecraft.world.effect.MobEffectInstance(modern, org.kylebeep.legacyconnector.core.EndlessEffects.toModern(duration, mcc$endlessAt), amplifier, isAmbient, showParticles)
                : new org.kylebeep.legacyconnector.core.OwnEffectInstance(modern, new mcc$Own(this));
        // the items this effect names (changed through it, or a mod's own class of effect); the potion's are in the new instance already
        if (mcc$curativeItems != null || getClass() != PotionEffect.class) {
            org.kylebeep.legacyconnector.v1_12_2.entity.Cures1122.name(instance.getCures(), getCurativeItems());
        }
        return instance;
    }

    /** A mod's own class of effect, asked by the game as 1.12.2 asked it. */
    private record mcc$Own(PotionEffect effect) implements org.kylebeep.legacyconnector.core.OwnEffectInstance.Own {
        @Override
        public void merge(net.minecraft.world.effect.MobEffectInstance given) {
            var other = mcc$fromModern(given);
            if (other != null) effect.combine(other);
        }

        @Override
        public boolean live(net.minecraft.world.entity.LivingEntity entity) {
            return effect.onUpdate(org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(entity)
                    instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l ? l : null);
        }

        @Override
        public int duration() {
            return org.kylebeep.legacyconnector.core.EndlessEffects.toModern(effect.getDuration(), effect.mcc$endlessAt);
        }

        @Override
        public int amplifier() {
            return effect.getAmplifier();
        }

        @Override
        public boolean ambient() {
            return effect.getIsAmbient();
        }

        @Override
        public boolean visible() {
            return effect.doesShowParticles();
        }
    }

    @Override
    public int compareTo(PotionEffect other) {
        int ambient = Boolean.compare(isAmbient, other.isAmbient);
        if (ambient != 0) return ambient;
        // both without an end in sight, or both of a beacon: by colour alone
        if (duration <= 32147 || other.duration <= 32147) {
            if (!isAmbient && duration != other.duration) return Integer.compare(duration, other.duration);
        }
        return Integer.compare(potion == null ? 0 : potion.getLiquidColor(), other.potion == null ? 0 : other.potion.getLiquidColor());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PotionEffect e && duration == e.duration && amplifier == e.amplifier && isAmbient == e.isAmbient
                && java.util.Objects.equals(potion, e.potion);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(potion, duration, amplifier, isAmbient);
    }

    @Override
    public String toString() {
        return getEffectName() + (amplifier > 0 ? " x " + (amplifier + 1) : "") + ", Duration: " + duration + (showParticles ? "" : ", Particles: false");
    }

    // ------------------------------------------------------------------ ticking and curing (area E, 1.12.2)

    private java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> mcc$curativeItems;

    /** Applies the potion's effect to the entity once, if it has time left (1.12). */
    public void performEffect(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        if (duration > 0 && potion != null) potion.performEffect(entity, amplifier);
    }

    /** One tick on an entity: the potion acts when ready, then the duration counts down; false once it ran out. */
    public boolean onUpdate(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        if (duration > 0) {
            if (potion != null && potion.isReady(duration, amplifier)) performEffect(entity);
            deincrementDuration();
        }
        return duration > 0;
    }

    public int deincrementDuration() {
        if (org.kylebeep.legacyconnector.core.EndlessEffects.toModern(duration, mcc$endlessAt) < 0) mcc$endlessAt = duration - 1;
        return --duration;
    }

    /** Forge: the stacks that cure this effect (a milk bucket unless changed). */
    public java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getCurativeItems() {
        if (mcc$curativeItems == null) {
            mcc$curativeItems = potion != null ? potion.getCurativeItems() : new java.util.ArrayList<>();
        }
        return mcc$curativeItems;
    }

    public void setCurativeItems(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> items) {
        this.mcc$curativeItems = items;
    }

    public boolean isCurativeItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        for (var s : getCurativeItems()) if (s.isItemEqual(stack)) return true;
        return false;
    }

    public void addCurativeItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!isCurativeItem(stack)) getCurativeItems().add(stack);
    }
}
