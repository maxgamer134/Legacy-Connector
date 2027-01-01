package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.player.Player;

/**
 * What a legacy mod's mob had from the code of its game class and 1.21.1 keeps in the attributes of the game's own mob: the step height the constructors set, the falls
 * of a horse and a fox ({@code calculateFallDamage}), and a jump of 0.42 whatever the {@code JUMP_STRENGTH} says, which was a horse's jump under its rider only. A mod
 * names its attributes itself, so its horse climbed no block and fell like a cow. Read from the game's classes of 1.14.4 to 1.20.1.
 */
public final class OldAttributes1201 {
    /** {@code horse.jump_strength}'s default up to 1.20.1; {@code generic.jump_strength} starts at 0.42. */
    static final double HORSE_JUMP = 0.7D;

    private OldAttributes1201() {}

    /** The defaults made for the mobs of a class, by those of their entity type. */
    private static final Map<AttributeSupplier, Map<Class<?>, AttributeSupplier>> DEFAULTS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * The defaults {@code LivingEntity}'s constructor makes the mob's attributes with. Not an instance changed afterwards: that would be saved with every mob, and
     * Apothic Attributes of 1.20.1 refuses a change before the constructor's end. A mod's own constructor may still set another step height.
     */
    public static AttributeSupplier defaults(LivingEntity entity, AttributeSupplier type) {
        return type == null ? null : defaults(entity, type, OldBody1201.version(entity));
    }

    static AttributeSupplier defaults(LivingEntity entity, AttributeSupplier type, String version) {
        if (type == null || version == null) return type;
        return DEFAULTS.computeIfAbsent(type, t -> new ConcurrentHashMap<>()).computeIfAbsent(entity.getClass(), c -> made(entity, type));
    }

    private static AttributeSupplier made(LivingEntity entity, AttributeSupplier type) {
        Map<Holder<Attribute>, Double> values = new LinkedHashMap<>();
        base(values, type, Attributes.STEP_HEIGHT, step(entity));
        if (entity instanceof AbstractHorse) { // ceil((distance * 0.5 - 3) * multiplier)
            base(values, type, Attributes.SAFE_FALL_DISTANCE, 6.0D);
            base(values, type, Attributes.FALL_DAMAGE_MULTIPLIER, 0.5D);
        } else if (entity instanceof Fox) { // ceil((distance - 5) * multiplier)
            base(values, type, Attributes.SAFE_FALL_DISTANCE, 5.0D);
        }
        if (values.isEmpty()) return type;
        AttributeSupplier.Builder out = new AttributeSupplier.Builder(type);
        values.forEach(out::add);
        return out.build();
    }

    private static void base(Map<Holder<Attribute>, Double> values, AttributeSupplier type, Holder<Attribute> attribute, double value) {
        if (type.hasAttribute(attribute) && type.getBaseValue(attribute) != value) values.put(attribute, value);
    }

    static double step(LivingEntity entity) {
        if (entity instanceof ArmorStand) return 0.0D;
        if (entity instanceof Camel) return 1.5D;
        if (entity instanceof AbstractHorse || entity instanceof IronGolem || entity instanceof Turtle || entity instanceof Drowned || entity instanceof EnderMan
                || entity instanceof Ravager || entity instanceof Axolotl || entity instanceof Frog) return 1.0D;
        return 0.6D; // the attribute's own default, to the digit: 0.6F is another number, and each kind of mob would be given defaults of its own for it
    }

    /** Up to 1.19.2 a mount climbed no higher because a player rode it. */
    public static float ridden(LivingEntity mount, float step) {
        if (!(mount.getControllingPassenger() instanceof Player)) return step;
        String version = OldBody1201.version(mount);
        return version == null || DamageRules1201.minor(version) >= 20 ? step : (float) mount.getAttributeValue(Attributes.STEP_HEIGHT);
    }

    /**
     * {@code getJumpPower()} of a legacy mob: 0.42 where 1.21.1 has the base of the attribute (what other mods add to that still counts). The camel's leap reads this
     * method in 1.21.1 and read the attribute before, so a camel keeps it.
     */
    public static float jump(LivingEntity entity, float power, float blockFactor) {
        return jump(entity, OldBody1201.version(entity), power, blockFactor);
    }

    static float jump(LivingEntity entity, String version, float power, float blockFactor) {
        if (version == null || entity instanceof Camel) return power;
        return power + (0.42F - (float) entity.getAttributeBaseValue(Attributes.JUMP_STRENGTH)) * blockFactor;
    }
}
