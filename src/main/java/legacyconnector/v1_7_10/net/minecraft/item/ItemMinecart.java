package legacyconnector.v1_7_10.net.minecraft.item;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDispenser;
import legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBlockSource;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.EnumFacing;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * A minecart item: {@link #minecartType} is the cart it places on a rail (0 rideable, 1 chest, 2 furnace, 3 TNT, 4 spawner,
 * 5 hopper, 6 command block). Mods' cart items usually place their own carts in their {@code onItemUse}.
 */
public class ItemMinecart extends Item {
    public int minecartType;

    public ItemMinecart(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
        String name = info.legacyName() == null ? "" : info.legacyName().substring(info.legacyName().indexOf(':') + 1);
        this.minecartType = switch (name) {
            case "chest_minecart" -> 1;
            case "furnace_minecart" -> 2;
            case "tnt_minecart" -> 3;
            case "hopper_minecart" -> 5;
            case "command_block_minecart" -> 6;
            default -> 0;
        };
    }

    public ItemMinecart(int type) {
        super();
        this.maxStackSize = 1;
        this.minecartType = type;
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabTransport);
        BlockDispenser.dispenseBehaviorRegistry.putObject(this, dispenserMinecartBehavior);
    }

    /** Dispensers put the cart on the rail in front of them, or on the one below that place; without a rail they drop the item. */
    private static final IBehaviorDispenseItem dispenserMinecartBehavior = new BehaviorDefaultDispenseItem() {
        private final BehaviorDefaultDispenseItem behaviourDefaultDispenseItem = new BehaviorDefaultDispenseItem();

        @Override
        public ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            EnumFacing facing = BlockDispenser.getFacingDirection(source.getBlockMetadata());
            World world = source.getWorld();
            int x = source.getXInt() + facing.getFrontOffsetX();
            int y = source.getYInt() + facing.getFrontOffsetY();
            int z = source.getZInt() + facing.getFrontOffsetZ();
            Block there = world.getBlock(x, y, z);
            double up;
            if (BlockRailBase.isRailBlock(there)) up = 0.0D;
            else if (there.getMaterial() == Material.air && BlockRailBase.isRailBlock(world.getBlock(x, y - 1, z))) up = -1.0D;
            else return behaviourDefaultDispenseItem.dispense(source, stack);
            EntityMinecart cart = EntityMinecart.createMinecart(world, source.getX() + facing.getFrontOffsetX() * 1.125F, source.getY() + facing.getFrontOffsetY() * 1.125F + up,
                    source.getZ() + facing.getFrontOffsetZ() * 1.125F, ((ItemMinecart) stack.getItem()).minecartType);
            if (stack.hasDisplayName()) cart.setMinecartName(stack.getDisplayName());
            world.spawnEntityInWorld(cart);
            stack.splitStack(1);
            return stack;
        }

        @Override
        protected void playDispenseSound(IBlockSource source) {
            source.getWorld().playAuxSFX(1000, source.getXInt(), source.getYInt(), source.getZInt(), 0);
        }
    };

    /** Places this item's vanilla cart on the rail that was clicked. */
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (mcc$vanilla != null) return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
        if (!legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase.isRailBlock(world.getBlock(x, y, z))) return false;
        if (!world.isRemote && minecartType >= 0 && minecartType < net.minecraft.world.entity.vehicle.minecart.AbstractMinecart.Type.values().length) {
            var level = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.server(world);
            if (level != null) {
                var cart = net.minecraft.world.entity.vehicle.minecart.AbstractMinecart.createMinecart(level, x + 0.5D, y + 0.0625D, z + 0.5D,
                        net.minecraft.world.entity.vehicle.minecart.AbstractMinecart.Type.values()[minecartType], stack.mcc$modern(),
                        player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p : null);
                level.addFreshEntity(cart);
            }
        }
        stack.mcc$setCount(stack.mcc$count() - 1);
        return true;
    }
}
