package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.block.Block;

/** The item form of a block; registered under the block's name it becomes the block's modern item. */
public class ItemBlock extends Item {
    protected final Block block;

    public ItemBlock(Block block) {
        this.block = block;
        legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.mcc$blockItem(block, this);
    }

    public Block getBlock() {
        return block;
    }

    @Override
    public String getUnlocalizedName() {
        String vanilla = mcc$blockKey(-1);
        if (vanilla != null) return vanilla;
        String foreign = mcc$foreignKey(null);
        if (foreign != null) return foreign;
        return block.getUnlocalizedName();
    }

    /**
     * 1.12.2's key of a vanilla block item: the block's own key (ItemBlock asks its block), with the item's per-metadata suffix
     * (tile.cloth.white) from the table. The table's item names were made from the block's key as the oracle registered them, so
     * their prefix is rebased onto the block's key.
     */
    private String mcc$blockKey(int meta) {
        String item = mcc$vanillaKey(meta);
        if (block == null || block.mcc$vanilla == null) return item;
        // 1.12's item was no ItemBlock (string, signs, doors, beds, redstone, repeaters, cauldrons...): its own item key, not the block's
        // (string was tile.tripWire, so legacy name lookups found no translation)
        String wide = mcc$vanillaKey(-1);
        if (wide != null && wide.startsWith("item.")) return item != null ? item : wide;
        String own = block.getUnlocalizedName();
        if (meta < 0 || item == null) return own;
        String prefix = mcc$vanillaKey(-1);
        if (prefix != null && item.startsWith(prefix)) return own + item.substring(prefix.length());
        return item;
    }

    @Override
    protected String defaultKey(ItemStack stack) {
        String vanilla = stack == null ? null : mcc$blockKey(stack.mcc$rawDamage());
        if (vanilla != null) return vanilla;
        String foreign = mcc$foreignKey(stack);
        if (foreign != null) return foreign;
        return block.getUnlocalizedName();
    }

    /**
     * 1.12's placement: into the clicked block when it can be replaced, else next to it; the block's state for placement from the
     * stack's metadata; one item used up. The modern item calls this only when the mod changed the placement (see Legacy1122BlockItem).
     */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY,
            float hitZ) {
        var games = mcc$placeGames(player, world, pos, hand, facing, hitX, hitY, hitZ);
        if (games != null) return games;
        var level = world.mcc$access(); // the region while a chunk generates
        if (!world.getBlockState(pos).getBlock().isReplaceable(world, pos)) pos = pos.offset(facing);
        ItemStack stack = mcc$held(player, hand);
        var target = pos.mcc$modern();
        boolean editable = !(player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p)
                || p.mayUseItemAt(target, facing.mcc$modern(), org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack));
        if (stack.isEmpty() || !editable || !world.mcc$levelObject().isInWorldBounds(target) || !world.mayPlace(block, pos, false, facing, player)) {
            return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL;
        }
        int meta = mcc$placedMeta(stack);
        var placer = player;
        var state = block.getStateForPlacement(world, pos, facing, hitX, hitY, hitZ, meta, placer, hand);
        if (placeBlockAt(stack, player, world, pos, facing, hitX, hitY, hitZ, state)) {
            var now = level.getBlockState(target);
            if (now.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
                // a mod's block is asked for its sound there and for this player
                var there = world.getBlockState(pos);
                var own = there.getBlock().getSoundType(there, world, pos, player);
                world.playSound(player, pos, own.getPlaceSound(), legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS, (own.getVolume() + 1.0F) / 2.0F, own.getPitch() * 0.8F);
                if (!(player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild)) stack.shrink(1);
                return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
            }
            var sound = now.getSoundType();
            level.playSound(player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p : null, target, sound.getPlaceSound(),
                    net.minecraft.sounds.SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
            if (!(player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild)) stack.shrink(1);
        }
        return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
    }

    /** One of the game's own items places as the modern one does, which knows today's states; null for a mod's, or when nobody holds it. */
    protected final legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult mcc$placeGames(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY, float hitZ) {
        return mcc$vanillaModern == null ? null
                : org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.VanillaItemBlock.placeModern(player, world, pos, hand, facing, hitX, hitY, hitZ);
    }

    /** The key of one of the game's own items when the table names its subtypes; null for a mod's and for the leaves, whose class names them. */
    protected final String mcc$gamesKey(ItemStack stack) {
        return mcc$vanilla == null || stack == null || mcc$vanillaKey(stack.mcc$rawDamage()) == null ? null : mcc$blockKey(stack.mcc$rawDamage());
    }

    /** The metadata 1.12.2 placed with: the block item's mapping of what the stack answers ({@code getMetadata(stack.getMetadata())}). */
    public final int mcc$placedMeta(ItemStack stack) {
        return getMetadata(stack.getMetadata());
    }

    /** Sets the block, then the tile entity data the stack carries and the block's own placement code. */
    public boolean placeBlockAt(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float hitX, float hitY, float hitZ,
            legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState newState) {
        if (!world.setBlockState(pos, newState, 11)) return false;
        var state = world.getBlockState(pos);
        if (state.getBlock() == block) {
            setTileEntityNBT(world, player, pos, stack);
            block.onBlockPlacedBy(world, pos, state, player, stack);
            if (player instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP placer) {
                legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.PLACED_BLOCK.trigger(placer, pos, stack);
            }
        }
        return true;
    }

    /** Copies the stack's {@code BlockEntityTag} into the placed tile entity (operators only for blocks that hold commands). */
    public static boolean setTileEntityNBT(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, ItemStack stack) {
        if (world == null || world.isRemote || stack == null) return false;
        var tag = stack.getSubCompound("BlockEntityTag");
        if (tag == null) return false;
        var te = world.getTileEntity(pos);
        if (te == null) return false;
        // a command block, spawner or sign: only an operator in creative mode may bring its contents along
        if (te.onlyOpsCanSetNbt() && (player == null || !player.canUseCommandBlock())) return false;
        var data = te.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        var before = (legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound) data.copy();
        data.merge(tag);
        data.setInteger("x", pos.getX());
        data.setInteger("y", pos.getY());
        data.setInteger("z", pos.getZ());
        if (data.equals(before)) return false;
        te.readFromNBT(data);
        te.markDirty();
        return true;
    }

    public boolean canPlaceBlockOnSide(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, ItemStack stack) {
        var there = world.getBlockState(pos).getBlock();
        if (!there.isReplaceable(world, pos)) pos = pos.offset(side);
        else if (there == legacyconnector.v1_12_2.net.minecraft.init.Blocks.SNOW_LAYER) side = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
        return world.mayPlace(block, pos, false, side, player);
    }

    @Override
    public String getUnlocalizedNameInefficiently(ItemStack stack) {
        return getUnlocalizedName(stack);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs getCreativeTab() {
        var own = super.getCreativeTab();
        return own != null ? own : block.getCreativeTab();
    }

    /** 1.12: a block item lists what its block lists (Block.getSubBlocks: one stack per subtype of a block like Candy World's gummy blocks). */
    @Override
    public void getSubItems(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab,
            legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> items) {
        if (mcc$vanillaSubItems(tab, items)) return;
        if (isInCreativeTab(tab)) block.getSubBlocks(tab, items);
    }

    /** A block item's tooltip is its block's. */
    @Override
    public void addInformation(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.world.World worldIn, java.util.List<String> tooltip,
            legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag flagIn) {
        super.addInformation(stack, worldIn, tooltip, flagIn);
        block.addInformation(stack, worldIn, tooltip, flagIn);
    }
}
