package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Fireball;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.Explosion;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * 1.19.2 damage sources on 1.21.1 (stage C, {@code mc-calls.tsv} / {@code mc-fields.tsv} rows): 1.19.4 replaced the flag-carrying
 * {@code DamageSource} with registered {@link DamageType}s and their tags. The constants ({@code DamageSource.FALL}), factories
 * ({@code DamageSource.playerAttack(p)}), constructors and builder calls of a 1.19.2 mod produce {@link LegacyDamageSource1192}s: vanilla ones are
 * bound to the vanilla type ({@code minecraft:fall}), a mod's own get a type of its own whose {@code damage_type} JSON and tag files this class
 * generates from the flags the mod set ({@link #contribute}).
 */
public final class Damage1192 {
    private Damage1192() {}

    // ------------------------------------------------------------------ keys

    /** The 1.19.2 message ids of the vanilla sources, to the 1.21.1 key of the same damage. */
    private static final Map<String, ResourceKey<DamageType>> VANILLA_IDS = new HashMap<>();

    static {
        VANILLA_IDS.put("inFire", DamageTypes.IN_FIRE);
        VANILLA_IDS.put("lightningBolt", DamageTypes.LIGHTNING_BOLT);
        VANILLA_IDS.put("onFire", DamageTypes.ON_FIRE);
        VANILLA_IDS.put("lava", DamageTypes.LAVA);
        VANILLA_IDS.put("hotFloor", DamageTypes.HOT_FLOOR);
        VANILLA_IDS.put("inWall", DamageTypes.IN_WALL);
        VANILLA_IDS.put("cramming", DamageTypes.CRAMMING);
        VANILLA_IDS.put("drown", DamageTypes.DROWN);
        VANILLA_IDS.put("starve", DamageTypes.STARVE);
        VANILLA_IDS.put("cactus", DamageTypes.CACTUS);
        VANILLA_IDS.put("fall", DamageTypes.FALL);
        VANILLA_IDS.put("flyIntoWall", DamageTypes.FLY_INTO_WALL);
        VANILLA_IDS.put("outOfWorld", DamageTypes.FELL_OUT_OF_WORLD);
        VANILLA_IDS.put("generic", DamageTypes.GENERIC);
        VANILLA_IDS.put("magic", DamageTypes.MAGIC);
        VANILLA_IDS.put("wither", DamageTypes.WITHER);
        VANILLA_IDS.put("anvil", DamageTypes.FALLING_ANVIL);
        VANILLA_IDS.put("fallingBlock", DamageTypes.FALLING_BLOCK);
        VANILLA_IDS.put("dragonBreath", DamageTypes.DRAGON_BREATH);
        VANILLA_IDS.put("dryout", DamageTypes.DRY_OUT);
        VANILLA_IDS.put("sweetBerryBush", DamageTypes.SWEET_BERRY_BUSH);
        VANILLA_IDS.put("freeze", DamageTypes.FREEZE);
        VANILLA_IDS.put("fallingStalactite", DamageTypes.FALLING_STALACTITE);
        VANILLA_IDS.put("stalagmite", DamageTypes.STALAGMITE);
        VANILLA_IDS.put("sting", DamageTypes.STING);
        VANILLA_IDS.put("mob", DamageTypes.MOB_ATTACK);
        VANILLA_IDS.put("player", DamageTypes.PLAYER_ATTACK);
        VANILLA_IDS.put("arrow", DamageTypes.ARROW);
        VANILLA_IDS.put("trident", DamageTypes.TRIDENT);
        VANILLA_IDS.put("fireworks", DamageTypes.FIREWORKS);
        VANILLA_IDS.put("fireball", DamageTypes.FIREBALL);
        VANILLA_IDS.put("witherSkull", DamageTypes.WITHER_SKULL);
        VANILLA_IDS.put("thrown", DamageTypes.THROWN);
        VANILLA_IDS.put("indirectMagic", DamageTypes.INDIRECT_MAGIC);
        VANILLA_IDS.put("thorns", DamageTypes.THORNS);
        VANILLA_IDS.put("explosion", DamageTypes.EXPLOSION);
        VANILLA_IDS.put("explosion.player", DamageTypes.PLAYER_EXPLOSION);
        VANILLA_IDS.put("sonic_boom", DamageTypes.SONIC_BOOM);
        VANILLA_IDS.put("badRespawnPoint", DamageTypes.BAD_RESPAWN_POINT);
    }

    /**
     * The key of a source a mod makes with {@code new DamageSource(msgId)}: a vanilla message id keeps the vanilla type, any other one is
     * {@code <mod being loaded>:<message id>} (lower case, characters a path cannot hold become {@code _}).
     */
    public static ResourceKey<DamageType> keyFor(String msgId) {
        ResourceKey<DamageType> vanilla = VANILLA_IDS.get(msgId);
        if (vanilla != null) return vanilla;
        // the first source with an id decides its key: a mod makes the same source again per hit, outside its constructor (no active mod then)
        return MOD_KEYS.computeIfAbsent(msgId, id -> ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(namespace(), path(id))));
    }

    private static final Map<String, ResourceKey<DamageType>> MOD_KEYS = new ConcurrentHashMap<>();

    /** The namespace of the mod whose code runs now (its constructor or a registry event), else the layer's own. */
    static String namespace() {
        String ns = Tabs1192.activeNamespace();
        return ns == null || ns.equals("minecraft") || !ResourceLocation.isValidNamespace(ns) ? "legacyconnector" : ns;
    }

    /** A message id as a resource path. */
    static String path(String msgId) {
        if (msgId == null || msgId.isEmpty()) return "unnamed";
        StringBuilder b = new StringBuilder(msgId.length());
        for (char ch : msgId.toLowerCase(Locale.ROOT).toCharArray()) b.append(ResourceLocation.validPathChar(ch) ? ch : '_');
        return b.toString();
    }

    // ------------------------------------------------------------------ the mod's own types

    /** Sources mods made with a key of their own, first one per key: what {@link #contribute} writes. */
    private static final Map<ResourceKey<DamageType>, LegacyDamageSource1192> OWN = new ConcurrentHashMap<>();
    private static final AtomicBoolean CONTRIBUTING = new AtomicBoolean();

    static void remember(LegacyDamageSource1192 source) {
        if (source.key.location().getNamespace().equals("minecraft")) return;
        OWN.putIfAbsent(source.key, source);
        if (CONTRIBUTING.compareAndSet(false, true)) GeneratedPack.addContributor(Damage1192::contribute);
    }

    /** Tags of 1.21.1 that the 1.19.2 flags stand for. */
    private static final List<Map.Entry<TagKey<DamageType>, java.util.function.Predicate<LegacyDamageSource1192>>> TAGS = List.of(
            Map.entry(DamageTypeTags.BYPASSES_ARMOR, s -> s.bypassArmor),
            Map.entry(DamageTypeTags.BYPASSES_SHIELD, s -> s.bypassArmor),
            Map.entry(DamageTypeTags.DAMAGES_HELMET, s -> s.damageHelmet),
            Map.entry(DamageTypeTags.BYPASSES_INVULNERABILITY, s -> s.bypassInvul),
            Map.entry(DamageTypeTags.BYPASSES_EFFECTS, s -> s.bypassMagic),
            Map.entry(DamageTypeTags.BYPASSES_RESISTANCE, s -> s.bypassMagic),
            Map.entry(DamageTypeTags.BYPASSES_ENCHANTMENTS, s -> s.bypassEnchantments),
            Map.entry(DamageTypeTags.IS_FIRE, s -> s.isFireSource),
            Map.entry(DamageTypeTags.IS_PROJECTILE, s -> s.isProjectile),
            Map.entry(DamageTypeTags.IS_EXPLOSION, s -> s.isExplosion),
            Map.entry(DamageTypeTags.IS_FALL, s -> s.isFall),
            Map.entry(DamageTypeTags.WITCH_RESISTANT_TO, s -> s.isMagic),
            Map.entry(DamageTypeTags.AVOIDS_GUARDIAN_THORNS, s -> s.isMagic), // Guardian.hurt: no thorns for magic damage
            Map.entry(DamageTypeTags.NO_ANGER, s -> s.noAggro));

    /** Whether the 1.19.2 flags of a source put it in a tag (the tags above; any other tag: no). */
    static boolean flag(LegacyDamageSource1192 s, TagKey<DamageType> tag) {
        for (var e : TAGS) if (e.getKey().equals(tag)) return e.getValue().test(s);
        return false;
    }

    /** The {@code damage_type} JSON of a mod's source. */
    static JsonObject typeJson(LegacyDamageSource1192 s) {
        JsonObject o = new JsonObject();
        o.addProperty("message_id", s.legacyMsgId);
        o.addProperty("scaling", s.scalesWithDifficulty ? "always" : "when_caused_by_living_non_player");
        o.addProperty("exhaustion", s.exhaustion);
        if (s.isFireSource) o.addProperty("effects", "burning");
        return o;
    }

    /** The generated data: one {@code damage_type} file per key mods made, and the vanilla tag files their flags put them in. */
    static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Map<TagKey<DamageType>, List<String>> tagged = new TreeMap<>(java.util.Comparator.comparing(t -> t.location().toString()));
        for (var e : OWN.entrySet()) {
            ResourceLocation id = e.getKey().location();
            byte[] json = typeJson(e.getValue()).toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + id.getNamespace() + "/damage_type/" + id.getPath() + ".json", () -> json);
            for (var t : TAGS) if (t.getValue().test(e.getValue())) tagged.computeIfAbsent(t.getKey(), k -> new ArrayList<>()).add(id.toString());
        }
        for (var e : tagged.entrySet()) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().stream().sorted().forEach(values::add);
            tag.add("values", values);
            byte[] json = tag.toString().getBytes(StandardCharsets.UTF_8);
            ResourceLocation id = e.getKey().location();
            out.put("data/" + id.getNamespace() + "/tags/damage_type/" + id.getPath() + ".json", () -> json);
        }
    }

    // ------------------------------------------------------------------ the registered type

    private record Cache(Registry<DamageType> registry, Map<ResourceKey<DamageType>, Holder<DamageType>> holders) {}

    private static volatile Cache cache;

    /** The registered type of a key in the current world (server, else client), or null before one exists or when the key is not registered. */
    @Nullable
    static Holder<DamageType> resolve(ResourceKey<DamageType> key) {
        RegistryAccess access;
        try {
            access = MigrateContext.registries();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        Registry<DamageType> registry = access.registry(Registries.DAMAGE_TYPE).orElse(null);
        if (registry == null) return null;
        Cache c = cache;
        if (c == null || c.registry != registry) cache = c = new Cache(registry, new ConcurrentHashMap<>());
        Holder<DamageType> h = c.holders.get(key);
        if (h == null) {
            h = registry.getHolder(key).orElse(null);
            if (h == null) return null;
            c.holders.put(key, h);
        }
        return h;
    }

    // ------------------------------------------------------------------ constructors and the old builder (receiver typed DamageSource)

    /** {@code new DamageSource(msgId)}. */
    public static DamageSource create(String msgId) {
        return new LegacyDamageSource1192(msgId);
    }

    /**
     * The type a mod's own subclass of {@code DamageSource} stands on ({@code super(msgId)} becomes {@code super(holder)}): the registered type of
     * its key when one exists, else a type made from the id. The subclass's flags (set through the builder) are not seen by vanilla code.
     */
    public static Holder<DamageType> holderFor(String msgId) {
        ResourceKey<DamageType> key = keyFor(msgId);
        Holder<DamageType> h = resolve(key);
        return h != null ? h : Holder.direct(new DamageType(msgId, DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, 0.1F));
    }

    @Nullable
    private static LegacyDamageSource1192 legacy(DamageSource s) {
        return s instanceof LegacyDamageSource1192 l ? l : null;
    }

    public static DamageSource bypassArmor(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassArmor() : ChangedDamage1192.add(s, ChangedDamage1192.ARMOR);
    }

    public static DamageSource damageHelmet(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.damageHelmet() : ChangedDamage1192.add(s, ChangedDamage1192.HELMET);
    }

    public static DamageSource bypassInvul(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassInvul() : ChangedDamage1192.add(s, ChangedDamage1192.INVULNERABILITY);
    }

    public static DamageSource bypassMagic(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassMagic() : ChangedDamage1192.add(s, ChangedDamage1192.MAGIC_TOO);
    }

    public static DamageSource bypassEnchantments(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.bypassEnchantments() : ChangedDamage1192.add(s, ChangedDamage1192.ENCHANTMENTS);
    }

    public static DamageSource setIsFire(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setIsFire() : ChangedDamage1192.add(s, ChangedDamage1192.FIRE);
    }

    public static DamageSource setProjectile(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setProjectile() : ChangedDamage1192.add(s, ChangedDamage1192.PROJECTILE);
    }

    public static DamageSource setExplosion(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setExplosion() : ChangedDamage1192.add(s, ChangedDamage1192.EXPLOSION);
    }

    public static DamageSource setNoAggro(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setNoAggro() : ChangedDamage1192.add(s, ChangedDamage1192.NO_AGGRO);
    }

    public static DamageSource setScalesWithDifficulty(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setScalesWithDifficulty() : ChangedDamage1192.add(s, ChangedDamage1192.DIFFICULTY);
    }

    public static DamageSource setMagic(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setMagic() : ChangedDamage1192.add(s, ChangedDamage1192.MAGIC);
    }

    public static DamageSource setIsFall(DamageSource s) {
        LegacyDamageSource1192 l = legacy(s);
        return l != null ? l.setIsFall() : ChangedDamage1192.add(s, ChangedDamage1192.FALL);
    }

    // ------------------------------------------------------------------ the old getters (tags of the source's type)

    public static boolean isProjectile(DamageSource s) {
        return s.is(DamageTypeTags.IS_PROJECTILE);
    }

    public static boolean isExplosion(DamageSource s) {
        return s.is(DamageTypeTags.IS_EXPLOSION);
    }

    public static boolean isBypassArmor(DamageSource s) {
        return s.is(DamageTypeTags.BYPASSES_ARMOR);
    }

    public static boolean isDamageHelmet(DamageSource s) {
        return s.is(DamageTypeTags.DAMAGES_HELMET);
    }

    public static boolean isBypassInvul(DamageSource s) {
        return s.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    public static boolean isBypassMagic(DamageSource s) {
        return s.is(DamageTypeTags.BYPASSES_EFFECTS);
    }

    public static boolean isBypassEnchantments(DamageSource s) {
        return s.is(DamageTypeTags.BYPASSES_ENCHANTMENTS);
    }

    public static boolean isFire(DamageSource s) {
        return s.is(DamageTypeTags.IS_FIRE);
    }

    public static boolean isNoAggro(DamageSource s) {
        return s.is(DamageTypeTags.NO_ANGER);
    }

    public static boolean isMagic(DamageSource s) {
        return s.is(DamageTypeTags.WITCH_RESISTANT_TO);
    }

    public static boolean isFall(DamageSource s) {
        return s.is(DamageTypeTags.IS_FALL);
    }

    /** {@code source.msgId} (a public field in 1.19.2). */
    public static String msgId(DamageSource s) {
        return s.getMsgId();
    }

    // ------------------------------------------------------------------ the constants (DamageSource.FALL...)

    private static final Map<String, LegacyDamageSource1192> CONSTANTS = new ConcurrentHashMap<>();

    private static LegacyDamageSource1192 constant(String msgId, String flags) {
        return CONSTANTS.computeIfAbsent(msgId, id -> vanilla(id, null, null, flags));
    }

    /** A source bound to a vanilla type, carrying the flags 1.19.2 gave it ({@code a}rmor, {@code i}nvulnerability, {@code m}agic bypass, ...). */
    static LegacyDamageSource1192 vanilla(String msgId, @Nullable Entity direct, @Nullable Entity causing, String flags) {
        ResourceKey<DamageType> key = VANILLA_IDS.getOrDefault(msgId, DamageTypes.GENERIC);
        LegacyDamageSource1192 s = direct == null && causing == null ? new LegacyDamageSource1192(msgId, key, null, null, true)
                : direct == causing ? new LegacyEntityDamageSource1192(msgId, key, direct, causing, true)
                : new LegacyIndirectEntityDamageSource1192(msgId, key, direct, causing, true);
        applyFlags(s, flags);
        return s;
    }

    /** Flag letters: a bypass armor, h damage helmet, i bypass invulnerability, m bypass magic, e bypass enchantments, f fire, p projectile, x explosion, d scales with difficulty, g magic, l fall. */
    static void applyFlags(LegacyDamageSource1192 s, String flags) {
        for (char ch : flags.toCharArray()) {
            switch (ch) {
                case 'a' -> {
                    s.bypassArmor = true;
                    s.exhaustion = 0.0F;
                }
                case 'h' -> s.damageHelmet = true;
                case 'i' -> s.bypassInvul = true;
                case 'm' -> {
                    s.bypassMagic = true;
                    s.exhaustion = 0.0F;
                }
                case 'e' -> s.bypassEnchantments = true;
                case 'f' -> s.isFireSource = true;
                case 'p' -> s.isProjectile = true;
                case 'x' -> s.isExplosion = true;
                case 'd' -> s.scalesWithDifficulty = true;
                case 'g' -> s.isMagic = true;
                case 'l' -> s.isFall = true;
                default -> throw new IllegalArgumentException("flag " + ch);
            }
        }
    }

    public static DamageSource IN_FIRE() { return constant("inFire", "af"); }
    public static DamageSource LIGHTNING_BOLT() { return constant("lightningBolt", ""); }
    public static DamageSource ON_FIRE() { return constant("onFire", "af"); }
    public static DamageSource LAVA() { return constant("lava", "f"); }
    public static DamageSource HOT_FLOOR() { return constant("hotFloor", "f"); }
    public static DamageSource IN_WALL() { return constant("inWall", "a"); }
    public static DamageSource CRAMMING() { return constant("cramming", "a"); }
    public static DamageSource DROWN() { return constant("drown", "a"); }
    public static DamageSource STARVE() { return constant("starve", "am"); }
    public static DamageSource CACTUS() { return constant("cactus", ""); }
    /** 1.15's constant (a factory with the rocket since 1.16). */
    public static DamageSource FIREWORKS() { return constant("fireworks", "x"); }
    public static DamageSource FALL() { return constant("fall", "al"); }
    public static DamageSource FLY_INTO_WALL() { return constant("flyIntoWall", "a"); }
    public static DamageSource OUT_OF_WORLD() { return constant("outOfWorld", "ai"); }
    public static DamageSource GENERIC() { return constant("generic", "a"); }
    public static DamageSource MAGIC() { return constant("magic", "ag"); }
    public static DamageSource WITHER() { return constant("wither", "a"); }
    public static DamageSource ANVIL() { return constant("anvil", "h"); }
    public static DamageSource FALLING_BLOCK() { return constant("fallingBlock", "h"); }
    public static DamageSource DRAGON_BREATH() { return constant("dragonBreath", "a"); }
    public static DamageSource DRY_OUT() { return constant("dryout", ""); }
    public static DamageSource SWEET_BERRY_BUSH() { return constant("sweetBerryBush", ""); }
    public static DamageSource FREEZE() { return constant("freeze", "a"); }
    public static DamageSource FALLING_STALACTITE() { return constant("fallingStalactite", "h"); }
    public static DamageSource STALAGMITE() { return constant("stalagmite", "al"); }

    // ------------------------------------------------------------------ the factories (1.19.2's own flags and message ids)

    public static DamageSource sting(LivingEntity e) { return vanilla("sting", e, e, ""); }
    public static DamageSource mobAttack(LivingEntity e) { return vanilla("mob", e, e, ""); }
    public static DamageSource indirectMobAttack(Entity direct, @Nullable LivingEntity owner) { return vanilla("mob", direct, owner, ""); }
    public static DamageSource playerAttack(Player p) { return vanilla("player", p, p, ""); }
    public static DamageSource arrow(AbstractArrow arrow, @Nullable Entity owner) { return vanilla("arrow", arrow, owner, "p"); }
    public static DamageSource trident(Entity trident, @Nullable Entity owner) { return vanilla("trident", trident, owner, "p"); }
    public static DamageSource fireworks(FireworkRocketEntity rocket, @Nullable Entity owner) { return vanilla("fireworks", rocket, owner, "x"); }
    public static DamageSource witherSkull(WitherSkull skull, Entity owner) { return vanilla("witherSkull", skull, owner, "p"); }
    public static DamageSource thrown(Entity thrown, @Nullable Entity owner) { return vanilla("thrown", thrown, owner, "p"); }
    public static DamageSource indirectMagic(Entity direct, @Nullable Entity owner) { return vanilla("indirectMagic", direct, owner, "ag"); }
    public static DamageSource sonicBoom(Entity e) { return vanilla("sonic_boom", e, e, "aeg"); }
    public static DamageSource badRespawnPointExplosion() { return vanilla("badRespawnPoint", null, null, "dx"); }

    /** 1.19.2: {@code onFire} without an owner, else {@code fireball}; both fire and projectile. */
    public static DamageSource fireball(Fireball fireball, @Nullable Entity owner) {
        return fireball((AbstractHurtingProjectile) fireball, owner);
    }

    /** The same for any hurting projectile (1.14 and 1.15 took one). */
    public static DamageSource fireball(AbstractHurtingProjectile fireball, @Nullable Entity owner) {
        if (owner == null) {
            LegacyDamageSource1192 s = new LegacyIndirectEntityDamageSource1192("onFire", DamageTypes.UNATTRIBUTED_FIREBALL, fireball, fireball, true);
            applyFlags(s, "fp");
            return s;
        }
        return vanilla("fireball", fireball, owner, "fp");
    }

    /** 1.19.2: thorns are magic and marked as thorns. */
    public static DamageSource thorns(Entity e) {
        LegacyEntityDamageSource1192 s = (LegacyEntityDamageSource1192) vanilla("thorns", e, e, "g");
        s.setThorns();
        return s;
    }

    public static DamageSource explosion(@Nullable Explosion explosion) {
        return explosion(explosion != null ? explosion.getIndirectSourceEntity() : null);
    }

    public static DamageSource explosion(@Nullable LivingEntity e) {
        return e != null ? vanilla("explosion.player", e, e, "dx") : vanilla("explosion", null, null, "dx");
    }

    static {
        // holders of the closed world's damage types
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            cache = null;
        });
    }
}
