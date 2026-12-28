package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * 1.18.2's {@code AbstractHorse.generateRandomMaxHealth()}, {@code generateRandomJumpStrength()} and {@code generateRandomSpeed()}: instance methods on the
 * horse's own random, which 1.19 gave a {@code RandomSource} argument and 1.20.5 made static over a supplier. Mod entities that extend a horse call them
 * to roll their stats (Pixelmon 9's base entity); the rolls are 1.18.2's, which 1.19 to 1.20.1 kept with the random as an argument.
 */
public final class Horses1182 {
    private Horses1182() {
    }

    public static float generateRandomMaxHealth(AbstractHorse horse) {
        return generateRandomMaxHealth(horse, horse.getRandom());
    }

    public static double generateRandomJumpStrength(AbstractHorse horse) {
        return generateRandomJumpStrength(horse, horse.getRandom());
    }

    public static double generateRandomSpeed(AbstractHorse horse) {
        return generateRandomSpeed(horse, horse.getRandom());
    }

    /**
     * {@code super.randomizeAttributes()} of a horse up to 1.18.2 (1.19 passes the random; forward/1.18.2/mc-bridges.tsv has 1.21.1 call the mod's own
     * override): the rolls of the game class the mod's horse extends, through the mod's own roll methods. An {@code AbstractHorse} rolls nothing.
     */
    public static void randomizeAttributes(AbstractHorse horse) {
        boolean all = horse instanceof net.minecraft.world.entity.animal.equine.Horse;
        if (all || horse instanceof net.minecraft.world.entity.animal.equine.AbstractChestedHorse) {
            roll(horse, Attributes.MAX_HEALTH, ownRoll(horse, "generateRandomMaxHealth", float.class, () -> generateRandomMaxHealth(horse)));
        }
        if (all) roll(horse, Attributes.MOVEMENT_SPEED, ownRoll(horse, "generateRandomSpeed", double.class, () -> generateRandomSpeed(horse)));
        if (all || horse instanceof net.minecraft.world.entity.animal.equine.SkeletonHorse || horse instanceof net.minecraft.world.entity.animal.equine.ZombieHorse) {
            roll(horse, Attributes.JUMP_STRENGTH, ownRoll(horse, "generateRandomJumpStrength", double.class, () -> generateRandomJumpStrength(horse)));
        }
    }

    private static void roll(AbstractHorse horse, Holder<Attribute> attribute, double value) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance instance = horse.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /** 1.19-1.20.1's {@code generateRandomMaxHealth(RandomSource)} (forward/1.20.1/mc-calls.tsv): the same roll on the random given. */
    public static float generateRandomMaxHealth(AbstractHorse horse, RandomSource r) {
        return 15.0F + r.nextInt(8) + r.nextInt(9);
    }

    public static double generateRandomJumpStrength(AbstractHorse horse, RandomSource r) {
        return 0.4F + r.nextDouble() * 0.2 + r.nextDouble() * 0.2 + r.nextDouble() * 0.2;
    }

    public static double generateRandomSpeed(AbstractHorse horse, RandomSource r) {
        return (0.45F + r.nextDouble() * 0.3 + r.nextDouble() * 0.3 + r.nextDouble() * 0.3) * 0.25;
    }

    /**
     * {@code parent.setOffspringAttributes(mate, foal)} up to 1.19.2: each of the foal's health, jump strength and speed is the mean of both parents' and a
     * fresh roll of the parent, so a mod's horse that rolls its own stats passes them on. 1.19.4 spreads the parents' mean within the bounds of the game's
     * horses instead and asks no roll.
     */
    public static void setOffspringAttributes(AbstractHorse parent, AgeableMob mate, AbstractHorse foal) {
        inherit(parent, mate, foal, Attributes.MAX_HEALTH, ownRoll(parent, "generateRandomMaxHealth", float.class, () -> generateRandomMaxHealth(parent)));
        inherit(parent, mate, foal, Attributes.JUMP_STRENGTH, ownRoll(parent, "generateRandomJumpStrength", double.class, () -> generateRandomJumpStrength(parent)));
        inherit(parent, mate, foal, Attributes.MOVEMENT_SPEED, ownRoll(parent, "generateRandomSpeed", double.class, () -> generateRandomSpeed(parent)));
    }

    private static void inherit(AbstractHorse parent, AgeableMob mate, AbstractHorse foal, Holder<Attribute> attribute, double roll) {
        foal.getAttribute(attribute).setBaseValue(mean(parent.getAttributeBaseValue(attribute), mate.getAttributeBaseValue(attribute), roll));
    }

    static double mean(double parent, double mate, double roll) {
        return (parent + mate + roll) / 3.0;
    }

    /** The roll of the mod class's own method, else the game's old one. */
    private static double ownRoll(AbstractHorse horse, String name, Class<?> returns, java.util.function.DoubleSupplier game) {
        java.lang.invoke.MethodHandle own = ownRollMethod(horse.getClass(), name, returns);
        if (own == null) return game.getAsDouble();
        Object roll = own.type().parameterCount() == 2 ? OwnMethods1201.invoke(own, horse, horse.getRandom()) : OwnMethods1201.invoke(own, horse);
        return ((Number) roll).doubleValue();
    }

    /** A mod horse class's own roll method (1.19: takes a random; 1.18.2: no argument), or null. */
    static java.lang.invoke.MethodHandle ownRollMethod(Class<?> horse, String name, Class<?> returns) {
        OwnMethods1201.Own own = OwnMethods1201.nearest(horse, OwnMethods1201::belowTheGame, name, returns, RandomSource.class);
        if (own == null) own = OwnMethods1201.nearest(horse, OwnMethods1201::belowTheGame, name, returns);
        return own == null ? null : own.handle();
    }
}
