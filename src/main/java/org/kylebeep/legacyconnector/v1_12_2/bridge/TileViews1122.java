package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityLockableLoot;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Legacy views of the game's own block entities, so 1.12.2 code that asks a world for the tile entity at a chest, furnace, sign or
 * spawner gets the 1.12 class ({@code TileEntityChest}, {@code TileEntityFurnace}, ...) reading and writing the modern one. One view per
 * block entity, refreshed each time it is handed out. Any other block entity with an inventory is a plain lockable inventory view.
 */
public final class TileViews1122 {
    private static final Map<BlockEntity, TileEntity> VIEWS = new WeakHashMap<>();

    static {
        // the views hold their block entity (and through it its level): dropped when the game is done with it
        if (org.kylebeep.legacyconnector.core.ViewLiveness.sweepDeadViews()) {
            org.kylebeep.legacyconnector.core.ViewSweeper.register("1.12.2 game block entity", VIEWS,
                    org.kylebeep.legacyconnector.core.ViewLiveness::blockEntityGone);
        }
    }

    private TileViews1122() {}

    /** The legacy view of a game block entity; a bare tile entity, never kept, for one that neither 1.12.2 had a class for nor offers it anything. */
    public static TileEntity view(World world, BlockEntity be) {
        if (be == null) return null;
        if (be instanceof LegacyMovingPiston1122 own) return own.legacy();
        TileEntity view = existing(be);
        boolean made = false;
        if (view == null) {
            // without the lock: a view may read its block, which can wait for a chunk whose generator asks for a view as well
            view = create(be);
            if (view == null) return be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity ? null : plain(world, be);
            synchronized (VIEWS) {
                TileEntity first = VIEWS.putIfAbsent(be, view);
                if (first != null) view = first;
                else made = true;
            }
        }
        var p = be.getBlockPos();
        view.mcc$bind(world, new BlockPos(p.getX(), p.getY(), p.getZ()), be);
        if (made) TileViewData1122.load(view, be);
        refresh(view);
        return view;
    }

    private static TileEntity plain(World world, BlockEntity be) {
        TileEntity view = new PlainTile1122();
        var p = be.getBlockPos();
        view.mcc$bind(world, new BlockPos(p.getX(), p.getY(), p.getZ()), be);
        return view;
    }

    /**
     * A tile entity put on a block that has the game's own (or a modern mod's) block entity: that one takes over what the tile holds. The tile is the
     * view of one taken away elsewhere (a mod that carries blocks), or a tile of its own that a mod filled or loaded from a tag ({@code TileEntity.create}).
     * It is the block's from there on, as 1.12.2's chunk kept the object it was given. Whether anything was done.
     */
    public static boolean fill(World world, BlockEntity be, TileEntity te, net.minecraft.core.HolderLookup.Provider registries) {
        if (te.mcc$host == be) {
            shows(world, be, te);
            return true;
        }
        try {
            // a head's kind and a bed's or banner's colour are the block today, which the block entity does not say
            boolean inBlock = te instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull || te instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBed
                    || te instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner;
            // that first, it may bring a new block entity
            if (te.mcc$host != null && be.getLevel() != null && !be.isRemoved() && te instanceof org.kylebeep.legacyconnector.core.flatten.ToldByTile.OfBlock says) {
                var now = org.kylebeep.legacyconnector.core.flatten.ToldByTile.place(be.getLevel(), be.getBlockPos(), says);
                if (now != null && now.getType() == be.getType()) be = now;
            }
            if (te.mcc$host != null && org.kylebeep.legacyconnector.core.MovedBlockEntities.copy(te.mcc$host, be, registries) && !inBlock) {
                // the metadata a mod carries beside a view of a block 1.12.2 did not have does not tell its state
                if (te.getClass().getName().startsWith("org.kylebeep.legacyconnector.")) org.kylebeep.legacyconnector.core.MovedBlockEntities.stands(be, te.mcc$host.getBlockState());
                shows(world, be, te);
                return true;
            }
            TileEntity view = view(world, be);
            if (te instanceof AnsweredTile1122 answer) {
                // the block's own answer: what a mod read into it goes into the block entity; one nothing was read into leaves it as it is
                if (view == null) return false;
                if (answer.data() != null) read(view, answer.data());
                answer.placedAs(view);
                return true;
            }
            // a class of the mod's own is no tile of this block
            if (view == null || view == te || view.getClass() != te.getClass()) return false;
            view.readFromNBT(te.writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()));
            // a head of another kind is another block, with a block entity of its own
            BlockEntity now = view.mcc$host == null ? be : view.mcc$host;
            var p = now.getBlockPos();
            view.mcc$bind(world, new BlockPos(p.getX(), p.getY(), p.getZ()), now);
            org.kylebeep.legacyconnector.core.MovedBlockEntities.changed(now);
            shows(world, now, te);
            return true;
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("The contents of a legacy tile entity {} did not reach the block at {}",
                    te.getClass().getName(), be.getBlockPos(), e);
            return false;
        }
    }

    /** A tag of another place read into the view of a block entity, which stays where it is. */
    static void read(TileEntity view, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        BlockEntity be = view.mcc$host;
        World world = view.getWorld();
        var at = view.getPos();
        view.readFromNBT(tag);
        view.mcc$bind(world, at, be);
        if (be != null) org.kylebeep.legacyconnector.core.MovedBlockEntities.changed(be);
    }

    /**
     * The world hands out this tile entity for the block entity from here on, and what is written into it goes there and no longer into the block it came
     * from, which gets a view of its own when it still stands. Without a world the block entity is one made for a save: the tile entity stays what it is.
     */
    static void shows(World world, BlockEntity be, TileEntity te) {
        if (world == null) return;
        if (te instanceof PlainTile1122) { // never kept
            var at = be.getBlockPos();
            te.mcc$bind(world, new BlockPos(at.getX(), at.getY(), at.getZ()), be);
            te.updateContainingBlockInfo();
            te.validate();
            return;
        }
        TileEntity before;
        synchronized (VIEWS) {
            before = VIEWS.get(be);
            if (before != te) {
                if (te.mcc$host != null) VIEWS.remove(te.mcc$host, te);
                VIEWS.put(be, te);
            }
        }
        var p = be.getBlockPos();
        te.mcc$bind(world, new BlockPos(p.getX(), p.getY(), p.getZ()), be);
        if (before != te) {
            if (before != null) before.invalidate();
            te.mcc$show(be);
        }
        te.updateContainingBlockInfo();
        te.validate();
    }

    /** The tile entities a generator put into the chunk it made go into the game's chunk with the blocks they belong to: 1.12.2 loaded them with the chunk. */
    public static void intoChunk(net.minecraft.world.level.chunk.ChunkAccess chunk, legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk made) {
        var tiles = made.getTileEntityMap();
        if (tiles.isEmpty()) return;
        for (var entry : new java.util.ArrayList<>(tiles.entrySet())) {
            TileEntity te = entry.getValue();
            if (te == null || te.isInvalid()) continue;
            var at = entry.getKey();
            var pos = new net.minecraft.core.BlockPos(chunk.getPos().getMinBlockX() + (at.getX() & 15), at.getY(), chunk.getPos().getMinBlockZ() + (at.getZ() & 15));
            try {
                var legacy = made.getBlockState(at);
                var state = chunk.getBlockState(pos);
                if (!legacy.getBlock().hasTileEntity(legacy) || StatesBridge1122.toModern(legacy) != state) continue;
                var be = org.kylebeep.legacyconnector.core.SwappedTiles.make(pos, state);
                if (be == null) continue;
                World world = te.getWorld();
                var level = world == null ? null : world.mcc$access();
                if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host) host.mcc$setLegacy(te);
                else if (!fill(world, be, te, level == null ? net.minecraft.core.RegistryAccess.EMPTY : level.registryAccess())) continue;
                chunk.setBlockEntity(be);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities"),
                        "a tile entity its generator placed", te, pos.toShortString(), e);
            }
        }
    }

    /** A tile entity of legacy code that became the game's block entity: it is the view of it from now on. */
    public static void adopt(BlockEntity be, TileEntity tile) {
        synchronized (VIEWS) {
            VIEWS.put(be, tile);
        }
    }

    /** The view already made for a block entity, or null (none is made). */
    static TileEntity existing(BlockEntity be) {
        synchronized (VIEWS) {
            return VIEWS.get(be);
        }
    }

    private static void refresh(TileEntity view) {
        try {
            if (view instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest c) c.mcc$refresh();
            else if (view instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace f) f.mcc$refresh();
            else if (view instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBrewingStand b) b.mcc$refresh();
            else if (view instanceof Refreshable r) r.mcc$refresh();
        } catch (RuntimeException e) {
            // a view shows what it last read
        }
    }

    /** The id a tile entity is saved under: its class's; a view of a block entity 1.12.2 had no class for (a barrel, another mod's machine) has that one's own id. */
    public static String idOf(TileEntity tile, BlockEntity host) {
        String name = TileEntityBridge1122.nameOf(tile.getClass());
        if (host == null || name == null || !name.startsWith(TileEntityBridge1122.VIEW)) return name;
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(host.getType());
        return id == null ? name : id.toString();
    }

    /** A view that reads state from its block entity when handed out. */
    public interface Refreshable {
        void mcc$refresh();
    }

    private static TileEntity create(BlockEntity be) {
        try {
            for (var factory : FACTORIES) {
                TileEntity t = factory.apply(be);
                if (t != null) return t;
            }
            if (be instanceof net.minecraft.world.level.block.entity.SignBlockEntity s) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySign(s);
            if (be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity s) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull(s);
            if (be instanceof net.minecraft.world.level.block.entity.BannerBlockEntity b) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner(b);
            if (be instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity s) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner(s);
            if (be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity h) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper(h);
            if (be instanceof net.minecraft.world.level.block.entity.DropperBlockEntity d) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDropper(d);
            if (be instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity d) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDispenser(d);
            if (be instanceof net.minecraft.world.level.block.entity.BedBlockEntity b) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBed(b);
            if (be instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity p) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston(p);
            if (be instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity s) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityShulkerBox(s);
            if (be instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity j) return new legacyconnector.v1_12_2.net.minecraft.block.BlockJukebox.TileEntityJukebox(j);
            if (be instanceof net.minecraft.world.level.block.entity.ComparatorBlockEntity c) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityComparator(c);
            if (be instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity g) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndGateway(g);
            if (be instanceof net.minecraft.world.level.block.entity.TheEndPortalBlockEntity) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEndPortal();
            if (be instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity b) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBeacon(b);
            if (be instanceof net.minecraft.world.level.block.entity.CommandBlockEntity c) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock(c);
            if (be instanceof net.minecraft.world.level.block.entity.StructureBlockEntity s) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityStructure(s);
            if (be instanceof net.minecraft.world.level.block.entity.EnderChestBlockEntity) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnderChest();
            if (be instanceof net.minecraft.world.level.block.entity.DaylightDetectorBlockEntity) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDaylightDetector();
            if (be instanceof net.minecraft.world.level.block.entity.EnchantingTableBlockEntity) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityEnchantmentTable();
            if (be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest(chest);
            }
            if (be instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace) {
                return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace(furnace);
            }
            if (be instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity b) return new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBrewingStand(b);
            if (be instanceof net.minecraft.world.WorldlyContainer w) return new SidedInventoryView(w);
            if (be instanceof net.minecraft.world.Container c) return new InventoryView(c);
            // a modern chest or machine that is no Container but offers an item handler: the view answers the item handler capability
            if (ModernItems1122.offers(be) || ModernFluids1122.offers(be)) return new ItemsTile(be);
            // a modern machine without an inventory but with the energy capability: legacy generators and cables push into it
            if (ModernEnergy1122.offers(be)) return new ModernEnergy1122.EnergyTile(be);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").debug("No legacy view of {}: {}", be.getClass().getName(), e.toString());
        }
        return null;
    }

    /**
     * Views of blocks the game keeps no block entity for (a note block, a flower pot), per level and position. Held weakly: a view holds its world, and
     * reads the block again each time it is handed out, so it is kept only while legacy code has it.
     */
    private static final Map<net.minecraft.world.level.LevelAccessor, Map<Long, TileEntity>> BLOCK_VIEWS = new WeakHashMap<>();
    /** Per modern block: the 1.12.2 tile entity class its vanilla block had (from the vanilla table), or null. */
    private static final Map<net.minecraft.world.level.block.Block, java.util.Optional<Class<? extends TileEntity>>> BLOCK_TILES =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The view of a block that had a tile entity in 1.12.2 and has no block entity now (the note block keeps its note in the block state,
     * the flower pot its plant in the block): the class named by the vanilla table, bound to the position, or null.
     */
    public static TileEntity blockView(World world, net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos p) {
        var state = org.kylebeep.legacyconnector.core.worldgen.KeptLand.state(level, p); // in a region a mod kept the live land's, as getBlockState says
        if (state == null) return null;
        var block = state.getBlock();
        if (block instanceof net.minecraft.world.level.block.EntityBlock) return null;
        var type = BLOCK_TILES.computeIfAbsent(block, TileViews1122::vanillaTile);
        if (type.isEmpty()) return null;
        TileEntity view;
        synchronized (BLOCK_VIEWS) {
            var at = BLOCK_VIEWS.computeIfAbsent(level, k -> new com.google.common.collect.MapMaker().weakValues().makeMap());
            view = at.get(p.asLong());
            if (view == null || view.getClass() != type.get()) {
                try {
                    view = Declared.publicConstructor(type.get()).newInstance();
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    return null;
                }
                at.put(p.asLong(), view);
            }
        }
        view.mcc$bind(world, new BlockPos(p.getX(), p.getY(), p.getZ()), null);
        refresh(view);
        return view;
    }

    /** The tile entity class 1.12.2's block of the game made, or null. */
    static Class<? extends TileEntity> kindOf(net.minecraft.world.level.block.Block block) {
        return BLOCK_TILES.computeIfAbsent(block, TileViews1122::vanillaTile).orElse(null);
    }

    private static java.util.Optional<Class<? extends TileEntity>> vanillaTile(net.minecraft.world.level.block.Block modern) {
        try {
            // only the game's own blocks: 1.12.2's vanilla blocks are among them
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(modern);
            if (id == null || !"minecraft".equals(id.getNamespace())) return java.util.Optional.empty();
            var back = StatesBridge1122.toLegacy(modern.defaultBlockState());
            var legacy = back == null ? null : back.getBlock();
            String name = legacy == null || legacy.mcc$vanilla == null ? null : legacy.mcc$vanilla.get("te");
            if (name == null) return java.util.Optional.empty();
            Class<?> c = Class.forName("legacyconnector.v1_12_2.net.minecraft.tileentity." + name, false, TileViews1122.class.getClassLoader());
            return TileEntity.class.isAssignableFrom(c) ? java.util.Optional.of(c.asSubclass(TileEntity.class)) : java.util.Optional.empty();
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            return java.util.Optional.empty();
        }
    }

    /** Views of further block entity kinds, tried in order before the built-in ones. */
    private static final java.util.List<java.util.function.Function<BlockEntity, TileEntity>> FACTORIES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addFactory(java.util.function.Function<BlockEntity, TileEntity> factory) {
        FACTORIES.add(factory);
    }

    /** A modern block entity with an item handler capability and no container, as a legacy tile entity answering the item handler capability. */
    public static final class ItemsTile extends TileEntity {
        private BlockEntity modern;

        ItemsTile(BlockEntity modern) {
            this.modern = modern;
        }

        @Override
        public void mcc$show(BlockEntity be) {
            super.mcc$show(be);
            modern = be;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
            super.writeToNBT(compound);
            org.kylebeep.legacyconnector.core.MovedBlockEntities.write(modern, compound.mcc$modern());
            return compound;
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
            super.readFromNBT(compound);
            org.kylebeep.legacyconnector.core.MovedBlockEntities.read(modern, compound.mcc$modern());
        }

        @Override
        public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            if (capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return ModernItems1122.modern(modern, facing) != null;
            if (capability == legacyconnector.v1_12_2.net.minecraftforge.energy.CapabilityEnergy.ENERGY) return ModernEnergy1122.modern(modern, facing) != null;
            if (capability == legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return ModernFluids1122.modern(modern, facing) != null;
            return super.hasCapability(capability, facing);
        }

        @Override
        public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            T items = ModernItems1122.capability(modern, capability, facing);
            if (items != null) return items;
            T fluids = ModernFluids1122.capability(modern, capability, facing);
            if (fluids != null) return fluids;
            T energy = ModernEnergy1122.capability(modern, capability, facing);
            return energy != null ? energy : super.getCapability(capability, facing);
        }
    }

    /** A game block entity with an inventory (a barrel, a brewing stand, a mod's modern container) as a legacy inventory tile entity. */
    public static class InventoryView extends TileEntityLockableLoot {
        private net.minecraft.world.Container modern;
        private NonNullList<ItemStack> items;

        InventoryView(net.minecraft.world.Container modern) {
            this.modern = modern;
            this.items = new ModernStackList1122(modern);
        }

        @Override
        public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
            super.mcc$show(be);
            if (!(be instanceof net.minecraft.world.Container container)) return;
            modern = container;
            items = new ModernStackList1122(container);
        }

        @Override
        protected NonNullList<ItemStack> getItems() {
            return items;
        }

        @Override
        public int getSizeInventory() {
            return org.kylebeep.legacyconnector.core.inventory.Slotless.slots(modern);
        }

        /** Mods that carry a block with its contents save the tile entity and load it again at the new place. */
        @Override
        public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
            super.writeToNBT(compound);
            if (modern instanceof BlockEntity be) org.kylebeep.legacyconnector.core.MovedBlockEntities.write(be, compound.mcc$modern());
            legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper.saveAllItems(compound, items);
            if (hasCustomName()) compound.setString("CustomName", getName());
            return compound;
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound compound) {
            super.readFromNBT(compound);
            if (modern instanceof BlockEntity be) org.kylebeep.legacyconnector.core.MovedBlockEntities.readItems(be, modern, compound.mcc$modern());
            ModernStackList1122.load(compound, items); // after that one: the mod may have changed them in the tag
            mcc$readName(compound);
        }

        @Override
        protected Object mcc$viewed() {
            return modern;
        }

        /** 1.12.2's limit was 64 (the modern default is 99). */
        @Override
        public int getInventoryStackLimit() {
            return Math.min(64, modern.getMaxStackSize());
        }

        /** The block entity's progress values (brewing time, fuel...): 1.12.2's getField/setField/getFieldCount. */
        private net.minecraft.world.inventory.ContainerData data() {
            for (Class<?> c = modern.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (var f : Declared.fields(c)) {
                    if (!net.minecraft.world.inventory.ContainerData.class.isAssignableFrom(f.getType()) || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        return (net.minecraft.world.inventory.ContainerData) f.get(modern);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return null;
                    }
                }
            }
            return null;
        }

        @Override
        public int getField(int id) {
            var d = data();
            return d != null && id >= 0 && id < d.getCount() ? d.get(id) : 0;
        }

        @Override
        public void setField(int id, int value) {
            var d = data();
            if (d != null && id >= 0 && id < d.getCount()) d.set(id, value);
        }

        @Override
        public int getFieldCount() {
            var d = data();
            return d == null ? 0 : d.getCount();
        }

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return modern.canPlaceItem(index, Stacks1122.toModern(stack));
        }

        @Override
        public String getName() {
            if (!(modern instanceof net.minecraft.world.Nameable n)) return "container";
            // 1.12.2 answered the translation key until the container was named (container.brewing)
            if (!n.hasCustomName() && n.getName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) return t.getKey();
            return n.getName().getString();
        }

        @Override
        public boolean hasCustomName() {
            return modern instanceof net.minecraft.world.Nameable n && n.hasCustomName();
        }

        @Override
        public void markDirty() {
            modern.setChanged();
        }

        @Override
        public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            if (modern instanceof BlockEntity be) {
                if (capability == legacyconnector.v1_12_2.net.minecraftforge.energy.CapabilityEnergy.ENERGY) return ModernEnergy1122.modern(be, facing) != null;
                if (capability == legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
                    return ModernItems1122.modern(be, facing) != null || super.hasCapability(capability, facing);
                }
                if (capability == legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
                    return ModernFluids1122.modern(be, facing) != null;
                }
            }
            return super.hasCapability(capability, facing);
        }

        /** A modern machine with an inventory and the energy capability answers Forge Energy. */
        @Override
        public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            if (modern instanceof BlockEntity be) {
                T energy = ModernEnergy1122.capability(be, capability, facing);
                if (energy != null) return energy;
                // the block entity's own handler of the side (a barrel, a modern mod's chest), else the whole inventory
                T items = ModernItems1122.capability(be, capability, facing);
                if (items != null) return items;
                T fluids = ModernFluids1122.capability(be, capability, facing);
                if (fluids != null) return fluids;
            }
            return super.getCapability(capability, facing);
        }

        @Override
        public String getGuiID() {
            return "minecraft:container";
        }

        @Override
        public Container createContainer(InventoryPlayer playerInventory, EntityPlayer playerIn) {
            return null;
        }
    }

    /** A game block entity whose slots differ per side (a brewing stand) as a legacy sided inventory. */
    public static final class SidedInventoryView extends InventoryView implements legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory {
        private net.minecraft.world.WorldlyContainer sided;

        SidedInventoryView(net.minecraft.world.WorldlyContainer modern) {
            super(modern);
            this.sided = modern;
        }

        @Override
        public void mcc$show(net.minecraft.world.level.block.entity.BlockEntity be) {
            super.mcc$show(be);
            if (!(be instanceof net.minecraft.world.WorldlyContainer container)) return;
            sided = container;
        }

        @Override
        public int[] getSlotsForFace(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) {
            return sided.getSlotsForFace(side == null ? net.minecraft.core.Direction.UP : side.mcc$modern());
        }

        @Override
        public boolean canInsertItem(int index, ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
            return sided.canPlaceItemThroughFace(index, Stacks1122.toModern(stack), direction == null ? null : direction.mcc$modern());
        }

        @Override
        public boolean canExtractItem(int index, ItemStack stack, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing direction) {
            return sided.canTakeItemThroughFace(index, Stacks1122.toModern(stack), direction == null ? net.minecraft.core.Direction.DOWN : direction.mcc$modern());
        }
    }
}
