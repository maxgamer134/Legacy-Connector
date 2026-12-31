package legacyconnector.v1_7_10.net.minecraft.block;

/** The flower pot; RenderBlocks draws the plant its tile entity holds inside it (render type 33). */
public class BlockFlowerPot extends BlockContainer {
    public BlockFlowerPot(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public BlockFlowerPot() {
        super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits);
        setBlockBoundsForItemRender();
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack(legacyconnector.v1_7_10.net.minecraft.block.Block block, int damage) {
        return new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(block, 1, damage);
    }

    /** 1.4.7/1.5 Forge: the plant a pot of the given metadata (1 to 11) holds; null for an empty pot. */
    public static legacyconnector.v1_7_10.net.minecraft.item.ItemStack getPlantForMeta(int meta) {
        switch (meta) {
            case 1: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower, 0);
            case 2: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower, 0);
            case 3: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling, 0);
            case 4: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling, 1);
            case 5: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling, 2);
            case 6: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling, 3);
            case 7: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_mushroom, 0);
            case 8: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.brown_mushroom, 0);
            case 9: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.cactus, 0);
            case 10: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.deadbush, 0);
            case 11: return stack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 2);
            default: return null;
        }
    }

    /** The inverse of {@link #getPlantForMeta}: the pot metadata for a plant stack, 0 when it cannot be potted. */
    public static int getMetaForPlant(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (stack == null || stack.getItem() == null) return 0;
        for (int meta = 1; meta <= 11; meta++) {
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack plant = getPlantForMeta(meta);
            if (plant != null && plant.getItem() == stack.getItem() && plant.getItemDamage() == stack.getItemDamage()) return meta;
        }
        return 0;
    }

    @Override
    public void setBlockBoundsForItemRender() {
        float h = 0.375F;
        float r = h / 2.0F;
        setBlockBounds(0.5F - r, 0.0F, 0.5F - r, 0.5F + r, h, 0.5F + r);
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 33;
    }

    @Override
    public boolean isFlowerPot() {
        return true;
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
        // a mod's pot too: the metadata it is written with names the plant
        var full = org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.state(140, meta & 15);
        var plant = full.getBlock() instanceof net.minecraft.world.level.block.FlowerPotBlock pot ? pot.getPotted().defaultBlockState() : null;
        if (plant == null || plant.isAir()) return new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot(null, 0);
        return new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(
                org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(plant)), org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(plant));
    }

    /** In creative the pot is emptied first, so nothing of the plant is left to drop. */
    @Override
    public void onBlockHarvested(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        super.onBlockHarvested(world, x, y, z, meta, player);
        if (mcc$vanilla != null || !legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) return;
        if (world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot pot) pot.func_145964_a(null, 0);
    }

    // ------------------------------------------------------------------ what a mod's pot inherits; the game's is asked in its modern block

    private static legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot mcc$pot(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        return world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot pot ? pot : null;
    }

    /** What a pot takes: flowers, cactus, mushrooms, saplings, dead bushes and ferns. */
    private static boolean mcc$takes(legacyconnector.v1_7_10.net.minecraft.block.Block plant, int damage) {
        return plant != null && (plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.yellow_flower || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_flower || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.cactus || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.brown_mushroom
                || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_mushroom || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.sapling || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.deadbush || plant == legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass && damage == 2);
    }

    @Override
    public boolean onBlockActivated(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanilla != null) return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
        var held = player.inventory.getCurrentItem();
        if (held == null || !(held.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock)) return false;
        var pot = mcc$pot(world, x, y, z);
        if (pot == null || pot.getFlowerPotItem() != null) return false;
        if (!mcc$takes(legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(held.getItem()), held.getItemDamage())) return false;
        pot.func_145964_a(held.getItem(), held.getItemDamage());
        pot.markDirty();
        if (!world.setBlockMetadataWithNotify(x, y, z, held.getItemDamage(), 2)) world.markBlockForUpdate(x, y, z);
        if (!legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
            held.mcc$setCount(held.mcc$count() - 1);
            if (held.mcc$count() <= 0) player.inventory.setInventorySlotContents(legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.mcc$get$currentItem(player.inventory), null);
        }
        return true;
    }

    /** A middle click picks the plant, or the pot when it is empty. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItem(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.getItem(world, x, y, z);
        var pot = mcc$pot(world, x, y, z);
        return pot != null && pot.getFlowerPotItem() != null ? pot.getFlowerPotItem() : legacyconnector.v1_7_10.net.minecraft.init.Items.flower_pot;
    }

    @Override
    public int getDamageValue(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.getDamageValue(world, x, y, z);
        var pot = mcc$pot(world, x, y, z);
        return pot != null && pot.getFlowerPotItem() != null ? pot.getFlowerPotData() : 0;
    }

    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && (mcc$vanilla != null || legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z));
    }

    @Override
    public void onNeighborBlockChange(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block neighbor) {
        if (mcc$vanilla != null) {
            super.onNeighborBlockChange(world, x, y, z, neighbor);
        } else if (!legacyconnector.v1_7_10.net.minecraft.world.World.doesBlockHaveSolidTopSurface(world, x, y - 1, z)) {
            dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        return mcc$vanilla != null ? super.getItemDropped(meta, random, fortune) : legacyconnector.v1_7_10.net.minecraft.init.Items.flower_pot;
    }

    /** The pot and its plant. */
    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> getDrops(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int metadata, int fortune) {
        var drops = super.getDrops(world, x, y, z, metadata, fortune);
        var pot = mcc$vanilla != null || world == null ? null : mcc$pot(world, x, y, z);
        if (pot != null && pot.getFlowerPotItem() != null) drops.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(pot.getFlowerPotItem(), 1, pot.getFlowerPotData()));
        return drops;
    }

    /** Forge: a pot that is harvested stays until its drops, which its tile entity knows, are out. */
    @Override
    public boolean removedByPlayer(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        return mcc$vanilla == null && willHarvest || super.removedByPlayer(world, player, x, y, z, willHarvest);
    }

    @Override
    public void harvestBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, meta);
        if (mcc$vanilla == null) world.setBlockToAir(x, y, z);
    }
}
