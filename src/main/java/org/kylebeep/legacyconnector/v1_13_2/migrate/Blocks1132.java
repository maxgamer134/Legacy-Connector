package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/** Block methods 1.14 reshaped: shapes without a context, activation with the hit as floats, block face shapes, drops decided in code. */
public final class Blocks1132 {
    private Blocks1132() {}

    public static CollisionContext context() {
        return CollisionContext.empty();
    }

    // ------------------------------------------------------------------ activation (bridged to 1.14's boolean use, forward/1.13.2/mc-bridges.tsv)

    public static float hitX(BlockPos pos, BlockHitResult hit) {
        return (float) (hit.getLocation().x - pos.getX());
    }

    public static float hitY(BlockPos pos, BlockHitResult hit) {
        return (float) (hit.getLocation().y - pos.getY());
    }

    public static float hitZ(BlockPos pos, BlockHitResult hit) {
        return (float) (hit.getLocation().z - pos.getZ());
    }

    /** {@code super.onBlockActivated(...)}: what the parent does with a click; side and place in the block become the hit result again. */
    public static boolean superActivated(Object block, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, Direction side,
            float x, float y, float z) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers.superUse(block, "func_196250_a(Lnet/minecraft/world/level/block/state/BlockState;"
                + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;"
                + "Lnet/minecraft/core/Direction;FFF)Z", state, level, pos, player, hand,
                new BlockHitResult(new net.minecraft.world.phys.Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z), side, pos, false)).consumesAction();
    }

    // ------------------------------------------------------------------ full cubes and face shapes

    /** {@code state.isFullCube()}. */
    public static boolean isFullCube(BlockState state) {
        return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static boolean isFullCube(Object block, BlockState state) {
        return isFullCube(state);
    }

    /** A 1.13 block class with {@code func_149637_q(state)}, its own word on being a solid cube. */
    public interface SolidCube {
        boolean func_149637_q(BlockState state);
    }

    /** A 1.13 block class with {@code isNormalCube(state)}. */
    public interface NormalCube {
        boolean func_149721_r(BlockState state);
    }

    public static boolean isSolidCube(BlockState state) {
        return isSolidCube(state.getBlock(), state);
    }

    public static boolean isSolidCube(Object block, BlockState state) {
        return block instanceof SolidCube own ? own.func_149637_q(state) : superSolidCube(block, state);
    }

    /** 1.13 {@code Block.func_149637_q(state)}: a full cube of a material that blocks movement. */
    @SuppressWarnings("deprecation")
    public static boolean superSolidCube(Object block, BlockState state) {
        return state.blocksMotion() && isFullCube(state);
    }

    public static boolean isNormalCube(BlockState state) {
        return isNormalCube(state.getBlock(), state);
    }

    public static boolean isNormalCube(Object block, BlockState state) {
        return block instanceof NormalCube own ? own.func_149721_r(state) : superNormalCube(block, state);
    }

    /** 1.13 {@code Block.isNormalCube(state)}: an opaque full cube that gives no redstone power itself; 1.21.1 keeps the first part per block. */
    public static boolean superNormalCube(Object block, BlockState state) {
        return state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !state.isSignalSource();
    }

    /** {@code super.isFullCube(state)}: asked while the state's cache is filled, so not through the state. */
    public static boolean superFullCube(Object block, BlockState state) {
        return Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
    }

    /** A 1.13 block class with {@code isFullCube(state)}. */
    public interface FullCube {
        boolean func_149686_d(BlockState state);
    }

    /** A 1.13 block class with {@code getAmbientOcclusionLightValue(state)}. */
    public interface LightValue {
        float func_185485_f(BlockState state);
    }

    /** 1.21.1's {@code getShadeBrightness} of a 1.13 block that answers one of the two: the game's own goes by the collision shape and asks neither. */
    public static float shade(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        return block instanceof LightValue own ? own.func_185485_f(state) : superShade(block, state);
    }

    /** {@code super.getAmbientOcclusionLightValue(state)}: 1.13's {@code Block} darkened smooth light beside full cubes of a material that blocks movement. */
    @SuppressWarnings("deprecation")
    public static float superShade(Object block, BlockState state) {
        return state.blocksMotion() && (block instanceof FullCube own ? own.func_149686_d(state) : superFullCube(block, state)) ? 0.2F : 1.0F;
    }

    /** {@code state.getAmbientOcclusionLightValue()}. */
    public static float shade(BlockState state) {
        return state.getShadeBrightness(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static float shade(Object block, BlockState state) {
        return shade(state);
    }

    /** A 1.13 block class with {@code getBlockFaceShape(world, state, pos, side)}. */
    public interface FaceShape {
        BlockFaceShape1132 func_193383_a(BlockGetter level, BlockState state, BlockPos pos, Direction side);
    }

    public static BlockFaceShape1132 superFaceShape(Object block, BlockGetter level, BlockState state, BlockPos pos, Direction side) {
        return BlockFaceShape1132.SOLID;
    }

    public static BlockFaceShape1132 faceShape(Object block, BlockGetter level, BlockState state, BlockPos pos, Direction side) {
        return faceShape(state, level, pos, side);
    }

    /** {@code state.getBlockFaceShape(world, pos, side)}. */
    public static BlockFaceShape1132 faceShape(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        if (state.getBlock() instanceof FaceShape old) return old.func_193383_a(level, state, pos, side);
        if (state.isFaceSturdy(level, pos, side)) return BlockFaceShape1132.SOLID;
        return state.isFaceSturdy(level, pos, side, net.minecraft.world.level.block.SupportType.CENTER) ? BlockFaceShape1132.CENTER : BlockFaceShape1132.UNDEFINED;
    }

    /** The support shape of a block that names its face shapes: a slab on each solid side, a post on a side that only carries things in its middle. */
    public static VoxelShape supportShape(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        FaceShape faces = (FaceShape) block;
        VoxelShape out = Shapes.empty();
        int solid = 0;
        for (Direction side : Direction.values()) {
            BlockFaceShape1132 shape = faces.func_193383_a(level, state, pos, side);
            if (shape == null || shape == BlockFaceShape1132.UNDEFINED || shape == BlockFaceShape1132.BOWL) continue;
            if (shape == BlockFaceShape1132.SOLID) solid++;
            out = Shapes.or(out, slab(side, switch (shape) {
                case SOLID -> 0;
                case CENTER_BIG, MIDDLE_POLE_THICK -> 4;
                case CENTER, MIDDLE_POLE -> 6;
                default -> 7;
            }));
        }
        return solid == 6 ? Shapes.block() : out;
    }

    /** A plate one pixel thick on {@code side}, {@code inset} pixels in from the block's edges. */
    private static VoxelShape slab(Direction side, int inset) {
        double a = inset;
        double b = 16 - inset;
        return switch (side) {
            case DOWN -> Block.box(a, 0, a, b, 1, b);
            case UP -> Block.box(a, 15, a, b, 16, b);
            case NORTH -> Block.box(a, a, 0, b, b, 1);
            case SOUTH -> Block.box(a, a, 15, b, b, 16);
            case WEST -> Block.box(0, a, a, 1, b, b);
            case EAST -> Block.box(15, a, a, 16, b, b);
        };
    }

    // ------------------------------------------------------------------ drops (loot tables since 1.14)

    /** A 1.13 block class with {@code getItemDropped(state, world, pos, fortune)}. */
    public interface DropItem {
        ItemLike func_199769_a(BlockState state, Level level, BlockPos pos, int fortune);
    }

    /** A 1.13 block class with {@code quantityDropped(state, random)}. */
    public interface DropCount {
        int func_196264_a(BlockState state, Random random);
    }

    /** A 1.13 block class with Forge's {@code getDrops(state, drops, world, pos, fortune)}. */
    public interface DropList {
        void getDrops(BlockState state, NonNullList<ItemStack> drops, Level level, BlockPos pos, int fortune);
    }

    /** A 1.13 block class with {@code quantityDropped(state, fortune, world, pos, random)}: the count with fortune. */
    public interface DropBonus {
        int func_196251_a(BlockState state, int fortune, Level level, BlockPos pos, Random random);
    }

    /** 1.13 leaves with {@code getSaplingDropChance(state)}: one in so many. */
    public interface SaplingChance {
        int func_196472_i(BlockState state);
    }

    /** 1.13 leaves with {@code dropApple(world, pos, state, chance)}, which puts its item into the world itself. */
    public interface AppleDrop {
        void func_196474_a(Level level, BlockPos pos, BlockState state, int chance);
    }

    /**
     * The drops of a 1.13 mod's block that has no loot table, or null when the block is not such a mod's: 1.13 mods ship none, a block dropped itself (or
     * what its class says) without one.
     */
    public static List<ItemStack> withoutTable(Block block, BlockState state, LootParams.Builder params) {
        var name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        return org.kylebeep.legacyconnector.util.LegacyCallers.registeredBy(name.getNamespace()).startsWith("1.13") ? drops(block, state, params, false) : null;
    }

    /** 1.21.1's {@code getDrops(state, params)} of a 1.13 block that decides its drops in code. */
    public static List<ItemStack> drops(Object block, BlockState state, LootParams.Builder params) {
        return drops(block, state, params, true);
    }

    /** {@code askTable}: false when the block's loot table is what turned out to be missing. */
    private static List<ItemStack> drops(Object block, BlockState state, LootParams.Builder params, boolean askTable) {
        ServerLevel level = params.getLevel();
        Vec3 origin = params.getOptionalParameter(LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? BlockPos.ZERO : BlockPos.containing(origin);
        ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        // harvestBlock: silk touch gave the block's silk touch item where the block allowed it
        if (enchantment(level, tool, Enchantments.SILK_TOUCH) > 0 && silkHarvest(block)) {
            ItemStack silk = BlockQueries1132.silkTouchDrop(block, state);
            return silk == null || silk.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(silk));
        }
        // shears took leaves whole (Forge's IShearable, asked when they start on the block)
        if (block instanceof LeavesBlock leaves && tool != null && tool.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHEARS_DIG)) {
            return new ArrayList<>(List.of(new ItemStack(leaves)));
        }
        int fortune = enchantment(level, tool, Enchantments.FORTUNE);
        var ownDrop = ownDrop(block);
        if (ownDrop != null) {
            // dropBlockAsItemWithChance of the mod: it puts its items into the world itself
            Float blast = params.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS);
            org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(ownDrop, block, state, level, pos, blast == null ? 1.0F : 1.0F / blast, fortune);
            return new ArrayList<>();
        }
        NonNullList<ItemStack> drops = NonNullList.create();
        if (askTable) callDrops(block, state, drops, level, pos, fortune);
        else plainDrops(block, state, drops, level, pos, fortune);
        // dropBlockAsItemWithChance: an explosion left each stack with a chance of 1 / radius
        Float radius = params.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS);
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack stack : drops) {
            if (!stack.isEmpty() && (radius == null || level.random.nextFloat() <= 1.0F / radius)) out.add(stack);
        }
        return out;
    }

    /** {@code block.getDrops(state, drops, world, pos, fortune)}. */
    public static void callDrops(Object block, BlockState state, NonNullList<ItemStack> drops, Level level, BlockPos pos, int fortune) {
        if (block instanceof DropList list) list.getDrops(state, drops, level, pos, fortune);
        else if (!(block instanceof DropItem) && !(block instanceof DropCount) && !(block instanceof DropBonus) && level instanceof ServerLevel server) {
            drops.addAll(Block.getDrops(state, server, pos, level.getBlockEntity(pos)));   // a block of a later version or the game: its loot table
        } else plainDrops(block, state, drops, level, pos, fortune);
    }

    /** {@code super.getDrops(state, drops, world, pos, fortune)}: Forge's own, over the two methods above. */
    public static void plainDrops(Object block, BlockState state, NonNullList<ItemStack> drops, Level level, BlockPos pos, int fortune) {
        plainDrops(block, state, drops, level, pos, fortune, Random1182.random(level.random));
    }

    static void plainDrops(Object block, BlockState state, NonNullList<ItemStack> drops, Level level, BlockPos pos, int fortune, Random random) {
        if (block instanceof LeavesBlock) {
            int chance = block instanceof SaplingChance s ? s.func_196472_i(state) : superSaplingChance(block, state);
            if (random.nextInt(Math.max(1, withFortune(chance, fortune, 2, 10))) == 0) {
                ItemLike sapling = block instanceof DropItem d ? d.func_199769_a(state, level, pos, fortune) : superDropItem(block, state, level, pos, fortune);
                if (sapling != null) drops.add(new ItemStack(sapling));
            }
            if (block instanceof AppleDrop a) a.func_196474_a(level, pos, state, withFortune(200, fortune, 10, 40));
            return;
        }
        if (block instanceof NetherWartBlock && !(block instanceof DropItem) && !(block instanceof DropCount)) {
            int warts = 1;
            if (state.getValue(NetherWartBlock.AGE) >= 3) {
                warts = 2 + random.nextInt(3);
                if (fortune > 0) warts += random.nextInt(fortune + 1);
            }
            for (int i = 0; i < warts; i++) drops.add(new ItemStack(Items.NETHER_WART));
            return;
        }
        int count = dropBonus(block, state, fortune, level, pos, random);
        for (int i = 0; i < count; i++) {
            ItemLike item = block instanceof DropItem d ? d.func_199769_a(state, level, pos, fortune) : superDropItem(block, state, level, pos, fortune);
            if (item != null) drops.add(new ItemStack(item));
        }
        if (block instanceof CropBlock crop && crop.getAge(state) >= crop.getMaxAge()) { // a ripe one: up to 3 seeds more, and one for each fortune level
            for (int i = 0; i < 3 + fortune; i++) if (random.nextInt(2 * crop.getMaxAge()) <= crop.getAge(state)) drops.add(new ItemStack(seeds(crop)));
            if (block instanceof net.minecraft.world.level.block.PotatoBlock && random.nextInt(50) == 0) drops.add(new ItemStack(Items.POISONOUS_POTATO));
        }
    }

    // ------------------------------------------------------------------ crops

    private static ItemLike seeds(CropBlock crop) {
        var seeds = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.resolved(CropBlock.class, "getBaseSeedId", java.lang.invoke.MethodType.methodType(ItemLike.class));
        ItemLike item = (ItemLike) org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(seeds, crop);
        return item == null ? Items.AIR : item;
    }

    /** {@code crop.getCropsItem()}: what a ripe crop gives. */
    public static ItemLike cropItem(Object crop) {
        var own = BlockQueries1132.own(crop, "func_199773_g", ItemLike.class);
        return own != null ? (ItemLike) org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own, crop) : superCropItem(crop);
    }

    /** What the game's own class answers: carrots, potatoes and beetroots had a class each. */
    public static ItemLike superCropItem(Object crop) {
        if (crop instanceof net.minecraft.world.level.block.CarrotBlock) return Items.CARROT;
        if (crop instanceof net.minecraft.world.level.block.PotatoBlock) return Items.POTATO;
        if (crop instanceof net.minecraft.world.level.block.BeetrootBlock) return Items.BEETROOT;
        return Items.WHEAT;
    }

    // ------------------------------------------------------------------ silk touch

    /** {@code block.canSilkHarvest()}. */
    public static boolean silkHarvest(Object block) {
        var own = BlockQueries1132.own(block, "func_149700_E", boolean.class);
        return own != null ? (Boolean) org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own, block) : superSilkHarvest(block);
    }

    /** Forge 25's {@code block.canSilkHarvest(state, level, pos, player)}, which asked the block's own. */
    public static boolean silkHarvest(net.minecraft.world.level.block.Block block, BlockState state, net.minecraft.world.level.LevelReader level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player) {
        return silkHarvest(block);
    }

    /** The game's own: a full cube without a tile entity, no slab; glass, panes, webs, snow layers, turtle eggs, ender chests and corals too. */
    public static boolean superSilkHarvest(Object block) {
        if (block instanceof SlabBlock) return false;
        if (block instanceof TransparentBlock || block instanceof net.minecraft.world.level.block.IronBarsBlock || block instanceof net.minecraft.world.level.block.WebBlock
                || block instanceof net.minecraft.world.level.block.SnowLayerBlock || block instanceof net.minecraft.world.level.block.TurtleEggBlock
                || block instanceof net.minecraft.world.level.block.EnderChestBlock || block instanceof net.minecraft.world.level.block.BaseCoralPlantTypeBlock) return true;
        BlockState state = ((Block) block).defaultBlockState();
        return !state.hasBlockEntity() && isFullCube(state);
    }

    /** A leaf's chance (one in so many) after fortune: lowered by {@code step << fortune}, down to {@code least}. */
    static int withFortune(int chance, int fortune, int step, int least) {
        return fortune > 0 ? Math.max(least, chance - (step << fortune)) : chance;
    }

    /** {@code block.getItemDropped(state, world, pos, fortune)}. */
    public static ItemLike dropItem(Object block, BlockState state, Level level, BlockPos pos, int fortune) {
        return block instanceof DropItem d ? d.func_199769_a(state, level, pos, fortune) : superDropItem(block, state, level, pos, fortune);
    }

    /** {@code state.dropBlockAsItem(world, pos, fortune)}. */
    public static void dropAsItem(BlockState state, Level level, BlockPos pos, int fortune) {
        dropWithChance(state.getBlock(), state, level, pos, 1.0F, fortune);
    }

    /** {@code getItemDropped} of the game's own block classes: a sapling from leaves, nothing from the second half of a door, tall plant or bed, else the block. */
    public static ItemLike superDropItem(Object block, BlockState state, Level level, BlockPos pos, int fortune) {
        if (block instanceof LeavesBlock) return Items.OAK_SAPLING;
        if (block instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) return Items.AIR;
        if (block instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) return Items.AIR;
        if (block instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.FOOT) return Items.AIR;
        if (block instanceof CropBlock crop) return crop.getAge(state) >= crop.getMaxAge() ? cropItem(crop) : seeds(crop);
        if (block instanceof net.minecraft.world.level.block.VineBlock || block instanceof net.minecraft.world.level.block.CakeBlock) return Items.AIR;
        if (block instanceof net.minecraft.world.level.block.DeadBushBlock) return Items.STICK;
        return (Block) block;
    }

    /** {@code quantityDropped} of the game's own block classes: two from a double slab, none from glass, a sapling from one leaf in twenty. */
    public static int superDropCount(Object block, BlockState state, Random random) {
        if (block instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) return 2;
        if (block instanceof TransparentBlock) return 0;
        if (block instanceof LeavesBlock) return random.nextInt(20) == 0 ? 1 : 0;
        if (block instanceof net.minecraft.world.level.block.DeadBushBlock) return random.nextInt(3);
        return 1;
    }

    /** {@code block.quantityDropped(state, fortune, world, pos, random)}. */
    public static int dropBonus(Object block, BlockState state, int fortune, Level level, BlockPos pos, Random random) {
        return block instanceof DropBonus b ? b.func_196251_a(state, fortune, level, pos, random) : superDropBonus(block, state, fortune, level, pos, random);
    }

    /** The game's own: the plain count, times up to fortune + 1 for an ore that drops something else than itself. */
    public static int superDropBonus(Object block, BlockState state, int fortune, Level level, BlockPos pos, Random random) {
        int count = block instanceof DropCount c ? c.func_196264_a(state, random) : superDropCount(block, state, random);
        if (fortune <= 0 || !(block instanceof DropExperienceBlock ore)) return count;
        ItemLike item = block instanceof DropItem d ? d.func_199769_a(state, level, pos, fortune) : ore;
        if (item == null || item.asItem() == ore.asItem()) return count;
        return count * (Math.max(0, random.nextInt(fortune + 2) - 1) + 1);
    }

    public static int superSaplingChance(Object block, BlockState state) {
        return 20;
    }

    /** Only the game's own oak and dark oak leaves dropped apples. */
    public static void superApple(Object block, Level level, BlockPos pos, BlockState state, int chance) {}

    /** {@code block.dropBlockAsItemWithChance(state, world, pos, chance, fortune)}: its drops into the world, each with that chance. */
    public static void dropWithChance(Object block, BlockState state, Level level, BlockPos pos, float chance, int fortune) {
        var own = ownDrop(block);
        if (own != null) org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own, block, state, level, pos, chance, fortune);
        else superDropWithChance(block, state, level, pos, chance, fortune);
    }

    private static java.lang.invoke.MethodHandle ownDrop(Object block) {
        return BlockQueries1132.own(block, "func_196255_a", void.class, BlockState.class, Level.class, BlockPos.class, float.class, int.class);
    }

    /** The game's own. A block with a method of its own is asked by that name from the loot table's place too, so its super call must not go back there. */
    public static void superDropWithChance(Object block, BlockState state, Level level, BlockPos pos, float chance, int fortune) {
        if (level.isClientSide) return;
        NonNullList<ItemStack> drops = NonNullList.create();
        if (ownDrop(block) == null) callDrops(block, state, drops, level, pos, fortune);
        else if (block instanceof DropList list) list.getDrops(state, drops, level, pos, fortune);
        else plainDrops(block, state, drops, level, pos, fortune);
        for (ItemStack stack : drops) if (!stack.isEmpty() && level.random.nextFloat() <= chance) Block.popResource(level, pos, stack);
    }

    private static int enchantment(ServerLevel level, ItemStack tool, ResourceKey<Enchantment> key) {
        if (tool == null || tool.isEmpty()) return 0;
        Holder<Enchantment> holder = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key).orElse(null);
        return holder == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(holder, tool);
    }

    /** Flowers had no effect in a suspicious stew before 1.14. */
    public static net.minecraft.world.item.component.SuspiciousStewEffects noStew() {
        return net.minecraft.world.item.component.SuspiciousStewEffects.EMPTY;
    }
}
