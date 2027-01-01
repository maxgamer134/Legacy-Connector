package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Argument and result converters the generated bridge methods call ({@code mc-bridges.tsv}): they turn the 1.21.1 parameters of an overridden method
 * back into what the mod's 1.20.1 method expects, and its result into what 1.21.1 wants.
 */
public final class BridgeHelpers {
    private BridgeHelpers() {}

    // ------------------------------------------------------------------ block interaction

    /** The registry provider of the running level, for a call of a library method that gained a {@code HolderLookup.Provider} parameter (the argument is ignored). */
    public static HolderLookup.Provider providerFor(net.minecraft.nbt.CompoundTag ignored) {
        return MigrateContext.provider();
    }

    /**
     * The result of the mod's {@code Block.use} as the result of {@code useItemOn}. In 1.20.1 {@code use} was all a block did with a click: after a pass the
     * item in hand had its turn. {@code PASS_TO_DEFAULT_BLOCK_INTERACTION} would first run {@code useWithoutItem}, which a mod's class inherits from its
     * parent (a door the mod keeps shut opened, a chest showed its contents).
     */
    public static ItemInteractionResult toItemResult(InteractionResult r) {
        if (r == null) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return switch (r) {
            case SUCCESS -> ItemInteractionResult.SUCCESS;
            case CONSUME -> ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> ItemInteractionResult.FAIL;
            default -> ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        };
    }

    /** Catnip's {@code PlacementOffset.placeInWorld} returned an {@code InteractionResult} in 1.20.1 and returns an {@code ItemInteractionResult} now (Create 6). */
    public static InteractionResult placeInWorld(Object offset, Level level, net.minecraft.world.item.BlockItem item, Player player, InteractionHand hand, BlockHitResult hit) {
        try {
            java.lang.reflect.Method m = Declared.publicMethod(offset.getClass(), "placeInWorld", Level.class, net.minecraft.world.item.BlockItem.class, Player.class, InteractionHand.class, BlockHitResult.class);
            ItemInteractionResult r = (ItemInteractionResult) m.invoke(offset, level, item, player, hand, hit);
            return switch (r) {
                case SUCCESS -> InteractionResult.SUCCESS;
                case CONSUME -> InteractionResult.CONSUME;
                case CONSUME_PARTIAL -> InteractionResult.CONSUME_PARTIAL;
                case FAIL -> InteractionResult.FAIL;
                default -> InteractionResult.PASS;
            };
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlacementOffset.placeInWorld", e);
        }
    }

    /** 1.20.1 {@code BlockState.use(Level, Player, InteractionHand, BlockHitResult)}: the held stack first, then the bare interaction, whichever hand it is. */
    public static InteractionResult use(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        // NeoForge's event in front of the block's answer asks the player for the stack; 1.20.1 went to the block at once
        if (player == null) return blockUse(state.getBlock(), (BlockState) state, level, hit.getBlockPos(), null, hand, hit);
        InteractionResult first = result(state.useItemOn(player.getItemInHand(hand), level, player, hand, hit));
        return first != null ? first : state.useWithoutItem(level, player, hit);
    }

    /** Built on first use: a class constant in this helper's own initialiser would load Minecraft classes before mixins are ready. */
    private static final class Use {
        static final MethodType ITEM = MethodType.methodType(ItemInteractionResult.class, ItemStack.class, BlockState.class, Level.class, BlockPos.class, Player.class,
                InteractionHand.class, BlockHitResult.class);
        static final MethodType OLD = MethodType.methodType(InteractionResult.class, BlockState.class, Level.class, BlockPos.class, Player.class, InteractionHand.class,
                BlockHitResult.class);
        static final MethodType BARE = MethodType.methodType(InteractionResult.class, BlockState.class, Level.class, BlockPos.class, Player.class, BlockHitResult.class);
    }

    /**
     * {@code super.use(...)} of a block whose parent is Minecraft's: both halves of what that parent does with a click in 1.21.1. A parent the translator
     * could not read (a library's class) that has the old method itself is asked with it.
     */
    public static InteractionResult superUse(Object block, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        String caller = SuperCalls.superCaller(block, "use(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)"
                + "Lnet/minecraft/world/InteractionResult;");
        try {
            MethodHandle own = SuperCalls.superMethod(block, caller, "use", Use.OLD);
            if (own != null) return (InteractionResult) own.invokeExact(state, level, pos, player, hand, hit);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
        return superUseFrom(block, caller, state, level, pos, player, hand, hit);
    }

    /**
     * The same for a version whose method was {@code key} (name and descriptor). The parent's methods are invoked specially from the mod's class: the
     * object's own {@code useItemOn} is the bridge that called the mod. The bare half runs for either hand: 1.20.1's {@code use} did not ask which it
     * was, except the respawn anchor's, whose 1.21.1 item half decides that.
     */
    public static InteractionResult superUse(Object block, String key, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return superUseFrom(block, SuperCalls.superCaller(block, key), state, level, pos, player, hand, hit);
    }

    private static InteractionResult superUseFrom(Object block, String caller, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        try {
            MethodHandle item = SuperCalls.superMethod(block, caller, "useItemOn", Use.ITEM);
            if (item != null) {
                InteractionResult first = result((ItemInteractionResult) item.invokeExact(held(player, hand), state, level, pos, player, hand, hit));
                if (first != null) return first;
            }
            MethodHandle bare = SuperCalls.superMethod(block, caller, "useWithoutItem", Use.BARE);
            return bare == null ? InteractionResult.PASS : (InteractionResult) bare.invokeExact(state, level, pos, player, hit);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** {@code block.use(...)} called on a block, which need not be the state's: that block's answer, as {@link #superUse} puts it together. */
    public static InteractionResult blockUse(net.minecraft.world.level.block.state.BlockBehaviour block, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        InteractionResult first = result(BlockCalls1201.useItemOn(block, held(player, hand), state, level, pos, player, hand, hit));
        return first != null ? first : BlockCalls1201.useWithoutItem(block, state, level, pos, player, hit);
    }

    /** What the click is made with: a machine may click without a player, whom 1.20.1's {@code use} only handed on. */
    private static ItemStack held(Player player, InteractionHand hand) {
        return player == null ? ItemStack.EMPTY : player.getItemInHand(hand);
    }

    /** What {@code useItemOn} answered in 1.20.1's terms, or null when the bare half is still to come. */
    private static InteractionResult result(ItemInteractionResult item) {
        return switch (item) {
            case SUCCESS -> InteractionResult.SUCCESS;
            case CONSUME -> InteractionResult.CONSUME;
            case CONSUME_PARTIAL -> InteractionResult.CONSUME_PARTIAL;
            case FAIL -> InteractionResult.FAIL;
            case SKIP_DEFAULT_BLOCK_INTERACTION -> InteractionResult.PASS;
            case PASS_TO_DEFAULT_BLOCK_INTERACTION -> null;
        };
    }

    // ------------------------------------------------------------------ tooltips

    /** The context of the tooltip a mod's old method is writing, which got only its level: its super call and the methods it calls get it back. */
    private static final ThreadLocal<java.lang.ref.WeakReference<Object>> TOOLTIP = new ThreadLocal<>();

    public static net.minecraft.world.level.BlockGetter tooltipGetter(Item.TooltipContext ctx) {
        return tooltipLevel(ctx);
    }

    public static Level tooltipLevel(Item.TooltipContext ctx) {
        if (ctx == null) return null;
        TOOLTIP.set(new java.lang.ref.WeakReference<>(ctx));
        return ctx.level();
    }

    /** The level a 1.20.1 tooltip passes on (null: none) as the context of 1.21.1: the one the game asked with when it is that level's, else a new one. */
    public static Item.TooltipContext tooltipContext(Level level) {
        var asked = TOOLTIP.get();
        return asked != null && asked.get() instanceof Item.TooltipContext ctx && ctx.level() == level ? ctx : Item.TooltipContext.of(level);
    }

    /** The same for a block's tooltip, which was handed a getter. */
    public static Item.TooltipContext tooltipContext(net.minecraft.world.level.BlockGetter level) {
        return tooltipContext(level instanceof Level l ? l : null);
    }

    // ------------------------------------------------------------------ recipes

    /** {@code GameEventListener.handleGameEvent}: 1.21.1 passes the event as a holder, 1.20.1 mods take the event itself. */
    public static net.minecraft.world.level.gameevent.GameEvent gameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> holder) {
        return holder.value();
    }

    /** The registry access argument of {@code assemble}/{@code getResultItem}: 1.21.1 passes a provider, the mod wants the {@code RegistryAccess}. */
    public static RegistryAccess registryAccess(HolderLookup.Provider provider) {
        MigrateContext.remember(provider);
        return provider instanceof RegistryAccess ra ? ra : MigrateContext.registries();
    }

    /** A {@link RecipeInput} as the {@link Container} 1.20.1 recipes were matched against (a crafting grid when the input is one). */
    public static Container container(RecipeInput input) {
        if (input instanceof ContainerInput ci) return ci.container();
        Container origin = input == null ? null : CRAFT_ORIGINS.get(input);
        if (origin != null) return origin;
        if (!(input instanceof CutGrid1201 grid) || input == CraftingInput.EMPTY) return new GridContainer(input);
        // one for all recipes asked with this input: a lookup asks each recipe of a hosted mod. Another thread gets its own
        GridContainer shown = grid.legacyconnector$shown();
        if (shown == null) grid.legacyconnector$shown(shown = new GridContainer(input));
        else if (shown.owner != Thread.currentThread().threadId()) return new GridContainer(input);
        else shown.showInput();
        return shown;
    }

    /** A {@link Container} as the {@link RecipeInput} 1.21.1 recipes are matched against. */
    public static RecipeInput input(Container container) {
        // a recipe that asks for other recipes with its container: up to 1.20.1 there was one container, the table's, so they see what it wrote and it sees
        // what they write. Containers of their own would hide both from a mod that counts on it, so a nested question stays on the same one
        if (container instanceof GridContainer g) return g.input instanceof CraftingInput && !g.holdsInput() ? craftInput(g) : g.input;
        if (container instanceof CraftingContainer cc) return craftInput(cc);
        return new ContainerInput(container);
    }

    /**
     * The crafting input of a grid, the same object while the grid holds the same stacks: a lookup that tests every recipe of a type against one
     * legacy container (a mod's {@code getRecipeFor} over thousands of recipes) made a new input and a new {@link #CRAFT_ORIGINS} entry per recipe,
     * millions between two collections, and grew that map's tables to millions of slots.
     */
    static CraftingInput craftInput(CraftingContainer cc) {
        LastInput last = LAST_INPUTS.get(cc);
        if (last != null && last.holds(cc)) return last.input();
        CraftingInput in = cc.asCraftInput();
        if (in == CraftingInput.EMPTY) return in; // the shared empty input belongs to no container
        CRAFT_ORIGINS.put(in, cc);
        LAST_INPUTS.put(cc, LastInput.of(in, cc));
        return in;
    }

    /** Remembers the grid an input was made from, for a legacy recipe that is handed the input back ({@link #container}). */
    static CraftingInput madeFrom(CraftingInput input, CraftingContainer grid) {
        CRAFT_ORIGINS.put(input, grid);
        return input;
    }

    /** A grid's last input with the stacks it was made from (the same objects, and copies to see a stack changed in place). */
    private record LastInput(CraftingInput input, ItemStack[] stacks, ItemStack[] copies) {
        static LastInput of(CraftingInput input, CraftingContainer cc) {
            int n = cc.getContainerSize();
            ItemStack[] stacks = new ItemStack[n], copies = new ItemStack[n];
            for (int i = 0; i < n; i++) {
                stacks[i] = cc.getItem(i);
                copies[i] = stacks[i].copy();
            }
            return new LastInput(input, stacks, copies);
        }

        boolean holds(CraftingContainer cc) {
            if (cc.getContainerSize() != stacks.length) return false;
            for (int i = 0; i < stacks.length; i++) {
                ItemStack now = cc.getItem(i);
                if (now != stacks[i] || !ItemStack.matches(now, copies[i])) return false;
            }
            return true;
        }
    }

    // --- ATM8 client gaps
    /**
     * The container each crafting input was made from (weak identity keys), so 1.20.1 code handed the input back gets its own container, not a copy: a mod's
     * inventory that extends the vanilla crafting container (and carries more, such as fluids) is cast back to its own type by the mod's recipe. Copied,
     * the cast failed and the server crashed ticking the block (pack client run 40).
     */
    private static final java.util.concurrent.ConcurrentMap<RecipeInput, Container> CRAFT_ORIGINS = new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();
    /** Each grid's last input ({@link #craftInput}); the origins map holds its grids weakly, so a grid and its last input are collected together. */
    private static final java.util.concurrent.ConcurrentMap<CraftingContainer, LastInput> LAST_INPUTS = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    // --- END ATM8 client gaps

    /**
     * The input a recipe of this type takes in 1.21.1, from the container a 1.20.1 caller passed: vanilla's cooking and stonecutting recipes cast it to
     * {@code SingleRecipeInput} (the container's first slot), smithing to {@code SmithingRecipeInput} (slots 0-2); other types get {@link #input(Container)}.
     */
    public static RecipeInput input(net.minecraft.world.item.crafting.RecipeType<?> type, Container container) {
        if (container instanceof GridContainer) return input(container);
        if (type == net.minecraft.world.item.crafting.RecipeType.SMELTING || type == net.minecraft.world.item.crafting.RecipeType.BLASTING
                || type == net.minecraft.world.item.crafting.RecipeType.SMOKING || type == net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING
                || type == net.minecraft.world.item.crafting.RecipeType.STONECUTTING) {
            return new net.minecraft.world.item.crafting.SingleRecipeInput(container.getContainerSize() > 0 ? container.getItem(0) : ItemStack.EMPTY);
        }
        if (type == net.minecraft.world.item.crafting.RecipeType.SMITHING && container.getContainerSize() >= 3) {
            return new net.minecraft.world.item.crafting.SmithingRecipeInput(container.getItem(0), container.getItem(1), container.getItem(2));
        }
        // up to 1.19.3 the smithing table had no template: the item, then what is added to it
        if (type == net.minecraft.world.item.crafting.RecipeType.SMITHING && container.getContainerSize() == 2) {
            return new net.minecraft.world.item.crafting.SmithingRecipeInput(ItemStack.EMPTY, container.getItem(0), container.getItem(1));
        }
        // a crafting container used for another recipe type (a mod's machine inventory built on the vanilla grid) stays itself: the mod's recipe gets it back
        if (container instanceof CraftingContainer) return type == net.minecraft.world.item.crafting.RecipeType.CRAFTING ? input(container) : new ContainerInput(container);
        return input(container);
    }

    /** {@link #input(net.minecraft.world.item.crafting.RecipeType, Container)} for the input class this recipe's own 1.21.1 class takes. */
    public static RecipeInput input(net.minecraft.world.item.crafting.Recipe<?> recipe, Container container) {
        if (recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe || recipe instanceof net.minecraft.world.item.crafting.SingleItemRecipe) {
            return input(net.minecraft.world.item.crafting.RecipeType.SMELTING, container);
        }
        if (recipe instanceof net.minecraft.world.item.crafting.SmithingRecipe) return input(net.minecraft.world.item.crafting.RecipeType.SMITHING, container);
        if (container instanceof CraftingContainer && !(container instanceof GridContainer) && !(recipe instanceof net.minecraft.world.item.crafting.CraftingRecipe)) {
            return new ContainerInput(container);
        }
        return input(container);
    }

    /** Input view of a container that is not a crafting grid. */
    public record ContainerInput(Container container) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            return container.getItem(index);
        }

        @Override
        public int size() {
            return container.getContainerSize();
        }

        /**
         * Never: 1.21.1's recipe manager finds nothing for an empty input without asking a recipe, up to 1.20.1 every recipe was asked. A mod's container may
         * have no slots at all and carry what its recipes look at itself (Mantle's {@code IEmptyInventory}: Tinkers' stations), or hold only a fluid.
         */
        @Override
        public boolean isEmpty() {
            return false;
        }
    }

    /**
     * Container view of an input (copies the stacks: recipes only read them). An input that was cut out of a grid is shown as that whole grid, the items where they
     * lie in it: a mod's shaped recipe that keeps its empty rows and columns (a tool in one corner, a plate in another) compared them with a smaller grid
     * and never matched.
     */
    public static final class GridContainer extends net.minecraft.world.SimpleContainer implements CraftingContainer {
        final RecipeInput input;
        private final int width;
        private final int height;
        /** Columns of the input, and the slot of the grid its first item lies in. */
        private final int columns;
        private final int first;
        /** The thread it was made in; no other one is shown it ({@link #container}). */
        final long owner = Thread.currentThread().threadId();

        GridContainer(RecipeInput input) {
            this(input, input instanceof CutGrid1201 cut && cut.legacyconnector$gridWidth() > 0 ? cut : null);
        }

        private GridContainer(RecipeInput input, CutGrid1201 cut) {
            super(cut == null ? input.size() : cut.legacyconnector$gridWidth() * cut.legacyconnector$gridHeight());
            this.input = input;
            this.columns = input instanceof CraftingInput g ? g.width() : input.size();
            this.width = cut == null ? columns : cut.legacyconnector$gridWidth();
            this.height = cut != null ? cut.legacyconnector$gridHeight() : input instanceof CraftingInput g ? g.height() : 1;
            this.first = cut == null ? 0 : cut.legacyconnector$top() * width + cut.legacyconnector$left();
            showInput();
        }

        /** The items of the input again, for the next recipe asked: the last one may have put something else into the container. */
        void showInput() {
            for (int i = 0; i < getContainerSize(); i++) {
                ItemStack item = given(i);
                if (getItem(i) != item) setItem(i, item);
            }
        }

        boolean holdsInput() {
            for (int i = 0; i < getContainerSize(); i++) {
                ItemStack given = given(i), now = getItem(i);
                if (now != given && !(now.isEmpty() && given.isEmpty())) return false;
            }
            return true;
        }

        /** What the input has in this slot of the grid. */
        private ItemStack given(int slot) {
            int column = slot % width - first % width;
            int row = slot / width - first / width;
            int at = column < 0 || column >= columns || row < 0 ? -1 : row * columns + column;
            return at < 0 || at >= input.size() ? ItemStack.EMPTY : input.getItem(at);
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }
    }

    // ------------------------------------------------------------------ blocks and block entities

    /** {@code BlockEntity.saveWithFullMetadata()}: the provider is the one of the running game. */
    public static net.minecraft.nbt.CompoundTag saveWithFullMetadata(net.minecraft.world.level.block.entity.BlockEntity be) {
        return OldItemKeys1201.shown(be.saveWithFullMetadata(MigrateContext.provider()));
    }

    /** {@code LootContext.getResolver().getLootTable(id)}. */
    public static net.minecraft.world.level.storage.loot.LootTable lootTable(net.minecraft.core.HolderGetter.Provider provider, net.minecraft.resources.ResourceLocation id) {
        return provider.get(net.minecraft.core.registries.Registries.LOOT_TABLE, net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id))
                .map(net.minecraft.core.Holder::value).orElse(net.minecraft.world.level.storage.loot.LootTable.EMPTY);
    }

    private static java.lang.reflect.Field evaluatorMob;

    /** {@code NodeEvaluator.getBlockPathType(level, x, y, z)}: the path type at a position, asked with the evaluator's own mob. */
    public static net.minecraft.world.level.pathfinder.PathType pathTypeAt(net.minecraft.world.level.pathfinder.NodeEvaluator evaluator, net.minecraft.world.level.BlockGetter level, int x, int y, int z) {
        try {
            if (evaluatorMob == null) {
                evaluatorMob = net.minecraft.world.level.pathfinder.NodeEvaluator.class.getDeclaredField("mob");
                evaluatorMob.setAccessible(true);
            }
            net.minecraft.world.entity.Mob mob = (net.minecraft.world.entity.Mob) evaluatorMob.get(evaluator);
            return evaluator.getPathType(new net.minecraft.world.level.pathfinder.PathfindingContext(mob.level(), mob), x, y, z);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return net.minecraft.world.level.pathfinder.PathType.OPEN;
        }
    }

    private static java.lang.reflect.Field evaluatorContext;

    /**
     * 1.20.1's inherited {@code NodeEvaluator.level} (the PathNavigationRegion the evaluator was prepared with); 1.21.1 keeps it in {@code currentContext.level()}
     * (a PathNavigationRegion at runtime: PathNavigation hands its region to prepare). Reads before prepare give null as in 1.20.1.
     */
    public static net.minecraft.world.level.PathNavigationRegion evaluatorLevel(net.minecraft.world.level.pathfinder.NodeEvaluator evaluator) {
        try {
            if (evaluatorContext == null) {
                evaluatorContext = net.minecraft.world.level.pathfinder.NodeEvaluator.class.getDeclaredField("currentContext");
                evaluatorContext.setAccessible(true);
            }
            var ctx = (net.minecraft.world.level.pathfinder.PathfindingContext) evaluatorContext.get(evaluator);
            return ctx != null && ctx.level() instanceof net.minecraft.world.level.PathNavigationRegion r ? r : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** A place on a sprite as 1.20.1's {@code getU(x)} and {@code getV(y)} counted it, 0 to 16; 1.21.1's go from 0 to 1. */
    public static double spriteUnits(float share) {
        return share * 16.0D;
    }
}
