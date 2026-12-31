package org.kylebeep.legacyconnector.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * The drops of a block an explosion takes. Up to 1.12 these passed Forge's HarvestDropsEvent like any other; NeoForge posts
 * BlockDropsEvent for a broken block but nothing on the explosion path, so {@code ExplosionHarvestMixin} hands the list to here.
 */
public final class ExplosionDrops {
    /** The drops as they should be; the list given when a listener changes nothing. */
    @FunctionalInterface
    public interface Listener {
        List<ItemStack> harvest(Level level, BlockPos pos, BlockState state, List<ItemStack> drops);
    }

    /**
     * Whether an explosion told the block it was broken ({@code spawnAfterBreak}: the experience of ores, the silverfish of infested blocks) in the version
     * its mod was written for. 1.19.2 did, as the game does now; 1.14 to 1.18.2 only dropped the items. The class of the block tells the version, for a plain block of
     * the game's the mod that registered it.
     */
    public static boolean breaksBlock(BlockState state) {
        var block = state.getBlock();
        String version = LegacyCallers.writtenFor(block.getClass());
        if (version.isEmpty()) {
            String namespace = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace();
            if (namespace.equals("minecraft")) return true;
            version = LegacyCallers.registeredBy(namespace);
        }
        return breaksBlock(version);
    }

    /** {@link #breaksBlock(BlockState)} for a version such as "1.16.5"; the empty string is a block of the game or of a native mod. */
    static boolean breaksBlock(String version) {
        for (String old : new String[] {"1.14", "1.15", "1.16", "1.17", "1.18"}) if (version.equals(old) || version.startsWith(old + ".")) return false;
        return true;
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private ExplosionDrops() {}

    public static void add(Listener listener) {
        LISTENERS.add(listener);
    }

    public static List<ItemStack> through(Level level, BlockPos pos, BlockState state, List<ItemStack> drops) {
        for (Listener listener : LISTENERS) drops = listener.harvest(level, pos, state, drops);
        return drops;
    }
}
