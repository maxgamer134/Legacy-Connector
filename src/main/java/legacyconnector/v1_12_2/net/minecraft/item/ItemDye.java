package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 dyes (one item, 16 colours by metadata) and bone meal. */
public class ItemDye extends Item {
    /** The RGB of each dye colour, by dye damage (0 black ... 15 white). */
    public static final int[] DYE_COLORS = {1973019, 11743532, 3887386, 5320730, 2437522, 8073150, 2651799, 11250603, 4408131, 14188952, 4312372, 14602026,
            6719955, 12801229, 15435844, 15790320};

    public ItemDye() {
        setHasSubtypes(true);
        setMaxDamage(0);
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.MATERIALS);
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (!isInCreativeTab(tab)) return;
        for (int meta = 0; meta < 16; meta++) items.add(new ItemStack(this, 1, meta));
    }

    /** The item's own key (not an override of the no-argument form below Item, as in 1.12.2) and the colour. */
    @Override
    protected String defaultKey(ItemStack stack) {
        return super.getTranslationKey() + "." + EnumDyeColor.byDyeDamage(stack.getMetadata()).getTranslationKey();
    }

    /** Bone meal on a block: grows what can grow there (through the modern bone meal, which reaches legacy growables too). */
    public static boolean applyBonemeal(ItemStack stack, World worldIn, BlockPos target) {
        if (worldIn != null && worldIn.mcc$liveLevel() == null) return mcc$generated(stack, worldIn, target, null, null);
        if (worldIn == null || !(worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel level)) return false;
        return mcc$grow(stack, level, target, net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level), null);
    }

    /**
     * Bone meal while a chunk is generated (a mod's world generator uses it): the generation region, never the real level (it is not safe to touch
     * from here). As in 1.12.2 it is used up wherever something can grow, whether it grew this time or not.
     */
    private static boolean mcc$generated(ItemStack stack, World world, BlockPos target, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (stack.isEmpty()) return false;
        var state = world.getBlockState(target);
        if (player != null) {
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.BonemealEvent(player, world, target, state, hand, stack);
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return false;
            if (event.getResult() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW) {
                if (!world.isRemote) stack.shrink(1);
                return true;
            }
        }
        if (!(state.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.IGrowable g) || !g.canGrow(world, target, state, world.isRemote)) return false;
        if (!world.isRemote) {
            if (g.canUseBonemeal(world, world.rand, target, state)) g.grow(world, world.rand, target, state);
            stack.shrink(1);
        }
        return true;
    }

    /** What {@link #applyBonemeal} was given and the stack the game gets for it: the event is told of the former (ForgeEventFactory.onApplyBonemeal). */
    public record mcc$Given(net.minecraft.world.item.ItemStack modern, ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {}

    private static final ThreadLocal<mcc$Given> GIVEN = new ThreadLocal<>();

    /** What a mod gave to {@link #applyBonemeal} when {@code stack} is the game's stack for it, else null. */
    public static mcc$Given mcc$given(net.minecraft.world.item.ItemStack stack) {
        var given = GIVEN.get();
        return given != null && given.modern == stack ? given : null;
    }

    /** Without particles or a sound: 1.12.2's caller sent those (level event 2005). The bone meal event comes from the modern bone meal. */
    private static boolean mcc$grow(ItemStack stack, net.minecraft.world.level.Level level, BlockPos target, net.minecraft.world.entity.player.Player player,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (stack.isEmpty()) return false;
        var modern = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BONE_MEAL, stack.getCount());
        int before = modern.getCount();
        var outer = GIVEN.get();
        GIVEN.set(new mcc$Given(modern, stack, hand));
        try {
            if (!org.kylebeep.legacyconnector.core.worldgen.OldBoneMeal.apply(modern, level, target.mcc$modern(), player)) return false;
        } finally {
            if (outer == null) GIVEN.remove();
            else GIVEN.set(outer);
        }
        stack.shrink(before - modern.getCount());
        return true;
    }

    public static boolean applyBonemeal(ItemStack stack, World worldIn, BlockPos target, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (worldIn != null && worldIn.mcc$liveLevel() == null) return mcc$generated(stack, worldIn, target, player, hand);
        var level = worldIn == null ? null : worldIn.mcc$level();
        if (level == null || player == null || worldIn.mcc$liveLevel() == null) return applyBonemeal(stack, worldIn, target);
        return mcc$grow(stack, level, target, player.mcc$player(), hand);
    }

    /** 1.11's form (1.12 added the hand). */
    public static boolean applyBonemeal(ItemStack stack, World worldIn, BlockPos target, EntityPlayer player) {
        return applyBonemeal(stack, worldIn, target, player, null);
    }

    /** White is bone meal, brown plants cocoa on the side of a jungle log. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(EntityPlayer player, World worldIn, BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (mcc$vanillaModern != null) return super.onItemUse(player, worldIn, pos, hand, facing, hitX, hitY, hitZ); // the game's own item
        ItemStack stack = player.getHeldItem(hand);
        if (!player.canPlayerEdit(pos.offset(facing), facing, stack)) return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL;
        EnumDyeColor color = EnumDyeColor.byDyeDamage(stack.getMetadata());
        if (color == EnumDyeColor.WHITE) {
            if (applyBonemeal(stack, worldIn, pos, player, hand)) {
                if (!worldIn.isRemote) worldIn.playEvent(2005, pos, 0);
                return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
            }
        } else if (color == EnumDyeColor.BROWN) {
            var state = worldIn.getBlockState(pos);
            if (state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.LOG && state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockOldLog.VARIANT)
                    == legacyconnector.v1_12_2.net.minecraft.block.BlockPlanks.EnumType.JUNGLE) {
                if (facing == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.DOWN || facing == legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP) {
                    return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL;
                }
                BlockPos beside = pos.offset(facing);
                if (worldIn.isAirBlock(beside)) {
                    worldIn.setBlockState(beside, legacyconnector.v1_12_2.net.minecraft.init.Blocks.COCOA.getStateForPlacement(worldIn, beside, facing, hitX, hitY, hitZ, 0,
                            player, hand), 10);
                    if (!player.isCreative()) stack.shrink(1);
                    return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS;
                }
            }
            return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL;
        }
        return legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
    }

    /** The bone meal particles at a position: 0 means 15, and over a whole block's height where there is only air. */
    public static void spawnBonemealParticles(World worldIn, BlockPos pos, int amount) {
        if (amount == 0) amount = 15;
        var state = worldIn.getBlockState(pos);
        boolean air = state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR;
        for (int i = 0; i < amount; i++) {
            double vx = itemRand.nextGaussian() * 0.02D;
            double vy = itemRand.nextGaussian() * 0.02D;
            double vz = itemRand.nextGaussian() * 0.02D;
            worldIn.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.VILLAGER_HAPPY, pos.getX() + itemRand.nextFloat(),
                    pos.getY() + itemRand.nextFloat() * (air ? 1.0D : state.getBoundingBox(worldIn, pos).maxY), pos.getZ() + itemRand.nextFloat(), vx, vy, vz);
        }
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer playerIn, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target,
            legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        return mcc$dye(stack, target);
    }

    /** Dyes the fleece of an unshorn sheep; whether the target was a sheep at all (the click is used up then). */
    public static boolean mcc$dye(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
        if (!(target instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySheep sheep)) return false;
        var color = EnumDyeColor.byDyeDamage(stack.mcc$rawDamage());
        if (!sheep.getSheared() && sheep.getFleeceColor() != color) {
            sheep.setFleeceColor(color);
            stack.shrink(1);
        }
        return true;
    }
}
