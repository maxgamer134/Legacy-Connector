package legacyconnector.v1_7_10.net.minecraft.util;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.level.Level;

/**
 * Damage sources are registry-driven damage types in modern Minecraft. Legacy sources are translated by their
 * damage type string to the closest vanilla damage type; custom mod sources become "generic" with the legacy
 * flags preserved for legacy code that inspects them.
 */
public class DamageSource {
    public static DamageSource inFire = new DamageSource("inFire").setFireDamage();
    public static DamageSource onFire = new DamageSource("onFire").setDamageBypassesArmor().setFireDamage();
    public static DamageSource lava = new DamageSource("lava").setFireDamage();
    public static DamageSource inWall = new DamageSource("inWall").setDamageBypassesArmor();
    public static DamageSource drown = new DamageSource("drown").setDamageBypassesArmor();
    public static DamageSource starve = new DamageSource("starve").setDamageBypassesArmor().setDamageIsAbsolute();
    public static DamageSource cactus = new DamageSource("cactus");
    public static DamageSource fall = new DamageSource("fall").setDamageBypassesArmor();
    public static DamageSource outOfWorld = new DamageSource("outOfWorld").setDamageBypassesArmor().setDamageAllowedInCreativeMode();
    /** Static field of 1.4.7 to 1.6.4 (1.7.10 only has the factory method below). */
    public static DamageSource explosion = new DamageSource("explosion").setExplosion();
    public static DamageSource generic =new DamageSource("generic").setDamageBypassesArmor();
    public static DamageSource magic = new DamageSource("magic").setDamageBypassesArmor().setMagicDamage();
    public static DamageSource wither = new DamageSource("wither").setDamageBypassesArmor();
    public static DamageSource anvil = new DamageSource("anvil");
    public static DamageSource fallingBlock = new DamageSource("fallingBlock");

    public String damageType;
    private boolean isUnblockable;
    private boolean isDamageAllowedInCreativeMode;
    private boolean damageIsAbsolute;
    private float hungerDamage = 0.3F;
    private boolean fireDamage;
    private boolean projectile;
    private boolean difficultyScaled;
    private boolean magicDamage;
    private boolean mcc$explosion;
    protected Entity mcc$source;
    protected Entity mcc$direct;
    /** The modern source this legacy one was made from (kept so it round-trips unchanged). */
    private net.minecraft.world.damagesource.DamageSource mcc$original;

    public DamageSource(String type) {
        this.damageType = type;
    }

    public static DamageSource causeMobDamage(EntityLivingBase mob) {
        return new EntityDamageSource("mob", mob);
    }

    public static DamageSource causePlayerDamage(EntityPlayer player) {
        return new EntityDamageSource("player", player);
    }

    public static DamageSource causeArrowDamage(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow arrow, Entity shooter) {
        return new EntityDamageSourceIndirect("arrow", arrow, shooter).setProjectile();
    }

    public static DamageSource causeFireballDamage(legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball fireball, Entity shooter) {
        return shooter == null
                ? new EntityDamageSourceIndirect("onFire", fireball, fireball).setFireDamage().setProjectile()
                : new EntityDamageSourceIndirect("fireball", fireball, shooter).setFireDamage().setProjectile();
    }

    public static DamageSource causeThrownDamage(Entity direct, Entity indirect) {
        return new EntityDamageSourceIndirect("thrown", direct, indirect).setProjectile();
    }

    public static DamageSource causeIndirectMagicDamage(Entity direct, Entity indirect) {
        return new EntityDamageSourceIndirect("indirectMagic", direct, indirect).setDamageBypassesArmor().setMagicDamage();
    }

    public static DamageSource causeThornsDamage(Entity source) {
        return new EntityDamageSource("thorns", source).setMagicDamage();
    }

    public boolean isProjectile() {
        return projectile;
    }

    public DamageSource setProjectile() {
        projectile = true;
        return this;
    }

    public boolean isExplosion() {
        return mcc$explosion;
    }

    public DamageSource setExplosion() {
        mcc$explosion = true;
        return this;
    }

    public boolean isUnblockable() {
        return isUnblockable;
    }

    public float getHungerDamage() {
        return hungerDamage;
    }

    public boolean canHarmInCreative() {
        return isDamageAllowedInCreativeMode;
    }

    public boolean isDamageAbsolute() {
        return damageIsAbsolute;
    }

    public Entity getSourceOfDamage() {
        return getEntity();
    }

    public Entity getEntity() {
        return null;
    }

    protected DamageSource setDamageBypassesArmor() {
        isUnblockable = true;
        hungerDamage = 0.0F;
        return this;
    }

    protected DamageSource setDamageAllowedInCreativeMode() {
        isDamageAllowedInCreativeMode = true;
        return this;
    }

    protected DamageSource setDamageIsAbsolute() {
        damageIsAbsolute = true;
        hungerDamage = 0.0F;
        return this;
    }

    protected DamageSource setFireDamage() {
        fireDamage = true;
        return this;
    }

    public boolean isFireDamage() {
        return fireDamage;
    }

    public String getDamageType() {
        return damageType;
    }

    public DamageSource setDifficultyScaled() {
        difficultyScaled = true;
        return this;
    }

    public boolean isDifficultyScaled() {
        return difficultyScaled;
    }

    public boolean isMagicDamage() {
        return magicDamage;
    }

    public DamageSource setMagicDamage() {
        magicDamage = true;
        return this;
    }

    /** "death.attack.&lt;type&gt;" with the victim, or its ".player" form with who fought the victim too, when the language file has one. */
    public IChatComponent getDeathMessage(EntityLivingBase victim) {
        EntityLivingBase attacker = victim.func_94060_bK();
        String key = "death.attack." + damageType + ".player";
        if (attacker != null && StatCollector.canTranslate(key)) {
            return new ChatComponentTranslation(key, victim.getFormattedCommandSenderName(), attacker.getFormattedCommandSenderName());
        }
        return new ChatComponentTranslation("death.attack." + damageType, victim.getFormattedCommandSenderName());
    }

    /** Damage types the modern game knows with a message of its own; other types and mods' subclasses carry their own death message. */
    private static final java.util.Set<String> MCC$VANILLA_TYPES = java.util.Set.of("inFire", "onFire", "lava", "inWall", "drown",
            "starve", "cactus", "fall", "outOfWorld", "magic", "wither", "anvil", "fallingBlock", "generic", "mob", "player", "arrow",
            "thrown", "fireball", "explosion", "explosion.player", "indirectMagic", "thorns", "dragonBreath", "genericKill");

    /** Translates to the closest modern damage source. */
    public net.minecraft.world.damagesource.DamageSource mcc$modern(Level level) {
        if (mcc$original != null) return mcc$original;
        var base = mcc$modernBase(level);
        Class<?> c = getClass();
        boolean plain = c == DamageSource.class || c == EntityDamageSource.class || c == EntityDamageSourceIndirect.class;
        // a mod's own source: its death message (override or "death.attack.<type>" of its own language entry) must show
        boolean games = plain && (damageType == null || MCC$VANILLA_TYPES.contains(damageType));
        // a type of the game's own scales with the difficulty by the modern type's rule (whoever threw it); 1.7.10 asked the source (the thing that hit)
        // ... and only an attacker threw the victim back
        boolean pushes = base.is(net.minecraft.tags.DamageTypeTags.NO_KNOCKBACK) != (base.getEntity() != null);
        if (games && pushes && base.scalesWithDifficulty() == isDifficultyScaled()) return base;
        return new org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyDamageSource1710(base, this, !games);
    }

    /**
     * The closest vanilla source. The flags are read through their methods: a mod's source may override them instead of calling the
     * setters (a source that answers isUnblockable with true bypasses armor, and the armor takes no wear).
     */
    private net.minecraft.world.damagesource.DamageSource mcc$modernBase(Level level) {
        boolean projectile = isProjectile(), magicDamage = isMagicDamage(), fireDamage = isFireDamage(), explosion = isExplosion();
        DamageSources s = level.damageSources();
        var attacker = getEntity() == null ? null : getEntity().mcc$entity;
        var direct = getSourceOfDamage() == null ? null : getSourceOfDamage().mcc$entity;
        if (attacker instanceof net.minecraft.world.entity.player.Player p && !projectile) return s.playerAttack(p);
        if (attacker instanceof net.minecraft.world.entity.LivingEntity l && !projectile && !magicDamage) return s.mobAttack(l);
        if (magicDamage && direct != null) return s.indirectMagic(direct, attacker);
        // a projectile keeps its entities and its projectile damage type, so a raised shield blocks it (a fireball fell through to inFire(),
        // which has no source position: the shield never saw it)
        if (projectile && direct != null && !magicDamage && !explosion) {
            var type = fireDamage ? "onFire".equals(damageType) ? net.minecraft.world.damagesource.DamageTypes.UNATTRIBUTED_FIREBALL // nobody threw it
                    : net.minecraft.world.damagesource.DamageTypes.FIREBALL
                    : "mob".equals(damageType) ? net.minecraft.world.damagesource.DamageTypes.MOB_PROJECTILE
                    : "arrow".equals(damageType) ? net.minecraft.world.damagesource.DamageTypes.ARROW : net.minecraft.world.damagesource.DamageTypes.THROWN;
            return s.source(type, direct, attacker);
        }
        return switch (damageType) {
            case "inFire" -> s.inFire();
            case "onFire" -> s.onFire();
            case "lava" -> s.lava();
            case "inWall" -> s.inWall();
            case "drown" -> s.drown();
            case "starve" -> s.starve();
            case "cactus" -> s.cactus();
            case "fall" -> s.fall();
            case "outOfWorld" -> s.fellOutOfWorld();
            case "magic" -> s.magic();
            case "wither" -> s.wither();
            case "generic" -> s.generic();
            case "anvil" -> s.anvil(null);
            case "fallingBlock" -> s.fallingBlock(null);
            default -> fireDamage ? s.inFire() : explosion ? s.explosion(direct, attacker)
                    // modern generic() bypasses armor; a legacy source that never called setDamageBypassesArmor
                    // (a mod's own electricity/radiation-style type) must be reduced by armor and wear it
                    : mcc$armorApplies() ? s.cactus() : s.generic();
        };
    }

    /** Whether armor reduces this damage and takes wear from it (1.7.10: not when unblockable or absolute, as the source answers). */
    public boolean mcc$armorApplies() {
        return !isUnblockable() && !isDamageAbsolute();
    }

    /** Legacy view of a modern damage source (vanilla names and flags; attacker entities as legacy views). */
    public static DamageSource mcc$wrap(net.minecraft.world.damagesource.DamageSource modern) {
        if (modern == null) return null;
        if (modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyDamageSource1710 own) return own.legacy();
        // sources without an entity are the 1.7.10 constants: mods compare them by identity (source == DamageSource.outOfWorld in an
        // immune mob's attackEntityFrom, fall, drown, inWall ...), and /kill's modern genericKill is 1.7.10's outOfWorld
        if (modern.getEntity() == null && modern.getDirectEntity() == null) {
            DamageSource constant = switch (modern.getMsgId()) {
                case "inFire" -> inFire;
                case "onFire" -> onFire;
                case "lava" -> lava;
                case "inWall" -> inWall;
                case "drown" -> drown;
                case "starve" -> starve;
                case "cactus" -> cactus;
                case "fall" -> fall;
                case "outOfWorld", "genericKill" -> outOfWorld;
                case "magic" -> magic;
                case "wither" -> wither;
                case "generic" -> generic;
                default -> null;
            };
            if (constant != null) return constant;
        }
        String type = modern.getMsgId();
        String legacyType = switch (type) {
            case "outOfWorld", "genericKill" -> "outOfWorld"; // /kill: 1.7.10's command dealt outOfWorld damage
            case "player" -> "player";
            case "mob" -> "mob";
            default -> type;
        };
        Entity attacker = modern.getEntity() == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(modern.getEntity());
        Entity direct = modern.getDirectEntity() == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(modern.getDirectEntity());
        DamageSource out;
        if (attacker != null && direct != null && direct != attacker) out = new EntityDamageSourceIndirect(legacyType, direct, attacker);
        else if (attacker != null) out = new EntityDamageSource(legacyType, attacker);
        else out = new DamageSource(legacyType);
        if (modern.is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) out.setDamageBypassesArmor();
        if (modern.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) out.setFireDamage();
        if (modern.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) out.setProjectile();
        if (modern.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) out.setExplosion();
        if (modern.is(net.minecraft.tags.DamageTypeTags.WITCH_RESISTANT_TO)) out.setMagicDamage();
        if (modern.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) out.setDamageAllowedInCreativeMode();
        if (modern.scalesWithDifficulty()) out.setDifficultyScaled();
        out.mcc$original = modern;
        return out;
    }

    private legacyconnector.v1_7_10.net.minecraft.world.Explosion explosionSource;

    /** 1.7.10's explosion damage: attributed to whoever placed the explosion (when known), scaled by difficulty. */
    public static DamageSource setExplosionSource(legacyconnector.v1_7_10.net.minecraft.world.Explosion source) {
        DamageSource out = source != null && source.getExplosivePlacedBy() != null
                ? new EntityDamageSource("explosion.player", source.getExplosivePlacedBy())
                : new DamageSource("explosion");
        out.explosionSource = source;
        return out.setDifficultyScaled().setExplosion();
    }

    public legacyconnector.v1_7_10.net.minecraft.world.Explosion mcc$explosionSource() {
        return explosionSource;
    }
}
