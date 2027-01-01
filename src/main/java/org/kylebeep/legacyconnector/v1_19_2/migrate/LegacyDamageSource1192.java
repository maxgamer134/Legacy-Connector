package org.kylebeep.legacyconnector.v1_19_2.migrate;

import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DamageRules1201;

/**
 * A damage source a 1.19.2 mod made itself ({@code new DamageSource("myMod.laser").bypassArmor()}) or read from a {@code DamageSource.FALL}-style
 * constant. 1.19.4 moved what a source is into data (a registered {@link DamageType} and its tags); a 1.19.2 source is made before any world exists
 * and keeps its flags in fields. This one does both: it carries the old flags and message id, and answers {@link #typeHolder()} and {@link #is(TagKey)}
 * with the registered type of its key when the current world has one ({@link Damage1192#resolve}), so vanilla code that checks
 * {@code source.is(DamageTypeTags.BYPASSES_ARMOR)} sees the old flag, and the damage event packet names a type the client knows. A mod's own
 * source has a key of its own ({@code <mod>:<message id>}), for which Legacy Connector generates the {@code damage_type} data
 * ({@link Damage1192#contribute}); until that data is loaded the source stands on {@code minecraft:generic} for the network and keeps its own
 * message and flags.
 */
public class LegacyDamageSource1192 extends DamageSource {
    final String legacyMsgId;
    final ResourceKey<DamageType> key;
    /** The type the old flags describe, used when the world has no registered type for {@link #key}. */
    private final Holder<DamageType> placeholder;
    boolean damageHelmet;
    boolean bypassArmor;
    boolean bypassInvul;
    boolean bypassMagic;
    boolean bypassEnchantments;
    float exhaustion = 0.1F;
    boolean isFireSource;
    boolean isProjectile;
    boolean scalesWithDifficulty;
    boolean isMagic;
    boolean isExplosion;
    boolean isFall;
    boolean noAggro;
    /** Set for the vanilla constants (minecraft:fall...): the flags come from the type's tags, not from this object. */
    final boolean vanilla;
    /** A builder method ran after construction ({@code DamageSource.mobAttack(e).bypassArmor()}): its flags count for a vanilla source too. */
    boolean modified;

    public LegacyDamageSource1192(String msgId) {
        this(msgId, Damage1192.keyFor(msgId), null, null, false);
    }

    LegacyDamageSource1192(String msgId, ResourceKey<DamageType> key, @Nullable Entity direct, @Nullable Entity causing, boolean vanilla) {
        this(msgId, key, direct, causing, vanilla, Holder.direct(new DamageType(msgId, DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1F)));
    }

    private LegacyDamageSource1192(String msgId, ResourceKey<DamageType> key, @Nullable Entity direct, @Nullable Entity causing, boolean vanilla,
            Holder<DamageType> placeholder) {
        super(placeholder, direct, causing);
        this.legacyMsgId = msgId;
        this.key = key;
        this.vanilla = vanilla;
        this.placeholder = placeholder;
        if (!vanilla) Damage1192.remember(this);
    }

    /** The registered type of the key in the current world, or null. */
    @Nullable
    Holder<DamageType> registered() {
        return Damage1192.resolve(key);
    }

    @Override
    public Holder<DamageType> typeHolder() {
        Holder<DamageType> h = registered();
        if (h != null) return h;
        Holder<DamageType> generic = Damage1192.resolve(net.minecraft.world.damagesource.DamageTypes.GENERIC);
        return generic != null ? generic : placeholder;
    }

    @Override
    public DamageType type() {
        Holder<DamageType> h = registered();
        return h != null ? h.value() : new DamageType(legacyMsgId, scalesWithDifficulty ? DamageScaling.ALWAYS : DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                exhaustion);
    }

    @Override
    public boolean is(TagKey<DamageType> tag) {
        return DamageRules1201.is(this, tag, tagged(tag));
    }

    /** Whether the source stands on a type of the game (its message id is one of the game's). */
    public boolean vanillaType() {
        return key.location().getNamespace().equals("minecraft");
    }

    /** What the tag stood for up to 1.19.2 is asked of the source itself: a mod's class may answer it with a method of its own (an infection that armour does not stop). */
    private boolean tagged(TagKey<DamageType> tag) {
        if (tag == DamageTypeTags.BYPASSES_ARMOR || tag == DamageTypeTags.BYPASSES_SHIELD) return answered(isBypassArmor(), DamageTypeTags.BYPASSES_ARMOR, tag);
        if (tag == DamageTypeTags.BYPASSES_INVULNERABILITY) return isBypassInvul();
        if (tag == DamageTypeTags.BYPASSES_EFFECTS || tag == DamageTypeTags.BYPASSES_RESISTANCE) return answered(isBypassMagic(), DamageTypeTags.BYPASSES_EFFECTS, tag);
        if (tag == DamageTypeTags.BYPASSES_ENCHANTMENTS) return isBypassEnchantments();
        if (tag == DamageTypeTags.IS_FIRE) return isFire();
        if (tag == DamageTypeTags.IS_PROJECTILE) return isProjectile();
        if (tag == DamageTypeTags.IS_EXPLOSION) return isExplosion();
        if (tag == DamageTypeTags.IS_FALL) return isFall();
        if (tag == DamageTypeTags.DAMAGES_HELMET) return isDamageHelmet();
        if (tag == DamageTypeTags.WITCH_RESISTANT_TO || tag == DamageTypeTags.AVOIDS_GUARDIAN_THORNS) return answered(isMagic(), DamageTypeTags.WITCH_RESISTANT_TO, tag);
        if (tag == DamageTypeTags.NO_ANGER) return isNoAggro();
        return ofType(tag);
    }

    /** One old answer stands for two tags: an answer that is not the source's plain one holds for both, else each tag says its own. */
    private boolean answered(boolean own, TagKey<DamageType> asked, TagKey<DamageType> tag) {
        return tag == asked || own != ofType(asked) ? own : ofType(tag);
    }

    /** What the type and the flags say, without the methods a mod may override (those come here for {@code super}). */
    private boolean ofType(TagKey<DamageType> tag) {
        Holder<DamageType> h = registered();
        // no world yet (a mod reading DamageSource.FALL.isBypassArmor() while it loads): the 1.19.2 flags; else the type's tags, plus a mod source's own flags
        if (h == null) return Damage1192.flag(this, tag);
        return h.is(tag) || (!vanilla || modified) && Damage1192.flag(this, tag);
    }

    @Override
    public boolean is(ResourceKey<DamageType> other) {
        return key.equals(other);
    }

    @Override
    public String getMsgId() {
        return legacyMsgId;
    }

    @Override
    public float getFoodExhaustion() {
        Holder<DamageType> h = registered();
        return vanilla && h != null ? h.value().exhaustion() : exhaustion;
    }

    @Override
    public boolean scalesWithDifficulty() {
        if (vanilla) {
            Holder<DamageType> h = registered();
            if (h != null) return super.scalesWithDifficulty();
        }
        return scalesWithDifficulty;
    }

    /** The 1.19.2 message: {@code death.attack.<id>}, {@code .player} when someone gets the kill credit. */
    @Override
    public Component getLocalizedDeathMessage(LivingEntity dead) {
        LivingEntity killer = dead.getKillCredit();
        String base = "death.attack." + legacyMsgId;
        return killer != null ? Component.translatable(base + ".player", dead.getDisplayName(), killer.getDisplayName())
                : Component.translatable(base, dead.getDisplayName());
    }

    // ------------------------------------------------------------------ the old builder and getters (for receivers typed as this class)

    public DamageSource bypassArmor() {
        modified = true;
        bypassArmor = true;
        exhaustion = 0.0F;
        return this;
    }

    public DamageSource damageHelmet() {
        modified = true;
        damageHelmet = true;
        return this;
    }

    public DamageSource bypassInvul() {
        modified = true;
        bypassInvul = true;
        return this;
    }

    public DamageSource bypassMagic() {
        modified = true;
        bypassMagic = true;
        exhaustion = 0.0F;
        return this;
    }

    public DamageSource bypassEnchantments() {
        modified = true;
        bypassEnchantments = true;
        return this;
    }

    public DamageSource setIsFire() {
        modified = true;
        isFireSource = true;
        return this;
    }

    public DamageSource setProjectile() {
        modified = true;
        isProjectile = true;
        return this;
    }

    public DamageSource setExplosion() {
        modified = true;
        isExplosion = true;
        return this;
    }

    public DamageSource setNoAggro() {
        modified = true;
        noAggro = true;
        return this;
    }

    public DamageSource setScalesWithDifficulty() {
        modified = true;
        scalesWithDifficulty = true;
        return this;
    }

    public DamageSource setMagic() {
        modified = true;
        isMagic = true;
        return this;
    }

    public DamageSource setIsFall() {
        modified = true;
        isFall = true;
        return this;
    }

    public boolean isProjectile() {
        return ofType(DamageTypeTags.IS_PROJECTILE);
    }

    public boolean isExplosion() {
        return ofType(DamageTypeTags.IS_EXPLOSION);
    }

    public boolean isBypassArmor() {
        return ofType(DamageTypeTags.BYPASSES_ARMOR);
    }

    public boolean isDamageHelmet() {
        return ofType(DamageTypeTags.DAMAGES_HELMET);
    }

    public boolean isBypassInvul() {
        return ofType(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    public boolean isBypassMagic() {
        return ofType(DamageTypeTags.BYPASSES_EFFECTS);
    }

    public boolean isBypassEnchantments() {
        return ofType(DamageTypeTags.BYPASSES_ENCHANTMENTS);
    }

    public boolean isFire() {
        return ofType(DamageTypeTags.IS_FIRE);
    }

    public boolean isNoAggro() {
        return ofType(DamageTypeTags.NO_ANGER);
    }

    public boolean isMagic() {
        return ofType(DamageTypeTags.WITCH_RESISTANT_TO);
    }

    public boolean isFall() {
        return ofType(DamageTypeTags.IS_FALL);
    }

    @Override
    public String toString() {
        return "DamageSource (" + legacyMsgId + ")";
    }
}
