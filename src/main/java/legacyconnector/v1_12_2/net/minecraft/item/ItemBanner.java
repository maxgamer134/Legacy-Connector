package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers;
import legacyconnector.v1_12_2.net.minecraft.block.BlockStandingSign;
import legacyconnector.v1_12_2.net.minecraft.block.BlockWallSign;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;

/** 1.12.2 banner item: the static helpers mods use to make banners and read their colours (stored in {@code BlockEntityTag}: {@code Base}, {@code Patterns}). */
public class ItemBanner extends ItemBlock {
    public ItemBanner() {
        super(Blocks.STANDING_BANNER);
        this.maxStackSize = 16;
        setCreativeTab(CreativeTabs.DECORATIONS);
        setHasSubtypes(true);
        setMaxDamage(0);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World worldIn, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        var games = mcc$placeGames(player, worldIn, pos, hand, facing, hitX, hitY, hitZ);
        if (games != null) return games;
        IBlockState state = worldIn.getBlockState(pos);
        boolean replaceable = state.getBlock().isReplaceable(worldIn, pos);
        if (facing == EnumFacing.DOWN || !state.getMaterial().isSolid() && !replaceable || replaceable && facing != EnumFacing.UP) return EnumActionResult.FAIL;
        pos = pos.offset(facing);
        ItemStack itemstack = player.getHeldItem(hand);
        if (!player.canPlayerEdit(pos, facing, itemstack) || !Blocks.STANDING_BANNER.canPlaceBlockAt(worldIn, pos)) return EnumActionResult.FAIL;
        if (worldIn.isRemote) return EnumActionResult.SUCCESS;
        if (replaceable) pos = pos.down();
        if (facing == EnumFacing.UP) {
            int turn = MathHelper.floor((double) ((Entity.mcc$get$rotationYaw(player) + 180.0F) * 16.0F / 360.0F) + 0.5D) & 15;
            worldIn.setBlockState(pos, Blocks.STANDING_BANNER.getDefaultState().withProperty(BlockStandingSign.ROTATION, turn), 3);
        } else {
            worldIn.setBlockState(pos, Blocks.WALL_BANNER.getDefaultState().withProperty(BlockWallSign.FACING, facing), 3);
        }
        if (worldIn.getTileEntity(pos) instanceof TileEntityBanner banner) banner.setItemValues(itemstack, false);
        if (player instanceof EntityPlayerMP mp) CriteriaTriggers.PLACED_BLOCK.trigger(mp, pos, itemstack);
        itemstack.shrink(1);
        return EnumActionResult.SUCCESS;
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        return I18n.translateToLocal("item.banner." + getBaseColor(stack).getUnlocalizedName() + ".name");
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (isInCreativeTab(tab)) for (EnumDyeColor color : EnumDyeColor.values()) items.add(makeBanner(color, null));
    }

    /** A banner of the base colour with the given pattern list (compounds of {@code Pattern} and {@code Color}), or none. */
    public static ItemStack makeBanner(EnumDyeColor color, NBTTagList patterns) {
        ItemStack banner = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.BANNER, 1, color.getDyeDamage());
        if (patterns != null && !patterns.isEmpty()) banner.getOrCreateSubCompound("BlockEntityTag").setTag("Patterns", patterns.copy());
        return banner;
    }

    /**
     * The pattern lines of a banner's tooltip (at most six, "Pattern Colour" as the language file names them), read from
     * {@code BlockEntityTag.Patterns}; the 1.12 {@code ItemBanner} adds them from its own {@code addInformation}.
     */
    public static void appendHoverTextFromTileEntityTag(ItemStack stack, java.util.List<String> tooltip) {
        NBTTagCompound tag = stack.getSubCompound("BlockEntityTag");
        if (tag == null || !tag.hasKey("Patterns")) return;
        NBTTagList patterns = tag.getTagList("Patterns", 10);
        for (int i = 0; i < patterns.tagCount() && i < 6; i++) {
            NBTTagCompound entry = patterns.getCompoundTagAt(i);
            EnumDyeColor color = EnumDyeColor.byDyeDamage(entry.getInteger("Color") & 15);
            legacyconnector.v1_12_2.net.minecraft.tileentity.BannerPattern pattern =
                    legacyconnector.v1_12_2.net.minecraft.tileentity.BannerPattern.byHash(entry.getString("Pattern"));
            if (pattern != null) {
                tooltip.add(legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(
                        "item.banner." + pattern.getFileName() + "." + color.getUnlocalizedName()));
            }
        }
    }

    @Override
    public void addInformation(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.List<String> tooltip,
            legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flagIn) {
        appendHoverTextFromTileEntityTag(stack, tooltip);
    }

    /** The banner's base colour: its metadata, or what a stack of 1.8 to 1.10 says in its tag. */
    public static EnumDyeColor getBaseColor(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && tag.hasKey("BlockEntityTag", 10) && tag.getCompoundTag("BlockEntityTag").hasKey("Base", 99)) {
            return EnumDyeColor.byDyeDamage(tag.getCompoundTag("BlockEntityTag").getInteger("Base") & 15);
        }
        return EnumDyeColor.byDyeDamage(stack.mcc$rawDamage() & 15);
    }

    /** 1.8: the cloth has the base colour, the pole none. */
    @Override
    public int getColorFromItemStack(ItemStack stack, int renderPass) {
        return renderPass == 0 ? 16777215 : getBaseColor(stack).getMapColor().colorValue;
    }
}
