package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;

/** 1.7.10 seeds: an item that plants its crop block on top of its soil block. */
public class ItemSeeds extends Item implements IPlantable {
    private Block field_150925_a;
    private Block field_150184_b;

    /** Vanilla seeds are the modern items; the crop block is looked up lazily (the blocks do not exist yet when items are created). */
    public ItemSeeds(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public ItemSeeds(Block crops, Block soil) {
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabMaterials);
        this.field_150925_a = crops;
        this.field_150184_b = soil;
    }

    /** Up to 1.6.4: crop and soil by block id, looked up when asked (the blocks may be made after the item). */
    public ItemSeeds(int cropId, int soilId) {
        this(null, null);
        this.mcc$cropById = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(cropId);
        this.mcc$soilById = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(soilId);
    }

    private java.util.function.Supplier<Block> mcc$cropById;
    private java.util.function.Supplier<Block> mcc$soilById;

    private Block crops() {
        if (field_150925_a == null && mcc$cropById != null) field_150925_a = mcc$cropById.get();
        if (field_150925_a == null && mcc$vanilla != null) {
            field_150925_a = switch (mcc$vanilla.legacyName()) {
                case "minecraft:wheat_seeds" -> Blocks.wheat;
                case "minecraft:pumpkin_seeds" -> Blocks.pumpkin_stem;
                case "minecraft:melon_seeds" -> Blocks.melon_stem;
                case "minecraft:nether_wart" -> Blocks.nether_wart;
                default -> null;
            };
        }
        return field_150925_a;
    }

    /** The crop block the seeds were made with, for the id field of 1.4.7 to 1.6.4. */
    public Block mcc$crop() {
        return crops();
    }

    private Block soil() {
        if (field_150184_b == null && mcc$soilById != null) field_150184_b = mcc$soilById.get();
        if (field_150184_b == null && mcc$vanilla != null) {
            field_150184_b = mcc$vanilla.legacyName().equals("minecraft:nether_wart") ? Blocks.soul_sand : Blocks.farmland;
        }
        return field_150184_b;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        Block crops = crops();
        if (side != 1 || crops == null) return false;
        if (!player.canPlayerEdit(x, y, z, side, stack) || !player.canPlayerEdit(x, y + 1, z, side, stack)) return false;
        Block ground = world.getBlock(x, y, z);
        boolean soil = ground == soil()
                || ground != null && ground.canSustainPlant(world, x, y, z, ForgeDirection.UP, this);
        if (!soil || !world.isAirBlock(x, y + 1, z)) return false;
        world.setBlock(x, y + 1, z, crops);
        stack.mcc$setCount(stack.mcc$count() - 1);
        return true;
    }

    @Override
    public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
        return crops() == Blocks.nether_wart ? EnumPlantType.Nether : EnumPlantType.Crop;
    }

    @Override
    public Block getPlant(IBlockAccess world, int x, int y, int z) {
        return crops();
    }

    @Override
    public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
        return 0;
    }
}
