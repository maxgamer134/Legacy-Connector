package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * 1.7.10 coremod places of world generation and block updates ({@link CoremodSites} holds the catalog's first part, {@link CoremodSitesWorld} the second):
 * the biome layers' special biomes and river mix, the overworld populator (biome decorator, ice and snow), the End's island falloff, the flat
 * generator's chunk, a chunk's sky and precipitation checks, the grass and mycelium tick, an entity pushed out of a block. Values are legacy views.
 *
 * <p>Where the place is in a shim class the shim calls the helper here; where the modern game does the same work (snow and ice on generation, grass
 * spreading, items pushed out of blocks) a {@code *HookMixin} does. Hooks that post legacy events from generation workers run under one lock ({@link
 * #locked}): 1.7.10 ran them on one thread.
 */
public final class CoremodSitesGen {
    private CoremodSitesGen() {}

    private static final Class<?> CHUNK = legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.class;
    private static final Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
    private static final Class<?> BIOME = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.class;
    private static final Class<?> ENTITY = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
    private static final Class<?> FLAT = legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderFlat.class;

    private static final String GEN_LAYER_BIOME = "net/minecraft/world/gen/layer/GenLayerBiome.func_75904_a(IIII)[I#before:iastore";
    private static final String POPULATE = "net/minecraft/world/gen/ChunkProviderGenerate.func_73153_a(Lnet/minecraft/world/chunk/IChunkProvider;II)V";

    /**
     * GenLayerBiome.getInts, where it stores a special biome (the plateau of mesa, its forested variant, jungle, mega taiga) and the fallback
     * (mushroom island): the hook answers the biome id in its stead. Index 0 to 4 in that order (the loader's places {@code @1} to {@code @5}).
     * Value: the special flag of the cell ({@code (k & 3840) >> 8}).
     */
    public static final Site[] SPECIAL_BIOME = {
            CoremodSites.site("biome layer: hot special biome", new Class<?>[] {int.class}, "=" + GEN_LAYER_BIOME).returns(int.class).plain(),
            CoremodSites.site("biome layer: second hot special biome", new Class<?>[] {int.class}, "=" + GEN_LAYER_BIOME + "@2").returns(int.class).plain(),
            CoremodSites.site("biome layer: warm special biome", new Class<?>[] {int.class}, "=" + GEN_LAYER_BIOME + "@3").returns(int.class).plain(),
            CoremodSites.site("biome layer: cool special biome", new Class<?>[] {int.class}, "=" + GEN_LAYER_BIOME + "@4").returns(int.class).plain(),
            CoremodSites.site("biome layer: fallback biome", new Class<?>[] {int.class}, "=" + GEN_LAYER_BIOME + "@5").returns(int.class).plain()};

    /** GenLayerRiverMix.getInts, where a river cell takes the river's id: the hook sets {@code out[i]} in its stead. Values: biomes, rivers, out, index. */
    public static final Site RIVER_MIX = CoremodSites.site("biome layer: river mixed in", new Class<?>[] {int[].class, int[].class, int[].class, int.class},
            "net/minecraft/world/gen/layer/GenLayerRiverMix.func_75904_a(IIII)[I#const:255");

    /** ChunkProviderGenerate.populate, its call of BiomeGenBase.decorate: the hook runs the decoration in its stead. Values: biome, world, random, x, z. */
    public static final Site BIOME_DECORATOR = CoremodSites.site("biome decorator runs",
            new Class<?>[] {BIOME, WORLD, java.util.Random.class, int.class, int.class},
            POPULATE + "#replace:func_76728_a(Lnet/minecraft/world/World;Ljava/util/Random;II)V");

    /** ChunkProviderGenerate.populate, its World.isBlockFreezable check: whether water turns to ice on generation. Values: world, x, y, z. */
    public static final Site ICE_ON_GEN = CoremodSites.site("ice forms on generation", new Class<?>[] {WORLD, int.class, int.class, int.class},
            POPULATE + "#replace:func_72884_u(III)Z").returns(boolean.class);

    /** The same for snow (World.func_147478_e): whether a snow layer forms on generation. Values: world, x, y, z, whether light counts. */
    public static final Site SNOW_ON_GEN = CoremodSites.site("snow forms on generation",
            new Class<?>[] {WORLD, int.class, int.class, int.class, boolean.class}, POPULATE + "#replace:func_147478_e(IIIZ)Z").returns(boolean.class);

    /**
     * ChunkProviderEnd.initializeNoiseField, right after the island falloff of a column is computed (before it is clamped): the hook answers the
     * falloff. Values: world, the falloff, the column's x and z in noise cells (floats), the chunk's first cell x and z.
     */
    public static final Site END_ISLAND_BIAS = CoremodSites.site("End island falloff",
            new Class<?>[] {WORLD, float.class, float.class, float.class, int.class, int.class},
            "net/minecraft/world/gen/ChunkProviderEnd.func_73187_a([DIIIIII)[D#after:fload 22",
            // Forge's class: its InitNoiseField event is local 8, so the falloff is local 23
            "net/minecraft/world/gen/ChunkProviderEnd.func_73187_a([DIIIIII)[D#after:fload 23").returns(float.class).plain();

    /** ChunkProviderFlat.provideChunk, once the chunk is filled (before the structure generators). Values: generator, world, chunk x, chunk z, chunk. */
    public static final Site FLAT_CHUNK = CoremodSites.site("flat chunk filled", new Class<?>[] {FLAT, WORLD, int.class, int.class, CHUNK},
            "net/minecraft/world/gen/ChunkProviderFlat.func_73154_d(II)Lnet/minecraft/world/chunk/Chunk;#after:aload 0");

    /** Chunk.canBlockSeeTheSky, its height-map comparison: the hook answers. Values: chunk, x and z in the chunk, y. */
    public static final Site CAN_SEE_SKY = CoremodSites.site("block sees the sky", new Class<?>[] {CHUNK, int.class, int.class, int.class},
            "net/minecraft/world/chunk/Chunk.func_76619_d(III)Z#const:4").returns(boolean.class);

    /** Chunk.getPrecipitationHeight, its check of a block's material: whether the block stops rain and snow. Values: chunk, block, x and z in the chunk, y. */
    public static final Site PRECIPITATION_STOP = CoremodSites.site("block stops precipitation",
            new Class<?>[] {CHUNK, BLOCK, int.class, int.class, int.class}, "net/minecraft/world/chunk/Chunk.func_76626_d(II)I#replace:func_76230_c()Z")
            .returns(boolean.class);

    /** BlockGrass.updateTick: the hook runs the grass tick (dying in the dark, spreading in the light) in its stead. Values: world, x, y, z, random, block. */
    public static final Site GRASS_SPREAD = CoremodSites.site("grass tick", new Class<?>[] {WORLD, int.class, int.class, int.class, java.util.Random.class, BLOCK},
            "net/minecraft/block/BlockGrass.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#replace:nextInt(I)I");

    /** The same for mycelium (BlockMycelium.updateTick). */
    public static final Site MYCELIUM_SPREAD = CoremodSites.site("mycelium tick",
            new Class<?>[] {WORLD, int.class, int.class, int.class, java.util.Random.class, BLOCK},
            "net/minecraft/block/BlockMycelium.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#replace:func_147449_b(IIILnet/minecraft/block/Block;)Z");

    private static final String BUTTON_CHECK = "net/minecraft/block/BlockButton.func_150046_n(Lnet/minecraft/world/World;III)V";
    /**
     * BlockButton's arrow check (wooden buttons): a hook answers the entity class whose members in the button's box press it (instead of EntityArrow).
     * Place: 1.21's {@code ButtonBlock.checkPressed} (buttons arrows can press), whose press it decides then. Values: the class, whether the button
     * reacts to arrows.
     */
    public static final Site BUTTON_PRESS_CLASS = CoremodSites.site("button pressed by entities of a class", new Class<?>[] {Class.class, boolean.class},
            BUTTON_CHECK + "#after:ldc Lnet/minecraft/entity/projectile/EntityArrow;").returns(Class.class);
    /**
     * BlockButton's arrow check, when nothing was found: a hook answers whether the button is pressed all the same. Values: false, the block, world, x, y,
     * z, whether the button reacts to arrows.
     */
    public static final Site BUTTON_PRESSED = CoremodSites.site("button pressed (nothing found)",
            new Class<?>[] {boolean.class, BLOCK, WORLD, int.class, int.class, int.class, boolean.class}, BUTTON_CHECK + "#after:iconst_0").returns(boolean.class);

    /**
     * Whether stone buttons look for entities too. In 1.7.10 the callers of the check let only wooden buttons through; a hook that takes the button's own
     * "wooden" flag comes with those callers opened (the flag could only ever be true otherwise).
     */
    public static boolean stoneButtonsAsked() {
        return BUTTON_PRESS_CLASS.active() && BUTTON_PRESS_CLASS.wants(1) || BUTTON_PRESSED.active() && BUTTON_PRESSED.wants(6);
    }

    /**
     * Whether an arrow of a hosted 1.7.10 or 1.12.2 mod (its own subclass of {@code EntityArrow}) is in the button's box: the old check looked for that
     * class, the game's looks for its own arrows, which a hosted one is not.
     */
    public static boolean hostedArrow(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        net.minecraft.world.phys.AABB box = state.getShape(level, pos).bounds().move(pos);
        return !level.getEntities((net.minecraft.world.entity.Entity) null, box, CoremodSitesGen::isHostedArrow).isEmpty();
    }

    static boolean isHostedArrow(net.minecraft.world.entity.Entity e) {
        return e instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost h && h.mcc$legacy() instanceof legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow
                || e instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 n && n.mcc$legacy() instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow;
    }

    /** {@link #BUTTON_PRESS_CLASS} and {@link #BUTTON_PRESSED} from 1.21's {@code ButtonBlock.checkPressed}: whether the button is pressed. */
    public static boolean buttonPressed(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            boolean pressed, boolean wood) {
        if (level.isClientSide()) return pressed;
        if (!wood && !stoneButtonsAsked()) return pressed;
        legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        if (!wood && !pressed) pressed = hostedArrow(state, level, pos) || !level.getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class,
                state.getShape(level, pos).bounds().move(pos)).isEmpty(); // the game's check leaves a stone button's arrows out
        if (BUTTON_PRESS_CLASS.active() && BUTTON_PRESS_CLASS.modify(0, legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow.class, wood)
                instanceof Class<?> type && type != legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow.class) {
            net.minecraft.world.phys.AABB box = state.getShape(level, pos).bounds().move(pos);
            pressed = !level.getEntities((net.minecraft.world.entity.Entity) null, box, e -> type.isInstance(EntityBridge.wrap(e))).isEmpty();
        }
        if (!pressed && BUTTON_PRESSED.active()) {
            var block = BlockBridge.legacyBlock(state);
            block.setBlockBoundsBasedOnState(world, pos.getX(), pos.getY(), pos.getZ()); // the check set the button's box first; hooks read it off the block
            pressed = Boolean.TRUE.equals(BUTTON_PRESSED.modify(0, false, block, world, pos.getX(), pos.getY(), pos.getZ(), wood));
        }
        return pressed;
    }

    /**
     * Entity.pushOutOfBlocks (items and experience orbs inside a block), its check of the block: true leaves the entity where it is. Values: entity, the
     * block boxes its box collides with, the block's x, y, z.
     */
    public static final Site PUSH_OUT = CoremodSites.site("entity pushed out of a block",
            new Class<?>[] {ENTITY, java.util.List.class, int.class, int.class, int.class},
            "net/minecraft/entity/Entity.func_145771_j(DDD)Z#replace:func_147469_q(III)Z").returns(boolean.class);

    /**
     * ChunkProviderServer.populate, before the call of GameRegistry.generateWorld (the mods' IWorldGenerators of the chunk): a hook answering true skips
     * that pass for the chunk (a space mod keeps other mods' ores out of its worlds). Asked where the layer runs every generator of a chunk in one pass, the
     * chunks of mod dimensions; in the game's own dimensions each generator runs from a placed feature of its own, with no single pass to skip (as 1.12.2's
     * {@code CoremodSitesGame1122b.GENERATORS}). Values: chunk x, z, the world, the chunk generator, the chunk provider.
     */
    public static final Site SKIP_GENERATORS = CoremodSites.site("mods' world generators of a chunk skipped",
            new Class<?>[] {int.class, int.class, WORLD, legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider.class,
                    legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider.class},
            "net/minecraft/world/gen/ChunkProviderServer.func_73153_a(Lnet/minecraft/world/chunk/IChunkProvider;II)V#after:getfield "
                    + "net/minecraft/world/gen/ChunkProviderServer.field_73251_h Lnet/minecraft/world/WorldServer;").returns(boolean.class);

    /** {@link #SKIP_GENERATORS}: whether a hook skips the mods' generators of the chunk. */
    public static boolean generatorsSkipped(int chunkX, int chunkZ, Object world, Object generator, Object provider) {
        if (!SKIP_GENERATORS.listed() || !SKIP_GENERATORS.active() || world == null) return false;
        return SKIP_GENERATORS.cancels(chunkX, chunkZ, world, generator, provider);
    }

    private static final String FIRE_BLOCK_ADDED = "net/minecraft/block/BlockFire.func_149726_b(Lnet/minecraft/world/World;III)V#";
    static final String FIRE_PATCH = "net/minecraft/world/gen/feature/WorldGenFire.func_76484_a(Lnet/minecraft/world/World;Ljava/util/Random;III)Z#";
    static final String[] FIRE_ADDED_KEYS = {FIRE_BLOCK_ADDED + "after:aload 1", FIRE_BLOCK_ADDED + "head-cancel", FIRE_BLOCK_ADDED + "head"};
    private static final Class<?>[] FIRE_PATCH_VALUES = {legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFire.class, WORLD, java.util.Random.class,
            int.class, int.class, int.class};

    /**
     * BlockFire.onBlockAdded, first thing: true skips the method (no portal is lit, the fire is not scheduled). Asked for fire set in play and for fire that
     * world generation writes, as 1.7.10's chunk did. Values: block, world, x, y, z.
     */
    public static final Site FIRE_ADDED = CoremodSites.site("fire block added", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class},
            FIRE_ADDED_KEYS);

    /** WorldGenFire.generate, first thing: the patches of fire on the Nether's rock. Values: generator, world, random, x, y, z. */
    public static final Site FIRE_PATCH_START = CoremodSites.site("fire patch generation (start)", FIRE_PATCH_VALUES, FIRE_PATCH + "head");

    /** The same, last thing. */
    public static final Site FIRE_PATCH_END = CoremodSites.site("fire patch generation (end)", FIRE_PATCH_VALUES, FIRE_PATCH + "tail");

    /** Initialises the class (the start report counts these places). */
    public static void touch() {}

    // ------------------------------------------------------------------ one thread at a time

    private static final org.kylebeep.legacyconnector.core.RingLock LOCK = new org.kylebeep.legacyconnector.core.RingLock();

    /**
     * Runs a hook that posts a legacy event under one lock: 1.7.10 ran generation on one thread, and generation workers (C2ME) reach these places at the
     * same time. How long another one takes does not choose what the hook finds ({@link org.kylebeep.legacyconnector.core.RingLock}).
     */
    private static <T> T locked(Supplier<T> body) {
        return under(LOCK.enter(), body);
    }

    /** For questions that any thread asks, the client's too, and that place nothing: unlocked after a while. */
    private static <T> T lockedSoon(Supplier<T> body) {
        return under(LOCK.enter(TimeUnit.MILLISECONDS.toNanos(100)), body);
    }

    private static <T> T under(ReentrantLock held, Supplier<T> body) {
        try {
            return body.get();
        } finally {
            if (held != null) held.unlock();
        }
    }

    /**
     * Held for a whole patch of fire in a generation region: the end of one must not tell the mod "no fire is being generated" while another still sets its
     * fire. Such a patch only touches its own region and waits for no chunk, so the others wait for it as long as it takes.
     */
    private static final ReentrantLock PATCH_LOCK = new ReentrantLock();

    private static Boolean bool(Object[] answer) {
        return answer != null && answer[0] instanceof Boolean b ? b : null;
    }

    // ------------------------------------------------------------------ biome layers

    /** {@link #SPECIAL_BIOME}: the hook's biome id for place {@code place}, or {@code vanilla}. */
    public static int specialBiome(int place, int vanilla, int special) {
        Site site = SPECIAL_BIOME[place];
        if (!site.listed() || !site.active()) return vanilla;
        return site.replace(vanilla, special) instanceof Integer id ? id : vanilla;
    }

    /** {@link #RIVER_MIX}: true when a hook set {@code out[i]} (the layer's own store is then left out). */
    public static boolean riverMix(int[] biomes, int[] rivers, int[] out, int i) {
        if (!RIVER_MIX.listed() || !RIVER_MIX.active()) return false;
        return locked(() -> RIVER_MIX.stands(biomes, rivers, out, i));
    }

    // ------------------------------------------------------------------ population

    /** {@link #BIOME_DECORATOR}: true when a hook decorated (the caller's {@code biome.decorate} is then left out). Runs under the caller's locks. */
    public static boolean biomeDecorator(legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase biome, legacyconnector.v1_7_10.net.minecraft.world.World world,
            java.util.Random random, int x, int z) {
        if (!BIOME_DECORATOR.listed() || !BIOME_DECORATOR.active()) return false;
        return BIOME_DECORATOR.stands(biome, world, random, x, z);
    }

    /** {@link #ICE_ON_GEN} from the shim's populator: the hook's answer, or World.isBlockFreezable when no hook answered. */
    public static boolean iceOnGen(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        Boolean hooked = ICE_ON_GEN.active() ? locked(() -> bool(ICE_ON_GEN.answer(world, x, y, z))) : null;
        return hooked != null ? hooked : world.isBlockFreezable(x, y, z);
    }

    /** {@link #SNOW_ON_GEN} from the shim's populator: the hook's answer, or World.func_147478_e (canSnowAt) when no hook answered. */
    public static boolean snowOnGen(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, boolean checkLight) {
        Boolean hooked = SNOW_ON_GEN.active() ? locked(() -> bool(SNOW_ON_GEN.answer(world, x, y, z, checkLight))) : null;
        return hooked != null ? hooked : world.canSnowAt(x, y, z, checkLight);
    }

    /**
     * {@link #ICE_ON_GEN} / {@link #SNOW_ON_GEN} from the modern game's snow-and-freeze feature (the top layer every overworld biome freezes, 1.7.10's
     * pass at the end of populate): the hook's answer at the position (ice: the water block, snow: the block above the ground), or null for the game's
     * own check. Legacy code reads the generation region, never the live level.
     */
    public static Boolean onGenFeature(boolean snow, LevelReader level, BlockPos pos) {
        Site site = snow ? SNOW_ON_GEN : ICE_ON_GEN;
        if (!site.active() || !(level instanceof WorldGenLevel region)) return null;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ(); // the feature hands a mutable position: copied before legacy code runs
        net.minecraft.world.level.LevelAccessor previous = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$enterRegion(region);
        try {
            legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            return locked(() -> {
                org.kylebeep.legacyconnector.core.ServerWork.enter(); // a chunk it asks for is waited for where the others see it
                try {
                    return bool(snow ? site.answer(world, x, y, z, true) : site.answer(world, x, y, z));
                } finally {
                    org.kylebeep.legacyconnector.core.ServerWork.exit();
                }
            });
        } finally {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$leaveRegion(previous);
        }
    }

    /** Whether the game's own fire now stands where there was none: the hook is told of {@code Blocks.fire}, so not for a fire block of another mod. */
    public static boolean fireSet(net.minecraft.world.level.block.state.BlockState now, net.minecraft.world.level.block.state.BlockState before) {
        return now.is(net.minecraft.world.level.block.Blocks.FIRE) && !before.is(net.minecraft.world.level.block.Blocks.FIRE);
    }

    /**
     * {@link #FIRE_ADDED}: whether a hook ends the fire's own start-up. In world generation the hook reads and writes the generation region and the answer
     * changes nothing more: the region calls nothing on the block anyway.
     */
    public static boolean fireAdded(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        if (!FIRE_ADDED.active()) return false;
        Object fire = BlockBridge.legacyBlock(net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState());
        int x = pos.getX(), z = pos.getZ();
        if (level instanceof net.minecraft.world.level.Level) {
            return FIRE_ADDED.cancels(fire, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), x, pos.getY(), z);
        }
        int y = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$legacyY(pos.getY());
        return inRegion(level, world -> locked(() -> FIRE_ADDED.cancels(fire, world, x, y, z)));
    }

    /** Whether a hook stands at {@link #FIRE_PATCH_START} or {@link #FIRE_PATCH_END}. */
    public static boolean firePatchListed() {
        return FIRE_PATCH_START.listed() || FIRE_PATCH_END.listed();
    }

    /** Whether a random patch places the game's fire (what 1.7.10's WorldGenFire did). */
    public static boolean isFirePatch(net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration patch) {
        return patch.feature().value().feature().value().config() instanceof net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration block
                && block.toPlace() instanceof net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider one
                && one.getState(RandomSource.create(0L), BlockPos.ZERO).is(net.minecraft.world.level.block.Blocks.FIRE);
    }

    /**
     * {@link #FIRE_PATCH_START} and {@link #FIRE_PATCH_END} around the modern game's patch, under the lock: a hook that notes "fire is being generated" for
     * the time between them would otherwise be told so by two workers at once. The hooks' random is their own, so the terrain does not change with them.
     */
    public static boolean firePatch(WorldGenLevel region, BlockPos origin, Supplier<Boolean> patch) {
        int x = origin.getX(), y = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$legacyY(origin.getY()), z = origin.getZ();
        return inRegion(region, world -> firePatch(new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFire(), world,
                new java.util.Random(Mth.getSeed(origin)), x, y, z, patch));
    }

    /** The same around the shim's own WorldGenFire, which a mod runs. */
    public static boolean firePatch(legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFire generator,
            legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random random, int x, int y, int z, Supplier<Boolean> patch) {
        // in the live world (a mod's generator on the server thread) a patch may wait for a chunk a worker generates: that one takes the short lock
        boolean region = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$inRegion();
        Supplier<Boolean> hooked = () -> {
            if (FIRE_PATCH_START.active()) FIRE_PATCH_START.fire(generator, world, random, x, y, z);
            try {
                return patch.get();
            } finally {
                if (FIRE_PATCH_END.active()) FIRE_PATCH_END.fire(generator, world, random, x, y, z);
            }
        };
        if (!region) return locked(hooked);
        PATCH_LOCK.lock();
        try {
            return hooked.get();
        } finally {
            PATCH_LOCK.unlock();
        }
    }

    /** Runs legacy code against a generation region, never the live level. */
    private static <T> T inRegion(net.minecraft.world.level.LevelAccessor region, java.util.function.Function<legacyconnector.v1_7_10.net.minecraft.world.World, T> body) {
        net.minecraft.world.level.LevelAccessor previous = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$enterRegion(region);
        try {
            return body.apply(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region));
        } finally {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$leaveRegion(previous);
        }
    }

    /** {@link #END_ISLAND_BIAS}: the hook's falloff, or {@code bias}. Pure arithmetic in the hooks: no lock. */
    public static float endIslandBias(legacyconnector.v1_7_10.net.minecraft.world.World world, float bias, float cellX, float cellZ, int x, int z) {
        if (!END_ISLAND_BIAS.listed() || !END_ISLAND_BIAS.active()) return bias;
        return END_ISLAND_BIAS.replace(bias, world, bias, cellX, cellZ, x, z) instanceof Float f ? f : bias;
    }

    /** {@link #FLAT_CHUNK}: the hooks change the filled chunk (caves and ravines carved into a flat world). */
    public static void flatChunk(legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderFlat provider, legacyconnector.v1_7_10.net.minecraft.world.World world,
            int cx, int cz, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk) {
        if (!FLAT_CHUNK.listed() || !FLAT_CHUNK.active()) return;
        locked(() -> {
            FLAT_CHUNK.fire(provider, world, cx, cz, chunk);
            return null;
        });
    }

    // ------------------------------------------------------------------ chunk checks

    /** The private chunk view {@link #canSeeSky} hands the hook, kept per thread for the same chunk (one at a time, like the world's region view). */
    private record SkyChunk(legacyconnector.v1_7_10.net.minecraft.world.World world, ChunkAccess access, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk view) {}

    private static final org.kylebeep.legacyconnector.core.WorldLocal<SkyChunk> SKY_CHUNK = new org.kylebeep.legacyconnector.core.WorldLocal<>();

    /**
     * {@link #CAN_SEE_SKY}: the hook's answer, its default ({@code y >= heightMap[...]}, 1.7.10's own check) being the layer's answer {@code sky}: the hook
     * gets a private view of the chunk whose height-map entry for the column says so (the shared view's is a snapshot of the real heights).
     */
    public static boolean canSeeSky(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk,
            int x, int y, int z, boolean sky) {
        long started = SKY_CHUNK.generation();
        if (chunk == null || !CAN_SEE_SKY.active()) return sky;
        ChunkAccess access = chunk.mcc$modern();
        if (access == null) return sky; // an empty stand-in chunk: nothing to ask about
        SkyChunk own = SKY_CHUNK.get();
        if (own == null || own.world() != world || own.access() != access) {
            own = new SkyChunk(world, access, new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(world, access));
            SKY_CHUNK.setIfCurrent(started, own);
        }
        legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk view = own.view();
        int lx = x & 15, lz = z & 15;
        view.mcc$ownHeights()[lz << 4 | lx] = sky ? y : y + 1;
        Boolean hooked = lockedSoon(() -> bool(CAN_SEE_SKY.answer(view, lx, y, lz)));
        return hooked != null ? hooked : sky;
    }

    /** {@link #PRECIPITATION_STOP}: the hook's answer for a block of the column, or {@code stops} (whether the block blocks motion or holds liquid). */
    public static boolean precipitationStops(legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk, legacyconnector.v1_7_10.net.minecraft.block.Block block,
            int x, int y, int z, boolean stops) {
        if (!PRECIPITATION_STOP.active()) return stops;
        Boolean hooked = lockedSoon(() -> bool(PRECIPITATION_STOP.answer(chunk, block, x, y, z)));
        return hooked != null ? hooked : stops;
    }

    // ------------------------------------------------------------------ block and entity updates

    /**
     * {@link #GRASS_SPREAD} / {@link #MYCELIUM_SPREAD} from the modern block's random tick (vanilla grass and mycelium): true when a hook ran the tick
     * (the game's own tick is then left out). The first hook that runs stands in: each replaces the whole tick, so running a second would tick twice.
     */
    public static boolean spreadTick(boolean mycelium, ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state, RandomSource random) {
        Site site = mycelium ? MYCELIUM_SPREAD : GRASS_SPREAD;
        if (!site.active()) return false;
        Object block = BlockBridge.legacyBlock(state);
        return site.answer(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(),
                new java.util.Random(random.nextLong()), block) != null;
    }

    /** The same from the shim's BlockGrass.updateTick (a mod's grass block that keeps 1.7.10's grass tick). */
    public static boolean spreadTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random,
            legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        if (!GRASS_SPREAD.listed() || !GRASS_SPREAD.active()) return false;
        return GRASS_SPREAD.answer(world, x, y, z, random, block) != null;
    }

    /**
     * {@link #PUSH_OUT} from the modern {@code Entity.moveTowardsClosestSpace} (items and experience orbs stuck in a block, as 1.7.10's
     * pushOutOfBlocks): true when a hook keeps the entity where it is.
     */
    public static boolean staysInBlock(net.minecraft.world.entity.Entity entity, double x, double y, double z) {
        if (!PUSH_OUT.active() || entity.level().isClientSide()) return false;
        Object view = EntityBridge.wrap(entity);
        if (view == null) return false;
        legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(entity.level());
        java.util.List<?> boxes = world.func_147461_a(legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(entity.getBoundingBox()));
        return PUSH_OUT.cancels(view, boxes, Mth.floor(x), Mth.floor(y), Mth.floor(z));
    }
}
