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
