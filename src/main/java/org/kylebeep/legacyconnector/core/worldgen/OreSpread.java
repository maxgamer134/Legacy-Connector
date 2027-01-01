package org.kylebeep.legacyconnector.core.worldgen;

/**
 * Where a legacy ore vein of a shifted-mode generator lands (see {@code deepLayer.spread}). A generator runs several times per chunk with
 * the same random sequence: once at its own heights (pass 0, the normal pass) and once per extra shift (the deep passes: legacy y=0 at the
 * world bottom, and at evenly spaced heights between it and 0). Each ore VEIN is kept by exactly one pass, whole:
 * <ul>
 * <li>a vein whose first block is at or above legacy y=64 (above sea level) stays at its own height (pass 0);</li>
 * <li>a vein that starts below it goes to one of the passes by a hash of where it starts. With the passes {@link #step()} blocks apart (up to
 * 64) the shifted copies of an ore's height range overlap into one continuous band from (range bottom - 64) to the range top, so no height
 * is left without ore, also for ores whose own range starts above y=0.</li>
 * </ul>
 * The game's own vein generator says where a vein starts ({@link #vein}), and the call of a mod's own {@code WorldGenerator} does ({@link VeinCalls}). For
 * any other code a vein is the run of ore writes that stay within {@link #REACH} blocks of its first write (the generator writes a vein in one go); which
 * write is the first depends on what stands there.
 * A vein whose own height lies above the ground there ({@link Ground}: over a valley, in the water of an ocean) is nobody's: the old game put it into air or
 * water, where no stone was, and a deeper pass would find some (Thermal Foundation's copper, y 40-75, was more than five times as common under oceans).
 * Bedrock-floor ores are not spread: they always land on the real floor (the pass at the world bottom).
 */
public final class OreSpread {
    /** Legacy sea level: a vein starting at or above it is not moved. */
    public static final int PIVOT = 64;
    /** Writes within this many blocks (each axis) of a vein's first write belong to the same vein (WorldGenMinable's largest veins are 2 x 16/8 wide). */
    public static final int REACH = 10;
    /** The height a legacy world had below sea level: the largest shift. */
    public static final int FLOOR = 64;

    /** What a generator's own column looks like at the mod's own heights; every pass gets the same answer. */
    @FunctionalInterface
    public interface Ground {
        /** One above the topmost solid block of the terrain before anything was generated on it; {@code Integer.MAX_VALUE} when it cannot be told. */
        int above(int x, int z);
    }

    /** The game's vein generator puts the middle of a vein this far from the start it is given. */
    private static final int MIDDLE = 8;

    /** An addon's own choice of the pass of a vein ({@code LegacyOreVeins}). */
    @FunctionalInterface
    public interface Rule {
        int choose(int y, int choices, double roll);
    }

    /** {@code null}: every pass has the same chance. */
    private static volatile Rule rule;
    private static volatile boolean ruleFailed;

    public static void rule(Rule chosen) {
        ruleFailed = false;
        rule = chosen;
    }

    private OreSpread() {}

    private static final ThreadLocal<int[]> ANCHOR = new ThreadLocal<>();
    private static volatile int enabled = -1;
    private static volatile int copies = -1;

    /** Set while a generator runs on this thread whose ores move as one piece ({@code deepLayer.unspreadMods}). */
    private static final ThreadLocal<Boolean> UNSPREAD = new ThreadLocal<>();

    /**
     * Runs a generator with the pure shift of its ores (all at legacy y - 64, from the one pass at the world bottom) when {@code unspread}, else as
     * {@code deepLayer.spread} says. The normal pass and the deep pass of a generator must be told the same.
     */
    public static void running(boolean unspread, Runnable generator) {
        Boolean before = UNSPREAD.get();
        if (unspread) UNSPREAD.set(true);
        else UNSPREAD.remove();
        try {
            generator.run();
        } finally {
            if (before == null) UNSPREAD.remove();
            else UNSPREAD.set(before);
        }
    }

    /** {@code deepLayer.spread} (on): off keeps the pure shift of every ore (all ores at legacy y - 64). */
    public static boolean enabled() {
        if (UNSPREAD.get() != null) return false;
        int e = enabled;
        if (e < 0) enabled = e = org.kylebeep.legacyconnector.core.LegacyConfig.deepSpread() ? 1 : 0;
        return e == 1;
    }

    /** {@code deepLayer.spreadSteps}: the number of heights a vein can land at (the normal pass plus this many - 1 deep passes). */
    public static int copies() {
        int c = copies;
        if (c < 0) copies = c = Math.max(2, Math.min(9, org.kylebeep.legacyconnector.core.LegacyConfig.deepSpreadSteps()));
        return c;
    }

    /** The distance between two neighbouring shifts. */
    public static int step() {
        return stepFor(copies());
    }

    public static int stepFor(int copies) {
        return Math.max(1, Math.round(FLOOR / (float) (copies - 1)));
    }

    /** How many deep passes a generator gets in a dimension whose bottom is {@code min} (0: none, the Nether and the End). */
    public static int deepPasses(int min) {
        return deepPasses(min, enabled() ? copies() : 2);
    }

    public static int deepPasses(int min, int copies) {
        if (min >= 0) return 0;
        int step = stepFor(copies), n = 0;
        for (int k = 0; k < copies - 1 && min + k * step < 0; k++) n++;
        return n;
    }

    /** How many deep passes the data of a generator holds (one per shift; a pass whose bottom is at or above y=0 does nothing). */
    public static int featureCount(boolean unspread) {
        return enabled() && !unspread ? copies() - 1 : 1;
    }

    /** The modern y where legacy y=0 is during the deep pass number {@code k} (0 = at the bottom of the world). */
    public static int bottomOfPass(int min, int k) {
        return min + k * step();
    }

    /**
     * The index of a pass: 0 = the normal pass (the mod's own heights), {@code deepPasses} = the pass with legacy y=0 at the world bottom.
     *
     * @param shift modern y of legacy y=0 in the pass (0 for the normal pass)
     */
    public static int passIndex(int shift, int min, int deepPasses) {
        return passIndex(shift, min, deepPasses, step());
    }

    public static int passIndex(int shift, int min, int deepPasses, int step) {
        if (shift == 0 || deepPasses <= 0) return 0;
        int k = Math.round((shift - min) / (float) step);
        return Math.max(1, Math.min(deepPasses, deepPasses - k));
    }

    /**
     * The pass that keeps the vein this ore write (legacy coordinates) belongs to; 0 = stays at its legacy height. Never throws.
     */
    public static int veinPass(int x, int y, int z, int deepPasses) {
        return veinPass(x, y, z, deepPasses, null);
    }

    /** The same where the ground is known: a vein that starts above it stays at its own height, where the old game had nothing to put it into. */
    public static int veinPass(int x, int y, int z, int deepPasses, Ground ground) {
        if (deepPasses <= 0) return 0;
        if (!enabled()) return deepPasses; // the pure shift moves the whole column, whatever stands there
        int[] a = ANCHOR.get();
        if (a == null) ANCHOR.set(a = new int[5]);
        else if (a[3] == 2) return a[4] >= 0 ? a[4] : (a[4] = choose(a[0], a[1], a[2], MIDDLE, deepPasses, ground));
        int[] call = VeinCalls.of(x, y, z);
        if (call != null) {
            if (call[3] < 0) call[3] = choose(call[0], call[1], call[2], MIDDLE, deepPasses, ground);
            a[0] = x;
            a[1] = y;
            a[2] = z;
            a[3] = 1;
            return a[4] = call[3];
        }
        if (a[3] == 1 && Math.abs(x - a[0]) <= REACH && Math.abs(y - a[1]) <= REACH && Math.abs(z - a[2]) <= REACH) return a[4];
        a[0] = x;
        a[1] = y;
        a[2] = z;
        a[3] = 1;
        return a[4] = choose(x, y, z, 0, deepPasses, ground);
    }

    /** What each vein was judged by (only for a look into a test game). */
    public static final java.util.concurrent.ConcurrentHashMap<String, String> LOOK = new java.util.concurrent.ConcurrentHashMap<>();

    private static int choose(int x, int y, int z, int middle, int deepPasses, Ground ground) {
        int top = ground == null ? Integer.MAX_VALUE : ground.above(x + middle, z + middle);
        int pass = y >= top ? 0 : decide(x, y, z, deepPasses);
        if (middle != 0) LOOK.put(x + " " + y + " " + z, top + "/" + pass);
        return pass;
    }

    /**
     * Makes one vein that starts at the given legacy position: every ore written meanwhile belongs to it. The first ore that is written is no such
     * position: the passes read the ground at different heights, and where one finds coal or dripstone in the place of the first block, the vein
     * began at another block for it and was kept by two passes or by none; two worlds of one seed got it at different heights for the same reason.
     */
    public static <T> T vein(int x, int y, int z, java.util.function.Supplier<T> make) {
        int[] before = ANCHOR.get();
        ANCHOR.set(new int[] {x, y, z, 2, -1});
        try {
            return make.get();
        } finally {
            if (before == null) ANCHOR.remove();
            else ANCHOR.set(before);
        }
    }

    /** The first ore of a vein that is written without {@link #vein}, for {@link #startY} alone: {@link #ANCHOR} also keeps a pass. */
    private static final ThreadLocal<int[]> FIRST = new ThreadLocal<>();

    /** The legacy height the vein of this ore write starts at: its own start inside {@link #vein}, else that of the first ore written near it. */
    public static int startY(int x, int y, int z) {
        int[] a = ANCHOR.get();
        if (a != null && a[3] == 2) return a[1];
        int[] call = VeinCalls.of(x, y, z);
        if (call != null) return call[1];
        int[] first = FIRST.get();
        if (first == null || Math.abs(x - first[0]) > REACH || Math.abs(y - first[1]) > REACH || Math.abs(z - first[2]) > REACH) FIRST.set(first = new int[] {x, y, z});
        return first[1];
    }

    /**
     * Whether the split mode refuses an ore in the running pass. Both passes place legacy heights 0 to 63, and a cell belongs to one of them; the normal pass
     * alone has everything above. The deep pass goes on above modern 0, into the cells the normal pass leaves it there, only with a vein that starts in its own
     * layer: one that starts higher stands at its own height already and would come a second time.
     *
     * @param top    how high above modern 0 the deep layer's own heights begin, in legacy blocks (64 with a world bottom of -64)
     * @param toDeep whether the cell is the deep pass's
     */
    public static boolean refuseSplit(boolean deep, int legacyY, int modernY, int startY, int top, boolean toDeep) {
        if (deep) return !toDeep || modernY >= 0 && startY >= top;
        return toDeep && legacyY >= 0 && legacyY <= 63;
    }

    /** The choice for a vein starting at the given legacy position (deterministic: all passes agree). */
    public static int decide(int x, int y, int z, int deepPasses) {
        if (y >= PIVOT || deepPasses <= 0) return 0;
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        int even = Integer.remainderUnsigned(h, deepPasses + 1);
        Rule own = rule;
        return own == null ? even : ask(own, y, deepPasses + 1, h, even);
    }

    private static int ask(Rule own, int y, int choices, int h, int even) {
        try {
            int pass = own.choose(y, choices, Integer.toUnsignedLong(h) / (double) (1L << 32));
            if (pass >= 0 && pass < choices) return pass;
        } catch (RuntimeException e) {
            if (!ruleFailed) org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").warn("An addon's rule for the depth of ore veins failed; veins it fails for are spread evenly", e);
            ruleFailed = true;
        }
        return even;
    }

    /**
     * Whether a write is refused by the ore partition. Pass 0 keeps everything but the ores of the other passes, a deep pass keeps only the
     * ore writes of the veins that belong to it; the bedrock floor is the bottom pass's alone.
     *
     * @param pass       the index of the running pass (see {@link #passIndex})
     * @param bottomPass whether the running pass is the one at the world bottom
     * @param vein       the pass the write's vein belongs to (see {@link #veinPass}); only read for ore writes
     */
    public static boolean refuse(boolean ore, boolean bedrockOre, int pass, boolean bottomPass, int vein) {
        if (bedrockOre) return !bottomPass;
        if (!ore) return pass != 0;
        return pass != vein;
    }

    /** Whether a write puts one ore in the place of another: a generator's own form of an ore it finds in the rock it lays, or a mod's ore for the game's. */
    public static boolean swapsOre(net.minecraft.world.level.block.state.BlockState there, net.minecraft.world.level.block.state.BlockState state) {
        var ores = net.neoforged.neoforge.common.Tags.Blocks.ORES;
        return there.is(ores) && state.is(ores) && !state.hasBlockEntity();
    }

    /**
     * Whether the running pass refuses such a write. While a vein is being written the swap is part of it: a layer of rock and the ores it turns into its
     * own come from one pass, and an ore of a layer that another pass keeps stays as it is. Far from the vein every pass keeps it. A generator that
     * has laid no rock at all only swaps ores, and may do so by chance (random places, one try each): there one pass has each ore, see
     * {@link #swapPass}, since every pass that sees it would try again.
     *
     * @param min the bottom of the world
     */
    public static boolean refuseSwap(int x, int y, int z, int pass, int min) {
        if (!enabled()) return false;
        int[] a = ANCHOR.get();
        if (a == null) {
            int passes = deepPasses(min);
            return pass != swapPass(x, y + (pass == 0 ? 0 : bottomOfPass(min, passes - pass)), z, passes, min);
        }
        if (a[4] < 0) return false;
        boolean near = a[3] == 2 || a[3] == 1 && Math.abs(x - a[0]) <= REACH && Math.abs(y - a[1]) <= REACH && Math.abs(z - a[2]) <= REACH;
        return near && pass != a[4];
    }

    /** The pass that may swap the single ore at a modern height: the normal one from y=0 up, below it one of the deep passes that have the block at legacy y 0 or above. */
    static int swapPass(int x, int modernY, int z, int passes, int min) {
        if (modernY >= 0 || passes <= 0) return 0;
        int seen = Math.max(1, Math.min(passes, (modernY - min) / step() + 1));
        int h = x * 73856093 ^ modernY * 19349663 ^ z * 83492791;
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return passes - Integer.remainderUnsigned(h, seen);
    }

    /** Whether an ore written past the generation region (legacy coordinates) belongs to another pass than the one with legacy y=0 at {@code shift} (0: the normal pass). */
    public static boolean farOreOfOtherPass(int x, int y, int z, int shift, int min) {
        return farOreOfOtherPass(x, y, z, shift, min, null);
    }

    public static boolean farOreOfOtherPass(int x, int y, int z, int shift, int min, Ground ground) {
        int passes = deepPasses(min);
        return refuse(true, false, passIndex(shift, min, passes), shift != 0 && shift == min, veinPass(x, y, z, passes, ground));
    }

    /** Forgets the vein being tracked on this thread (start of a pass, tests). */
    public static void reset() {
        ANCHOR.remove();
        FIRST.remove();
    }
}
