package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.BlockColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.IBlockColor;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.IItemColor;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/**
 * Legacy block and item colour handlers on the game's colour registries. Handlers registered before the game asks for colour handlers
 * wait in the legacy registries and are added in {@code RegisterColorHandlersEvent}; later ones are added at once. Colours get an
 * opaque alpha (the game multiplies item tints by their alpha; legacy colours had none).
 */
public final class Colors1122 {
    private static final BlockColors BLOCKS = new BlockColors();
    private static final ItemColors ITEMS = new ItemColors(BLOCKS);
    private static volatile boolean blocksOpen, itemsOpen;
    private static volatile net.minecraft.client.color.block.BlockColors gameBlockColors;

    /** The game's block colours, also while it is still building them ({@code Minecraft.getBlockColors()} is null until it has). */
    private static net.minecraft.client.color.block.BlockColors gameBlockColors() {
        var colors = gameBlockColors;
        if (colors != null) return colors;
        var client = Minecraft.getInstance();
        return client == null ? null : client.getBlockColors();
    }

    private Colors1122() {}

    public static BlockColors blocks() {
        return BLOCKS;
    }

    public static ItemColors items() {
        return ITEMS;
    }

    /** The world legacy colour handlers read (the client world; a chunk mesher's region shows the same blocks). */
    static IBlockAccess world() {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        Object world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        return world instanceof IBlockAccess access ? access : null;
    }

    static net.minecraft.client.color.block.BlockColor modernBlock(IBlockColor handler) {
        return (state, level, pos, tint) -> {
            try {
                IBlockState legacy = StatesBridge1122.toLegacy(state);
                BlockPos lp = pos == null ? null : new BlockPos(pos.getX(), pos.getY(), pos.getZ());
                IBlockAccess access = level == null ? null : world();
                // 1.12 handed the colour handler the ACTUAL state (the chunk renderer expanded it): a block that keeps its colour in a tile entity
                // reports it as a property of getActualState (Colored Redstone's dust reads its COLOR property there)
                if (legacy != null && access != null && lp != null) {
                    try {
                        IBlockState actual = legacy.getBlock().getActualState(legacy, access, lp);
                        if (actual != null) legacy = actual;
                    } catch (RuntimeException e) {
                        // the plain state stands in
                    }
                }
                return handler.colorMultiplier(legacy, access, lp, tint) | 0xFF000000;
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("a legacy block colour handler", e);
                return -1;
            }
        };
    }

    static net.minecraft.client.color.item.ItemColor modernItem(IItemColor handler) {
        return (stack, tint) -> {
            try {
                return ItemColorGuard.evaluate(stack, tint, net.minecraft.world.item.ItemStack::isSameItemSameComponents, () -> handler.colorMultiplier(Stacks1122.fromModern(stack), tint) | 0xFF000000);
            } catch (RuntimeException | LinkageError e) {
                RenderErrors1122.report("a legacy item colour handler", e);
                return -1;
            }
        };
    }

    public static void registerBlock(Block block, IBlockColor handler) {
        if (!blocksOpen || !(block.mcc$modern instanceof net.minecraft.world.level.block.Block modern)) return;
        original(modern);
        gameBlockColors().register(modernBlock(handler), modern);
    }

    /** The game's own colour handler of each block, taken before a legacy handler replaces it (null: the block has none). */
    private static final java.util.Map<net.minecraft.world.level.block.Block, java.util.Optional<net.minecraft.client.color.block.BlockColor>> ORIGINALS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Takes the game's handler of the block before anything replaces it. */
    public static void snapshot(net.minecraft.world.level.block.Block modern) {
        original(modern);
    }

    private static net.minecraft.client.color.block.BlockColor original(net.minecraft.world.level.block.Block modern) {
        var colors = gameBlockColors();
        if (colors == null) return null; // not built yet: ask again later
        return ORIGINALS.computeIfAbsent(modern, b -> java.util.Optional.ofNullable(((org.kylebeep.legacyconnector.mixin.BlockColorsAccess)
                colors).legacyconnector$blockColors().get(b))
        ).orElse(null);
    }

    /**
     * The game's own colour of a state, never a legacy handler (the vanilla handler mods take from BlockColors.blockColorMap to wrap:
     * Quark wraps grass's and registers the wrapper for grass, so asking the game's colours again looped until the stack overflowed).
     */
    public static int originalBlockColor(IBlockState state, BlockPos pos, int tint) {
        try {
            var modernState = StatesBridge1122.toModern(state);
            var provider = original(modernState.getBlock());
            if (provider == null) return 0xFFFFFF;
            var level = Minecraft.getInstance().level;
            var modernPos = pos == null ? null : new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
            return provider.getColor(modernState, modernPos == null ? null : level, modernPos, tint) & 0xFFFFFF;
        } catch (RuntimeException | LinkageError e) {
            return 0xFFFFFF;
        }
    }

    public static void registerItem(Item item, IItemColor handler) {
        if (!itemsOpen) return;
        var modern = modernItems(item);
        if (modern.length > 0) Minecraft.getInstance().getItemColors().register(modernItem(handler), modern);
    }

    /** Capture the current native providers before a legacy wrapper replaces them. */
    public static IItemColor snapshotItemHandler(Item item) {
        try {
            var client = Minecraft.getInstance();
            if (client == null || client.getItemColors() == null) return null;
            var nativeHandlers = ((org.kylebeep.legacyconnector.mixin.ItemColorsAccess) client.getItemColors())
                    .legacyconnector$itemColors();
            var modernVariants = java.util.Arrays.stream(modernItems(item)).map(net.minecraft.world.level.ItemLike::asItem).toList();
            var snapshot = ItemColorSnapshot.capture(nativeHandlers, modernVariants);
            if (snapshot.isEmpty()) return null;
            return (stack, tint) -> {
                var modern = Stacks1122.toModern(stack);
                var provider = snapshot.get(modern.getItem());
                return provider == null ? -1 : provider.getColor(modern, tint);
            };
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("capturing an item colour handler", e);
            return null;
        }
    }

    private static net.minecraft.world.level.ItemLike[] modernItems(Item item) {
        java.util.LinkedHashSet<net.minecraft.world.item.Item> set = new java.util.LinkedHashSet<>();
        for (int meta : ItemBridge1122.subtypeMetas(item)) {
            var m = ItemBridge1122.modern(item, meta);
            if (m != null) set.add(m);
        }
        if (set.isEmpty() && item.mcc$modern instanceof net.minecraft.world.item.Item m) set.add(m);
        return set.toArray(new net.minecraft.world.level.ItemLike[0]);
    }

    static void onBlockColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        // before the legacy event: a mod that wraps the game's handler there (Mystcraft's grass) needs it taken now, or the "original"
        // looked up later is its own wrapper, which then calls itself until the stack overflows
        gameBlockColors = event.getBlockColors();
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.client.event.ColorHandlerEvent.Block(BLOCKS));
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("posting ColorHandlerEvent.Block", e);
        }
        // 1.8 blocks tint their faces themselves (colorMultiplier(world, pos, renderPass), the model's tint index is the pass): the
        // handler 1.9 introduced for it, for each block that overrides the method and has none
        try {
            for (Block b : Block.REGISTRY) {
                if (b != null && BLOCKS.mcc$handler(b) == null && (Block.MCC_COLOR18.get(b.getClass()) || tinted18(b))) {
                    BLOCKS.registerBlockColorHandler((state, access, pos, tint) -> access == null || pos == null ? 0xFFFFFF
                            : b.colorMultiplier(access, pos, tint) & 0xFFFFFF, b);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("registering 1.8 block colours", e);
        }
        for (var e : BLOCKS.mcc$handlers().entrySet()) {
            if (e.getKey().mcc$modern instanceof net.minecraft.world.level.block.Block modern) {
                original(modern);
                event.register(modernBlock(e.getValue()), modern);
            }
        }
        blocksOpen = true;
    }

    static void onItemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new legacyconnector.v1_12_2.net.minecraftforge.client.event.ColorHandlerEvent.Item(ITEMS, BLOCKS));
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("posting ColorHandlerEvent.Item", e);
        }
        // 1.8 items tint their layers themselves (getColorFromItemStack(stack, renderPass)): the handler 1.9 introduced for it
        try {
            for (Item i : Item.REGISTRY) {
                if (i != null && ITEMS.mcc$handlers().get(i) == null && (Item.MCC_COLOR18.get(i.getClass()) || tinted18(i))) {
                    ITEMS.registerItemColorHandler((stack, tint) -> i.getColorFromItemStack(stack, tint) & 0xFFFFFF, i);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("registering 1.8 item colours", e);
        }
        for (var e : ITEMS.mcc$handlers().entrySet()) {
            var modern = modernItems(e.getKey());
            if (modern.length > 0) event.register(modernItem(e.getValue()), modern);
        }
        itemsOpen = true;
    }

    /**
     * A block or item of a 1.8 mod whose game class tinted it (grass, leaves, vines, stems, dust...; armour, potions, eggs, firework charges and the
     * items of tinted blocks): only a mod that wanted another colour overrode it. From 1.9 on only the game's own had handlers, a mod registers its own.
     */
    static boolean tinted18(Block block) {
        return mcc$tints(block.getClass(), Block.class) && block.getRegistryName() != null
                && org.kylebeep.legacyconnector.v1_12_2.Assets1122.source189(block.getRegistryName().getNamespace());
    }

    static boolean tinted18(Item item) {
        return mcc$tints(item.getClass(), Item.class) && item.getRegistryName() != null
                && org.kylebeep.legacyconnector.v1_12_2.Assets1122.source189(item.getRegistryName().getNamespace());
    }

    /** Whether 1.8's game class behind {@code c} (a kind of {@code Block} or {@code Item}) tinted what it drew. */
    public static boolean mcc$tints(Class<?> c, Class<?> kind) {
        return kind == Block.class ? gameClassHas(c, kind, "colorMultiplier", IBlockAccess.class, BlockPos.class, int.class)
                : gameClassHas(c, kind, "getColorFromItemStack", ItemStack.class, int.class);
    }

    /** Whether the nearest class of the game above {@code c} answers the method itself rather than leaving it to {@code base}. */
    static boolean gameClassHas(Class<?> c, Class<?> base, String method, Class<?>... parameters) {
        while (!c.getName().startsWith("legacyconnector.")) {
            c = c.getSuperclass();
            if (c == null) return false;
        }
        try {
            return org.kylebeep.legacyconnector.util.Declared.publicOwner(c, method, parameters) != base;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** A block without a handler answered -1, as it does today; 1.12's own handlers gave colours without alpha. */
    static int ofModern(int color) {
        return color == -1 ? -1 : color & 0xFFFFFF;
    }

    /** The game's colour of a state with no legacy handler (vanilla grass, leaves, water). */
    public static int modernBlockColor(IBlockState state, BlockPos pos, int tint) {
        try {
            var level = Minecraft.getInstance().level;
            var modernPos = pos == null ? null : new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
            return ofModern(Minecraft.getInstance().getBlockColors().getColor(StatesBridge1122.toModern(state), modernPos == null ? null : level, modernPos, tint));
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    /** {@code getColor(state, world, pos)}: the handler's colour without a place, for a block without one its colour on maps. */
    public static int modernBlockColor(IBlockState state, BlockPos pos) {
        try {
            return ofModern(Minecraft.getInstance().getBlockColors().getColor(StatesBridge1122.toModern(state), Minecraft.getInstance().level, pos == null ? null : pos.mcc$modern()));
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    public static int modernItemColor(ItemStack stack, int tint) {
        try {
            return Minecraft.getInstance().getItemColors().getColor(Stacks1122.toModern(stack), tint);
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }
}
