package org.kylebeep.legacyconnector.compat.curios;

import com.google.common.collect.MapMaker;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;

/**
 * The worn baubles of a dying player that Curios would have dropped and that went back into their slots, by Baubles' slot number: Baubles dropped them
 * in its own handler of the old death event, so a mod that is asked before it finds them worn. Free of Curios' classes.
 */
final class WaitingBaubles {
    private static final class Death {
        final Map<ItemStack, Integer> worn = new IdentityHashMap<>();
        final Set<Integer> slots = new TreeSet<>();
    }

    /** By the player object, which is another one after the respawn. */
    private final Map<Object, Death> deaths = new MapMaker().weakKeys().makeMap();

    /** Curios is about to drop what the player wears: {@code worn} are the old mods' baubles, the stacks the slots hold. */
    void dies(Object wearer, Map<Integer, ItemStack> worn) {
        Death death = new Death();
        worn.forEach((slot, stack) -> death.worn.put(stack, slot));
        deaths.put(wearer, death);
    }

    /** What Curios drops: the baubles in it that {@code putBack} gets into their slots again are taken out. */
    <T> void dropped(Object wearer, Collection<T> drops, Function<T, ItemStack> stackOf, BiPredicate<Integer, ItemStack> putBack) {
        Death death = deaths.get(wearer);
        if (death == null) return;
        drops.removeIf(drop -> {
            ItemStack stack = stackOf.apply(drop);
            Integer slot = death.worn.get(stack);
            if (slot == null || !putBack.test(slot, stack)) return false;
            death.slots.add(slot);
            return true;
        });
        death.worn.clear();
    }

    /** The slots Baubles' own handler has to empty now, each death's once; null for a player whose baubles Curios was not asked about. */
    Set<Integer> take(Object wearer) {
        Death death = deaths.get(wearer);
        if (death == null) return null;
        Set<Integer> slots = new TreeSet<>(death.slots);
        death.slots.clear();
        return slots;
    }
}
