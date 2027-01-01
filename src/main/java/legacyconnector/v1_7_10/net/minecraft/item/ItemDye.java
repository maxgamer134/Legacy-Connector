package legacyconnector.v1_7_10.net.minecraft.item;

/** Dye: the colour tables mods index by dye metadata (0 black .. 15 white). */
public class ItemDye extends Item {
    public static final String[] dyeColorNames = {"black", "red", "green", "brown", "blue", "purple", "cyan", "silver", "gray", "pink", "lime", "yellow",
            "lightBlue", "magenta", "orange", "white"};
    /** Icon name suffixes (vanilla's dye_powder_ + these; mods build their own texture names from them, e.g. HBM's concrete_silver). */
    public static final String[] dyeIcons = {"black", "red", "green", "brown", "blue", "purple", "cyan", "silver", "gray", "pink", "lime", "yellow",
            "light_blue", "magenta", "orange", "white"};
    public static final int[] dyeColors = {1973019, 11743532, 3887386, 5320730, 2437522, 8073150, 2651799, 11250603, 4408131, 14188952, 4312372, 14602026,
            6719955, 12801229, 15435844, 15790320};

    public ItemDye() {
        setHasSubtypes(true);
        setMaxDamage(0);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabMaterials);
    }

    private legacyconnector.v1_7_10.net.minecraft.util.IIcon[] mcc$icons;

    @Override
    public void registerIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerIcons(register);
            return;
        }
        mcc$icons = new legacyconnector.v1_7_10.net.minecraft.util.IIcon[dyeIcons.length];
        for (int i = 0; i < dyeIcons.length; ++i) mcc$icons[i] = register.registerIcon(getIconString() + "_" + dyeIcons[i]);
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIconFromDamage(int damage) {
        if (mcc$vanilla != null || mcc$icons == null) return super.getIconFromDamage(damage);
        return mcc$icons[legacyconnector.v1_7_10.net.minecraft.util.MathHelper.clamp_int(damage, 0, 15)];
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        if (mcc$vanillaShell()) return super.getUnlocalizedName(stack);
        return super.getUnlocalizedName() + "." + dyeColorNames[legacyconnector.v1_7_10.net.minecraft.util.MathHelper.clamp_int(stack.getItemDamage(), 0, 15)];
    }

    /** White (15) is bone meal, brown (3) plants cocoa on the side of a jungle log. */
    @Override
    public boolean onItemUse(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side,
            float hitX, float hitY, float hitZ) {
        // the modern dye wants a level; in a chunk being generated 1.7.10's own way below works on the region
        if (mcc$vanillaShell() && org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.live(world) != null) return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        if (!player.canPlayerEdit(x, y, z, side, stack)) return false;
        if (stack.getItemDamage() == 15) {
            if (!applyBonemeal(stack, world, x, y, z, player)) return false;
            if (!world.isRemote) world.playAuxSFX(2005, x, y, z, 0);
            return true;
        }
        if (stack.getItemDamage() != 3) return false;
        if (world.getBlock(x, y, z) != legacyconnector.v1_7_10.net.minecraft.init.Blocks.log || legacyconnector.v1_7_10.net.minecraft.block.BlockLog.func_150165_c(world.getBlockMetadata(x, y, z)) != 3) return false;
        if (side == 0 || side == 1) return false;
        x += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsXForSide[side];
        z += legacyconnector.v1_7_10.net.minecraft.util.Facing.offsetsZForSide[side];
        if (world.isAirBlock(x, y, z)) {
            int meta = legacyconnector.v1_7_10.net.minecraft.init.Blocks.cocoa.onBlockPlaced(world, x, y, z, side, hitX, hitY, hitZ, 0);
            world.setBlock(x, y, z, legacyconnector.v1_7_10.net.minecraft.init.Blocks.cocoa, meta, 2);
            if (!legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) stack.mcc$setCount(stack.mcc$count() - 1);
        }
        return true;
    }

    @Override
    public void getSubItems(legacyconnector.v1_7_10.net.minecraft.item.Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        if (mcc$vanillaShell()) {
            super.getSubItems(item, tab, list);
            return;
        }
        for (int i = 0; i < 16; ++i) list.add(new ItemStack(item, 1, i));
    }

    /**
     * The wrapper of vanilla's dye: without this constructor {@code ItemBridge.vanilla} fell back to a plain {@link Item}, so a mod's
     * {@code stack.getItem() instanceof ItemDye} (Traincraft paints a train with a dye) was false for every dye.
     */
    public ItemDye(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    /**
     * Bone meal on the block at the position (the modern bone meal logic, with Forge's bonemeal event): one item of {@code stack}
     * is used up when it worked, as in 1.7.10.
     */
    public static boolean applyBonemeal(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, legacyconnector.v1_7_10.net.minecraft.world.World world,
            int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (world == null) return false;
        var level = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.live(world);
        if (level == null) return mcc$grow(stack, world, x, y, z, player);
        net.minecraft.world.item.ItemStack modern = stack == null || ItemStack.mcc$toModern(stack).isEmpty()
                ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE_MEAL) : ItemStack.mcc$toModern(stack);
        return org.kylebeep.legacyconnector.core.worldgen.OldBoneMeal.apply(modern, level, new net.minecraft.core.BlockPos(x, y, z),
                player == null ? null : (net.minecraft.world.entity.player.Player) player.mcc$entity);
    }

    /**
     * 1.7.10's bone meal itself, for a world that is a chunk being generated (there is no level to hand the modern bone meal): the block is asked
     * through the world given. One item is used up as soon as the block can grow, whether or not it did.
     */
    private static boolean mcc$grow(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        var block = world.getBlock(x, y, z);
        if (player != null) { // a fake player is not made here: its constructor looks for a spawn place in the level
            var event = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.BonemealEvent(player, world, block, x, y, z);
            if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return false;
            if (event.getResult() == legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.ALLOW) {
                if (!world.isRemote && stack != null) stack.mcc$setCount(stack.mcc$count() - 1);
                return true;
            }
        }
        if (!(block instanceof legacyconnector.v1_7_10.net.minecraft.block.IGrowable plant) || !plant.canFertilize(world, x, y, z, world.isRemote)) return false;
        if (!world.isRemote) {
            if (plant.shouldFertilize(world, world.rand, x, y, z)) plant.fertilize(world, world.rand, x, y, z);
            if (stack != null) stack.mcc$setCount(stack.mcc$count() - 1);
        }
        return true;
    }

    /** Bone meal without a player (dispensers, machines): applied as the world's fake player on the server, nothing on the client. */
    public static boolean func_150919_a(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (world == null || world.isRemote) return false;
        return applyBonemeal(stack, world, x, y, z, null);
    }

    /** The green growth particles over a block that was bone mealed ({@code count} 0 means 15), over a whole block's height where there is only air. */
    public static void func_150918_a(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int count) {
        if (count == 0) count = 15;
        legacyconnector.v1_7_10.net.minecraft.block.Block block = world.getBlock(x, y, z);
        boolean air = block == null || block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.air;
        if (!air) block.setBlockBoundsBasedOnState(world, x, y, z);
        java.util.Random rand = world.rand;
        for (int i = 0; i < count; ++i) {
            double vx = rand.nextGaussian() * 0.02D;
            double vy = rand.nextGaussian() * 0.02D;
            double vz = rand.nextGaussian() * 0.02D;
            world.spawnParticle("happyVillager", x + rand.nextFloat(), y + rand.nextFloat() * (air ? 1.0D : block.getBlockBoundsMaxY()), z + rand.nextFloat(),
                    vx, vy, vz);
        }
    }

    /** Dyes the fleece of an unshorn sheep; true for every sheep (the click is used up). */
    @Override
    public boolean itemInteractionForEntity(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        if (!(entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.passive.EntitySheep sheep)) return false;
        int color = legacyconnector.v1_7_10.net.minecraft.block.BlockColored.func_150032_b(stack.getItemDamage());
        if (!sheep.getSheared() && sheep.getFleeceColor() != color) {
            sheep.setFleeceColor(color);
            stack.mcc$setCount(stack.mcc$count() - 1);
        }
        return true;
    }
}
