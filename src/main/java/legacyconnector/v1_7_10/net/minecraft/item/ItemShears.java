package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Vanilla 1.7.10 shears: fast on wool, leaves and cobwebs, harvest cobwebs and redstone, shear {@code IShearable} entities. */
public class ItemShears extends Item {
    public ItemShears(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    protected ItemShears() {
        super();
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabTools);
        this.maxStackSize = 1;
        this.setMaxDamage(238);
    }

    @Override
    public boolean onBlockDestroyed(ItemStack stack, World world, Block block, int x, int y, int z, EntityLivingBase entity) {
        Material m = block.getMaterial();
        if (m == Material.leaves || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.web || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass
                || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.vine || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.tripwire
                || block instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IShearable) {
            // Forge wore them in onBlockStartBreak, on the server, for what they shear; that is no cobweb and no tripwire
            if (!world.isRemote && block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.web && block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.tripwire) {
                stack.damageItem(1, entity);
            }
            return true;
        }
        return super.onBlockDestroyed(stack, world, block, x, y, z, entity);
    }

    @Override
    public boolean canItemHarvestBlock(Block block) {
        return block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.web || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.redstone_wire
                || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.tripwire;
    }

    @Override
    public float getStrVsBlock(ItemStack stack, Block block) {
        if (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.web || block.getMaterial() == Material.leaves) return 15.0F;
        return block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.wool ? 5.0F : super.getStrVsBlock(stack, block);
    }

    /**
     * Forge: shears about to break a block that is {@code IShearable} drop what it says and wear by one; the break goes on. The layer does this itself for
     * the block a player breaks ({@code Shears1710}); this is for the other blocks a mod's shears ask it for (area shears, which then clear the block).
     */
    @Override
    public boolean onBlockStartBreak(ItemStack stack, int x, int y, int z, EntityPlayer player) {
        World world = player == null ? null : player.mcc$world();
        if (world == null || world.isRemote) return false;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.Shears1710.breaking(world, x, y, z)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.Shears1710.asked();
            return false;
        }
        if (!(world.getBlock(x, y, z) instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IShearable target)) return false;
        if (!target.isShearable(stack, world, x, y, z)) return false;
        var drops = target.onSheared(stack, world, x, y, z, legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(
                legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.fortune.effectId, stack));
        org.kylebeep.legacyconnector.v1_7_10.bridge.Shears1710.drop(world, x, y, z, drops);
        stack.damageItem(1, player);
        return false;
    }

    /** Forge: shearing an entity that is {@code IShearable} drops what it says and costs one durability. */
    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase entity) {
        if (entity.mcc$world().isRemote) return false;
        if (entity instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IShearable target) {
            int x = (int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(entity));
            int y = (int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(entity));
            int z = (int) Math.floor(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(entity));
            if (target.isShearable(stack, entity.mcc$world(), x, y, z)) {
                java.util.ArrayList<ItemStack> drops = target.onSheared(stack, entity.mcc$world(), x, y, z, legacyconnector.v1_7_10.net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(
                        legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.fortune.effectId, stack));
                if (drops != null) for (ItemStack drop : drops) entity.entityDropItem(drop, 1.0F);
                stack.damageItem(1, entity);
            }
            return true;
        }
        return false;
    }
}
