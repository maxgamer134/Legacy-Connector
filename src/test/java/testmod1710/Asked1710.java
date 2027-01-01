package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/** Blocks, an item and chunk providers of a 1.7.10 mod whose answers change while the game runs. */
public final class Asked1710 {
    private Asked1710() {}

    /** Drops things its own way and gives experience. */
    public static class Payer extends Block {
        public final List<Integer> paid = new ArrayList<>();
        public int harvested;

        public Payer() {
            super(Material.rock);
        }

        @Override
        public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
            harvested++;
        }

        @Override
        public int getExpDrop(IBlockAccess world, int metadata, int fortune) {
            return 9;
        }

        @Override
        public void dropXpOnBlockBreak(World world, int x, int y, int z, int amount) {
            paid.add(amount);
        }
    }

    public static class Tooled extends Block {
        public String tool = "pickaxe";
        public int level;

        public Tooled() {
            super(Material.rock);
        }

        @Override
        public String getHarvestTool(int metadata) {
            return tool;
        }

        @Override
        public int getHarvestLevel(int metadata) {
            return level;
        }
    }

    /** Only a ray that stops at liquids meets it. */
    public static class Ghost extends Block {
        public Ghost() {
            super(Material.rock);
        }

        @Override
        public boolean canCollideCheck(int meta, boolean includeLiquid) {
            return includeLiquid;
        }
    }

    public static class Plain extends Block {
        public Plain() {
            super(Material.rock);
        }
    }

    public static class Portal extends Block {
        public Portal() {
            super(Material.portal);
        }
    }

    /** A thin block with a collision box of its own. */
    public static class Boxed extends Block {
        public Boxed(Material material) {
            super(material);
            setBlockBounds(0, 0, 0, 1, 0.0625F, 1);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.0625D, z + 1);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    /** Used up by the first block it breaks. */
    public static class Breaker extends Item {
        public final List<String> asked = new ArrayList<>();

        @Override
        public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase entity) {
            asked.add("destroyed");
            ItemStack.mcc$set$stackSize(stack, ItemStack.mcc$get$stackSize(stack) - 1);
            return true;
        }
    }

    /** A pickaxe like the game's: the base class does the wear. */
    public static class Pick extends legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe {
        public Pick() {
            super(Item.ToolMaterial.IRON);
        }
    }

    /** What nearly every mod's provider says to the question. */
    public static class Idle implements IChunkProvider {
        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public String makeString() {
            return "";
        }

        @Override
        public int getLoadedChunkCount() {
            return 0;
        }

        @Override
        public boolean unloadQueuedChunks() {
            return false;
        }
    }

    /** A block of nothing but its material. */
    public static class Of extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        public Of(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
            super(material);
        }
    }

    public static class Rungs extends legacyconnector.v1_7_10.net.minecraft.block.BlockLadder {}

    public static class Flame extends legacyconnector.v1_7_10.net.minecraft.block.BlockTorch {}

    /** Has a low box of its own whatever its material. */
    public static class Low extends Of {
        public Low(Material material) {
            super(material);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.5, z + 1);
        }

        @Override
        public boolean isOpaqueCube() {
            return false;
        }
    }

    /** A whole cube that gives power. */
    public static class Powering extends Of {
        public Powering() {
            super(Material.iron);
        }

        @Override
        public boolean canProvidePower() {
            return true;
        }
    }

    /** Says its material itself, as a mod that wants its own answer does. */
    public static class SaysItself extends Of {
        public SaysItself() {
            super(Material.iron);
        }

        @Override
        public Material getMaterial() {
            return Material.circuits;
        }
    }

    /** A ladder that hands on the material of a vanilla one. */
    public static class OwnRungs extends Rungs {
        @Override
        public Material getMaterial() {
            return Material.circuits;
        }
    }

    /** A pillar by class only. */
    public static class Cable extends legacyconnector.v1_7_10.net.minecraft.block.BlockRotatedPillar {
        public Cable(Material material) {
            super(material);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.IIcon getSideIcon(int meta) {
            return null;
        }
    }

    /** Gives itself and what it holds as many mods do: itself with the drops, the contents when it breaks. */
    public static class Holder extends Of {
        public final List<String> gave = new ArrayList<>();

        public Holder() {
            super(Material.circuits);
        }

        public static class Tile extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {
            public int items;
        }

        @Override
        public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
            gave.add("itself, holding " + ((Tile) world.getTileEntity(x, y, z)).items);
            return new ArrayList<>();
        }

        @Override
        public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
            gave.add("its " + ((Tile) world.getTileEntity(x, y, z)).items);
        }
    }

    /** A material that blocks movement only while it is shut. */
    public static class Gate extends legacyconnector.v1_7_10.net.minecraft.block.material.Material {
        public boolean shut;
        public int asked;

        public Gate() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.MapColor.pinkColor);
        }

        @Override
        public boolean blocksMovement() {
            asked++;
            return shut;
        }
    }

    /** Stops entities by a box of its own, whatever its material says. */
    public static class BoxedCube extends Of {
        public BoxedCube(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
            super(material);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        }
    }

    public static class Forgets extends Idle {
        public int calls;
        public boolean fails;

        @Override
        public boolean unloadQueuedChunks() {
            calls++;
            if (fails) throw new IllegalStateException("on purpose");
            return false;
        }
    }
}
