package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem;
import legacyconnector.v1_7_10.net.minecraft.dispenser.IBlockSource;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.EnumFacing;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.level.block.DispenserBlock;

/** Legacy dispenser behaviours ({@code BlockDispenser.dispenseBehaviorRegistry.putObject}) become modern ones. */
public final class DispenserBridge {
    private DispenserBridge() {}

    public static void register(Object key, Object behavior) {
        if (!(key instanceof Item item) || !(behavior instanceof IBehaviorDispenseItem legacy)) return;
        DispenseItemBehavior modern = legacy instanceof ModernBehavior m ? m.modern : toModern(legacy);
        if (item.mcc$vanilla != null && item.mcc$vanilla.modern() instanceof net.minecraft.world.item.Item vanilla) {
            DispenserBlock.registerBehavior(vanilla, modern);
        }
        for (var variant : item.mcc$variants.values()) DispenserBlock.registerBehavior(variant, modern);
        synchronized (GIVEN) {
            GIVEN.put(item, modern);
        }
    }

    /** The behaviours of mods' items: an item's constructor may give one before the item has its modern items. */
    private static final java.util.Map<Item, DispenseItemBehavior> GIVEN = new java.util.IdentityHashMap<>();

    /** Called for each modern item a legacy one gets: it is dispensed as the legacy item was given. */
    public static void variantRegistered(Item item, net.minecraft.world.item.Item variant) {
        DispenseItemBehavior modern;
        synchronized (GIVEN) {
            modern = GIVEN.get(item);
        }
        if (modern != null) DispenserBlock.registerBehavior(variant, modern);
    }

    private static final java.util.Map<DispenseItemBehavior, ModernBehavior> WRAPPERS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * What 1.7.10's registry answers for an item no 1.7.10 code registered a behaviour for: the modern dispenser's behaviour of the item (a
     * vanilla one, or one another legacy version's mod registered: a 1.12.2 add-on's), as a 1.7.10 behaviour, so 1.7.10 code that wraps
     * the existing behaviour (vanilla's glass bottle, bucket) wraps the real one as it did; null when the item has only the default.
     */
    public static IBehaviorDispenseItem modernOf(Object key) {
        if (!(key instanceof Item item)) return null;
        net.minecraft.world.item.Item modernItem;
        try {
            var stack = ItemBridge.toModern(item, 1, 0);
            modernItem = stack == null || stack.isEmpty() ? null : stack.getItem();
        } catch (RuntimeException e) {
            modernItem = null;
        }
        if (modernItem == null) return null;
        DispenseItemBehavior modern = DispenserBlock.DISPENSER_REGISTRY.get(modernItem);
        if (modern == null || modern.getClass() == net.minecraft.core.dispenser.DefaultDispenseItemBehavior.class) return null;
        return fromModern(modern);
    }

    /** A modern behaviour as a 1.7.10 one (the same wrapper for the same behaviour); a wrapped 1.7.10 behaviour stays itself. */
    public static IBehaviorDispenseItem fromModern(DispenseItemBehavior modern) {
        if (modern == null) return null;
        if (modern instanceof Legacy l) return l.legacy;
        return WRAPPERS.computeIfAbsent(modern, ModernBehavior::new);
    }

    /**
     * A modern dispenser behaviour as a 1.7.10 one: runs on the real dispenser at the source's position. A {@code BehaviorDefaultDispenseItem}, as all but one
     * of those the old game registered were (Bootstrap; the splash potion's is not): mods cast the water bucket's to it.
     */
    public static final class ModernBehavior extends BehaviorDefaultDispenseItem implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        final DispenseItemBehavior modern;

        ModernBehavior(DispenseItemBehavior modern) {
            this.modern = modern;
        }

        // the modern behaviour makes its own sound and particles
        @Override
        protected void playDispenseSound(IBlockSource source) {}

        @Override
        protected void spawnDispenseParticles(IBlockSource source, EnumFacing facing) {}

        @Override
        protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            if (source == null || stack == null || source.getWorld() == null
                    || !(source.getWorld().mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel server)) return stack;
            var pos = new net.minecraft.core.BlockPos(source.getXInt(), source.getYInt(), source.getZInt());
            var be = server.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity d ? d : null;
            try {
                // the view shares its modern stack, so a behaviour that shrinks the stack shrinks the 1.7.10 one
                var shared = ItemStack.mcc$toModern(stack);
                var rest = modern.dispense(new BlockSource(server, pos, server.getBlockState(pos), be), shared);
                if (rest == shared) return stack;
                if (rest == null || rest.isEmpty()) {
                    ItemStack.mcc$set$stackSize(stack, 0);
                    return stack;
                }
                return ItemStack.mcc$wrap(rest);
            } catch (RuntimeException e) {
                // a behaviour that needs a real dispenser block entity: the default (drop the item) as 1.7.10 did for an unknown item
                return new BehaviorDefaultDispenseItem().dispense(source, stack);
            }
        }
    }

    /** A 1.7.10 behaviour as a modern one, keeping the behaviour it wraps (so it converts back to itself). */
    private record Legacy(IBehaviorDispenseItem legacy) implements DispenseItemBehavior {
        @Override
        public net.minecraft.world.item.ItemStack dispense(BlockSource source, net.minecraft.world.item.ItemStack stack) {
            ItemStack legacyStack = ItemStack.mcc$wrap(stack);
            ItemStack rest = legacy.dispense(new Source(source), legacyStack);
            // BlockDispenser.func_149941_e emptied the slot when nothing was left, it did not keep a stack of none
            return rest == null || ItemStack.mcc$get$stackSize(rest) <= 0 ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(rest);
        }
    }

    /** A 1.7.10 behaviour as a modern one: runs with the legacy view of the dispenser. */
    public static DispenseItemBehavior toModern(IBehaviorDispenseItem legacy) {
        return legacy instanceof ModernBehavior m ? m.modern : new Legacy(legacy);
    }

    /** The legacy view of the dispenser a behaviour runs for. */
    private record Source(BlockSource source) implements IBlockSource {
        @Override
        public double getX() {
            return source.pos().getX() + 0.5D;
        }

        @Override
        public double getY() {
            return source.pos().getY() + 0.5D;
        }

        @Override
        public double getZ() {
            return source.pos().getZ() + 0.5D;
        }

        @Override
        public int getXInt() {
            return source.pos().getX();
        }

        @Override
        public int getYInt() {
            return source.pos().getY();
        }

        @Override
        public int getZInt() {
            return source.pos().getZ();
        }

        @Override
        public int getBlockMetadata() {
            var state = source.state();
            return state.hasProperty(DispenserBlock.FACING) ? state.getValue(DispenserBlock.FACING).get3DDataValue() : BlockBridge.legacyMeta(state);
        }

        @Override
        public TileEntity getBlockTileEntity() {
            return getWorld().getTileEntity(getXInt(), getYInt(), getZInt());
        }

        @Override
        public World getWorld() {
            return World.mcc$wrap(source.level());
        }
    }
}
