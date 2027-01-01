package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;

/**
 * Base values of a player's attributes that a mod of 1.20.1 or older set.
 *
 * <p>Up to 1.20.1 the player who came back from a death or from the End was a new one with the attributes of a new player. 1.21.1 copies the base values over,
 * so what an old mod set (full knockback resistance while a shield is up, a wider reach) stayed for good when the player died before the mod took it back, and
 * a mod that adds its bonus again after each death added it to the last one. A value an old mod set is marked and is not carried over; the mark is saved with
 * the player. Anybody else who sets the value (the game, a command, a 1.21.1 mod) takes the mark away, and the value is carried over as in 1.21.1. Modifiers are
 * not copied in any of the versions.</p>
 */
public final class ModBaseValues {
    private ModBaseValues() {}

    /** On {@link AttributeInstance}. */
    public interface Mark {
        /** The base value before an old mod first changed it; null when the value is not an old mod's. */
        Double legacyconnector$beforeOldMod();

        void legacyconnector$beforeOldMod(Double base);
    }

    private static final String TAG = "legacyconnector:old_mod_base_values";

    /** {@code AttributeInstance.setBaseValue(double)} in an old mod. */
    public static void set(AttributeInstance instance, double value) {
        Double before = before(instance);
        if (before == null) before = instance.getBaseValue();
        instance.setBaseValue(value);
        mark(instance, before);
    }

    private static Double before(AttributeInstance instance) {
        return instance instanceof Mark mark ? mark.legacyconnector$beforeOldMod() : null;
    }

    private static void mark(AttributeInstance instance, Double before) {
        if (instance instanceof Mark mark) mark.legacyconnector$beforeOldMod(before);
    }

    /** All attributes an entity has an instance of. */
    private static Iterable<AttributeInstance> all(AttributeMap map) {
        return new ArrayList<>(((Instances) map).legacyconnector$instances());
    }

    /** On {@link AttributeMap}: the instances made so far. */
    public interface Instances {
        java.util.Collection<AttributeInstance> legacyconnector$instances();
    }

    /** {@code game} copies the base values of a player who is gone into those of the new one; of marked ones it gets
     * the value from before the old mod, unless an old mod has given the new player one already. */
    public static void carryOver(AttributeMap fresh, AttributeMap gone, Runnable game) {
        carryOver(fresh, all(gone), game);
    }

    static void carryOver(AttributeMap fresh, Iterable<AttributeInstance> gone, Runnable game) {
        record Kept(AttributeInstance instance, double base, Double before) {}
        List<Kept> kept = new ArrayList<>();
        for (AttributeInstance old : gone) {
            AttributeInstance now = before(old) != null ? fresh.getInstance(old.getAttribute()) : null;
            if (now != null) kept.add(before(now) != null ? new Kept(now, now.getBaseValue(), before(now)) : new Kept(now, before(old), null));
        }
        game.run();
        for (Kept k : kept) {
            k.instance.setBaseValue(k.base);
            mark(k.instance, k.before);
        }
    }

    public static void save(AttributeMap attributes, CompoundTag player) {
        save(all(attributes), player);
    }

    static void save(Iterable<AttributeInstance> attributes, CompoundTag player) {
        CompoundTag values = new CompoundTag();
        for (AttributeInstance a : attributes) {
            if (before(a) != null) a.getAttribute().unwrapKey().ifPresent(key -> values.putDouble(key.location().toString(), before(a)));
        }
        if (!values.isEmpty()) player.put(TAG, values);
    }

    /** After the attributes themselves were read. */
    public static void load(AttributeMap attributes, CompoundTag player) {
        CompoundTag values = player.getCompound(TAG);
        for (String key : values.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            var attribute = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
            AttributeInstance instance = attribute == null ? null : attributes.getInstance(attribute);
            if (instance != null) mark(instance, values.getDouble(key));
        }
    }
}
