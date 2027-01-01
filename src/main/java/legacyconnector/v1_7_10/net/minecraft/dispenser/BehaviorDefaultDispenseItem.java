package legacyconnector.v1_7_10.net.minecraft.dispenser;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDispenser;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.EnumFacing;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** The dispenser's default: drops one item in front of it. Mods subclass it and override {@link #dispenseStack}. */
public class BehaviorDefaultDispenseItem implements IBehaviorDispenseItem {
    @Override
    public final ItemStack dispense(IBlockSource source, ItemStack stack) {
        ItemStack rest = dispenseStack(source, stack);
        playDispenseSound(source);
        spawnDispenseParticles(source, BlockDispenser.getFacing(source.getBlockMetadata()));
        return rest;
    }

    protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
        EnumFacing facing = BlockDispenser.getFacing(source.getBlockMetadata());
        IPosition position = BlockDispenser.getIPositionFromBlockSource(source);
        ItemStack one = stack.splitStack(1);
        doDispense(source.getWorld(), one, 6, facing, position);
        return stack;
    }

    /**
     * Throws the stack out at {@code position} towards {@code facing} with the numbers of the game's own dispensers today: the item starts a little higher than
     * in 1.7.10 (higher still out of the top and the bottom) and never strays further than 0.0172275 times {@code speed} a tick.
     */
    public static void doDispense(World world, ItemStack stack, int speed, EnumFacing facing, IPosition position) {
        double y = position.getY() - (facing.getFrontOffsetY() != 0 ? 0.125D : 0.15625D);
        EntityItem item = new EntityItem(world, position.getX(), y, position.getZ(), stack);
        if (item.mcc$entity == null) item.setPosition(position.getX(), y + item.yOffset, position.getZ()); // y is where it lies, posY its middle
        double power = world.rand.nextDouble() * 0.1D + 0.2D;
        double spread = 0.0172275D * speed;
        Entity.mcc$set$motionX(item, stray(world.rand, facing.getFrontOffsetX() * power, spread));
        Entity.mcc$set$motionY(item, stray(world.rand, 0.2D, spread));
        Entity.mcc$set$motionZ(item, stray(world.rand, facing.getFrontOffsetZ() * power, spread));
        world.spawnEntityInWorld(item);
    }

    /** {@code RandomSource.triangle}. */
    private static double stray(Random random, double middle, double spread) {
        return middle + spread * (random.nextDouble() - random.nextDouble());
    }

    protected void playDispenseSound(IBlockSource source) {
        source.getWorld().playAuxSFX(1000, source.getXInt(), source.getYInt(), source.getZInt(), 0);
    }

    protected void spawnDispenseParticles(IBlockSource source, EnumFacing facing) {
        source.getWorld().playAuxSFX(2000, source.getXInt(), source.getYInt(), source.getZInt(), facing.getFrontOffsetX() + 1 + (facing.getFrontOffsetZ() + 1) * 3);
    }
}
