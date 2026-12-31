package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * Hand-written from the generated shell of the 1.7.10 class {@code net.minecraft.block.BlockFire}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour.
 * Mods' fire blocks get vanilla fire's behaviour (see below); the game's own fire is the modern block.
 */
public class BlockFire extends legacyconnector.v1_7_10.net.minecraft.block.Block {
    public BlockFire(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockFire(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
        setTickRandomly(true);
    }

    protected BlockFire() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.fire);
    }

    /** Fire re-ticks every 30 ticks. */
    @Override
    public int tickRate() {
        return 30;
    }

    // ------------------------------------------------------------------ 1.7.10 fire behaviour for mods' fire blocks (subclasses)
    // A mod's fire (AbyssalCraft's mimic, coralium and dread fire, ...) inherited these from vanilla BlockFire: no collision, no drop, the first
    // scheduled tick when lit (without it a fire that only burns out in its own updateTick burned forever), going out without support, and its
    // crackle and smoke. The wrapper of vanilla fire (mcc$vanilla) keeps the plain Block answers, which ask the modern fire block.

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(legacyconnector.v1_7_10.net.minecraft.world.World world,
            int x, int y, int z) {
        return mcc$vanilla != null ? super.getCollisionBoundingBoxFromPool(world, x, y, z) : null;
    }

    @Override
    public int quantityDropped(java.util.Random random) {
        return 0;
    }

    /** Its ticks wait their turn even while a feature is placed. */
    @Override
    public boolean requiresUpdates() {
        return false;
    }

    /** Never a target of the crosshair or a mod's ray trace, vanilla fire included (1.7.10's BlockFire answered false for both). */
    @Override
    public boolean isCollidable() {
        return false;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.block.material.MapColor getMapColor(int meta) {
        return mcc$vanilla != null ? super.getMapColor(meta) : legacyconnector.v1_7_10.net.minecraft.block.material.MapColor.tntColor;
    }

    /** Vanilla's private {@code canNeighborBurn}: a burnable block on any side. */
    private boolean mcc$neighborBurns(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        for (var face : legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
            if (canCatchFire(world, x - face.offsetX, y - face.offsetY, z - face.offsetZ, face)) return true;
        }
        return false;
    }

    private boolean mcc$supported(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) || mcc$neighborBurns(world, x, y, z);
    }

    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.canPlaceBlockAt(world, x, y, z) : mcc$supported(world, x, y, z);
    }

    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.block.Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
            return;
        }
        if (!mcc$supported(world, x, y, z)) world.setBlockToAir(x, y, z);
    }

    /** Lit: goes out without support, else its first update comes after {@code tickRate + 0..9} ticks (vanilla's portal check left out). */
    @Override
    public void onBlockAdded(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) {
            super.onBlockAdded(world, x, y, z);
            return;
        }
        if (!mcc$supported(world, x, y, z)) world.setBlockToAir(x, y, z);
        else world.scheduleBlockUpdate(x, y, z, this, tickRate(world) + world.rand.nextInt(10));
    }

    @Override
    public void randomDisplayTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$vanilla != null) {
            super.randomDisplayTick(world, x, y, z, random);
            return;
        }
        if (random.nextInt(24) == 0) {
            world.playSound(x + 0.5F, y + 0.5F, z + 0.5F, "fire.fire", 1.0F + random.nextFloat(), random.nextFloat() * 0.7F + 0.3F, false);
        }
        var up = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP;
        if (!legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) && !canCatchFire(world, x, y - 1, z, up)) {
            if (canCatchFire(world, x - 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.EAST)) {
                for (int i = 0; i < 2; i++) world.spawnParticle("largesmoke", x + random.nextFloat() * 0.1F, y + random.nextFloat(), z + random.nextFloat(), 0, 0, 0);
            }
            if (canCatchFire(world, x + 1, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.WEST)) {
                for (int i = 0; i < 2; i++) world.spawnParticle("largesmoke", x + 1 - random.nextFloat() * 0.1F, y + random.nextFloat(), z + random.nextFloat(), 0, 0, 0);
            }
            if (canCatchFire(world, x, y, z - 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.SOUTH)) {
                for (int i = 0; i < 2; i++) world.spawnParticle("largesmoke", x + random.nextFloat(), y + random.nextFloat(), z + random.nextFloat() * 0.1F, 0, 0, 0);
            }
            if (canCatchFire(world, x, y, z + 1, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.NORTH)) {
                for (int i = 0; i < 2; i++) world.spawnParticle("largesmoke", x + random.nextFloat(), y + random.nextFloat(), z + 1 - random.nextFloat() * 0.1F, 0, 0, 0);
            }
            if (canCatchFire(world, x, y + 1, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.DOWN)) {
                for (int i = 0; i < 2; i++) world.spawnParticle("largesmoke", x + random.nextFloat(), y + 1 - random.nextFloat() * 0.1F, z + random.nextFloat(), 0, 0, 0);
            }
        } else {
            for (int i = 0; i < 3; i++) world.spawnParticle("largesmoke", x + random.nextFloat(), y + random.nextFloat() * 0.5F + 0.5F, z + random.nextFloat(), 0, 0, 0);
        }
    }

    /** {encouragement, flammability} by block; each fire has its own table, and the blocks ask the one of the game's fire. Made when first used. */
    private java.util.Map<legacyconnector.v1_7_10.net.minecraft.block.Block, int[]> mcc$info;
    private boolean mcc$filled;

    /** The game's own fire table. The modern fire already has it. */
    public static void func_149843_e() {
        if (legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire != null) legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire.mcc$table();
    }

    private java.util.Map<legacyconnector.v1_7_10.net.minecraft.block.Block, int[]> mcc$map() {
        if (mcc$info == null) {
            synchronized (this) {
                if (mcc$info == null) mcc$info = new java.util.concurrent.ConcurrentHashMap<>();
            }
        }
        return mcc$info;
    }

    /** The table to read: the game's fire has its own blocks in it, except where a mod gave odds already; a mod's own fire starts with an empty one, as it did. */
    private java.util.Map<legacyconnector.v1_7_10.net.minecraft.block.Block, int[]> mcc$table() {
        var map = mcc$map();
        if (!mcc$filled && this == legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire) {
            synchronized (this) {
                if (!mcc$filled) {
                    mcc$fillVanilla();
                    mcc$filled = true;
                }
            }
        }
        return map;
    }

    private void mcc$fillVanilla() {
        mcc$vanilla(5, 20, legacyconnector.v1_7_10.net.minecraft.init.Blocks.planks,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.double_wooden_slab, legacyconnector.v1_7_10.net.minecraft.init.Blocks.wooden_slab,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.fence, legacyconnector.v1_7_10.net.minecraft.init.Blocks.oak_stairs,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.birch_stairs, legacyconnector.v1_7_10.net.minecraft.init.Blocks.spruce_stairs,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.jungle_stairs);
        mcc$vanilla(5, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.log, legacyconnector.v1_7_10.net.minecraft.init.Blocks.log2);
        mcc$vanilla(30, 60, legacyconnector.v1_7_10.net.minecraft.init.Blocks.leaves, legacyconnector.v1_7_10.net.minecraft.init.Blocks.leaves2);
        mcc$vanilla(30, 20, legacyconnector.v1_7_10.net.minecraft.init.Blocks.bookshelf);
        mcc$vanilla(15, 100, legacyconnector.v1_7_10.net.minecraft.init.Blocks.tnt);
        mcc$vanilla(60, 100, legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.double_plant, legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower,
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower);
        mcc$vanilla(30, 60, legacyconnector.v1_7_10.net.minecraft.init.Blocks.wool);
        mcc$vanilla(15, 100, legacyconnector.v1_7_10.net.minecraft.init.Blocks.vine);
        mcc$vanilla(5, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.coal_block);
        mcc$vanilla(60, 20, legacyconnector.v1_7_10.net.minecraft.init.Blocks.hay_block, legacyconnector.v1_7_10.net.minecraft.init.Blocks.carpet);
    }

    private void mcc$vanilla(int encouragement, int flammability, legacyconnector.v1_7_10.net.minecraft.block.Block... blocks) {
        for (var block : blocks) if (block != null) mcc$map().putIfAbsent(block, new int[] {encouragement, flammability});
    }

    /**
     * How readily fire spreads onto the block ({@code encouragement}) and how fast it burns away ({@code flammability}). What the game's fire is told about
     * a block of the game, the modern fire learns for each kind of it; it asks a mod's block itself.
     */
    public void setFireInfo(legacyconnector.v1_7_10.net.minecraft.block.Block block, int encouragement, int flammability) {
        if (block == null) return;
        mcc$map().put(block, new int[] {encouragement, flammability});
        if (block.mcc$vanilla == null || this != legacyconnector.v1_7_10.net.minecraft.init.Blocks.fire) return;
        var fire = (net.minecraft.world.level.block.FireBlock) net.minecraft.world.level.block.Blocks.FIRE;
        java.util.Set<net.minecraft.world.level.block.Block> told = new java.util.HashSet<>();
        for (int meta = 0; meta < 16; meta++) {
            var state = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, meta);
            if (!state.isAir() && told.add(state.getBlock())) fire.setFlammable(state.getBlock(), encouragement, flammability);
        }
    }

    /** 1.7.10's id-keyed {@code func_149842_a(blockId, encouragement, flammability)}: the same as {@link #setFireInfo} for the block with that id. */
    public void func_149842_a(int blockId, int encouragement, int flammability) {
        setFireInfo(Block.getBlockById(blockId), encouragement, flammability);
    }

    /** 1.6.4 and older name of {@link #func_149842_a}, a private method mods call by reflection. */
    public void setBurnRate(int blockId, int encouragement, int flammability) {
        setFireInfo(legacyconnector.v1_6_4.net.minecraft.util.Ids.blockOrAir(blockId), encouragement, flammability);
    }

    /** Forge: puts the numbers of {@link #setFireInfo} into the arrays by block id again; they are kept by block here. */
    public void rebuildFireInfo() {
    }

    /** The larger of {@code oldChance} and how readily the block at the position spreads fire (asked at its top). */
    public int func_149846_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int oldChance) {
        return getChanceToEncourageFire(world, x, y, z, oldChance, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP);
    }

    /**
     * Phantom fields: 1.2.5 and 1.4.7 {@code chanceToEncourageFire} and {@code abilityToCatchFire}, the fire odds by block id (mods reach them by
     * field position or name). Reading builds the array from the odds the game uses now; writing an array sets the odds of every block whose
     * entry differs, in this table and in the modern fire block (so a mod that zeroes both arrays to stop fire spreading, and puts the saved
     * copies back later, does that).
     */
    @Deprecated
    private int[] chanceToEncourageFire;
    @Deprecated
    private int[] abilityToCatchFire;

    public static int[] mcc$get$chanceToEncourageFire(BlockFire self) {
        return mcc$oddsArray(self, 0);
    }

    public static void mcc$set$chanceToEncourageFire(BlockFire self, int[] odds) {
        mcc$applyOdds(self, odds, 0);
    }

    public static int[] mcc$get$abilityToCatchFire(BlockFire self) {
        return mcc$oddsArray(self, 1);
    }

    public static void mcc$set$abilityToCatchFire(BlockFire self, int[] odds) {
        mcc$applyOdds(self, odds, 1);
    }

    /** Whether the block is registered, so that the modern game has one for it. */
    private static boolean mcc$isPlaced(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        if (block == null || block.mcc$modern == null && block.mcc$vanilla == null) return false;
        var modern = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(block);
        return modern != net.minecraft.world.level.block.Blocks.AIR;
    }

    /** {encouragement, flammability} of the block, or null for none. */
    private static int[] mcc$odds(BlockFire self, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        net.minecraft.world.level.block.Block modern = block == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(block);
        if (modern == null || modern == net.minecraft.world.level.block.Blocks.AIR) return null;
        int[] info = self.mcc$table().get(block);
        if (info != null) return info.clone();
        var state = modern.defaultBlockState();
        var level = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        return new int[] {state.getFireSpreadSpeed(level, net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.UP),
                state.getFlammability(level, net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.UP)};
    }

    /**
     * An odds array a mod holds: it was the game's own, so what the mod writes into it later counts.
     *
     * @param blocks the blocks by the numbers of the mod that got the array
     * @param byId   the same for a number that had no block yet
     */
    private record HeldOdds(int[] array, int[] known, legacyconnector.v1_7_10.net.minecraft.block.Block[] blocks,
            java.util.function.IntFunction<legacyconnector.v1_7_10.net.minecraft.block.Block> byId) {}

    private final HeldOdds[] mcc$held = new HeldOdds[2];

    private static synchronized int[] mcc$oddsArray(BlockFire self, int which) {
        self.mcc$takeHeldOdds();
        int size = legacyconnector.v1_6_4.net.minecraft.util.Ids.blockTableSize();
        HeldOdds held = self.mcc$held[which];
        int[] out = held != null && held.array.length == size ? held.array : new int[size];
        mcc$hold(self, out, which, true);
        return out;
    }

    private static void mcc$hold(BlockFire self, int[] array, int which, boolean fill) {
        var blocks = new legacyconnector.v1_7_10.net.minecraft.block.Block[array.length];
        var byId = legacyconnector.v1_6_4.net.minecraft.util.Ids.blocksOfCaller();
        int[] known = array.clone();
        for (int id = 1; id < array.length; id++) {
            blocks[id] = byId.apply(id);
            if (!mcc$isPlaced(blocks[id])) {
                known[id] = 0; // odds written already wait for the block
                continue;
            }
            if (!fill) continue;
            int[] odds = mcc$odds(self, blocks[id]);
            known[id] = array[id] = odds == null ? 0 : odds[which];
        }
        self.mcc$held[which] = new HeldOdds(array, known, blocks, byId);
    }

    /** Takes over what mods wrote into the arrays they hold; at the end of loading and before the odds are read. */
    public void mcc$takeHeldOdds() {
        for (int which = 0; which < 2; which++) {
            HeldOdds held = mcc$held[which];
            if (held == null || java.util.Arrays.equals(held.array, held.known)) continue;
            for (int id = 1; id < held.array.length; id++) {
                if (held.array[id] == held.known[id]) continue;
                if (held.blocks[id] == null) held.blocks[id] = held.byId.apply(id);
                if (!mcc$isPlaced(held.blocks[id])) continue; // a mod may write the odds before it makes or registers the block
                held.known[id] = held.array[id];
                mcc$applyOdds(this, held.blocks[id], held.array[id], which);
            }
        }
    }

    private static synchronized void mcc$applyOdds(BlockFire self, int[] array, int which) {
        if (array == null) return;
        self.mcc$takeHeldOdds();
        var byId = legacyconnector.v1_6_4.net.minecraft.util.Ids.blocksOfCaller();
        for (int id = 1; id < array.length; id++) mcc$applyOdds(self, byId.apply(id), array[id], which);
        mcc$hold(self, array, which, false);
    }

    private static void mcc$applyOdds(BlockFire self, legacyconnector.v1_7_10.net.minecraft.block.Block block, int value, int which) {
        var fire = (net.minecraft.world.level.block.FireBlock) net.minecraft.world.level.block.Blocks.FIRE;
        int[] odds = mcc$odds(self, block);
        if (odds == null || odds[which] == value) return;
        odds[which] = value;
        self.setFireInfo(block, odds[0], odds[1]);
        fire.setFlammable(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modernBlock(block), odds[0], odds[1]);
    }

    public int getEncouragement(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        mcc$takeHeldOdds();
        int[] info = block == null ? null : mcc$table().get(block);
        return info == null ? 0 : info[0];
    }

    public int getFlammability(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        mcc$takeHeldOdds();
        int[] info = block == null ? null : mcc$table().get(block);
        return info == null ? 0 : info[1];
    }

    private legacyconnector.v1_7_10.net.minecraft.util.IIcon[] field_149850_M;

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        field_149850_M = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[] {register.registerIcon(getTextureName() + "_layer_0"),
                register.registerIcon(getTextureName() + "_layer_1")};
    }

    /** The two animated fire layers (0, 1) that the fire renderer draws. */
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getFireIcon(int layer) {
        if (field_149850_M != null && layer >= 0 && layer < field_149850_M.length && field_149850_M[layer] != null) return field_149850_M[layer];
        return mcc$vanillaIcon(layer == 1 ? "fire_layer_1" : "fire_layer_0");
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        return getFireIcon(0);
    }

    /** Forge: whether fire can burn the block at the position from that face. */
    public boolean canCatchFire(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection face) {
        return world.getBlock(x, y, z).isFlammable(world, x, y, z, face);
    }

    /** Forge: the larger of {@code oldChance} and how readily the block at the position spreads fire from that face. */
    public int getChanceToEncourageFire(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int oldChance,
            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection face) {
        int chance = world.getBlock(x, y, z).getFireSpreadSpeed(world, x, y, z, face);
        return Math.max(chance, oldChance);
    }

    /** 1.6.4 Forge: whether the block at the position catches fire from the given side. */
    public boolean canBlockCatchFire(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection face) {
        return canCatchFire(world, x, y, z, face);
    }

    /** Vanilla 1.7.10: {@code canBlockCatchFire}, the face-less check. */
    public boolean canBlockCatchFire(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return canCatchFire(world, x, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP);
    }

    /** 1.7.10's fire: it ages, goes out in rain, without fuel or by chance, eats what burns beside it and jumps up to four blocks high; into its own kind of fire. */
    @Override
    public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
        if (mcc$vanilla != null) {
            super.updateTick(world, x, y, z, random);
            return;
        }
        if (!world.getGameRules().getGameRuleBooleanValue("doFireTick")) return;
        boolean eternal = world.getBlock(x, y - 1, z).isFireSource(world, x, y - 1, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP);
        if (!canPlaceBlockAt(world, x, y, z)) world.setBlockToAir(x, y, z);
        if (!eternal && world.isRaining() && mcc$rainedOn(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
            return;
        }
        int age = world.getBlockMetadata(x, y, z);
        if (age < 15) world.setBlockMetadataWithNotify(x, y, z, age + random.nextInt(3) / 2, 4);
        world.scheduleBlockUpdate(x, y, z, this, tickRate(world) + random.nextInt(10));
        if (!eternal && !mcc$neighborBurns(world, x, y, z)) {
            if (!legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) || age > 3) world.setBlockToAir(x, y, z);
            return;
        }
        if (!eternal && !canCatchFire(world, x, y - 1, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP) && age == 15 && random.nextInt(4) == 0) {
            world.setBlockToAir(x, y, z);
            return;
        }
        boolean humid = world.isBlockHighHumidity(x, y, z);
        int less = humid ? -50 : 0;
        mcc$tryCatchFire(world, x + 1, y, z, 300 + less, random, age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.WEST);
        mcc$tryCatchFire(world, x - 1, y, z, 300 + less, random, age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.EAST);
        mcc$tryCatchFire(world, x, y - 1, z, 250 + less, random, age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP);
        mcc$tryCatchFire(world, x, y + 1, z, 250 + less, random, age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.DOWN);
        mcc$tryCatchFire(world, x, y, z - 1, 300 + less, random, age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.SOUTH);
        mcc$tryCatchFire(world, x, y, z + 1, 300 + less, random, age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.NORTH);
        for (int i = x - 1; i <= x + 1; ++i) {
            for (int k = z - 1; k <= z + 1; ++k) {
                for (int j = y - 1; j <= y + 4; ++j) {
                    if (i == x && j == y && k == z) continue;
                    int sides = j > y + 1 ? 100 + (j - (y + 1)) * 100 : 100;
                    int fuel = mcc$fuelAround(world, i, j, k);
                    if (fuel <= 0) continue;
                    int chance = (fuel + 40 + legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$difficultySetting(world).getDifficultyId() * 7) / (age + 30);
                    if (humid) chance /= 2;
                    if (chance > 0 && random.nextInt(sides) <= chance && !(world.isRaining() && mcc$rainedOn(world, i, j, k))) {
                        world.setBlock(i, j, k, this, Math.min(15, age + random.nextInt(5) / 4), 3);
                    }
                }
            }
        }
    }

    private static boolean mcc$rainedOn(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return world.canLightningStrikeAt(x, y, z) || world.canLightningStrikeAt(x - 1, y, z) || world.canLightningStrikeAt(x + 1, y, z)
                || world.canLightningStrikeAt(x, y, z - 1) || world.canLightningStrikeAt(x, y, z + 1);
    }

    /** Vanilla's private {@code tryCatchFire}: the block there burns away or turns into this fire; TNT is lit. */
    private void mcc$tryCatchFire(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int sides, java.util.Random random, int age, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection face) {
        if (random.nextInt(sides) >= world.getBlock(x, y, z).getFlammability(world, x, y, z, face)) return;
        boolean tnt = world.getBlock(x, y, z) == legacyconnector.v1_7_10.net.minecraft.init.Blocks.tnt;
        if (random.nextInt(age + 10) < 5 && !world.canLightningStrikeAt(x, y, z)) world.setBlock(x, y, z, this, Math.min(15, age + random.nextInt(5) / 4), 3);
        else world.setBlockToAir(x, y, z);
        if (tnt) legacyconnector.v1_7_10.net.minecraft.init.Blocks.tnt.onBlockDestroyedByPlayer(world, x, y, z, 1);
    }

    /** Vanilla's private {@code getChanceOfNeighborsEncouragingFire}: how much the blocks around an empty place feed a fire there. */
    private int mcc$fuelAround(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (!world.isAirBlock(x, y, z)) return 0;
        int chance = 0;
        for (var face : legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.VALID_DIRECTIONS) {
            chance = getChanceToEncourageFire(world, x - face.offsetX, y - face.offsetY, z - face.offsetZ, chance, face);
        }
        return chance;
    }
}
