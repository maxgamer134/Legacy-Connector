package legacyconnector.v1_7_10.net.minecraft.block;

/**
 * Generated shell of the 1.7.10 class {@code net.minecraft.block.BlockDoublePlant}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour. Vanilla-specific logic is not ported yet.
 * Regenerate with tools/gen_vanilla_shims.py; replace with a hand-written class to add behaviour.
 */
public class BlockDoublePlant extends legacyconnector.v1_7_10.net.minecraft.block.BlockBush implements legacyconnector.v1_7_10.net.minecraft.block.IGrowable,
        legacyconnector.v1_7_10.net.minecraftforge.common.IShearable {
    public BlockDoublePlant(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected BlockDoublePlant(legacyconnector.v1_7_10.net.minecraft.block.material.Material material) {
        super(material);
    }

    /** As 1.7.10's constructor: breaks at once and sounds like grass. */
    public BlockDoublePlant() {
        this(legacyconnector.v1_7_10.net.minecraft.block.material.Material.plants);
        setHardness(0.0F);
        setStepSound(soundTypeGrass);
        setBlockName("doublePlant");
    }

    /** The plant types by the low three metadata bits; bit 3 marks the upper half. */
    public static final String[] field_149892_a = {"sunflower", "syringa", "grass", "fern", "rose", "paeonia"};
    protected legacyconnector.v1_7_10.net.minecraft.util.IIcon[] doublePlantBottomIcons;
    protected legacyconnector.v1_7_10.net.minecraft.util.IIcon[] doublePlantTopIcons;
    protected legacyconnector.v1_7_10.net.minecraft.util.IIcon[] sunflowerIcons;

    /** Whether the metadata is the upper half's. */
    public static boolean func_149887_c(int meta) {
        return (meta & 8) != 0;
    }

    /** The plant type of a lower half's metadata. */
    public static int func_149890_d(int meta) {
        return meta & 7;
    }

    /** Forge's rule as it was: the upper half's metadata (its bit 3 set) with 3 or 4 in the low bits, which is the half's facing, not its plant. */
    @Override
    public boolean isShearable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        int type = func_149890_d(meta);
        return func_149887_c(meta) && (type == 3 || type == 4);
    }

    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item,
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int fortune) {
        java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> ret = new java.util.ArrayList<>();
        int type = func_149890_d(world.getBlockMetadata(x, y, z));
        if (type == 3 || type == 2) {
            ret.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 2, type == 3 ? 2 : 1));
        }
        return ret;
    }

    /** The plant type at the position, read from the lower half. */
    public int func_149885_e(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        return !func_149887_c(meta) ? meta & 7 : world.getBlockMetadata(x, y - 1, z) & 7;
    }

    /** The icon of a plant type's upper or lower half. */
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon func_149888_a(boolean top, int type) {
        legacyconnector.v1_7_10.net.minecraft.util.IIcon[] icons = top ? doublePlantTopIcons : doublePlantBottomIcons;
        if (icons != null && type >= 0 && type < icons.length && icons[type] != null) return icons[type];
        if (type < 0 || type >= field_149892_a.length) type = 0;
        return mcc$vanillaIcon("double_plant_" + field_149892_a[type] + (top ? "_top" : "_bottom"));
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIcon(int side, int meta) {
        return func_149887_c(meta) ? func_149888_a(false, 0) : func_149888_a(false, meta & 7);
    }

    @Override
    public void registerBlockIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        doublePlantBottomIcons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[field_149892_a.length];
        doublePlantTopIcons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[field_149892_a.length];
        for (int i = 0; i < field_149892_a.length; ++i) {
            doublePlantBottomIcons[i] = register.registerIcon(getTextureName() + "_" + field_149892_a[i] + "_bottom");
            doublePlantTopIcons[i] = register.registerIcon(getTextureName() + "_" + field_149892_a[i] + "_top");
        }
        sunflowerIcons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[] {register.registerIcon(getTextureName() + "_sunflower_front"),
                register.registerIcon(getTextureName() + "_sunflower_back")};
    }

    /** Places the plant: the lower half with its type and the upper half (metadata 8) above it. */
    public void func_149889_c(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int type, int flags) {
        if (mcc$vanilla != null) {
            // the modern upper half is its own plant's (metadata 8 alone would flatten to a sunflower top)
            var lower = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(this, type);
            var half = net.minecraft.world.level.block.DoublePlantBlock.HALF;
            if (lower.hasProperty(half)) {
                if (world.setBlock(x, y, z, this, type, flags) && world.mcc$level() != null) {
                    world.mcc$level().setBlock(new net.minecraft.core.BlockPos(x, y + 1, z),
                            lower.setValue(half, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), flags);
                }
                return;
            }
        }
        world.setBlock(x, y, z, this, type, flags);
        world.setBlock(x, y + 1, z, this, 8, flags);
    }

    @Override
    public boolean canFertilize(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, boolean isClient) {
        int type = func_149885_e(world, x, y, z);
        return type != 2 && type != 3;
    }

    @Override
    public boolean shouldFertilize(legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random random, int x, int y, int z) {
        return true;
    }

    @Override
    public void fertilize(legacyconnector.v1_7_10.net.minecraft.world.World world, java.util.Random random, int x, int y, int z) {
        dropBlockAsItem(world, x, y, z, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(this, 1, func_149885_e(world, x, y, z)));
    }

    /** The sunflower head's front (0) and back (1) icons. */
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$sunflowerIcon(int side) {
        if (sunflowerIcons != null && sunflowerIcons[side] != null) return sunflowerIcons[side];
        return mcc$vanillaIcon(side == 0 ? "double_plant_sunflower_front" : "double_plant_sunflower_back");
    }

    // ------------------------------------------------------------------ what a mod's tall plant inherits; the game's are asked in their modern blocks

    @Override
    public void setBlockBoundsBasedOnState(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (mcc$vanilla != null) super.setBlockBoundsBasedOnState(world, x, y, z);
        else setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    /** It needs the block above as well. */
    @Override
    public boolean canPlaceBlockAt(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return world.isAirBlock(x, y + 1, z) && super.canPlaceBlockAt(world, x, y, z);
    }

    /** The upper half stands on the lower one, the lower one on its ground and under the upper one. */
    @Override
    public boolean canBlockStay(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) != this) return super.canBlockStay(world, x, y, z);
        if (func_149887_c(world.getBlockMetadata(x, y, z))) return world.getBlock(x, y - 1, z) == this;
        return world.getBlock(x, y + 1, z) == this && super.canBlockStay(world, x, y, z);
    }

    @Override
    protected void checkAndDropBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (mcc$vanilla != null) {
            super.checkAndDropBlock(world, x, y, z);
            return;
        }
        if (canBlockStay(world, x, y, z)) return;
        int meta = world.getBlockMetadata(x, y, z);
        if (!func_149887_c(meta)) {
            dropBlockAsItem(world, x, y, z, meta, 0);
            if (world.getBlock(x, y + 1, z) == this) world.setBlock(x, y + 1, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
        }
        world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
    }

    /** The upper half, tall grass and large ferns drop nothing. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.item.Item getItemDropped(int meta, java.util.Random random, int fortune) {
        if (mcc$vanilla != null) return super.getItemDropped(meta, random, fortune);
        int type = func_149890_d(meta);
        return func_149887_c(meta) || type == 3 || type == 2 ? null : legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(this);
    }

    @Override
    public int damageDropped(int meta) {
        if (mcc$vanilla != null) return super.damageDropped(meta);
        return func_149887_c(meta) ? 0 : meta & 7;
    }

    @Override
    public int getDamageValue(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        return mcc$vanilla != null ? super.getDamageValue(world, x, y, z) : func_149885_e(world, x, y, z);
    }

    /** The upper half goes on top, with the way the placer looks. */
    @Override
    public void onBlockPlacedBy(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase placer, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (mcc$vanilla != null) {
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockPlacedBy")) return; // a mod's block running in a vanilla one
            var level = mcc$gameLevel(world, x, y, z);
            if (level != null) org.kylebeep.legacyconnector.core.GameBlockCalls.placed(level, new net.minecraft.core.BlockPos(x, y, z), null);
            return;
        }
        int facing = (((int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(placer) * 4.0F / 360.0F + 0.5D) & 3) + 2) % 4;
        world.setBlock(x, y + 1, z, this, 8 | facing, 2);
    }

    /** Breaking one half takes the other: the lower half's drops come with it, in creative mode none. */
    @Override
    public void onBlockHarvested(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.superToVanilla(this, "onBlockHarvested")) return; // a mod's block running in a vanilla one: the game removes the other half itself
        if (player != null) {
            boolean creative = legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities);
            if (func_149887_c(meta)) {
                if (world.getBlock(x, y - 1, z) == this) {
                    int lower = world.getBlockMetadata(x, y - 1, z);
                    int type = func_149890_d(lower);
                    if (creative) {
                        world.setBlockToAir(x, y - 1, z);
                    } else if (type != 3 && type != 2) {
                        world.breakBlock(x, y - 1, z, true);
                    } else {
                        if (!world.isRemote && mcc$shears(player)) mcc$shorn(world, x, y, z, lower);
                        world.setBlockToAir(x, y - 1, z);
                    }
                }
            } else if (mcc$vanilla == null && creative && world.getBlock(x, y + 1, z) == this) { // the game's upper half goes by itself and drops nothing
                world.setBlock(x, y + 1, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, 0, 2);
            }
        }
        super.onBlockHarvested(world, x, y, z, meta, player);
    }

    /** Shears turn the lower half of tall grass and large ferns into two of the small ones. */
    @Override
    public void harvestBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z, int meta) {
        if (mcc$vanilla == null && !world.isRemote && player != null && mcc$shears(player) && !func_149887_c(meta) && mcc$shorn(world, x, y, z, meta)) return;
        super.harvestBlock(world, player, x, y, z, meta);
    }

    private static boolean mcc$shears(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        var held = player.getCurrentEquippedItem();
        return held != null && held.getItem() == legacyconnector.v1_7_10.net.minecraft.init.Items.shears;
    }

    private boolean mcc$shorn(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int meta) {
        int type = func_149890_d(meta);
        if (type != 3 && type != 2) return false;
        dropBlockAsItem(world, x, y, z, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, 2, type == 3 ? 2 : 1));
        return true;
    }

    @Override
    public void getSubBlocks(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        if (mcc$vanilla != null || doublePlantBottomIcons == null) super.getSubBlocks(item, tab, list);
        else for (int i = 0; i < doublePlantBottomIcons.length; ++i) list.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, i));
    }

    /** Only tall grass and large ferns take the biome's colour. */
    @Override
    public int colorMultiplier(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (mcc$vanilla != null) return super.colorMultiplier(world, x, y, z);
        int type = func_149885_e(world, x, y, z);
        return type != 2 && type != 3 ? 16777215 : world.getBiomeGenForCoords(x, z).getBiomeGrassColor(x, y, z);
    }
}
