package org.kylebeep.legacyconnector.core;

import com.mojang.serialization.Dynamic;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyFluidTag;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.slf4j.LoggerFactory;

/**
 * Item stacks of a world made by Forge 1.13 to 1.20.4. Forge wrote what mods keep in a stack's capabilities under {@code ForgeCaps}, beside the stack's
 * {@code tag}; the game's upgrade leaves the key there, where 1.21.1 reads nothing, so a backpack was empty and an item's energy gone.
 */
public final class OldForgeStacks {
    private static final String KEY = "ForgeCaps", COMPONENTS = "components", CAPS = "legacyconnector:forge_caps";

    private static volatile boolean active;

    private OldForgeStacks() {}

    /** Called when mods of those versions are hosted: nothing else reads such data. */
    public static void enable() {
        active = true;
    }

    static boolean active() {
        return active;
    }

    /**
     * A stack as the game's upgrade has just written it ({@code id}, {@code count}, {@code components}): its capability data becomes the component the layer
     * keeps it in ({@code CompatComponents.FORGE_CAPS}). In a world of 1.12.2 or older the data is that version's mods', whose format is another one.
     */
    public static Dynamic<?> upgraded(Dynamic<?> stack) {
        if (!active || OriginalIds.current() != null) return stack;
        Dynamic<?> caps = stack.get(KEY).result().orElse(null);
        if (caps == null || caps.getMapValues().result().map(Map::isEmpty).orElse(true)) return stack;
        Dynamic<?> components = stack.get(COMPONENTS).orElseEmptyMap();
        if (components.get(CAPS).result().isEmpty()) components = components.set(CAPS, caps);
        return stack.remove(KEY).set(COMPONENTS, components);
    }

    /**
     * An entry with {@code Count}, which the present game passes over, as the version that wrote it reads it; an empty slot as none. That is what Forge 1.13 to
     * 1.20.4 saved into a mod's data ({@code id}, {@code Count}, {@code tag}), where no upgrade of the game reaches it, and what the layer writes for a mod:
     * today's keys may stand beside the old ones, and then the old ones win where a mod changed them. Null for every other entry and for an item nobody has:
     * those are the present game's to read.
     */
    public static Optional<ItemStack> read(Tag entry, HolderLookup.Provider registries) {
        if (!(entry instanceof CompoundTag saved) || !saved.contains("Count", Tag.TAG_ANY_NUMERIC)) return null;
        // beside today's count only what the layer wrote is old: a present mod may keep a number of its own under that name
        if (saved.contains("count") && !saved.contains("Count", Tag.TAG_BYTE) && !saved.contains(ItemStackNbt.WRITTEN)) return null;
        boolean older = saved.contains("Damage");
        if (!older && (!active || !saved.contains("id", Tag.TAG_STRING))) return null;
        MigrateContext.remember(registries);
        ItemStack stack = older ? older(saved) : forge(saved);
        if (stack == null) return null;
        if (!stack.isEmpty()) return Optional.of(stack);
        return saved.getInt("Count") > 0 ? null : Optional.empty();
    }

    /** One of 1.12.2 or older: the layer's own by their marks, any other only where such mods are hosted. */
    private static ItemStack older(CompoundTag saved) {
        ItemStack marked = OldStackTags.foreign(saved, "");
        if (marked != null) return marked;
        boolean plain = saved.contains("id", Tag.TAG_STRING) && !saved.contains("count") && !saved.contains(COMPONENTS) && !OldPlayerTags.given(saved);
        return plain && LegacyMods.hasFamily("1.12.2") ? OldStackTags.of1122(saved) : null;
    }

    private static ItemStack forge(CompoundTag saved) {
        // a codec writes the number as an integer: more than a byte holds must not turn into another number
        int large = saved.contains("count") || saved.contains("Count", Tag.TAG_BYTE) ? 0 : saved.getInt("Count");
        if (large > Byte.MAX_VALUE) {
            saved = saved.copy();
            saved.putByte("Count", (byte) 1);
        }
        ItemStack stack;
        try {
            stack = ItemStackNbt.of(saved);
        } catch (RuntimeException unreadable) {
            stack = withRawTag(saved, unreadable);
        }
        if (large > Byte.MAX_VALUE && !stack.isEmpty()) stack.setCount(large);
        return stack;
    }

    /** A stack whose tag could not be translated keeps its number and the tag as it was saved: as one plain item it would be written back for good. */
    private static ItemStack withRawTag(CompoundTag saved, RuntimeException why) {
        LoggerFactory.getLogger("LegacyConnector").error("The tag of a saved {} could not be read; it is kept as it is", saved.getString("id"), why);
        CompoundTag bare = saved.copy();
        bare.remove("tag");
        ItemStack stack = ItemStackNbt.of(bare);
        if (!stack.isEmpty()) stack.set(DataComponents.CUSTOM_DATA, CustomData.of(saved.getCompound("tag")));
        return stack;
    }

    /** A fluid Forge saved, or null for any other entry. */
    public static Optional<FluidStack> readFluid(Tag entry, HolderLookup.Provider registries) {
        if (!active || !(entry instanceof CompoundTag c) || !c.contains("FluidName", Tag.TAG_STRING)) return null;
        FluidStack fluid = LegacyFluidTag.read(c, registries);
        return fluid.isEmpty() ? Optional.empty() : Optional.of(fluid);
    }

    /** A list of offers ({@code Recipes}) with the old stacks in it as the present game's codec reads them, which passes by the readers above. */
    public static CompoundTag offers(CompoundTag saved, HolderLookup.Provider registries) {
        CompoundTag out = saved.copy();
        for (Tag t : out.getList("Recipes", Tag.TAG_COMPOUND)) {
            CompoundTag offer = (CompoundTag) t;
            for (String key : new String[] {"buy", "buyB", "sell"}) {
                Optional<ItemStack> stack = read(offer.get(key), registries);
                if (stack == null) continue;
                if (stack.isPresent()) offer.put(key, stack.get().save(registries));
                else if (key.equals("buyB")) offer.remove(key); // no second price was written as none of air
            }
        }
        return out;
    }
}
