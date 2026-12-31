package testmod1122;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemPickaxe;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Hooks of 1.12.2 blocks and tools for OldAnswers1122Test. */
public final class OldAnswers1122 {
    private OldAnswers1122() {}

    /** Notes what it is told. */
    public static class Listener extends Block {
        public final List<String> told = new ArrayList<>();

        public Listener() {
            super(Material.ROCK);
        }

        @Override
        public void onEntityWalk(World world, BlockPos pos, Entity entity) {
            told.add("walked");
        }

        @Override
        public void onBlockHarvested(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            told.add("harvested");
        }
    }

    /** A pickaxe that takes cloth and nothing else. */
    public static class ClothPick extends ItemPickaxe {
        public ClothPick() {
            super(Item.ToolMaterial.DIAMOND);
        }

        @Override
        public boolean canHarvestBlock(IBlockState state) {
            return state.getMaterial() == Material.CLOTH;
        }
    }

    public static class Pick extends ItemPickaxe {
        public Pick() {
            super(Item.ToolMaterial.DIAMOND);
        }
    }
}
