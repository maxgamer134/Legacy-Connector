package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.7.10 places in the random tick of the vanilla plants (crops, stems, cocoa, nether wart, sugar cane, cactus, saplings, mushrooms): a coremod asks whether
 * the plant may grow this tick and is told when it grew (AppleCore's plant growth events, which mods such as Hunger Overhaul answer).
 *
 * <p>The asking hook returns a {@code Event.Result}: DENY stops the growth, ALLOW grows the plant past vanilla's own conditions, DEFAULT leaves them. Which
 * conditions ALLOW passes is the patched 1.7.10 method's, per plant ({@link Plant}): the light check and the random chance of crops, stems and saplings, the
 * random chance of cocoa, nether wart and mushrooms; sugar cane and cactus have no chance to pass (only DENY counts there). The told hook gets the plant's
 * metadata from before it grew (mushrooms: none, a spread changes no metadata).
 *
 * <p>The places are in two spots. Vanilla plants tick natively: {@code PlantGrowthHookMixin} (the six plants whose 1.21.1 tick asks NeoForge's
 * {@code CommonHooks.canCropGrow}), {@code SaplingGrowthHookMixin} and {@code MushroomGrowthHookMixin} call {@link #begin}, {@link #light},
 * {@link #mayGrow}, {@link #chance}, {@link #grows} and {@link #end}. A legacy mod's own plant that extends the shim's {@code BlockCrops}, {@code BlockStem},
 * {@code BlockReed}, {@code BlockCactus} or {@code BlockSapling} runs the shim's tick, which calls {@link #ask} and {@link #grew} where the patched 1.7.10
 * method did.
 */
public final class CoremodSitesPlants {
    private CoremodSitesPlants() {}

    private static final String BLOCKS = "net/minecraft/block/";
    private static final String TICK = ".func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#";
    private static final String AFTER_BUSH = "after:invokespecial net/minecraft/block/BlockBush.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V";

    /** Answers of the asking hook. */
    public static final int DENY = -1, DEFAULT = 0, ALLOW = 1;

    /** The vanilla plants and the keys of their two places (where the 1.7.10 transformers put the calls); each key a whole constant, as the shim index reads them. */
    public enum Plant {
        CROPS(BLOCKS + "BlockCrops" + TICK + AFTER_BUSH, BLOCKS + "BlockCrops" + TICK + "tail", true),
        STEM(BLOCKS + "BlockStem" + TICK + AFTER_BUSH, BLOCKS + "BlockStem" + TICK + "tail", true),
        COCOA(BLOCKS + "BlockCocoa" + TICK + "after:iload 4", BLOCKS + "BlockCocoa" + TICK + "tail", true),
        NETHER_WART(BLOCKS + "BlockNetherWart" + TICK + "after:iload 4", BLOCKS + "BlockNetherWart" + TICK + "after:aload 0", true),
        REED(BLOCKS + "BlockReed" + TICK + "after:if_icmpge", BLOCKS + "BlockReed" + TICK + "tail", true),
        CACTUS(BLOCKS + "BlockCactus" + TICK + "after:if_icmpge", BLOCKS + "BlockCactus" + TICK + "tail", true),
        SAPLING(BLOCKS + "BlockSapling" + TICK + AFTER_BUSH, BLOCKS + "BlockSapling" + TICK + "tail", true),
        MUSHROOM(BLOCKS + "BlockMushroom" + TICK + "after:aload 5", BLOCKS + "BlockMushroom" + TICK + "tail", false);

        /** Values: block, world, x, y, z, random. Answers an {@code Event.Result}. */
        final CoremodSites.Site allow;
        /** Values: block, world, x, y, z and (but for mushrooms) the metadata before the plant grew. */
        final CoremodSites.Site grew;
        final boolean withMeta;
        /** The keys of the two places. */
        final String askKey, grewKey;

        Plant(String askKey, String grewKey, boolean withMeta) {
            this.askKey = askKey;
            this.grewKey = grewKey;
            String name = name().replace("_", "").toLowerCase(java.util.Locale.ROOT);
            // class literals, not outer-class statics: reading an outer static here ran the outer initializer, which calls Plant.values() while $VALUES is still null
            Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
            Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
            this.allow = CoremodSites.site(name + " growth (may it grow)", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, java.util.Random.class},
                    askKey).returns(Object.class);
            this.grew = CoremodSites.site(name + " growth (it grew)", withMeta ? new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class, int.class}
                    : new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class}, grewKey);
            this.withMeta = withMeta;
        }
    }

    /** Lazy, so initializing the outer class never runs while {@link Plant} is still initializing (a cycle left $VALUES null and poisoned the class). */
    private static final class AnyHolder {
        static final boolean ANY;

        static {
            boolean any = false;
            for (Plant p : Plant.values()) any |= p.allow.listed() || p.grew.listed();
            ANY = any;
        }
    }

    /** Whether any plant place has a hook (a vanilla plant's tick does nothing more without one). */
    public static boolean any() {
        return AnyHolder.ANY;
    }

    /** Registers the places (for the report line). */
    public static void touch() {}

    /** The asking hook's answer for a legacy plant at x, y, z ({@link #DEFAULT} without one, or when it named no result). */
    public static int ask(Plant plant, Object block, Object world, int x, int y, int z, java.util.Random random) {
        if (!plant.allow.active()) return DEFAULT;
        Object[] answer = plant.allow.answer(block, world, x, y, z, random);
        return answer == null ? DEFAULT : code(answer[0]);
    }

    /** {@code Event.Result} (the legacy enum, or anything named like it) as {@link #ALLOW}, {@link #DENY} or {@link #DEFAULT}. */
    static int code(Object result) {
        if (!(result instanceof Enum<?> e)) return DEFAULT;
        return switch (e.name()) {
            case "ALLOW" -> ALLOW;
            case "DENY" -> DENY;
            default -> DEFAULT;
        };
    }

    /** Tells the hooks that the legacy plant at x, y, z grew; {@code previousMeta} is its metadata before (not passed for mushrooms). */
    public static void grew(Plant plant, Object block, Object world, int x, int y, int z, int previousMeta) {
        if (!plant.grew.active()) return;
        if (plant.withMeta) plant.grew.fire(block, world, x, y, z, previousMeta);
        else plant.grew.fire(block, world, x, y, z);
    }

    // ------------------------------------------------------------------ vanilla plants (server thread, one tick at a time)

    /** One random tick of a vanilla plant: its legacy views, what the asking hook answered (once), whether it grew. */
    private static final class Tick {
        Plant plant;
        BlockState state;
        ServerLevel level;
        BlockPos pos;
        RandomSource random;
        boolean asked;
        int answer;
        boolean grew;
    }

    private static final ThreadLocal<Tick> CURRENT = new ThreadLocal<>();

    /** The plant whose 1.7.10 class a 1.21.1 block stands for, or null. */
    static Plant plantOf(net.minecraft.world.level.block.Block block) {
        if (block instanceof net.minecraft.world.level.block.CropBlock) return Plant.CROPS;
        if (block instanceof net.minecraft.world.level.block.StemBlock) return Plant.STEM;
        if (block instanceof net.minecraft.world.level.block.CocoaBlock) return Plant.COCOA;
        if (block instanceof net.minecraft.world.level.block.NetherWartBlock) return Plant.NETHER_WART;
        if (block instanceof net.minecraft.world.level.block.SugarCaneBlock) return Plant.REED;
        if (block instanceof net.minecraft.world.level.block.CactusBlock) return Plant.CACTUS;
        if (block instanceof net.minecraft.world.level.block.SaplingBlock) return Plant.SAPLING;
        if (block instanceof net.minecraft.world.level.block.MushroomBlock) return Plant.MUSHROOM;
        return null;
    }

    /**
     * Start of a vanilla plant's random tick. Cocoa, nether wart and mushrooms are asked here: the patched 1.7.10 tick asked first thing, every tick (also
     * for a grown plant, whose answer then changes nothing).
     */
    public static void begin(net.minecraft.world.level.block.Block block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        CURRENT.remove();
        Plant plant = plantOf(block);
        if (plant == null || !(plant.allow.listed() || plant.grew.listed())) return;
        Tick t = new Tick();
        t.plant = plant;
        t.state = state;
        t.level = level;
        t.pos = pos.immutable();
        t.random = random;
        CURRENT.set(t);
        if (plant == Plant.COCOA || plant == Plant.NETHER_WART || plant == Plant.MUSHROOM) answer(t);
    }

    private static int answer(Tick t) {
        if (!t.asked) {
            t.asked = true;
            if (t.plant.allow.active()) {
                t.answer = ask(t.plant, BlockBridge.legacyBlock(t.state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(t.level),
                        t.pos.getX(), t.pos.getY(), t.pos.getZ(), new java.util.Random(t.random.nextLong()));
            }
        }
        return t.answer;
    }

    /** The light level the tick of crops, stems and saplings compares with 9: ALLOW passes it, DENY fails it (the hook is asked here, every tick). */
    public static int light(int light) {
        Tick t = CURRENT.get();
        return t == null ? light : lightFor(answer(t), light);
    }

    static int lightFor(int answer, int light) {
        return answer == ALLOW ? 15 : answer == DENY ? 0 : light;
    }

    /**
     * NeoForge's {@code canCropGrow(level, pos, state, def)}: the value {@code def} to pass on (ALLOW makes vanilla's chance pass), or -1 when the plant must
     * not grow (DENY; NeoForge's event is not asked then). Sugar cane and cactus are asked here (after their height check, as in 1.7.10).
     */
    public static int mayGrow(boolean def) {
        Tick t = CURRENT.get();
        return t == null ? (def ? 1 : 0) : mayGrowFor(answer(t), def);
    }

    static int mayGrowFor(int answer, boolean def) {
        if (answer == DENY) return -1;
        return def || answer == ALLOW ? 1 : 0;
    }

    /** The random draw of a sapling's or mushroom's chance: 0 (the chance passes) for ALLOW, 1 (it fails) for DENY, else the draw. */
    public static int chance(int draw) {
        Tick t = CURRENT.get();
        return t == null ? draw : chanceFor(answer(t), draw);
    }

    static int chanceFor(int answer, int draw) {
        return answer == ALLOW ? 0 : answer == DENY ? 1 : draw;
    }

    /** The plant grew (or, for {@code canCropGrow}'s answer, will grow) this tick. */
    public static void grows(boolean grows) {
        Tick t = CURRENT.get();
        if (t != null && grows) t.grew = true;
    }

    /** End of the random tick: the told hook runs when the plant grew. */
    public static void end() {
        Tick t = CURRENT.get();
        if (t == null) return;
        CURRENT.remove();
        if (!t.grew || !t.plant.grew.active()) return;
        grew(t.plant, BlockBridge.legacyBlock(t.state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(t.level), t.pos.getX(), t.pos.getY(), t.pos.getZ(),
                BlockBridge.legacyMeta(t.state));
    }
}
