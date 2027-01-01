package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 hoe: right-click tills grass and dirt under an air block (a mod's hoe such as Thaumcraft's has no modern tilling logic of its own). */
public class ItemHoe extends Item {
    protected Item.ToolMaterial theToolMaterial;

    public ItemHoe(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        this.theToolMaterial = ItemTool.mcc$materialOf(info);
    }

    public ItemHoe(Item.ToolMaterial material) {
        this.theToolMaterial = material == null ? Item.ToolMaterial.WOOD : material;
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabTools);
        this.maxStackSize = 1;
        this.setMaxDamage(theToolMaterial.getMaxUses());
    }

    @Override
    public boolean isFull3D() {
        return true;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (!player.canPlayerEdit(x, y, z, side, stack)) return false;
        var event = new legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.UseHoeEvent(player, stack, world, x, y, z);
        if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) return false;
        if (event.getResult() == legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.ALLOW) {
            stack.damageItem(1, player);
            return true;
        }
        Block block = world.getBlock(x, y, z);
        if (side != 0 && world.isAirBlock(x, y + 1, z) && (block == Blocks.grass || block == Blocks.dirt)) {
            Block farmland = Blocks.farmland;
            world.mcc$playPlaceSound(farmland, x, y, z);
            if (world.isRemote) return true;
            world.setBlock(x, y, z, farmland);
            stack.damageItem(1, player);
            return true;
        }
        return false;
    }

    public String getToolMaterialName() {
        return theToolMaterial.toString();
    }

    // A hoe mined nothing faster in this version; on 1.21.1 it is the tool of leaves, hay, moss, sculk and the like (mineable/hoe), at its material's
    // speed and wearing as it breaks them. A mod's own answer (an overridden method) stays.

    /** 0 not asked yet, 1 no, 2 yes. */
    private byte mcc$era;

    /** A mod for 1.6.4 or older made it: its hoe was a plain item there, which digs like a hand and does not wear by it. */
    private boolean mcc$plain() {
        byte era = mcc$era;
        if (era == 0) mcc$era = era = (byte) (legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore17(this) ? 2 : 1);
        return era == 2;
    }

    private boolean mcc$mines(Block block, int meta) {
        return !mcc$plain() && theToolMaterial != null && ItemTool.effectiveFor("hoe", block, meta);
    }

    @Override
    public float getStrVsBlock(ItemStack stack, Block block) {
        return mcc$mines(block, 0) ? theToolMaterial.getEfficiencyOnProperMaterial() : super.getStrVsBlock(stack, block);
    }

    @Override
    public float getDigSpeed(ItemStack stack, Block block, int meta) {
        return mcc$mines(block, meta) ? theToolMaterial.getEfficiencyOnProperMaterial() : super.getDigSpeed(stack, block, meta);
    }

    @Override
    public boolean canHarvestBlock(Block block, ItemStack stack) {
        if (!mcc$mines(block, 0)) return super.canHarvestBlock(block, stack);
        return theToolMaterial.getHarvestLevel() >= (block.getHarvestTool(0) != null ? block.getHarvestLevel(0) : ItemTool.requiredLevel(block));
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        if (!mcc$mines(block, 0) || block.getBlockHardness(world, x, y, z) == 0.0F) return super.onBlockDestroyed(stack, world, block, x, y, z, entity);
        stack.damageItem(1, entity);
        return true;
    }
}
