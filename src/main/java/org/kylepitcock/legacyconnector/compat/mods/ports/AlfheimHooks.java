package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BuildHeight;

/** MOD-SPECIFIC: runtime side of the Alfheim fixes ({@code loader/.../compat/ports/AlfheimFixes}). */
public final class AlfheimHooks {
    private AlfheimHooks() {}

    /** ItemElvenResource.onItemUse: the kudzu seed is used up only by a real player's planting (a deployer's fake player planted nothing). */
    public static int kudzuSeedUse(boolean truePlayer) {
        return truePlayer ? -1 : 0;
    }

    /** BlockRainbowGrass.fertilize: the Bifrost double plant needs a free (replaceable) block above, like every vanilla double plant. */
    public static boolean doublePlantFits(Block plant, World world, int x, int y, int z) {
        if (plant == null || world == null || !plant.canPlaceBlockAt(world, x, y, z)) return false;
        if (y + 1 > BuildHeight.lastY(world)) return false;
        return world.getBlock(x, y + 1, z).isReplaceable(world, x, y + 1, z);
    }

    /** AModNatural.generateMana: {@code ticks % (delay * slowdown)}; 1.7.10 wrote {@code ticks % delay * slowdown}, so the 10x slower rate never applied. */
    public static int everyNth(int ticks, int delay, int slowdown) {
        int period = Math.max(1, delay * slowdown);
        return ticks % period;
    }

    /** GodAttributesHooks.breakOtherBlock: the Sif ring (its stack, or null) counts only while Ragnarok does not block Sif. */
    public static Object unlessBlocked(Object sifRing, boolean blocked) {
        return blocked ? null : sifRing;
    }

    private static final StackWalker STACK = StackWalker.getInstance();

    /**
     * canExportManaToItem of the aura rings (Botania's, made a mana item by ItemAuraRingExtender, and Alfheim's): they hold endless mana
     * (getMana 1 or 10, addMana does nothing), so 1.7.10's {@code ManaItemHandler.requestMana*}, which asks only this (isNoExport is just for
     * the HUD), paid tools from them for free. A request now gets nothing; dispatching the ring's mana into mana items stays as it was.
     */
    public static boolean auraRingExports(Object ring, Object ringStack, Object other) {
        return STACK.walk(frames -> frames.limit(8).noneMatch(f -> f.getMethodName().startsWith("requestMana")));
    }
}
