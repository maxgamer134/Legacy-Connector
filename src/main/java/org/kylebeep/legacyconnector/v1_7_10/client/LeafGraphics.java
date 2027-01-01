package org.kylebeep.legacyconnector.v1_7_10.client;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockLeavesBase;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;

/**
 * The graphics level of legacy leaves. Up to 1.7.10 the game asked {@code getIcon} every time it drew a block, and told only its own leaves the level
 * ({@code RenderGlobal.loadRenderers}); a mod passed it on to its leaves from a tick handler, which runs long after the block models are baked here.
 * So leaves whose icons follow the flag are drawn per place ({@link VanillaBlockRenderers#forBlock}), and their models (items, particles) are made
 * with the player's level.
 */
public final class LeafGraphics {
    private static Boolean told;

    private LeafGraphics() {}

    /**
     * Whether a mod block's leaf icons differ between the two levels. The flags are left as they were. The game's own leaves are told the level as well
     * while it is asked: a mod's leaves may keep no flag and ask {@code Blocks.leaves.isOpaqueCube()} instead. Called only while block models are made.
     */
    static boolean dependsOnGraphics(Block block) {
        if (!(block instanceof BlockLeavesBase leaves) || block.mcc$vanilla != null) return false;
        List<BlockLeavesBase> all = gameLeaves();
        all.add(leaves);
        List<Runnable> back = new ArrayList<>();
        for (BlockLeavesBase one : all) back.add(flags(one));
        try {
            for (int meta = 0; meta < 16; meta++) {
                try {
                    for (BlockLeavesBase one : all) one.mcc$tellGraphics(true);
                    IIcon fancy = block.getIcon(0, meta);
                    for (BlockLeavesBase one : all) one.mcc$tellGraphics(false);
                    if (block.getIcon(0, meta) != fancy) return true;
                } catch (RuntimeException | LinkageError e) {
                    // a metadata the block has no icon for
                }
            }
            return false;
        } finally {
            back.reversed().forEach(Runnable::run); // two blocks may share a static flag: the first note of it is the right one
        }
    }

    /**
     * Notes the fields of these leaves; run the result to put them back. Telling the old level again would not do: leaves that nobody told
     * stand on neither level (cut out, not opaque), and a mod's own {@code setGraphicsLevel} may keep a flag of its own.
     */
    static Runnable flags(BlockLeavesBase leaves) {
        List<Runnable> back = new ArrayList<>();
        for (Class<?> c = leaves.getClass(); c != Block.class && c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isFinal(field.getModifiers())) continue;
                try {
                    field.setAccessible(true);
                    Object was = field.get(leaves);
                    back.add(() -> {
                        try {
                            field.set(leaves, was);
                        } catch (IllegalAccessException e) {
                            throw new IllegalStateException(e); // it was readable a moment ago
                        }
                    });
                } catch (IllegalAccessException | RuntimeException e) {
                    // a field out of reach stays as the mod's method leaves it
                }
            }
        }
        return () -> back.forEach(Runnable::run);
    }

    private static boolean fancy() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null || mc.options == null || mc.options.graphicsMode().get() != net.minecraft.client.GraphicsStatus.FAST;
    }

    /** The game's own two leaves are told the player's level, which mods copy to theirs; again when the player changes it. */
    public static void tellGameLeaves(boolean always) {
        boolean now = fancy();
        if (!always && told != null && told == now) return;
        told = now;
        for (BlockLeavesBase leaves : gameLeaves()) leaves.mcc$tellGraphics(now);
    }

    /** What stands in the places of the game's own leaves. */
    private static List<BlockLeavesBase> gameLeaves() {
        List<BlockLeavesBase> out = new ArrayList<>();
        for (Block slot : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.vanillaSlots()) {
            if (slot instanceof BlockLeavesBase leaves) out.add(leaves);
        }
        return out;
    }

    /** Gives the leaves that follow the level the player's while their models are made; run the result to put the flags back. */
    public static Runnable asDrawn(Iterable<Block> blocks) {
        boolean now = fancy();
        List<Runnable> back = new ArrayList<>();
        for (Block block : blocks) {
            try {
                if (!dependsOnGraphics(block)) continue;
                BlockLeavesBase leaves = (BlockLeavesBase) block;
                back.add(flags(leaves));
                leaves.mcc$tellGraphics(now);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Leaves").warn("The graphics level could not be given to {}: {}", block, e.toString());
            }
        }
        return () -> back.reversed().forEach(Runnable::run); // two blocks may share a static flag: the first note of it is the right one
    }
}
