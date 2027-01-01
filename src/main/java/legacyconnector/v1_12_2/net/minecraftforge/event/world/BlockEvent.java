package legacyconnector.v1_12_2.net.minecraftforge.event.world;

import java.util.EnumSet;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Cancelable;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;

/**
 * Forge's block events. BreakEvent, PlaceEvent, HarvestDropsEvent, NeighborNotifyEvent and FarmlandTrampleEvent are posted from their
 * modern counterparts (see {@code WorldEvents1122}); cancelling them cancels the modern action.
 */
public class BlockEvent extends Event {
    private final World world;
    private final BlockPos pos;
    private final IBlockState state;

    public BlockEvent(World world, BlockPos pos, IBlockState state) {
        this.pos = pos;
        this.world = world;
        this.state = state;
    }

    public World getWorld() {
        return world;
    }

    public BlockPos getPos() {
        return pos;
    }

    public IBlockState getState() {
        return state;
    }

    /** The drops of a broken block; handlers change the list and the chance each one drops. */
    public static class HarvestDropsEvent extends BlockEvent {
        private final int fortuneLevel;
        private final List<ItemStack> drops;
        private final boolean isSilkTouching;
        private float dropChance;
        private final EntityPlayer harvester;

        public HarvestDropsEvent(World world, BlockPos pos, IBlockState state, int fortuneLevel, float dropChance, List<ItemStack> drops,
                EntityPlayer harvester, boolean isSilkTouching) {
            super(world, pos, state);
            this.fortuneLevel = fortuneLevel;
            this.dropChance = dropChance;
            this.drops = drops;
            this.isSilkTouching = isSilkTouching;
            this.harvester = harvester;
        }

        public int getFortuneLevel() {
            return fortuneLevel;
        }

        public List<ItemStack> getDrops() {
            return drops;
        }

        public boolean isSilkTouching() {
            return isSilkTouching;
        }

        public float getDropChance() {
            return dropChance;
        }

        public void setDropChance(float dropChance) {
            this.dropChance = dropChance;
        }

        public EntityPlayer getHarvester() {
            return harvester;
        }
    }

    @Cancelable
    public static class BreakEvent extends BlockEvent {
        private final EntityPlayer player;
        private int exp;

        public BreakEvent(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            super(world, pos, state);
            this.player = player;
            this.exp = mcc$exp(world, pos, state, player);
        }

        /** What the block gives this player: nothing when the player cannot harvest it or takes it with silk touch. */
        private static int mcc$exp(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            if (world == null || state == null || player == null) return 0;
            var block = state.getBlock();
            try {
                if (!legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.canHarvestBlock(block, player, world, pos)) return 0;
                var tool = player.getHeldItemMainhand();
                if (block.canSilkHarvest(world, pos, world.getBlockState(pos), player) && legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper
                        .getEnchantmentLevel(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.SILK_TOUCH, tool) > 0) {
                    return 0;
                }
                Integer asked = org.kylebeep.legacyconnector.v1_20_1.migrate.BlockExperience1201.askedOf(world::mcc$level, pos.mcc$modern(), block);
                if (asked != null) return asked;
                return block.getExpDrop(state, world, pos, legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper
                        .getEnchantmentLevel(legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FORTUNE, tool));
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 getExpDrop", block, e);
                return 0;
            }
        }

        public EntityPlayer getPlayer() {
            return player;
        }

        public int getExpToDrop() {
            return isCanceled() ? 0 : exp;
        }

        public void setExpToDrop(int exp) {
            this.exp = exp;
            mcc$expSet = true;
        }

        private boolean mcc$expSet;

        /** Whether a handler decided the experience. */
        public boolean mcc$expSet() {
            return mcc$expSet;
        }
    }

    /** A block placed by any entity (or by nothing: a null entity); {@link PlaceEvent} is the player's placement. */
    @Cancelable
    public static class EntityPlaceEvent extends BlockEvent {
        private final Entity entity;
        private final legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot;
        private final IBlockState placedBlock;
        private final IBlockState placedAgainst;

        public EntityPlaceEvent(legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, IBlockState placedAgainst, Entity entity) {
            this(blockSnapshot == null ? null : blockSnapshot.getWorld(), blockSnapshot == null ? null : blockSnapshot.getPos(),
                    blockSnapshot == null || blockSnapshot.getWorld() == null ? null : blockSnapshot.getWorld().getBlockState(blockSnapshot.getPos()),
                    blockSnapshot, placedAgainst, entity);
        }

        /** The modern placement as the legacy event: the world, position and placed state are known directly. */
        public EntityPlaceEvent(World world, BlockPos pos, IBlockState placed, legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot,
                IBlockState placedAgainst, Entity entity) {
            super(world, pos, placed);
            this.entity = entity;
            this.blockSnapshot = blockSnapshot;
            this.placedBlock = placed;
            this.placedAgainst = placedAgainst;
        }

        public Entity getEntity() {
            return entity;
        }

        public legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot getBlockSnapshot() {
            return blockSnapshot;
        }

        public IBlockState getPlacedBlock() {
            return placedBlock;
        }

        public IBlockState getPlacedAgainst() {
            return placedAgainst;
        }
    }

    @Cancelable
    public static class PlaceEvent extends EntityPlaceEvent {
        private final EntityPlayer player;
        private final EnumHand hand;

        /** 1.8: one hand. */
        public PlaceEvent(legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, IBlockState placedAgainst, EntityPlayer player) {
            this(blockSnapshot, placedAgainst, player, EnumHand.MAIN_HAND);
        }

        public PlaceEvent(legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, IBlockState placedAgainst, EntityPlayer player, EnumHand hand) {
            this(blockSnapshot == null ? null : blockSnapshot.getWorld(), blockSnapshot == null ? null : blockSnapshot.getPos(),
                    blockSnapshot == null || blockSnapshot.getWorld() == null ? null : blockSnapshot.getWorld().getBlockState(blockSnapshot.getPos()),
                    blockSnapshot, placedAgainst, player, hand);
        }

        /** The modern placement as the legacy event: the world, position and placed state are known directly. */
        public PlaceEvent(World world, BlockPos pos, IBlockState placed, legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot blockSnapshot, IBlockState placedAgainst, EntityPlayer player, EnumHand hand) {
            super(world, pos, placed, blockSnapshot, placedAgainst, player);
            this.player = player;
            this.hand = hand;
        }

        public EntityPlayer getPlayer() {
            return player;
        }

        public EnumHand getHand() {
            return hand;
        }

        /** 1.11.2: the stack in the placing hand (1.12 kept only the hand). */
        public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getItemInHand() {
            return player == null || hand == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : player.getHeldItem(hand);
        }
    }

    @Cancelable
    public static class MultiPlaceEvent extends PlaceEvent {
        private final List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> blockSnapshots;

        public MultiPlaceEvent(List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> blockSnapshots, IBlockState placedAgainst, EntityPlayer player, EnumHand hand) {
            super(blockSnapshots == null || blockSnapshots.isEmpty() ? null : blockSnapshots.get(0), placedAgainst, player, hand);
            this.blockSnapshots = blockSnapshots;
        }

        public List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> getReplacedBlockSnapshots() {
            return blockSnapshots;
        }
    }

    /** Several blocks placed at once by an entity that is no player, or by nothing. */
    @Cancelable
    public static class EntityMultiPlaceEvent extends EntityPlaceEvent {
        private final List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> blockSnapshots;

        public EntityMultiPlaceEvent(List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> blockSnapshots, IBlockState placedAgainst, Entity entity) {
            super(blockSnapshots.get(0), placedAgainst, entity);
            this.blockSnapshots = com.google.common.collect.ImmutableList.copyOf(blockSnapshots);
        }

        public List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> getReplacedBlockSnapshots() {
            return blockSnapshots;
        }
    }

    /** A flowing fluid between two sources is about to become a source: the result DENY stops it, ALLOW forces it. */
    @Event.HasResult
    public static class CreateFluidSourceEvent extends BlockEvent {
        public CreateFluidSourceEvent(World world, BlockPos pos, IBlockState state) {
            super(world, pos, state);
        }
    }

    @Cancelable
    public static class NeighborNotifyEvent extends BlockEvent {
        private final EnumSet<EnumFacing> notifiedSides;
        private final boolean forceRedstoneUpdate;

        public NeighborNotifyEvent(World world, BlockPos pos, IBlockState state, EnumSet<EnumFacing> notifiedSides, boolean forceRedstoneUpdate) {
            super(world, pos, state);
            this.notifiedSides = notifiedSides;
            this.forceRedstoneUpdate = forceRedstoneUpdate;
        }

        public EnumSet<EnumFacing> getNotifiedSides() {
            return notifiedSides;
        }

        public boolean getForceRedstoneUpdate() {
            return forceRedstoneUpdate;
        }
    }

    @Cancelable
    public static class FarmlandTrampleEvent extends BlockEvent {
        private final Entity entity;
        private final float fallDistance;

        public FarmlandTrampleEvent(World world, BlockPos pos, IBlockState state, float fallDistance, Entity entity) {
            super(world, pos, state);
            this.entity = entity;
            this.fallDistance = fallDistance;
        }

        public Entity getEntity() {
            return entity;
        }

        public float getFallDistance() {
            return fallDistance;
        }
    }

    /** A nether portal is about to be lit in a frame; cancelling it leaves the frame empty. */
    @Cancelable
    public static class PortalSpawnEvent extends BlockEvent {
        private final legacyconnector.v1_12_2.net.minecraft.block.BlockPortal.Size size;

        public PortalSpawnEvent(World world, BlockPos pos, IBlockState state, legacyconnector.v1_12_2.net.minecraft.block.BlockPortal.Size size) {
            super(world, pos, state);
            this.size = size;
        }

        public legacyconnector.v1_12_2.net.minecraft.block.BlockPortal.Size getPortalSize() {
            return size;
        }
    }

    /** Crop growth (Forge's CropGrowEvent): Pre may deny or allow a growth step. */
    public static class CropGrowEvent extends BlockEvent {
        public CropGrowEvent(World world, BlockPos pos, IBlockState state) {
            super(world, pos, state);
        }

        @Event.HasResult
        public static class Pre extends CropGrowEvent {
            public Pre(World world, BlockPos pos, IBlockState state) {
                super(world, pos, state);
            }
        }

        public static class Post extends CropGrowEvent {
            private final IBlockState originalState;

            public Post(World world, BlockPos pos, IBlockState original, IBlockState state) {
                super(world, pos, state);
                this.originalState = original;
            }

            public IBlockState getOriginalState() {
                return originalState;
            }
        }
    }

    /** Forge: flowing fluid is about to place a block (lava meeting water makes stone, cobblestone, obsidian); the new state may be replaced. */
    @Cancelable
    public static class FluidPlaceBlockEvent extends BlockEvent {
        private final BlockPos liquidPos;
        private IBlockState newState;
        private final IBlockState origState;

        public FluidPlaceBlockEvent(World world, BlockPos pos, BlockPos liquidPos, IBlockState state) {
            super(world, pos, state);
            this.liquidPos = liquidPos;
            this.newState = state;
            this.origState = world == null ? state : world.getBlockState(pos);
        }

        public BlockPos getLiquidPos() {
            return liquidPos;
        }

        public IBlockState getNewState() {
            return newState;
        }

        public void setNewState(IBlockState state) {
            this.newState = state;
        }

        public IBlockState getOriginalState() {
            return origState;
        }
    }
}
