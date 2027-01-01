package testmod1122;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Blocks, items and damage of a 1.12.2 mod whose answers change while the game runs. */
public final class Asked1122 {
    private Asked1122() {}

    /** Leaves that pass the question for their layer on to the game's own. */
    public static class AskingLeaves extends OwnLeaves {
        @Override
        public BlockRenderLayer getRenderLayer() {
            return legacyconnector.v1_12_2.net.minecraft.init.Blocks.LEAVES.getRenderLayer();
        }
    }

    /** Leaves on the game's class, whose mod tells them the graphics level itself. */
    public static class OwnLeaves extends legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves {
        @Override
        public legacyconnector.v1_12_2.net.minecraft.block.BlockPlanks.EnumType getWoodType(int meta) {
            return null;
        }

        @Override
        public List<ItemStack> onSheared(ItemStack item, IBlockAccess world, BlockPos pos, int fortune) {
            return List.of();
        }
    }

    /** Drops things its own way and gives experience. */
    public static class Payer extends Block {
        public final List<Integer> paid = new ArrayList<>();
        public int harvested;

        public Payer() {
            super(Material.ROCK);
        }

        @Override
        public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity te, ItemStack stack) {
            harvested++;
        }

        @Override
        public int getExpDrop(IBlockState state, IBlockAccess world, BlockPos pos, int fortune) {
            return 9;
        }

        @Override
        public void dropXpOnBlockBreak(World world, BlockPos pos, int amount) {
            paid.add(amount);
        }
    }

    /** Gives 9 while it stands in the world and 1 when it is gone; drops its things its own way. */
    public static class Standing extends Payer {
        public int asked;

        @Override
        public int getExpDrop(IBlockState state, IBlockAccess world, BlockPos pos, int fortune) {
            asked++;
            return world.getBlockState(pos).getBlock() == this ? 9 : 1;
        }
    }

    public static class Tooled extends Block {
        public String tool = "pickaxe";
        public int level;

        public Tooled() {
            super(Material.ROCK);
        }

        @Override
        public String getHarvestTool(IBlockState state) {
            return tool;
        }

        @Override
        public int getHarvestLevel(IBlockState state) {
            return level;
        }
    }

    /** Only a ray that stops at liquids meets it. */
    public static class Ghost extends Block {
        public Ghost() {
            super(Material.ROCK);
        }

        @Override
        public boolean canCollideCheck(IBlockState state, boolean hitIfLiquid) {
            return hitIfLiquid;
        }
    }

    public static class Plain extends Block {
        public Plain() {
            super(Material.ROCK);
        }
    }

    /** A material that blocks movement only while it is shut. */
    public static class Gate extends legacyconnector.v1_12_2.net.minecraft.block.material.MaterialLiquid {
        public boolean shut;
        public int asked;

        public Gate() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.MapColor.PINK);
        }

        @Override
        public boolean blocksMovement() {
            asked++;
            return shut;
        }
    }

    /** A pool of a mod's fluid: half full, and empty once it is drained. */
    public static class Pool extends Block implements legacyconnector.v1_12_2.net.minecraftforge.fluids.IFluidBlock {
        private final legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid fluid;
        public boolean drained;

        public Pool(legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid fluid) {
            super(Material.WATER);
            this.fluid = fluid;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid getFluid() {
            return fluid;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack drain(World world, BlockPos pos, boolean doDrain) {
            if (doDrain) drained = true;
            return new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(fluid, 500);
        }

        @Override
        public boolean canDrain(World world, BlockPos pos) {
            return !drained;
        }

        @Override
        public float getFilledPercentage(World world, BlockPos pos) {
            return drained ? 0.0F : 0.5F;
        }
    }

    /** A rail: iron, two sixteenths high, with no offset. */
    public static class Thin extends Block {
        public Thin(Material material) {
            super(material);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
            return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(0.0D, 0.0D, 0.0D, 1.0D, 0.125D, 1.0D);
        }
    }

    public static class Rungs extends legacyconnector.v1_12_2.net.minecraft.block.BlockLadder {}

    public static class Flame extends legacyconnector.v1_12_2.net.minecraft.block.BlockTorch {}

    /** Has a low box of its own whatever its material. */
    public static class Low extends Of {
        public Low(Material material) {
            super(material);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(0, 0, 0, 1, 0.5, 1);
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) {
            return false;
        }
    }

    /** Says its material itself, as a mod that wants its own answer does. */
    public static class SaysItself extends Of {
        public SaysItself() {
            super(Material.IRON);
        }

        @Override
        public Material getMaterial(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return Material.CIRCUITS;
        }
    }

    /** A ladder that hands on the material of a vanilla one. */
    public static class OwnRungs extends Rungs {
        @Override
        public Material getMaterial(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
            return Material.CIRCUITS;
        }
    }

    /** A pillar by class only. */
    public static class Cable extends legacyconnector.v1_12_2.net.minecraft.block.BlockRotatedPillar {
        public Cable(Material material) {
            super(material);
        }
    }

    /** Gives itself and what it holds as many mods do: itself with the drops, the contents when it breaks. */
    public static class Holder extends Of {
        public final List<String> gave = new ArrayList<>();

        public Holder() {
            super(Material.CIRCUITS);
        }

        public static class Tile extends TileEntity {
            public int items;
        }

        @Override
        public void getDrops(legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
            gave.add("itself, holding " + ((Tile) world.getTileEntity(pos)).items);
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            gave.add("its " + ((Tile) world.getTileEntity(pos)).items);
        }
    }

    /** A block of nothing but its material: the whole cube stops an entity, as in Block.getCollisionBoundingBox. */
    public static class Of extends Block {
        public Of(Material material) {
            super(material);
        }
    }

    public static class Hider extends Block {
        public boolean hides;
        public final List<String> asked = new ArrayList<>();

        public Hider() {
            super(Material.ROCK);
        }

        @Override
        public boolean doesSideBlockRendering(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing face) {
            asked.add(pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + face.name());
            return hides;
        }
    }

    public static class Shifty extends Block {
        public EnumOffsetType type = EnumOffsetType.NONE;

        public Shifty() {
            this(Material.PLANTS);
        }

        public Shifty(Material material) {
            super(material);
        }

        @Override
        public EnumOffsetType getOffsetType() {
            return type;
        }
    }

    public static class Layered extends Block {
        public BlockRenderLayer layer = BlockRenderLayer.SOLID;
        public final List<String> asked = new ArrayList<>();

        public Layered() {
            super(Material.ROCK);
        }

        @Override
        public boolean canRenderInLayer(IBlockState state, BlockRenderLayer asking) {
            return asking == layer;
        }

        @Override
        public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
            asked.add("actual");
            return state;
        }

        @Override
        public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
            asked.add("extended");
            return state;
        }
    }

    /** Says the same layer every time. */
    public static class Leafy extends Block {
        public Leafy() {
            super(Material.LEAVES);
        }

        @Override
        public BlockRenderLayer getRenderLayer() {
            return BlockRenderLayer.CUTOUT;
        }
    }

    public static class Changing extends Leafy {
        public boolean fancy;

        @Override
        public BlockRenderLayer getRenderLayer() {
            return fancy ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID;
        }
    }

    /** Used up by the first block it breaks, and asked whether a click goes to the block. */
    public static class Breaker extends Item {
        public final List<String> asked = new ArrayList<>();
        public boolean bypass;

        @Override
        public boolean onBlockDestroyed(ItemStack stack, World world, IBlockState state, BlockPos pos, EntityLivingBase entity) {
            asked.add("destroyed");
            stack.shrink(1);
            return true;
        }

        @Override
        public boolean doesSneakBypassUse(ItemStack stack, IBlockAccess world, BlockPos pos, EntityPlayer player) {
            asked.add("sneak");
            return bypass;
        }
    }

    /** A pickaxe like the game's: the base class does the wear. */
    public static class Pick extends legacyconnector.v1_12_2.net.minecraft.item.ItemPickaxe {
        public Pick() {
            super(Item.ToolMaterial.IRON);
        }
    }

    /** Damage from a place. */
    public static class Beam extends DamageSource {
        public Vec3d from;

        public Beam(Vec3d from) {
            super("beam");
            this.from = from;
        }

        @Override
        public Vec3d getDamageLocation() {
            return from;
        }
    }
}
