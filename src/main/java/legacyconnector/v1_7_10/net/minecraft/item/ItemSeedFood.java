package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable;

/** A food that is also a seed (carrots, potatoes): planted on the soil it grows the crop block. */
public class ItemSeedFood extends ItemFood implements IPlantable {
    private Block crop;
    private final Block soil;

    public ItemSeedFood(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.crop = null;
        this.soil = null;
    }

    public ItemSeedFood(int heal, float saturation, Block crop, Block soil) {
        super(heal, saturation, false);
        this.crop = crop;
        this.soil = soil;
    }

    /** 1.4.7 to 1.6.4: crop and soil by block id, looked up when asked (the blocks may be made after the item). */
    public ItemSeedFood(int heal, float saturation, int cropId, int soilId) {
        this(heal, saturation, null, null);
        this.mcc$cropById = legacyconnector.v1_6_4.net.minecraft.util.Ids.lazyBlock(cropId);
    }

    private java.util.function.Supplier<Block> mcc$cropById;

    /** Vanilla's carrot and potato name their crop when asked (the blocks do not exist yet when items are created), as {@link ItemSeeds} does. */
    private Block crop() {
        if (crop == null && mcc$cropById != null) crop = mcc$cropById.get();
        if (crop == null && mcc$vanilla != null) {
            crop = switch (mcc$vanilla.legacyName()) {
                case "minecraft:carrot" -> legacyconnector.v1_7_10.net.minecraft.init.Blocks.carrots;
                case "minecraft:potato" -> legacyconnector.v1_7_10.net.minecraft.init.Blocks.potatoes;
                default -> null;
            };
        }
        return crop;
    }

    /** Vanilla 1.7.10: plants the crop on the top face of soil that sustains it, consuming one item. */
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        Block crop = crop();
        if (side != 1 || crop == null) return false;
        if (!player.canPlayerEdit(x, y, z, side, stack) || !player.canPlayerEdit(x, y + 1, z, side, stack)) return false;
        Block ground = world.getBlock(x, y, z);
        if (ground == null || !ground.canSustainPlant(world, x, y, z, ForgeDirection.UP, this) || !world.isAirBlock(x, y + 1, z)) return false;
        world.setBlock(x, y + 1, z, crop);
        stack.mcc$setCount(stack.mcc$count() - 1);
        return true;
    }

    @Override
    public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
        return EnumPlantType.Crop;
    }

    @Override
    public Block getPlant(IBlockAccess world, int x, int y, int z) {
        return crop();
    }

    @Override
    public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
        return 0;
    }
}
