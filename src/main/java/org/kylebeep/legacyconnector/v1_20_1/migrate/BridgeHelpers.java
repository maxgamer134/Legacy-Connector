package org.kylebeep.legacyconnector.v1_20_1.migrate;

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

/**
 * Argument and result converters the generated bridge methods call ({@code mc-bridges.tsv}): they turn the 1.21.1 parameters of an overridden method
 * back into what the mod's 1.20.1 method expects, and its result into what 1.21.1 wants.
 */
public final class BridgeHelpers {
    private BridgeHelpers() {}

    // ------------------------------------------------------------------ block interaction

    /** The result of the mod's {@code Block.use} as the result of {@code useItemOn}: a pass lets vanilla try the empty-hand interaction. */
    /** The registry provider of the running level, for a call of a library method that gained a {@code HolderLookup.Provider} parameter (the argument is ignored). */
    public static HolderLookup.Provider providerFor(net.minecraft.nbt.CompoundTag ignored) {
        return MigrateContext.provider();
    }

    public static ItemInteractionResult toItemResult(InteractionResult r) {
        if (r == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return switch (r) {
            case SUCCESS -> ItemInteractionResult.SUCCESS;
            case CONSUME -> ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> ItemInteractionResult.FAIL;
            default -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        };
    }

    /** Catnip's {@code PlacementOffset.placeInWorld} returned an {@code InteractionResult} in 1.20.1 and returns an {@code ItemInteractionResult} now (Create 6). */
    public static InteractionResult placeInWorld(Object offset, Level level, net.minecraft.world.item.BlockItem item, Player player, InteractionHand hand, BlockHitResult hit) {
        try {
            java.lang.reflect.Method m = offset.getClass().getMethod("placeInWorld", Level.class, net.minecraft.world.item.BlockItem.class, Player.class, InteractionHand.class, BlockHitResult.class);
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

    /** 1.20.1 {@code BlockState.use(Level, Player, InteractionHand, BlockHitResult)}: the held stack first, then the bare interaction. */
    public static InteractionResult use(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase state, Level level, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult item = state.useItemOn(player.getItemInHand(hand), level, player, hand, hit);
        if (item != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && item != ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION) {
            return switch (item) {
                case SUCCESS -> InteractionResult.SUCCESS;
                case CONSUME -> InteractionResult.CONSUME;
                case CONSUME_PARTIAL -> InteractionResult.CONSUME_PARTIAL;
                default -> InteractionResult.FAIL;
            };
        }
        if (item == ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        return state.useWithoutItem(level, player, hit);
    }

    /** {@code super.use(...)} of a block whose parent is Minecraft's: the base block does nothing. */
    public static InteractionResult superUse(Object block, BlockState state, Level level, net.minecraft.core.BlockPos pos, Player player, InteractionHand hand,
                                             BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    // ------------------------------------------------------------------ tooltips

    /** {@code super.appendHoverText(...)} of an item whose parent is Minecraft's: nothing to add (1.21.1's own tooltips come from components). */
    public static void superAppendHoverText(Object item, ItemStack stack, Level level, java.util.List<net.minecraft.network.chat.Component> lines,
                                            net.minecraft.world.item.TooltipFlag flag) {}

    public static net.minecraft.world.level.BlockGetter tooltipGetter(Item.TooltipContext ctx) {
        return ctx == null ? null : ctx.level();
    }

    public static Level tooltipLevel(Item.TooltipContext ctx) {
        return ctx == null ? null : ctx.level();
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
        if (input instanceof CraftingInput grid) return new GridContainer(grid);
        return new GridContainer(input);
    }

    /** A {@link Container} as the {@link RecipeInput} 1.21.1 recipes are matched against. */
    public static RecipeInput input(Container container) {
        if (container instanceof GridContainer g) return g.input;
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

    /** Container view of an input (copies the stacks: recipes only read them). */
    public static final class GridContainer extends net.minecraft.world.SimpleContainer implements CraftingContainer {
        final RecipeInput input;
        private final int width;
        private final int height;

        GridContainer(RecipeInput input) {
            super(input.size());
            this.input = input;
            this.width = input instanceof CraftingInput g ? g.width() : input.size();
            this.height = input instanceof CraftingInput g ? g.height() : 1;
            for (int i = 0; i < input.size(); i++) setItem(i, input.getItem(i));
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
        return be.saveWithFullMetadata(MigrateContext.provider());
    }

    /** {@code super.appendHoverText(..)} of a block whose parent is Minecraft's: nothing to add. */
    public static void superAppendHoverText(Object block, ItemStack stack, net.minecraft.world.level.BlockGetter level, java.util.List<net.minecraft.network.chat.Component> lines,
                                            net.minecraft.world.item.TooltipFlag flag) {}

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
}
