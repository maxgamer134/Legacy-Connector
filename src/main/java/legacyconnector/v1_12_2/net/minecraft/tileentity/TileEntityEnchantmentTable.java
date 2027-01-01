package legacyconnector.v1_12_2.net.minecraft.tileentity;

/**
 * 1.12.2's enchanting table tile entity: its custom name and the book animation fields (mods' tables extend it and their renderers read
 * the fields). A table of the game is seen through a view; the game animates its own book.
 */
public class TileEntityEnchantmentTable extends TileEntity implements legacyconnector.v1_12_2.net.minecraft.util.ITickable,
        legacyconnector.v1_12_2.net.minecraft.world.IInteractionObject, org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable {
    public int tickCount;
    public float pageFlip;
    public float pageFlipPrev;
    public float flipT;
    public float flipA;
    public float bookSpread;
    public float bookSpreadPrev;
    public float bookRotation;
    public float bookRotationPrev;
    public float tRot;
    private String customName;

    @Override
    public void update() {
        if (world == null) return;
        bookSpreadPrev = bookSpread;
        bookRotationPrev = bookRotation;
        double x = getPos().getX() + 0.5F, y = getPos().getY() + 0.5F, z = getPos().getZ() + 0.5F;
        var player = world.getClosestPlayer(x, y, z, 3.0D, false);
        if (player != null) {
            // the book turns to the player and opens
            tRot = (float) legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.atan2(
                    legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posZ(player) - z,
                    legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posX(player) - x);
            bookSpread += 0.1F;
            if (bookSpread < 0.5F || rand.nextInt(40) == 0) {
                float before = flipT;
                do {
                    flipT += rand.nextInt(4) - rand.nextInt(4);
                } while (before == flipT);
            }
        } else {
            tRot += 0.02F;
            bookSpread -= 0.1F;
        }
        bookRotation = mcc$turn(bookRotation);
        tRot = mcc$turn(tRot);
        bookRotation += mcc$turn(tRot - bookRotation) * 0.4F;
        bookSpread = Math.max(0.0F, Math.min(1.0F, bookSpread));
        ++tickCount;
        pageFlipPrev = pageFlip;
        float push = Math.max(-0.2F, Math.min(0.2F, (flipT - pageFlip) * 0.4F));
        flipA += (push - flipA) * 0.9F;
        pageFlip += flipA;
    }

    private static final java.util.Random rand = new java.util.Random();

    /** The angle within half a turn either way. */
    private static float mcc$turn(float angle) {
        while (angle >= (float) Math.PI) angle -= (float) Math.PI * 2F;
        while (angle < -(float) Math.PI) angle += (float) Math.PI * 2F;
        return angle;
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (hasCustomName()) setCustomName(customName);
        else mcc$refresh();
    }

    /** The game's table has the name: its screen shows it. */
    @Override
    public void mcc$refresh() {
        if (mcc$host instanceof net.minecraft.world.level.block.entity.EnchantingTableBlockEntity table) customName = table.getCustomName() == null ? null : org.kylebeep.legacyconnector.core.LegacyText.of(table.getCustomName());
    }

    @Override
    public String getName() {
        return hasCustomName() ? customName : "container.enchant";
    }

    @Override
    public boolean hasCustomName() {
        return customName != null && !customName.isEmpty();
    }

    public void setCustomName(String customNameIn) {
        customName = customNameIn;
        if (!(mcc$host instanceof net.minecraft.world.level.block.entity.EnchantingTableBlockEntity table)) return;
        table.setCustomName(hasCustomName() ? net.minecraft.network.chat.Component.literal(customName) : null);
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(table);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        super.writeToNBT(compound);
        if (hasCustomName()) compound.setString("CustomName", customName);
        return compound;
    }

    @Override
    public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (compound.hasKey("CustomName", 8)) setCustomName(compound.getString("CustomName"));
    }

    @Override
    public String getGuiID() {
        return "minecraft:enchanting_table";
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.inventory.Container createContainer(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer playerInventory,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn) {
        return new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerEnchantment(playerInventory, world, pos);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        return hasCustomName() ? new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(getName()) : new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation(getName());
    }
}
