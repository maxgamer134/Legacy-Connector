package legacyconnector.v1_7_10.net.minecraft.item;

/** Mob heads: skeleton, wither skeleton, zombie, player (profile in the stack tag), creeper. */
public class ItemSkull extends Item {
    private static final String[] skullTypes = {"skeleton", "wither", "zombie", "char", "creeper"};

    public ItemSkull(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public ItemSkull() {
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabDecorations);
        setMaxDamage(0);
        setHasSubtypes(true);
    }

    @Override
    public int getMetadata(int damage) {
        return damage;
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        int meta = stack.getItemDamage();
        if (meta < 0 || meta >= skullTypes.length) meta = 0;
        return super.getUnlocalizedName() + "." + skullTypes[meta];
    }

    public static final String[] field_94587_a = {"skeleton", "wither", "zombie", "steve", "creeper"};
    private legacyconnector.v1_7_10.net.minecraft.util.IIcon[] mcc$icons;

    @Override
    public void registerIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerIcons(register);
            return;
        }
        mcc$icons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[field_94587_a.length];
        for (int i = 0; i < field_94587_a.length; ++i) mcc$icons[i] = register.registerIcon(getIconString() + "_" + field_94587_a[i]);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIconFromDamage(int damage) {
        if (mcc$vanilla != null || mcc$icons == null) return super.getIconFromDamage(damage);
        return mcc$icons[damage < 0 || damage >= skullTypes.length ? 0 : damage];
    }

    /** A head with an owner is the owner's. */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (!mcc$vanillaShell() && stack.getItemDamage() == 3 && stack.hasTagCompound()) {
            var tag = stack.getTagCompound();
            String owner = null;
            if (tag.hasKey("SkullOwner", 10)) {
                var profile = legacyconnector.v1_7_10.net.minecraft.nbt.NBTUtil.readGameProfileFromNBT(tag.getCompoundTag("SkullOwner"));
                if (profile != null) owner = profile.getName();
            } else if (tag.hasKey("SkullOwner", 8)) {
                owner = tag.getString("SkullOwner");
            }
            if (owner != null) return legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocalFormatted("item.skull.player.name", owner);
        }
        return super.getItemStackDisplayName(stack);
    }

    /** Puts the game's head block on the ground or a wall, with this kind, the owner and the way the player looks. */
    @Override
    public boolean onItemUse(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side,
            float hitX, float hitY, float hitZ) {
        if (mcc$vanillaShell()) return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        if (world.getBlock(x, y, z).isReplaceable(world, x, y, z) && side != 0) {
            side = 1;
            --y;
        }
        if (side == 0) return false;
        if (!world.getBlock(x, y, z).getMaterial().isSolid()
                && !world.isSideSolid(x, y, z, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(side))) return false;
        x += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsXForSide[side];
        y += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsYForSide[side];
        z += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsZForSide[side];
        if (world.isRemote) return true;
        if (!legacyconnector.v1_7_10.net.minecraft.init.Blocks.skull.canPlaceBlockOnSide(world, x, y, z, side)) return false;
        world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.skull, side, 2);
        int turn = side == 1 ? legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(player) * 16.0F / 360.0F + 0.5D) & 15 : 0;
        if (world.getTileEntity(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull skull) {
            if (stack.getItemDamage() == 3) skull.func_152106_a(mcc$owner(stack));
            else skull.func_152107_a(stack.getItemDamage());
            skull.func_145903_a(turn);
            if (legacyconnector.v1_7_10.net.minecraft.init.Blocks.skull instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSkull block) block.makeWither(world, x, y, z, skull);
        }
        stack.mcc$setCount(stack.mcc$count() - 1);
        return true;
    }

    private static com.mojang.authlib.GameProfile mcc$owner(ItemStack stack) {
        if (!stack.hasTagCompound()) return null;
        var tag = stack.getTagCompound();
        if (tag.hasKey("SkullOwner", 10)) return legacyconnector.v1_7_10.net.minecraft.nbt.NBTUtil.readGameProfileFromNBT(tag.getCompoundTag("SkullOwner"));
        if (!tag.hasKey("SkullOwner", 8) || tag.getString("SkullOwner").isEmpty()) return null;
        return new com.mojang.authlib.GameProfile(net.minecraft.util.Util.NIL_UUID, tag.getString("SkullOwner"));
    }

    @Override
    public void getSubItems(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        if (mcc$vanillaShell()) {
            super.getSubItems(item, tab, list);
            return;
        }
        for (int i = 0; i < skullTypes.length; ++i) list.add(new ItemStack(item, 1, i));
    }
}
