package org.kylebeep.legacyconnector.v1_20_1;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.effects.EnchantmentAttributeEffect;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityAi1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyProtectionEnchantment;
import org.slf4j.LoggerFactory;

/**
 * Enchantment getters of 1.14.4 to 1.20.1 that mods' mixins change and 1.21.1 no longer asks: {@code EnchantmentHelper.getMobLooting},
 * {@code getSweepingDamageRatio}, {@code getDepthStrider} and {@code getSneakingSpeedBonus} ({@code LegacyQueryMethodsMixin} puts them back with the modern game's own answer) and
 * {@code ProtectionEnchantment.getExplosionKnockbackAfterDampener} (on its stand-in). Each is asked where 1.20.1 asked it, only when a translated mixin
 * hooks it, and what the hooks make of the modern value is used.
 *
 * <p>{@code getEnchantmentLevel(enchantment, entity)} and {@code getRandomItemWith} too (mods add worn items of their own slots): 1.21.1 has attributes, loot
 * functions and data effects in their place. A level only the hooks give moves the attribute by what the enchantment's own data says a level adds. Not
 * covered: frost walker's protection from hot blocks and the soul speed particles for such a level, and the arrows of mobs.
 */
public final class EnchantmentQueries1201 {
    private static final String HELPER = "net/minecraft/world/item/enchantment/EnchantmentHelper";
    private static final String PROTECTION = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyProtectionEnchantment";
    private static final String LEGACY = "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyEnchantment;";
    /** 1.20.1's sneaking speed without Swift Sneak, the attribute's base value. */
    private static final float SNEAKING = 0.3F;

    private EnchantmentQueries1201() {}

    /** Asked after the classes are loaded, which is when their mixins are recorded. */
    private static final class Hooked {
        static {
            try {
                Class.forName(EnchantmentHelper.class.getName(), true, EnchantmentQueries1201.class.getClassLoader());
                Class.forName(LegacyProtectionEnchantment.class.getName(), true, EnchantmentQueries1201.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }

        static final boolean LOOTING = LegacyHookTargets.hooksAny(HELPER, Set.of("getMobLooting"));
        static final boolean SWEEPING = LegacyHookTargets.hooksAny(HELPER, Set.of("getSweepingDamageRatio"));
        static final boolean SNEAKING = LegacyHookTargets.hooksAny(HELPER, Set.of("getSneakingSpeedBonus"));
        static final boolean LEVEL = LegacyHookTargets.hooked(HELPER, "getEnchantmentLevel", "(" + LEGACY + "Lnet/minecraft/world/entity/LivingEntity;)I");
        static final boolean RANDOM_ITEM = LegacyHookTargets.hooked(HELPER, "getRandomItemWith",
                "(" + LEGACY + "Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)Ljava/util/Map$Entry;");
        static final boolean DEPTH = LegacyHookTargets.hooksAny(HELPER, Set.of("getDepthStrider"));
        static final boolean BLAST = LegacyHookTargets.hooksAny(PROTECTION, Set.of("getExplosionKnockbackAfterDampener"));
    }

    /** The modern looting level while the put-back getter is asked: its answer without hooks, and the sign that it is being asked. */
    private static final ThreadLocal<Integer> LOOTING_LEVEL = new ThreadLocal<>();

    /** The looting level of an entity, in loot tables. */
    public static int looting(Holder<Enchantment> enchantment, LivingEntity entity, int level) {
        // a handler that asks for the level itself gets the plain one
        if (!enchantment.is(Enchantments.LOOTING) || !Hooked.LOOTING || LOOTING_LEVEL.get() != null) return level;
        LOOTING_LEVEL.set(level);
        try {
            return Math.max(0, ask("getMobLooting", entity, level).intValue());
        } finally {
            LOOTING_LEVEL.remove();
        }
    }

    /** For the put-back {@code getMobLooting}: the level it answers without hooks. */
    public static int plainLooting(LivingEntity entity) {
        Integer asked = LOOTING_LEVEL.get();
        return asked != null ? asked : EntityAi1165.mobLooting(entity);
    }

    /** The share of a hit a sweep deals. */
    public static double sweeping(LivingEntity player, double ratio) {
        return Hooked.SWEEPING ? changed(ratio, (float) ratio, ask("getSweepingDamageRatio", player, (float) ratio).floatValue()) : ratio;
    }

    /** The sneaking speed of the local player; 1.20.1 kept it between nothing and full speed. */
    public static double sneaking(LivingEntity player, double speed) {
        if (!Hooked.SNEAKING) return speed;
        float plain = (float) speed - SNEAKING;
        return Math.max(0.0, Math.min(1.0, changed(speed, plain, ask("getSneakingSpeedBonus", player, plain).floatValue())));
    }

    /** For the put-back {@code getSneakingSpeedBonus}: with the level the hooks give, as the old getter asked it. */
    public static float plainSneaking(LivingEntity entity) {
        return entity.getAttributes().hasAttribute(Attributes.SNEAKING_SPEED) ? (float) attribute(entity, Attributes.SNEAKING_SPEED, entity.getAttributeValue(Attributes.SNEAKING_SPEED)) - SNEAKING : 0.0F;
    }

    /** How far water is from slowing the entity (0 to 1); 1.20.1 asked for the Depth Strider level and counted up to 3. */
    public static double waterMovement(LivingEntity entity, double efficiency) {
        if (!Hooked.DEPTH) return efficiency;
        int plain = org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat.getDepthStrider(entity);
        return waterMovement(efficiency, plain, ask("getDepthStrider", entity, plain).intValue());
    }

    static double waterMovement(double efficiency, int plain, int hooked) {
        if (hooked == plain) return efficiency;
        return Math.max(0.0, Math.min(1.0, efficiency + (Math.min(hooked, 3) - Math.min(plain, 3)) / 3.0));
    }

    /** The modern value with the difference between what the getter answers and what it answers without hooks. */
    static double changed(double modern, float plain, float hooked) {
        return hooked == plain ? modern : modern + hooked - plain;
    }

    /** The explosion knockback resistance of an entity the blast pushes by {@code factor}. */
    public static double blastResistance(LivingEntity entity, double factor, double resistance) {
        if (!(factor > 0.0) || !Hooked.BLAST) return resistance;
        double left = LegacyProtectionEnchantment.getExplosionKnockbackAfterDampener(entity, factor);
        return resistance(resistance, factor, LegacyProtectionEnchantment.plainKnockback(entity, factor), left);
    }

    /** The game multiplies the push by (1 - resistance): the resistance that leaves {@code left} of {@code factor}, when the hooks changed {@code plain}. */
    static double resistance(double modern, double factor, double plain, double left) {
        return left == plain ? modern : 1.0 - left / factor;
    }

    private static final Map<String, Method> METHODS = new ConcurrentHashMap<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private static Number ask(String getter, LivingEntity entity, Number plain) {
        if (FAILED.contains(getter)) return plain;
        try {
            Method m = METHODS.get(getter);
            if (m == null) {
                m = EnchantmentHelper.class.getDeclaredMethod(getter, LivingEntity.class);
                m.setAccessible(true);
                METHODS.put(getter, m);
            }
            return (Number) m.invoke(null, entity);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (FAILED.add(getter)) LoggerFactory.getLogger("LegacyConnector").warn("EnchantmentHelper.{} of 1.20.1 failed (reported once)", getter, e);
            return plain;
        }
    }

    /** The vanilla enchantments 1.20.1 asked an entity's level of, by the attribute that carries them now. */
    private static final class Asked {
        static final Map<Holder<Attribute>, ResourceKey<Enchantment>> BY_ATTRIBUTE = Map.of(
                Attributes.OXYGEN_BONUS, Enchantments.RESPIRATION,
                Attributes.WATER_MOVEMENT_EFFICIENCY, Enchantments.DEPTH_STRIDER,
                Attributes.MINING_EFFICIENCY, Enchantments.EFFICIENCY,
                Attributes.SUBMERGED_MINING_SPEED, Enchantments.AQUA_AFFINITY,
                Attributes.SWEEPING_DAMAGE_RATIO, Enchantments.SWEEPING_EDGE,
                Attributes.SNEAKING_SPEED, Enchantments.SWIFT_SNEAK,
                Attributes.BURNING_TIME, Enchantments.FIRE_PROTECTION,
                Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, Enchantments.BLAST_PROTECTION);
    }

    private static final ThreadLocal<Boolean> ASKING_LEVEL = ThreadLocal.withInitial(() -> false);

    /** The levels without and with the mods' hooks, or null when nothing hooks the getter, it is being asked, or the hooks change nothing. */
    private static int[] levels(Holder<Enchantment> enchantment, LivingEntity entity) {
        if (!Hooked.LEVEL || ASKING_LEVEL.get() || FAILED.contains("getEnchantmentLevel")) return null;
        ASKING_LEVEL.set(true);
        try {
            LegacyEnchantment view = LegacyEnchantment.of(enchantment);
            int plain = 0;
            for (ItemStack stack : view.getSlotItems(entity).values()) plain = Math.max(plain, HolderCompat.stackEnchantmentLevel(stack, view));
            Method m = METHODS.computeIfAbsent("getEnchantmentLevel", k -> declared(k, LegacyEnchantment.class, LivingEntity.class));
            int hooked = (int) m.invoke(null, view, entity);
            return hooked == plain ? null : new int[] {plain, hooked};
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (FAILED.add("getEnchantmentLevel")) LoggerFactory.getLogger("LegacyConnector").warn("EnchantmentHelper.getEnchantmentLevel of 1.20.1 failed (reported once)", e);
            return null;
        } finally {
            ASKING_LEVEL.set(false);
        }
    }

    private static Method declared(String name, Class<?>... args) {
        try {
            Method m = EnchantmentHelper.class.getDeclaredMethod(name, args);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Holder<Enchantment> holder(LivingEntity entity, ResourceKey<Enchantment> key) {
        return entity.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key).orElse(null);
    }

    /** An entity's level of an enchantment, for what still asks it (loot, mods' calls). */
    public static int level(Holder<Enchantment> enchantment, LivingEntity entity, int level) {
        int[] l = levels(enchantment, entity);
        return l == null ? level : Math.max(0, level + l[1] - l[0]);
    }

    /** The hooked level where hooks change it, else 0 (nothing to do beyond the game's own effect). */
    public static int changedLevel(ResourceKey<Enchantment> key, LivingEntity entity) {
        if (!Hooked.LEVEL) return 0;
        Holder<Enchantment> h = holder(entity, key);
        int[] l = h == null ? null : levels(h, entity);
        return l == null ? 0 : l[1];
    }

    /** The value of an attribute an enchantment raises, for the level the hooks give: the enchantment's own data says what a level adds. */
    public static double attribute(LivingEntity entity, Holder<Attribute> attribute, double value) {
        if (!Hooked.LEVEL) return value;
        ResourceKey<Enchantment> key = Asked.BY_ATTRIBUTE.get(attribute);
        Holder<Enchantment> h = key == null ? null : holder(entity, key);
        int[] l = h == null ? null : levels(h, entity);
        if (l == null) return value;
        for (EnchantmentAttributeEffect effect : h.value().getEffects(EnchantmentEffectComponents.ATTRIBUTES)) {
            if (!effect.attribute().equals(attribute)) continue;
            double plain = l[0] <= 0 ? 0.0 : effect.amount().calculate(l[0]);
            double hooked = l[1] <= 0 ? 0.0 : effect.amount().calculate(l[1]);
            value = moved(value, effect.operation(), added(entity, attribute), plain, hooked);
        }
        return attribute.value().sanitizeValue(value);
    }

    /** What the game multiplies with an {@code add_multiplied_base} modifier: the base and the added modifiers. */
    private static double added(LivingEntity entity, Holder<Attribute> attribute) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) return entity.getAttributeBaseValue(attribute);
        double sum = instance.getBaseValue();
        for (AttributeModifier m : instance.getModifiers()) if (m.operation() == AttributeModifier.Operation.ADD_VALUE) sum += m.amount();
        return sum;
    }

    /** {@code value} with one modifier's amount {@code plain} replaced by {@code hooked}. */
    static double moved(double value, AttributeModifier.Operation operation, double base, double plain, double hooked) {
        return switch (operation) {
            case ADD_VALUE -> value + hooked - plain;
            case ADD_MULTIPLIED_BASE -> value + base * (hooked - plain);
            case ADD_MULTIPLIED_TOTAL -> plain == -1.0 ? value : value * (1.0 + hooked) / (1.0 + plain);
        };
    }

    /** One per level, as in the enchantment's data ({@code minecraft:knockback}: base 1, 1 per level) and in 1.20.1. */
    public static float knockback(LivingEntity attacker, float knockback) {
        if (!Hooked.LEVEL) return knockback;
        Holder<Enchantment> h = holder(attacker, Enchantments.KNOCKBACK);
        int[] l = h == null ? null : levels(h, attacker);
        return l == null ? knockback : Math.max(0.0F, knockback + l[1] - l[0]);
    }

    /** Frost walker and soul speed, which 1.20.1 ran for the entity's level at each new block: run for a level only the hooks give, stopped when it is gone. */
    public static void changedBlock(ServerLevel level, LivingEntity entity) {
        if (!Hooked.LEVEL) return;
        for (ResourceKey<Enchantment> key : List.of(Enchantments.FROST_WALKER, Enchantments.SOUL_SPEED)) {
            Holder<Enchantment> h = holder(entity, key);
            if (h == null) continue;
            Enchantment e = h.value();
            LegacyEnchantment view = LegacyEnchantment.of(h);
            boolean own = view.getSlotItems(entity).values().stream().anyMatch(s -> HolderCompat.stackEnchantmentLevel(s, view) > 0);
            if (own) continue; // the game ran it; locationLevel raised the level
            // 1.20.1 used the boots' slot whatever carried the level (tryAddSoulSpeed damages the FEET item)
            EnchantedItemInUse boots = new EnchantedItemInUse(entity.getItemBySlot(EquipmentSlot.FEET), EquipmentSlot.FEET, entity);
            int[] l = levels(h, entity);
            if (l != null && l[1] > 0) e.runLocationChangedEffects(level, l[1], boots, entity);
            else if (entity.activeLocationDependentEnchantments().containsKey(e)) e.stopLocationBasedEffects(1, boots, entity);
        }
    }

    /** The level the game's own run of a location effect uses. */
    public static int locationLevel(Enchantment enchantment, LivingEntity entity, int level) {
        if (!Hooked.LEVEL) return level;
        for (ResourceKey<Enchantment> key : List.of(Enchantments.FROST_WALKER, Enchantments.SOUL_SPEED)) {
            Holder<Enchantment> h = holder(entity, key);
            if (h == null || h.value() != enchantment) continue;
            int[] l = levels(h, entity);
            return l == null ? level : Math.max(level, l[1]);
        }
        return level;
    }

    /** The item with an enchantment as the hooked getter picks it; {@code null} when nothing hooks it (the caller's own way then). */
    @SuppressWarnings({"unchecked", "OptionalAssignedToNull"})
    public static Optional<Map.Entry<EquipmentSlot, ItemStack>> randomItem(LegacyEnchantment enchantment, LivingEntity entity, Predicate<ItemStack> filter) {
        if (!Hooked.RANDOM_ITEM || FAILED.contains("getRandomItemWith")) return null;
        try {
            Method m = METHODS.computeIfAbsent("getRandomItemWith", k -> declared(k, LegacyEnchantment.class, LivingEntity.class, Predicate.class));
            return Optional.ofNullable((Map.Entry<EquipmentSlot, ItemStack>) m.invoke(null, enchantment, entity, filter));
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (FAILED.add("getRandomItemWith")) LoggerFactory.getLogger("LegacyConnector").warn("EnchantmentHelper.getRandomItemWith of 1.20.1 failed (reported once)", e);
            return null;
        }
    }

    @SuppressWarnings("OptionalAssignedToNull")
    public static Optional<EnchantedItemInUse> mending(LivingEntity entity, Predicate<ItemStack> filter) {
        Holder<Enchantment> h = Hooked.RANDOM_ITEM ? holder(entity, Enchantments.MENDING) : null;
        var entry = h == null ? null : randomItem(LegacyEnchantment.of(h), entity, filter);
        return entry == null ? null : entry.map(e -> new EnchantedItemInUse(e.getValue(), e.getKey(), entity));
    }
}
