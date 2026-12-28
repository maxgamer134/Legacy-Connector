package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers;
import legacyconnector.v1_12_2.net.minecraft.block.BlockSkull;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull;
import legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 skull item: the metadata is the kind (skeleton, wither, zombie, player, creeper, dragon), a player's has its owner in {@code SkullOwner}. */
public class ItemSkull extends Item {
    private static final String[] SKULL_TYPES = {"skeleton", "wither", "zombie", "char", "creeper", "dragon"};

    public ItemSkull() {
        setCreativeTab(CreativeTabs.DECORATIONS);
        setMaxDamage(0);
        setHasSubtypes(true);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World worldIn, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (mcc$vanillaModern != null) return super.onItemUse(player, worldIn, pos, hand, facing, hitX, hitY, hitZ); // the game's own item
        if (facing == EnumFacing.DOWN) return EnumActionResult.FAIL;
        if (worldIn.getBlockState(pos).getBlock().isReplaceable(worldIn, pos)) {
            facing = EnumFacing.UP;
            pos = pos.down();
        }
        if (!worldIn.getBlockState(pos).getBlock().isReplaceable(worldIn, pos)) {
            if (!worldIn.getBlockState(pos).getMaterial().isSolid() && !worldIn.isSideSolid(pos, facing, true)) return EnumActionResult.FAIL;
            pos = pos.offset(facing);
        }
        ItemStack itemstack = player.getHeldItem(hand);
        if (!player.canPlayerEdit(pos, facing, itemstack) || !Blocks.SKULL.canPlaceBlockAt(worldIn, pos)) return EnumActionResult.FAIL;
        if (worldIn.isRemote) return EnumActionResult.SUCCESS;
        worldIn.setBlockState(pos, Blocks.SKULL.getDefaultState().withProperty(BlockSkull.FACING, facing), 11);
        int turn = facing == EnumFacing.UP ? MathHelper.floor((double) (Entity.mcc$get$rotationYaw(player) * 16.0F / 360.0F) + 0.5D) & 15 : 0;
        if (worldIn.getTileEntity(pos) instanceof TileEntitySkull skull) {
            if (itemstack.getMetadata() == 3) {
                com.mojang.authlib.GameProfile owner = null;
                NBTTagCompound tag = itemstack.getTagCompound();
                if (tag != null && tag.hasKey("SkullOwner", 10)) owner = NBTUtil.readGameProfileFromNBT(tag.getCompoundTag("SkullOwner"));
                else if (tag != null && tag.hasKey("SkullOwner", 8) && !tag.getString("SkullOwner").isBlank()) owner = mcc$named(tag.getString("SkullOwner"));
                skull.setPlayerProfile(owner);
            } else {
                skull.setType(itemstack.getMetadata());
            }
            skull.setSkullRotation(turn);
            Blocks.SKULL.checkWitherSpawn(worldIn, pos, skull);
        }
        if (player instanceof EntityPlayerMP mp) CriteriaTriggers.PLACED_BLOCK.trigger(mp, pos, itemstack);
        itemstack.shrink(1);
        return EnumActionResult.SUCCESS;
    }

    /** A profile known by its name only: 1.12.2's had no id, today's may not lack one. */
    private static com.mojang.authlib.GameProfile mcc$named(String name) {
        return new com.mojang.authlib.GameProfile(net.minecraft.util.Util.NIL_UUID, name);
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (isInCreativeTab(tab)) for (int i = 0; i < SKULL_TYPES.length; ++i) items.add(new ItemStack(this, 1, i));
    }

    @Override
    public int getMetadata(int damage) {
        return damage;
    }

    @Override
    protected String defaultKey(ItemStack stack) {
        int kind = stack.mcc$rawDamage();
        return super.getUnlocalizedName() + "." + SKULL_TYPES[kind < 0 || kind >= SKULL_TYPES.length ? 0 : kind];
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        NBTTagCompound tag = stack.getMetadata() == 3 ? stack.getTagCompound() : null;
        if (tag != null && tag.hasKey("SkullOwner", 8)) return I18n.translateToLocalFormatted("item.skull.player.name", tag.getString("SkullOwner"));
        if (tag != null && tag.hasKey("SkullOwner", 10) && tag.getCompoundTag("SkullOwner").hasKey("Name", 8)) {
            return I18n.translateToLocalFormatted("item.skull.player.name", tag.getCompoundTag("SkullOwner").getString("Name"));
        }
        return super.getItemStackDisplayName(stack);
    }

    @Override
    public boolean updateItemStackNBT(NBTTagCompound nbt) {
        super.updateItemStackNBT(nbt);
        if (!nbt.hasKey("SkullOwner", 8) || nbt.getString("SkullOwner").isBlank()) return false;
        nbt.setTag("SkullOwner", NBTUtil.writeGameProfile(new NBTTagCompound(), TileEntitySkull.updateGameProfile(mcc$named(nbt.getString("SkullOwner")))));
        return true;
    }
}
