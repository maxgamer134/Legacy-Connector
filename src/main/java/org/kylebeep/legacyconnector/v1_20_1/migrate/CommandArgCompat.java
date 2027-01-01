package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.commands.arguments.ComponentArgument;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.data.registries.VanillaRegistries;

/** Command argument factories whose 1.20.1 signature lost or gained a parameter (call rows in mc-calls.tsv). */
public final class CommandArgCompat {
    private static volatile CommandBuildContext lookup;

    private CommandArgCompat() {}

    /** {@code SlotArgument.SLOTS} up to 1.20.4: 1.21.1's single slots without the ones it added. The armour of a horse has another number now. */
    private static final class Slots {
        private static final java.util.Map<String, Integer> OLD = new java.util.HashMap<>();

        static {
            net.minecraft.world.inventory.SlotRanges.singleSlotNames()
                    .filter(name -> !name.equals("contents") && !name.startsWith("player.") && !name.equals("armor.body"))
                    .forEach(name -> OLD.put(name, number(name)));
            OLD.put("horse.armor", number("armor.body"));
        }

        private static int number(String name) {
            return net.minecraft.world.inventory.SlotRanges.nameToIds(name).slots().getInt(0);
        }
    }

    public static java.util.Map<String, Integer> slots(net.minecraft.commands.arguments.SlotArgument type) {
        return Slots.OLD;
    }

    /** 1.20.1 {@code ComponentArgument.textComponent()}; 1.21.1 needs a registry lookup to parse components. */
    public static ComponentArgument textComponent() {
        CommandBuildContext l = lookup;
        if (l == null) lookup = l = CommandBuildContext.simple(VanillaRegistries.createLookup(), net.minecraft.world.flag.FeatureFlags.VANILLA_SET);
        return ComponentArgument.textComponent(l);
    }
}
