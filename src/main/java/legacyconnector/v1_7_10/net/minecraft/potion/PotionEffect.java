package legacyconnector.v1_7_10.net.minecraft.potion;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.EffectCures;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge;

/**
 * An active (or to be applied) effect. Effects read from an entity remember it: changing them ({@link #combine}, curative items)
 * changes the entity's modern effect, as changing the live object did in 1.7.10.
 */
public class PotionEffect {
    private int potionID;
    private int duration;
    private int amplifier;
    private boolean isAmbient;
    private boolean isSplashPotion;
    private boolean isPotionDurationMax;
    /** The number this effect reads as while it has no end ({@link org.kylebeep.legacyconnector.core.EndlessEffects}); 0 when it has one, or was never told. */
    private int mcc$endlessAt;
    /** The entity this effect was read from (null for a new effect). */
    private LivingEntity mcc$owner;
    /** While the game itself asks this effect to merge or tick: the game takes the change over, nothing is pushed. */
    private boolean mcc$asked;

    public PotionEffect(int id, int duration) {
        this(id, duration, 0);
    }

    public PotionEffect(int id, int duration, int amplifier) {
        this(id, duration, amplifier, false);
    }

    public PotionEffect(int id, int duration, int amplifier, boolean ambient) {
        this.potionID = id;
        this.duration = duration;
        this.amplifier = amplifier;
        this.isAmbient = ambient;
    }

    public PotionEffect(PotionEffect other) {
        this(other.potionID, other.duration, other.amplifier); // a copy is never ambient in 1.7.10
        mcc$endlessAt = other.mcc$endlessAt;
        if (other.curativeItems != null) this.curativeItems = new java.util.ArrayList<>(other.curativeItems);
    }

    /**
     * Merges another effect of the same potion into this one: a stronger one replaces it, an equally strong longer one extends it,
     * and a non-ambient one makes it non-ambient.
     */
    public void combine(PotionEffect other) {
        if (other == null) return;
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
        mcc$apply();
    }

    public int getPotionID() {
        return potionID;
    }

    public int getDuration() {
        return duration;
    }

    public int getAmplifier() {
        return amplifier;
    }

    public void setSplashPotion(boolean splash) {
        this.isSplashPotion = splash;
    }

    public boolean getIsAmbient() {
        return isAmbient;
    }

    public boolean getIsPotionDurationMax() {
        return isPotionDurationMax;
    }

    public void setPotionDurationMax(boolean max) {
        this.isPotionDurationMax = max;
    }

    /** One tick of an effect that is not driven by the modern game (a mod's own countdown): applies it when due and counts down. */
    public boolean onUpdate(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        if (duration > 0) {
            Potion p = potionID >= 0 && potionID < Potion.potionTypes.length ? Potion.potionTypes[potionID] : null;
            if (p != null && p.isReady(duration, amplifier)) performEffect(entity);
            deincrementDuration();
        }
        return duration > 0;
    }

    public void performEffect(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        Potion p = potionID >= 0 && potionID < Potion.potionTypes.length ? Potion.potionTypes[potionID] : null;
        if (p != null && duration > 0) p.performEffect(entity, amplifier);
    }

    private int deincrementDuration() {
        if (org.kylebeep.legacyconnector.core.EndlessEffects.toModern(duration, mcc$endlessAt) < 0) mcc$endlessAt = duration - 1;
        return --duration;
    }

    public String getEffectName() {
        Potion p = potionID >= 0 && potionID < Potion.potionTypes.length ? Potion.potionTypes[potionID] : null;
        return p != null ? p.getName() : "potion." + potionID;
    }

    @Override
    public String toString() {
        String s = amplifier > 0 ? getEffectName() + " x " + (amplifier + 1) + ", Duration: " + duration : getEffectName() + ", Duration: " + duration;
        if (isSplashPotion) s += ", Splash: true";
        return s;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PotionEffect e && potionID == e.potionID && amplifier == e.amplifier && duration == e.duration
                && isSplashPotion == e.isSplashPotion && isAmbient == e.isAmbient;
    }

    @Override
    public int hashCode() {
        return potionID;
    }

    // ------------------------------------------------------------------ NBT

    public NBTTagCompound writeCustomPotionEffectToNBT(NBTTagCompound tag) {
        boolean wide = mcc$wide(potionID);
        if (wide) tag.setInteger("IdExtended", potionID);
        tag.setByte("Id", wide ? -1 : (byte) potionID);
        tag.setByte("Amplifier", (byte) amplifier);
        tag.setInteger("Duration", duration);
        tag.setBoolean("Ambient", isAmbient);
        return tag;
    }

    /** Whether an id is saved as EndlessIDs saves it, in a number of its own: those above 127 in a pack with it, and everywhere those a byte cannot hold. */
    public static boolean mcc$wide(int id) {
        return id > (org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.ON ? 127 : 255);
    }

    /** The effect saved in {@code tag}, or null when its potion does not exist. */
    public static PotionEffect readCustomPotionEffectFromNBT(NBTTagCompound tag) {
        int id = tag.hasKey("IdExtended") ? tag.getInteger("IdExtended") : tag.getByte("Id") & 0xFF;
        if (id >= 0 && id < Potion.potionTypes.length && Potion.potionTypes[id] != null) {
            return new PotionEffect(id, tag.getInteger("Duration"), tag.getByte("Amplifier"), tag.getBoolean("Ambient"));
        }
        return null;
    }

    // ------------------------------------------------------------------ Forge curative items

    private java.util.List<ItemStack> curativeItems;

    public java.util.List<ItemStack> getCurativeItems() {
        if (curativeItems == null) {
            curativeItems = new java.util.ArrayList<>();
            curativeItems.add(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.milk_bucket));
        }
        return curativeItems;
    }

    public void setCurativeItems(java.util.List<ItemStack> items) {
        curativeItems = items;
        mcc$apply();
    }

    public boolean isCurativeItem(ItemStack stack) {
        if (stack == null) return false;
        for (ItemStack c : getCurativeItems()) if (c != null && c.isItemEqual(stack)) return true;
        return false;
    }

    /** Lets {@code stack} cure the effect too (with {@link legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase#curePotionEffects}). */
    public void addCurativeItem(ItemStack stack) {
        if (stack == null || isCurativeItem(stack)) return;
        getCurativeItems().add(stack);
        mcc$apply();
    }

    /** The modern cure an item stands for: milk for the milk bucket, otherwise one per item. */
    public static EffectCure mcc$cureFor(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return null;
        if (stack.getItem() == legacyconnector.v1_7_10.net.minecraft.init.Items.milk_bucket) return EffectCures.MILK;
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.mcc$modern().getItem());
        return EffectCure.get("legacyconnector:item/" + key);
    }

    // ------------------------------------------------------------------ modern

    public static PotionEffect mcc$wrap(MobEffectInstance modern) {
        return mcc$wrap(modern, null);
    }

    /** An effect another version's code hands over: one no 1.7.10 mod made gets a stand-in potion id ({@code PotionBridge.standInId}). */
    public static PotionEffect mcc$wrapAny(MobEffectInstance modern) {
        PotionEffect e = new PotionEffect(PotionBridge.standInId(modern.getEffect()), org.kylebeep.legacyconnector.core.EndlessEffects.toOld(modern), modern.getAmplifier(), modern.isAmbient());
        e.mcc$endlessAt = org.kylebeep.legacyconnector.core.EndlessEffects.endlessAt(modern);
        e.isPotionDurationMax = e.duration >= org.kylebeep.legacyconnector.core.EndlessEffects.OLD_LONGEST_SHOWN;
        return e;
    }

    /** A legacy view of an effect; with {@code owner}, changes to it are applied to the owner's effect. */
    public static PotionEffect mcc$wrap(MobEffectInstance modern, LivingEntity owner) {
        if (org.kylebeep.legacyconnector.core.OwnEffectInstance.effectOf(modern) instanceof PotionEffect own) {
            if (owner != null) own.mcc$owner = owner;
            return own;
        }
        int id = PotionBridge.idOf(modern.getEffect());
        if (id < 0) return null;
        PotionEffect e = new PotionEffect(id, org.kylebeep.legacyconnector.core.EndlessEffects.toOld(modern), modern.getAmplifier(), modern.isAmbient());
        e.mcc$endlessAt = org.kylebeep.legacyconnector.core.EndlessEffects.endlessAt(modern);
        e.isPotionDurationMax = e.duration >= org.kylebeep.legacyconnector.core.EndlessEffects.OLD_LONGEST_SHOWN;
        e.mcc$owner = owner;
        return e;
    }

    public MobEffectInstance mcc$modern() {
        // an object of a mod's own class stays on the entity and is asked itself
        MobEffectInstance instance = getClass() == PotionEffect.class
                ? new MobEffectInstance(PotionBridge.effect(potionID), org.kylebeep.legacyconnector.core.EndlessEffects.toModern(duration, mcc$endlessAt), amplifier, isAmbient, true)
                : new org.kylebeep.legacyconnector.core.OwnEffectInstance(PotionBridge.effect(potionID), new mcc$Own(this));
        // a mod's own class of effect may answer getCurativeItems instead of setting the list
        var curativeItems = this.curativeItems == null && getClass() != PotionEffect.class ? getCurativeItems() : this.curativeItems;
        if (curativeItems != null) {
            instance.getCures().remove(EffectCures.MILK); // the legacy list decides about milk; modern cures (totem, honey) stay
            for (ItemStack stack : curativeItems) {
                EffectCure cure = mcc$cureFor(stack);
                if (cure != null) instance.getCures().add(cure);
            }
        }
        return instance;
    }

    /** Pushes a change of an effect read from an entity to the entity. */
    private void mcc$apply() {
        LivingEntity owner = mcc$owner;
        if (mcc$asked || owner == null || owner.level().isClientSide()) return;
        var holder = PotionBridge.effectOrNull(potionID);
        if (holder == null || !owner.hasEffect(holder)) return;
        owner.forceAddEffect(mcc$modern(), null);
    }

    /** A mod's own class of effect, asked by the game as 1.7.10 asked it. */
    private record mcc$Own(PotionEffect effect) implements org.kylebeep.legacyconnector.core.OwnEffectInstance.Own {
        @Override
        public void merge(MobEffectInstance given) {
            var other = mcc$wrap(given);
            if (other == null) return;
            effect.mcc$asked = true;
            try {
                effect.combine(other);
            } finally {
                effect.mcc$asked = false;
            }
        }

        @Override
        public boolean live(LivingEntity entity) {
            effect.mcc$asked = true;
            try {
                return effect.onUpdate(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(entity)
                        instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase l ? l : null);
            } finally {
                effect.mcc$asked = false;
            }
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
            return true;
        }
    }
}
