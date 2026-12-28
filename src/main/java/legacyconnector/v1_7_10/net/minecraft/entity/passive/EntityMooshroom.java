package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 mooshroom: a cow that can be sheared and milked for soup. */
public class EntityMooshroom extends EntityCow implements legacyconnector.v1_7_10.net.minecraftforge.common.IShearable {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityMooshroom(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityMooshroom(World world) {
        super(world);
        mcc$kindSize(0.9F, 1.3F);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        return new EntityMooshroom(mcc$world());
    }

    /** Forge: an adult mooshroom can be sheared (it becomes a cow and drops mushrooms). */
    @Override
    public boolean isShearable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y,
            int z) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.cow.MushroomCow m && !mcc$hosted()) return m.readyForShearing();
        return !isChild();
    }

    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item,
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int fortune) {
        java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> drops = new java.util.ArrayList<>();
        if (mcc$entity instanceof net.minecraft.world.entity.animal.cow.MushroomCow m && !mcc$hosted()) {
            m.shear(net.minecraft.sounds.SoundSource.PLAYERS);
            return drops;
        }
        setDead();
        EntityCow cow = new EntityCow(mcc$world());
        legacyconnector.v1_7_10.net.minecraft.entity.Entity self = this;
        cow.setLocationAndAngles(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(self), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(self),
                legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(self), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationYaw(self),
                legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationPitch(self));
        cow.setHealth(getHealth());
        mcc$set$renderYawOffset(cow, mcc$get$renderYawOffset(this));
        mcc$world().spawnEntityInWorld(cow);
        mcc$world().spawnParticle("largeexplode", mcc$x(), mcc$y() + mcc$get$height(this) / 2.0F, mcc$z(), 0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 5; i++) {
            drops.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.red_mushroom));
        }
        // 1.7.10's sound; the game's own shearing up to 1.6.4 made none
        if (!legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass())) playSound("mob.sheep.shear", 1.0F, 1.0F);
        return drops;
    }

    /** A bowl is filled with mushroom stew; a grown one or one that bred. */
    @Override
    protected boolean interact(EntityPlayer player) {
        ItemStack held = mcc$hosted() ? player.inventory.getCurrentItem() : null;
        if (held != null && held.getItem() == Items.bowl && getGrowingAge() >= 0) {
            if (ItemStack.mcc$get$stackSize(held) == 1) {
                mcc$setHeld(player, new ItemStack(Items.mushroom_stew));
                return true;
            }
            if (player.inventory.addItemStackToInventory(new ItemStack(Items.mushroom_stew)) && !PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) {
                player.inventory.decrStackSize(InventoryPlayer.mcc$get$currentItem(player.inventory), 1);
                return true;
            }
        }
        return super.interact(player);
    }
}
