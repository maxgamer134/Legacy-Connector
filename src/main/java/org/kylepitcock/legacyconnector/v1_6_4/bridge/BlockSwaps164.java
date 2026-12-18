package org.kylepitcock.legacyconnector.v1_6_4.bridge;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.VanillaReplacement;

/**
 * Block replacements of the numeric-id versions (1.2.5 to 1.6.4). A mod replaced a block by clearing its id ({@code Block.blocksList[id] = null})
 * and constructing its own block on that id (Timber's logs, ChiselRetro's carvable stone), or, rarely, by storing a block object into
 * {@code blocksList}. The id table sees both ({@code Ids.claimBlock}, {@code Ids.reconcileBlocks}) and reports them here; the replacement then takes the
 * replaced block's place the way a 1.7.10 registry swap does ({@link VanillaReplacement#adopt}): a vanilla block's identity (name, id, world reads), or
 * the hosts of another mod's block, which run the replacement from then on.
 *
 * <p>The swap is recorded while the replacement is still in its constructor (the id claim is its {@code super(id)} call), so it is carried out when the
 * mod registers the replacement ({@link #adoptOnRegister}, which then registers no modern block of its own), or after postInit ({@link #flush}) for a
 * replacement that is never registered. Never called with the id table's or the block bridge's lock held.
 */
public final class BlockSwaps164 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks");
    /** Replacement to the block whose id it took, until the swap is carried out. */
    private static final Map<Block, Block> PENDING = new IdentityHashMap<>();
    /** Replacements whose swap is done: their registration registers nothing more. */
    private static final Map<Block, Block> DONE = new IdentityHashMap<>();

    private BlockSwaps164() {}

    /** {@code replacement} took the id of {@code original} (called from the id table, under its lock: only records). */
    public static synchronized void replaced(Block original, Block replacement) {
        if (original == replacement || DONE.containsKey(replacement)) return;
        // a chain (A replaced by B, B by C before B was adopted): C takes A's place
        Block first = PENDING.remove(original);
        PENDING.put(replacement, first != null ? first : original);
    }

    /** The block {@code replacement} is waiting to take the place of, or null. */
    public static synchronized Block pendingOriginal(Block replacement) {
        return PENDING.get(replacement);
    }

    /**
     * From the block bridge's registration, before it registers anything: true when {@code block} took another block's place, which it now holds (the
     * swap is carried out here if it was pending), so no modern block of its own is registered.
     */
    public static boolean adoptOnRegister(Block block) {
        Block original;
        synchronized (BlockSwaps164.class) {
            if (DONE.containsKey(block)) return true;
            original = PENDING.get(block);
        }
        return original != null && adopt(block, original);
    }

    /** After postInit: blocks stored into {@code blocksList} directly, then every swap not carried out at registration. Returns how many were. */
    public static int flush() {
        legacyconnector.v1_6_4.net.minecraft.util.Ids.inEachSpace(legacyconnector.v1_6_4.net.minecraft.util.Ids::reconcileBlocks);
        List<Map.Entry<Block, Block>> pending;
        synchronized (BlockSwaps164.class) {
            pending = new ArrayList<>(PENDING.entrySet());
        }
        int n = 0;
        for (var e : pending) if (adopt(e.getKey(), e.getValue())) n++;
        return n;
    }

    private static boolean adopt(Block replacement, Block original) {
        boolean vanilla = original.mcc$vanilla != null;
        if (vanilla) {
            if (replacement.mcc$vanilla != null) return false;
            VanillaReplacement.adopt(replacement, original);
            LOG.info("Block replaced: {} now stands for vanilla {} (id {})", replacement.getClass().getName(), original.mcc$vanilla.legacyName(),
                    original.mcc$vanilla.legacyId());
        } else if (original.mcc$modern == null || !org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge.adoptModBlock(replacement, original)) {
            // the replaced block never became a modern block (it was cleared before its mod registered it): the replacement registers as its own
            synchronized (BlockSwaps164.class) {
                PENDING.remove(replacement);
            }
            return false;
        }
        synchronized (BlockSwaps164.class) {
            PENDING.remove(replacement);
            DONE.put(replacement, original);
        }
        return true;
    }
}
