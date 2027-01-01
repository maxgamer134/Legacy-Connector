package legacyconnector.v1_12_2.net.minecraft.tileentity;

import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;

/**
 * 1.12.2's beacon: every 80 ticks it looks for its beam's colours and its pyramid and gives its effects. A mod's own beacon (a subclass, or this class
 * behind the mod's block) works by itself, as there; a beacon of the game is seen through a view reading the modern one, which does its own work.
 */
public class TileEntityBeacon extends TileEntityLockable implements legacyconnector.v1_12_2.net.minecraft.util.ITickable,
        legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory, org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.Refreshable {
    public static final Potion[][] EFFECTS_LIST = new Potion[][] {{MobEffects.SPEED, MobEffects.HASTE}, {MobEffects.RESISTANCE, MobEffects.JUMP_BOOST},
            {MobEffects.STRENGTH}, {MobEffects.REGENERATION}};
    /** Every effect a beacon may give (1.12's validation set). */
    private static final java.util.Set<Potion> VALID_EFFECTS = mcc$validEffects();

    private static java.util.Set<Potion> mcc$validEffects() {
        java.util.Set<Potion> out = new java.util.HashSet<>();
        for (Potion[] tier : EFFECTS_LIST) for (Potion p : tier) if (p != null) out.add(p);
        return out;
    }

    private int levels = -1;
    private Potion primaryEffect;
    private Potion secondaryEffect;
    private net.minecraft.world.level.block.entity.BeaconBlockEntity mcc$beacon;

    public TileEntityBeacon() {
        this.mcc$beacon = null;
    }

    /** A view of a game beacon. */
    public TileEntityBeacon(net.minecraft.world.level.block.entity.BeaconBlockEntity beacon) {
        this.mcc$beacon = beacon;
        mcc$refresh();
    }

    @Override
    public void mcc$refresh() {
        if (mcc$beacon == null) return;
        try {
            var f = net.minecraft.world.level.block.entity.BeaconBlockEntity.class.getDeclaredField("levels");
            f.setAccessible(true);
            levels = f.getInt(mcc$beacon);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // keep the last level
        }
    }

    @Override
    public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
        super.mcc$show(be);
        if (!(be instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity beacon)) return;
        mcc$beacon = beacon;
        if (hasCustomName()) setName(customName); // no data tag has it
        mcc$refresh();
    }

    /** The pyramid level (0-4; -1 before the first check). */
    public int getLevels() {
        return levels;
    }

    /** The IInventory-style fields of the beacon screen: 0 the pyramid level, 1 the primary and 2 the secondary effect id (0 when none). */
    public int getField(int id) {
        if (id == 0) return levels;
        if (id != 1 && id != 2) return 0;
        if (mcc$beacon == null) return Potion.getIdFromPotion(id == 1 ? primaryEffect : secondaryEffect);
        try {
            var f = net.minecraft.world.level.block.entity.BeaconBlockEntity.class.getDeclaredField(id == 1 ? "primaryPower" : "secondaryPower");
            f.setAccessible(true);
            var holder = (net.minecraft.core.Holder<?>) f.get(mcc$beacon);
            if (holder == null || !(holder.value() instanceof net.minecraft.world.effect.MobEffect effect)) return 0;
            var key = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect);
            Potion potion = key == null ? null : Potion.getPotionFromResourceLocation(key.toString());
            return potion == null ? 0 : Potion.getIdFromPotion(potion);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ IInventory: the payment slot of 1.12.2's beacon
    // (the modern beacon keeps its payment in the open menu only, so a view's slot is its own and starts empty)

    private legacyconnector.v1_12_2.net.minecraft.item.ItemStack payment = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    private String customName;

    @Override public int getSizeInventory() { return 1; }
    @Override public boolean isEmpty() { return payment.isEmpty(); }
    @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getStackInSlot(int index) {
        return index == 0 ? payment : legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
    }
    @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack decrStackSize(int index, int count) {
        if (index != 0 || payment.isEmpty() || count <= 0) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        if (count >= payment.getCount()) {
            var out = payment;
            payment = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
            return out;
        }
        return payment.splitStack(count);
    }
    @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack removeStackFromSlot(int index) {
        if (index != 0) return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        var out = payment;
        payment = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
        return out;
    }
    @Override public void setInventorySlotContents(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (index == 0) payment = stack == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : stack;
    }
    @Override public int getInventoryStackLimit() { return 1; }
    @Override public boolean isUsableByPlayer(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        if (world == null || world.getTileEntity(pos) != this) return false;
        return player != null && player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }
    @Override public void openInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {}
    @Override public void closeInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {}
    @Override public boolean isItemValidForSlot(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return index == 0 && stack != null && !stack.isEmpty() && stack.getItem().isBeaconPayment(stack);
    }
    @Override public void setField(int id, int value) {
        if (id == 0) levels = value;
        else if (id == 1) primaryEffect = isBeaconEffect(value);
        else if (id == 2) secondaryEffect = isBeaconEffect(value);
        if (mcc$beacon == null || id < 0 || id > 2) return;
        if (id == 0) {
            mcc$beacon.levels = value;
            return;
        }
        // a mod's own beacon window over the game's beacon: the effect is the beacon's, not the view's
        Potion effect = id == 1 ? primaryEffect : secondaryEffect;
        try {
            var f = net.minecraft.world.level.block.entity.BeaconBlockEntity.class.getDeclaredField(id == 1 ? "primaryPower" : "secondaryPower");
            f.setAccessible(true);
            f.set(mcc$beacon, effect == null ? null : effect.mcc$modern());
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the beacon keeps its effect
        }
    }

    /** The effect of an id, or null when a beacon does not give it. */
    private static Potion isBeaconEffect(int id) {
        Potion potion = Potion.getPotionById(id);
        return VALID_EFFECTS.contains(potion) ? potion : null;
    }

    @Override public int[] getSlotsForFace(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) { return new int[0]; }
    @Override public boolean canInsertItem(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) { return false; }
    @Override public boolean canExtractItem(int index, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) { return false; }
    @Override public String getGuiID() { return "minecraft:beacon"; }
    @Override public legacyconnector.v1_12_2.net.minecraft.inventory.Container createContainer(
            legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer playerInventory,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn) {
        return new legacyconnector.v1_12_2.net.minecraft.inventory.ContainerBeacon(playerInventory, this);
    }

    @Override
    public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (mcc$beacon != null) {
            if (!compound.hasKey("Primary")) return;
            setField(0, compound.getInteger("Levels"));
            setField(1, compound.getInteger("Primary"));
            setField(2, compound.getInteger("Secondary"));
            org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(mcc$beacon);
            return;
        }
        primaryEffect = isBeaconEffect(compound.getInteger("Primary"));
        secondaryEffect = isBeaconEffect(compound.getInteger("Secondary"));
        levels = compound.getInteger("Levels");
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger("Primary", getField(1));
        compound.setInteger("Secondary", getField(2));
        compound.setInteger("Levels", levels);
        return compound;
    }

    /** A view's payment slot is its own and no screen shows it: what a pipe put there would be lost, so a view offers no item handler. */
    private boolean mcc$hides(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability) {
        return mcc$beacon != null && capability != null
                && capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
    }

    @Override
    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        return !mcc$hides(capability) && super.hasCapability(capability, facing);
    }

    @Override
    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        return mcc$hides(capability) ? null : super.getCapability(capability, facing);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 65536.0D;
    }
    @Override public int getFieldCount() { return 3; }
    @Override public void clear() { payment = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY; }
    @Override public String getName() { return hasCustomName() ? customName : "container.beacon"; }
    @Override public boolean hasCustomName() { return customName != null && !customName.isEmpty(); }
    public void setName(String name) {
        customName = name;
        if (mcc$beacon != null) mcc$beacon.setCustomName(name == null || name.isEmpty() ? null : net.minecraft.network.chat.Component.literal(name));
    }

    /** The coloured parts of the beam (a mod's beacon fills them in its update; a view reads the modern beacon's). */
    private final java.util.List<BeamSegment> beamSegments = new java.util.ArrayList<>();
    /** Whether the beam reaches the sky from a pyramid of at least one level. */
    private boolean isComplete;
    /** When the beam was last drawn, and how far it has faded in. */
    private long beamRenderCounter;
    private float beamRenderScale;

    @Override
    public void update() {
        if (mcc$beacon == null && world != null && world.getTotalWorldTime() % 80L == 0L) updateBeacon();
    }

    /** Looks at the beam and the pyramid again and gives the effects (also asked when a neighbour changes and by the block event 1). */
    public void updateBeacon() {
        if (world == null) return;
        if (mcc$beacon != null) mcc$powers(); // the game's own looks for itself, over some ticks; who asks for it here gets it at once, as ever
        updateSegmentColors();
        if (mcc$beacon != null) mcc$beacon.levels = levels;
        addEffectsToPlayers();
    }

    /** The level and the effects of the game's beacon. */
    private void mcc$powers() {
        mcc$refresh();
        primaryEffect = mcc$power("primaryPower");
        secondaryEffect = mcc$power("secondaryPower");
    }

    private Potion mcc$power(String field) {
        try {
            var f = net.minecraft.world.level.block.entity.BeaconBlockEntity.class.getDeclaredField(field);
            f.setAccessible(true);
            return f.get(mcc$beacon) instanceof net.minecraft.core.Holder<?> h && h.value() instanceof net.minecraft.world.effect.MobEffect effect ? org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.legacy(effect) : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private void addEffectsToPlayers() {
        if (!isComplete || levels <= 0 || world.isRemote || primaryEffect == null) return;
        double range = levels * 10 + 10;
        int amplifier = levels >= 4 && primaryEffect == secondaryEffect ? 1 : 0;
        int duration = (9 + levels * 2) * 20;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var area = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(x, y, z, x + 1, y + 1, z + 1).grow(range).expand(0.0D, world.getHeight(), 0.0D);
        var hook = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122.BEACON_EFFECTS;
        if (hook.listed() && hook.active()) hook.fire(world, area, primaryEffect, secondaryEffect, duration, amplifier);
        java.util.List<?> players = world.getEntitiesWithinAABB(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, area);
        for (Object player : players) mcc$give(player, primaryEffect, duration, amplifier);
        if (levels >= 4 && primaryEffect != secondaryEffect && secondaryEffect != null) {
            for (Object player : players) mcc$give(player, secondaryEffect, duration, 0);
        }
    }

    private static void mcc$give(Object player, Potion effect, int duration, int amplifier) {
        ((legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) player).addPotionEffect(
                new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(effect, duration, amplifier, true, true));
    }

    /**
     * The beam's coloured parts up to the top of the world, then the pyramid. The numbers are those of 1.12.2's method; its bounds were y 256 and y 0,
     * here the running world's top and bottom.
     */
    private void updateSegmentColors() {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        int before = levels;
        levels = 0;
        beamSegments.clear();
        isComplete = true;
        BeamSegment segment = new BeamSegment(legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.WHITE.getColorComponentValues());
        beamSegments.add(segment);
        boolean first = true;
        int top = Math.max(256, world.getHeight());
        for (int at = y + 1; at < top; ++at) {
            var here = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(x, at, z);
            var state = world.getBlockState(here);
            var block = state.getBlock();
            float[] colors;
            if (block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STAINED_GLASS) {
                colors = state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockStainedGlass.COLOR).getColorComponentValues();
            } else if (block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STAINED_GLASS_PANE) {
                colors = state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockStainedGlassPane.COLOR).getColorComponentValues();
            } else {
                if (state.getLightOpacity(world, here) >= 15 && block != legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEDROCK) {
                    isComplete = false;
                    beamSegments.clear();
                    break;
                }
                colors = block.getBeaconColorMultiplier(state, world, here, getPos());
                if (colors == null) {
                    segment.incrementHeight();
                    continue;
                }
            }
            if (!first) {
                float[] under = segment.getColors();
                colors = new float[] {(under[0] + colors[0]) / 2.0F, (under[1] + colors[1]) / 2.0F, (under[2] + colors[2]) / 2.0F};
            }
            if (java.util.Arrays.equals(colors, segment.getColors())) {
                segment.incrementHeight();
            } else {
                segment = new BeamSegment(colors);
                beamSegments.add(segment);
            }
            first = false;
        }
        if (isComplete) {
            for (int level = 1; level <= 4 && y - level >= world.mcc$buildBottom() && mcc$layer(x, y - level, z, level); ++level) levels = level;
            if (levels == 0) isComplete = false;
        }
        if (!world.isRemote && before < levels) {
            var near = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(x, y, z, x, y - 4, z).grow(10.0D, 5.0D, 10.0D);
            for (Object player : world.getEntitiesWithinAABB(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class, near)) {
                legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers.CONSTRUCT_BEACON.trigger(
                        (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP) player, this);
            }
        }
    }

    /** Whether the layer {@code radius} blocks around a centre is all beacon bases. */
    private boolean mcc$layer(int x, int y, int z, int radius) {
        for (int i = x - radius; i <= x + radius; ++i) {
            for (int k = z - radius; k <= z + radius; ++k) {
                var here = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(i, y, k);
                if (!world.getBlockState(here).getBlock().isBeaconBase(world, here, getPos())) return false;
            }
        }
        return true;
    }

    @Override
    public boolean receiveClientEvent(int id, int type) {
        if (id != 1) return super.receiveClientEvent(id, type);
        updateBeacon();
        return true;
    }

    public java.util.List<BeamSegment> getBeamSegments() {
        if (mcc$beacon != null) {
            beamSegments.clear();
            for (var section : mcc$beacon.getBeamSections()) {
                int c = section.getColor();
                BeamSegment segment = new BeamSegment(new float[] {(c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F});
                segment.height = section.getHeight();
                beamSegments.add(segment);
            }
        }
        return beamSegments;
    }

    /** How strongly the beam is drawn: it grows in over 40 drawings a tick apart, and shrinks by the ticks nobody looked. */
    public float shouldBeamRender() {
        if (mcc$beacon != null) return mcc$beacon.getBeamSections().isEmpty() ? 0.0F : 1.0F;
        if (!isComplete) return 0.0F;
        long now = world.getTotalWorldTime();
        int unseen = (int) (now - beamRenderCounter);
        beamRenderCounter = now;
        if (unseen > 1) beamRenderScale = Math.max(0.0F, beamRenderScale - unseen / 40.0F);
        beamRenderScale = Math.min(1.0F, beamRenderScale + 0.025F);
        return beamRenderScale;
    }

    /** A vertical part of the beam with one colour. */
    public static class BeamSegment {
        private final float[] colors;
        private int height;

        public BeamSegment(float[] colorsIn) {
            this.colors = colorsIn;
            this.height = 1;
        }

        protected void incrementHeight() {
            ++this.height;
        }

        public float[] getColors() {
            return colors;
        }

        public int getHeight() {
            return height;
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound getUpdateTag() {
        return writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket() {
        return new legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 3, getUpdateTag());
    }

    @Override
    public boolean mcc$loadsPacket(int type) {
        return type == 3;
    }
}
