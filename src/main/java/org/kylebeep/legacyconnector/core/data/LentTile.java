package org.kylebeep.legacyconnector.core.data;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;

/** The data of a mod's tile entity that one of the game's own holds while the mod is not there. */
public final class LentTile {
    /**
     * What the game's tile entities count or find out by themselves, as 1.7.10 and 1.12.2 save it: a hopper counts on with nothing in it, a beacon looks at
     * its pyramid, a comparator at its neighbour. None of it can be taken out.
     */
    private static final Set<String> CLOCKS = Set.of("TransferCooldown", "BurnTime", "CookTime", "CookTimeTotal", "BrewTime", "Levels", "Delay", "OutputSignal", "Age",
            "SuccessCount", "LastOutput", "LastExecution", "powered", "conditionMet");

    private LentTile() {}

    /** Whether the tile entity, saved as {@code now}, still has all it took over ({@code lent}) and nothing else, wherever it stands. */
    public static boolean untouched(CompoundTag now, CompoundTag lent) {
        return !lent.isEmpty() && held(now).equals(held(lent));
    }

    private static CompoundTag held(CompoundTag saved) {
        CompoundTag out = saved.copy();
        CLOCKS.forEach(out::remove);
        for (String at : new String[] {"x", "y", "z"}) out.remove(at);
        return out;
    }
}
