package org.kylebeep.legacyconnector.compat.backport;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.slf4j.LoggerFactory;

/**
 * Et Futurum's own tools for barrels, on the game's barrel, which takes the place of the mod's wooden one: the cooper's mallet changes a chest into a barrel
 * and back, the barrel upgrade makes a metal barrel (Iron Chest) of it. The mod's code asks for its own block and tile entity on both sides.
 */
public final class BackportBarrels {
    static final String MALLET = "etfuturum:coopers_mallet", UPGRADE = "etfuturum:barrel_upgrade";
    /** The upgrades that fit a wooden barrel, by their damage ({@code ItemBarrelUpgrade}): the barrel each makes. */
    private static final String[] UPGRADES = {"iron_barrel", "copper_barrel"};

    private BackportBarrels() {}

    public static void register() {
        if (BackportSwitches.standing("etfuturum", "enableBarrel")) NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BackportBarrels::click);
    }

    private static void click(PlayerInteractEvent.RightClickBlock e) {
        Player player = e.getEntity();
        if (e.isCanceled() || e.getHand() != InteractionHand.MAIN_HAND || player.isSpectator()) return;
        ItemStack held = ItemStack.mcc$wrap(player.getMainHandItem());
        String name = held == null ? null : ItemBridge.nameOf(held.getItem());
        boolean barrel = e.getLevel().getBlockState(e.getPos()).is(Blocks.BARREL);
        if (MALLET.equals(name)) {
            // onItemUseFirst does nothing on the client, so the click goes to the server and nothing is guessed here
            if (e.getUseItem().isFalse() || !(e.getLevel() instanceof ServerLevel level) || !mallet(level, e.getPos(), player, held, barrel, e.getFace())) return;
        } else if (UPGRADE.equals(name) && barrel) {
            // BlockBarrel.onBlockActivated
            int damage = held.getItemDamage();
            if (e.getUseBlock().isFalse() || player.isShiftKeyDown() || damage < 0 || damage >= UPGRADES.length) return; // one for a metal barrel: it opens
            if (e.getLevel() instanceof ServerLevel level) {
                if (!upgrade(level, e.getPos(), UPGRADES[damage])) return;
                if (!player.getAbilities().instabuild) player.getMainHandItem().shrink(1);
            }
        } else {
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide()));
    }

    /** The mod looks beside the held slot for the block to change to, left before right ({@code swapSlots}). */
    private static boolean mallet(ServerLevel level, BlockPos pos, Player player, ItemStack held, boolean here, Direction face) {
        if (here && level.getBlockState(pos).getValue(BarrelBlock.OPEN) || !player.mayUseItemAt(pos, face, player.getMainHandItem())) return false;
        Class<?> mod = held.getItem().getClass();
        World world = World.mcc$wrap(level);
        EntityPlayer legacy = (EntityPlayer) EntityBridge.wrap(player);
        int selected = player.getInventory().selected;
        try {
            for (int slot : new int[] {selected - 1, selected + 1}) {
                if (slot < 0 || slot >= Inventory.getSelectionSize()) continue;
                net.minecraft.world.item.ItemStack other = player.getInventory().getItem(slot);
                if (other.isEmpty()) continue;
                boolean there = other.is(Items.BARREL);
                if (here && there) continue;
                ItemStack to = legacy.inventory.getStackInSlot(slot);
                if (!here && !there) {
                    if (makes(mod, to)) return false; // the mod's own case
                    continue;
                }
                Object from = here ? existing(mod, world, pos, level.getBlockState(pos)) : call(mod, "read", null, world, pos.getX(), pos.getY(), pos.getZ());
                if (from == null) return false;
                ItemStack drop = (ItemStack) call(from.getClass(), "drop", from);
                if (here ? !(boolean) call(mod, "swap", null, world, pos.getX(), pos.getY(), pos.getZ(), legacy, from, to)
                        : !toBarrel(level, world, pos, (IInventory) call(from.getClass(), "inventory", from), (int) call(from.getClass(), "facing", from))) continue;
                call(mod, "pay", null, legacy, slot, to, drop);
                return true;
            }
        } catch (ReflectiveOperationException e) {
            LoggerFactory.getLogger("LegacyConnector/Backport").warn("The mallet does not work on the game's barrels in this version of its mod: {}", e.toString());
        }
        return false;
    }

    /** Whether the mod has something to put down for this stack ({@code build}). */
    private static boolean makes(Class<?> mod, ItemStack stack) throws ReflectiveOperationException {
        return call(mod, "build", null, stack, 3) != null;
    }

    /** The mod's note of what stands there, for the game's barrel. */
    private static Object existing(Class<?> mod, World world, BlockPos pos, BlockState state) throws ReflectiveOperationException {
        if (!(world.getTileEntity(pos.getX(), pos.getY(), pos.getZ()) instanceof IInventory inventory)) return null;
        for (Class<?> c : mod.getDeclaredClasses()) {
            if (!c.getSimpleName().equals("Existing")) continue;
            Constructor<?> made = c.getDeclaredConstructor(IInventory.class, int.class, ItemStack.class);
            made.setAccessible(true);
            return made.newInstance(inventory, state.getValue(BarrelBlock.FACING).get3DDataValue(), ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.BARREL)));
        }
        throw new NoSuchMethodException("Existing");
    }

    private static boolean toBarrel(ServerLevel level, World world, BlockPos pos, IInventory from, int facing) {
        int size = from.getSizeInventory();
        if (size > 27) return false; // BarrelType.VANILLA
        net.minecraft.world.item.ItemStack[] items = new net.minecraft.world.item.ItemStack[size];
        String name = from.hasCustomInventoryName() ? from.getInventoryName() : null;
        for (int i = 0; i < size; i++) {
            ItemStack was = from.getStackInSlot(i);
            items[i] = was == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(was).copy();
            from.setInventorySlotContents(i, null);
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.from3DDataValue(facing)), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
            if (name != null) barrel.applyComponents(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.literal(name)).build(), net.minecraft.core.component.DataComponentPatch.EMPTY);
            for (int i = 0; i < size; i++) barrel.setItem(i, items[i]);
            barrel.setChanged();
        }
        world.playSoundEffect(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, "etfuturum:block.coopers_mallet.convert", 1.0F, level.random.nextFloat() * 0.1F + 0.9F);
        return true;
    }

    private static boolean upgrade(ServerLevel level, BlockPos pos, String metal) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("etfuturum", metal);
        BlockState was = level.getBlockState(pos);
        if (!(level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) || was.getValue(BarrelBlock.OPEN) || !BuiltInRegistries.BLOCK.containsKey(id)) return false;
        barrel.unpackLootTable(null);
        var saved = barrel.saveWithFullMetadata(level.registryAccess());
        net.minecraft.world.item.ItemStack[] items = new net.minecraft.world.item.ItemStack[barrel.getContainerSize()];
        for (int i = 0; i < items.length; i++) items[i] = barrel.getItem(i).copy();
        barrel.clearContent();
        World world = World.mcc$wrap(level);
        var block = legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry.findBlock("etfuturum", metal);
        if (block != null) world.setBlock(pos.getX(), pos.getY(), pos.getZ(), block, was.getValue(BarrelBlock.FACING).get3DDataValue(), 3);
        TileEntity tile = world.getTileEntity(pos.getX(), pos.getY(), pos.getZ());
        if (block == null || level.getBlockState(pos).is(Blocks.BARREL) || !(tile instanceof IInventory inventory) || inventory.getSizeInventory() < items.length) {
            level.setBlock(pos, was, Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof BarrelBlockEntity back) back.loadWithComponents(saved, level.registryAccess());
            return false;
        }
        if (barrel.getCustomName() != null) {
            NBTTagCompound nbt = new NBTTagCompound();
            tile.writeToNBT(nbt);
            nbt.setString("CustomName", org.kylebeep.legacyconnector.core.LegacyText.of(barrel.getCustomName()));
            tile.readFromNBT(nbt);
        }
        for (int i = 0; i < items.length; i++) if (!items[i].isEmpty()) inventory.setInventorySlotContents(i, ItemStack.mcc$wrap(items[i]));
        tile.markDirty();
        world.markBlockForUpdate(pos.getX(), pos.getY(), pos.getZ());
        return true;
    }

    /** The mod's own method of this name and number of parameters. */
    private static Object call(Class<?> owner, String name, Object on, Object... args) throws ReflectiveOperationException {
        for (Method m : owner.getDeclaredMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length || m.isSynthetic()) continue;
            m.setAccessible(true);
            try {
                return m.invoke(on, args);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException r) throw r;
                if (e.getCause() instanceof Error r) throw r;
                throw e;
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }
}
