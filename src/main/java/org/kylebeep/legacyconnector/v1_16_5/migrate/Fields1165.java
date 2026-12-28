package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.random.Weight;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;

/**
 * Instance fields of 1.16 classes that 1.21.1 still has under another type or holds elsewhere; a 1.16 mod's reads and writes reach them through
 * {@code $get$}/{@code $set$} rows of forward/1.16.5/mc-calls.tsv, which also match through a mod's subclass. Without them the linker's soft link
 * answered the default value (0, null) and dropped writes.
 */
public final class Fields1165 {
    /** A reflective field: a VarHandle cannot write a final field, reflection can (an instance field of a plain class). */
    private static final java.lang.reflect.Field WEIGHT;
    private static final VarHandle OFFSET;

    static {
        try {
            WEIGHT = WeightedEntry.IntrusiveBase.class.getDeclaredField("weight");
            WEIGHT.setAccessible(true);
            OFFSET = MethodHandles.privateLookupIn(FoliagePlacer.class, MethodHandles.lookup()).findVarHandle(FoliagePlacer.class, "offset", IntProvider.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private Fields1165() {}

    /** 1.16 {@code WeightedRandom.Item.weight} (an {@code EnchantmentData}'s weight; Quark's enchantment matrix reads and lowers it). */
    public static int weight(WeightedEntry.IntrusiveBase entry) {
        return entry.getWeight().asInt();
    }

    /** A 1.16 write of {@code WeightedRandom.Item.weight}: the entry's weight becomes that value (final since 1.17, set as 1.16 did). */
    public static void setWeight(WeightedEntry.IntrusiveBase entry, int weight) {
        try {
            WEIGHT.set(entry, Weight.of(Math.max(0, weight)));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("cannot write the weight of " + entry, e);
        }
    }

    /**
     * 1.16 {@code FoliagePlacer.offset} as a mod reads it ({@code FeatureSpread}, {@code UniformInt} after the renames; an {@code IntProvider} since
     * 1.17): the placer's own provider when it is uniform (every 1.16 placer's was), else a uniform range over the same values.
     */
    public static UniformInt foliageOffset(FoliagePlacer placer) {
        IntProvider offset = (IntProvider) OFFSET.get(placer);
        if (offset == null || offset instanceof UniformInt) return (UniformInt) offset;
        return UniformInt.of(offset.minInclusive(), offset.maxInclusive());
    }

    /**
     * 1.16 {@code ToolItem.blocks}: the blocks the tool is fast on. A digger built from a 1.16 block set answers that set itself (the mod's object,
     * {@link Harvest1165#diggerBlocks}); another answers the blocks its tool rules name (a copy: 1.21.1 holds them as tags).
     */
    public static Set<Block> diggerBlocks(DiggerItem item) {
        Set<Block> own = Harvest1165.legacyBlockSet(item);
        if (own != null) return own;
        Set<Block> blocks = new LinkedHashSet<>();
        Tool tool = item.components().get(DataComponents.TOOL);
        if (tool != null) for (Tool.Rule rule : tool.rules()) for (Holder<Block> b : rule.blocks()) blocks.add(b.value());
        return blocks;
    }
}
