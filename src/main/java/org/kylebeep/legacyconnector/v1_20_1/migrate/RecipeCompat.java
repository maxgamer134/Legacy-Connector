package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Recipe calls of 1.20.1 code: recipes are matched against a {@code Container} there and against a {@code RecipeInput} here, and the recipe manager hands out
 * {@code RecipeHolder}s (a recipe plus its id) instead of recipes. (The overrides of a mod's own recipe classes are bridge methods, see
 * {@code mc-bridges.tsv}; {@link BridgeHelpers} converts the argument.)
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class RecipeCompat {
    private RecipeCompat() {}

    public static boolean matches(Recipe recipe, Container container, Level level) {
        return recipe.matches(BridgeHelpers.input(recipe, container), level);
    }

    public static ItemStack assemble(Recipe recipe, Container container, RegistryAccess access) {
        MigrateContext.remember(access);
        return recipe.assemble(BridgeHelpers.input(recipe, container), access);
    }

    public static ItemStack getResultItem(Recipe recipe, RegistryAccess access) {
        MigrateContext.remember(access);
        return recipe.getResultItem(access);
    }

    public static net.minecraft.core.NonNullList<ItemStack> getRemainingItems(Recipe recipe, Container container) {
        return wholeGrid(recipe.getRemainingItems(BridgeHelpers.input(recipe, container)), container);
    }

    /**
     * What a craft leaves behind, one entry per slot of the container as up to 1.20.1. 1.21.1 matches a crafting grid cut down to its filled rows and
     * columns and answers a list for that part only: a mod's own crafting block read past its end (bread in the middle row: 3 entries for 9 slots) or put an
     * empty bucket back into another slot. A list that already has the container's size (a mod's own recipe was handed its container) is left as it is.
     */
    static net.minecraft.core.NonNullList<ItemStack> wholeGrid(net.minecraft.core.NonNullList<ItemStack> left, Container container) {
        if (left == null || !(container instanceof net.minecraft.world.inventory.CraftingContainer grid)) return left;
        int size = container.getContainerSize();
        if (left.size() >= size) return left;
        var cut = grid.asPositionedCraftInput();
        if (cut.input().size() != left.size()) return left;
        var whole = net.minecraft.core.NonNullList.withSize(size, ItemStack.EMPTY);
        int columns = cut.input().width();
        for (int i = 0; i < left.size(); i++) {
            int slot = (cut.top() + i / columns) * grid.getWidth() + cut.left() + i % columns;
            if (slot < size) whole.set(slot, left.get(i));
        }
        // slots a mod's grid has beyond its width and height are in no input; every slot of the container was asked
        for (int slot = grid.getWidth() * grid.getHeight(); slot < size; slot++) {
            ItemStack in = container.getItem(slot);
            if (in.hasCraftingRemainingItem()) whole.set(slot, in.getCraftingRemainingItem());
        }
        return whole;
    }

    /**
     * 1.21.1's {@code getRemainingItems(input)} of a mod's recipe that has the 1.20.1 one. Its answer has one entry per slot of the grid it was shown, and the game's
     * table reads one per slot of the input: the part the input was cut from is handed on (what a recipe leaves in a slot outside it has no way back). An
     * answer for a mod's own container stays whole, a mod asked for it.
     */
    public static net.minecraft.core.NonNullList<ItemStack> remainders(Object recipe, net.minecraft.world.item.crafting.RecipeInput input) {
        Container container = BridgeHelpers.container(input);
        var whole = ((OldRemainders1201) recipe).getRemainingItems(container);
        if (whole == null || !(input instanceof net.minecraft.world.item.crafting.CraftingInput part)
                || !(container instanceof BridgeHelpers.GridContainer grid) || whole.size() <= part.size()
                || whole.size() != grid.getWidth() * grid.getHeight()) return whole;
        if (!(input instanceof CutGrid1201 cut) || cut.legacyconnector$gridWidth() != grid.getWidth()) return whole;
        var left = net.minecraft.core.NonNullList.withSize(part.size(), ItemStack.EMPTY);
        for (int i = 0; i < left.size(); i++) left.set(i, whole.get((cut.legacyconnector$top() + i / part.width()) * grid.getWidth() + cut.legacyconnector$left() + i % part.width()));
        return left;
    }

    /**
     * The input of a {@code super.getRemainingItems(container)} call: the grid with its empty rows and columns, so the game's own answer has one entry per
     * slot, and the mod's override fills in its own by the container's slot numbers.
     */
    public static net.minecraft.world.item.crafting.RecipeInput wholeInput(Container container) {
        if (!(container instanceof net.minecraft.world.inventory.CraftingContainer grid)
                || container instanceof BridgeHelpers.GridContainer shown && shown.input.size() == container.getContainerSize()) {
            return BridgeHelpers.input(container);
        }
        var stacks = new java.util.ArrayList<ItemStack>(container.getContainerSize());
        for (int i = 0; i < container.getContainerSize(); i++) stacks.add(container.getItem(i));
        return BridgeHelpers.madeFrom(new net.minecraft.world.item.crafting.CraftingInput(grid.getWidth(), grid.getHeight(), stacks), grid);
    }

    public static Optional getRecipeFor(RecipeManager manager, RecipeType type, Container container, Level level) {
        Optional<RecipeHolder> found = manager.getRecipeFor(type, BridgeHelpers.input(type, container), level);
        return found.map(RecipeCompat::unwrap);
    }

    public static List getRecipesFor(RecipeManager manager, RecipeType type, Container container, Level level) {
        List<RecipeHolder> found = manager.getRecipesFor(type, BridgeHelpers.input(type, container), level);
        return found.stream().map(RecipeCompat::unwrap).collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    /**
     * The recipe of a holder the layer hands a legacy mod (1.20.1 and older listed recipes, each carrying its id): the id is remembered for
     * {@link #getId}. While the server's first data load runs the server is not "current" and the client may read another manager than the level's,
     * so the id was not found again: the server answered null (a mod's map keyed by id died on the null) and the client the shared placeholder (two
     * recipes under one key: "Duplicate key legacyconnector:unknown").
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static <R> R unwrap(RecipeHolder holder) {
        Object recipe = holder.value();
        rememberId(recipe, holder.id());
        return (R) recipe;
    }

    /**
     * What mod code takes out of a collection and casts to a recipe. The game's own collections hold {@code RecipeHolder}s since 1.20.2 and recipes up to
     * 1.20.1, under the same erased types: a mixin that gets such a collection as an argument, a local or a shadow field (the recipe book's groups, the
     * recipe manager's maps) failed its cast. Anything else is answered as it is.
     */
    public static Object listed(Object entry) {
        return entry instanceof RecipeHolder<?> holder ? unwrap(holder) : entry;
    }

    /**
     * {@code getAllRecipesFor(type)}: 1.21.1 lists {@code RecipeHolder}s, 1.20.1 listed the recipes (the erased list type is the same: a cast failed in the mod).
     * Like the lists of {@code getRecipesFor} and {@code getRecipes}, a new mutable list, as 1.18.2-1.20.1 collected it: mods sort it in place
     * (an immutable list threw UnsupportedOperationException in a JEI plugin's registerRecipes).
     */
    public static List getAllRecipesFor(RecipeManager manager, RecipeType type) {
        List<RecipeHolder> found = manager.getAllRecipesFor(type);
        return found.stream().map(RecipeCompat::unwrap).collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    }

    /** {@code getRecipes()}: 1.20.1 listed the recipes, 1.21.1 lists {@code RecipeHolder}s (same erased type: the cast fails in the mod). */
    public static java.util.Collection<Recipe<?>> getRecipes(RecipeManager manager) {
        java.util.Map<?, RecipeHolder<?>> all = manager.byName;
        boolean known = idsKnown(manager);
        int before = otherIds;
        var out = new java.util.ArrayList<Recipe<?>>(all.size());
        for (RecipeHolder<?> holder : manager.getRecipes()) out.add(known ? holder.value() : unwrap(holder));
        if (!known && all instanceof com.google.common.collect.ImmutableMap) listed(all, before);
        return out;
    }

    /**
     * The managers' recipes whose ids {@link #getRecipes} has remembered: a mod may list all of them once per item (Mana and Artifice's tiers, asked for each
     * item's tooltip). The game's map never changes; other recipes come with another map, and one that can change is looked through every time.
     */
    private static final java.util.Map<Object, Boolean> LISTED = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** How often a recipe was seen under another id than before. */
    private static volatile int otherIds;

    /** Not when that happened while the list was made: the list had passed the recipe already. */
    private static void listed(java.util.Map<?, ?> all, int before) {
        synchronized (LISTED) {
            if (before == otherIds) LISTED.put(all, Boolean.TRUE);
        }
    }

    static boolean idsKnown(RecipeManager manager) {
        return LISTED.containsKey(manager.byName);
    }

    /** {@code byKey(id)}: the recipe, not its holder. */
    public static Optional<Recipe<?>> byKey(RecipeManager manager, net.minecraft.resources.ResourceLocation id) {
        return manager.byKey(id).map(RecipeCompat::unwrap);
    }

    /**
     * {@code replaceRecipes(recipes)}: a mod that filters or reorders the manager's recipes hands back recipes; each keeps the id of its existing holder,
     * a new one is asked for its own legacy {@code getId()}.
     */
    public static void replaceRecipes(RecipeManager manager, Iterable<Recipe<?>> recipes) {
        var existing = new java.util.IdentityHashMap<Recipe<?>, RecipeHolder<?>>();
        for (RecipeHolder<?> holder : manager.getRecipes()) existing.put(holder.value(), holder);
        var replacement = new java.util.ArrayList<RecipeHolder<?>>();
        for (Recipe<?> recipe : recipes) {
            RecipeHolder<?> holder = existing.get(recipe);
            if (holder == null) holder = named(recipe);
            replacement.add(holder);
        }
        manager.replaceRecipes(replacement);
    }

    private static RecipeHolder<?> named(Recipe<?> recipe) {
        net.minecraft.resources.ResourceLocation id = ownId(recipe);
        if (id == null) id = LegacyRecipeIds.of(recipe);
        if (id == null) id = KNOWN_IDS.get(recipe);
        if (id == null) throw new IllegalArgumentException("Cannot add an unregistered recipe without an id to the recipe manager: " + recipe);
        return new RecipeHolder<>(id, recipe);
    }

    /** 1.13's {@code manager.addRecipe(recipe)}: one more recipe; an id the manager has was refused. */
    public static void addRecipe(RecipeManager manager, Recipe<?> recipe) {
        RecipeHolder<?> holder = named(recipe);
        if (manager.byKey(holder.id()).isPresent()) throw new IllegalStateException("Duplicate recipe ignored with ID " + holder.id());
        var all = new java.util.ArrayList<RecipeHolder<?>>(manager.getRecipes());
        all.add(holder);
        manager.replaceRecipes(all);
    }

    /** The id a 1.20.1 recipe class reports itself (its own {@code getId()} method, which 1.21.1's {@code Recipe} no longer declares). */
    private static net.minecraft.resources.ResourceLocation ownId(Recipe<?> recipe) {
        java.lang.invoke.MethodHandle m = OWN_ID.get(recipe.getClass()).orElse(null);
        if (m == null) return null;
        try {
            return (net.minecraft.resources.ResourceLocation) m.invoke(recipe);
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * The {@code getId()} a recipe class declares or inherits, looked up once per class: logging in asks for the ids of every recipe the player knows, and a
     * reflective search per call made that take seconds with a large pack.
     */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_ID = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            return java.util.Optional.ofNullable(OwnMethods1201.nearest(type, c -> true, "getId", net.minecraft.resources.ResourceLocation.class))
                    .map(OwnMethods1201.Own::handle);
        }
    };

    /**
     * {@code Player.awardRecipes(Collection<Recipe>)}: 1.21.1 awards {@code RecipeHolder}s (same erased type, so 1.20.1 recipes, e.g. from
     * {@code getRecipes()}, fail the cast inside the recipe book). Recipes are turned back into their holders through the player's server; elements that
     * already are holders pass unchanged, recipes the server does not hold are left out.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static int awardRecipes(net.minecraft.world.entity.player.Player player, java.util.Collection recipes) {
        return player.awardRecipes(holders(player, recipes));
    }

    /** {@code Player.resetRecipes(Collection<Recipe>)}: the same conversion as {@link #awardRecipes}. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static int resetRecipes(net.minecraft.world.entity.player.Player player, java.util.Collection recipes) {
        return player.resetRecipes(holders(player, recipes));
    }

    /** {@code new ClientboundUpdateRecipesPacket(Collection<Recipe>)}: every recipe with its id, also one the server's recipe manager does not hold. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket updateRecipes(java.util.Collection recipes) {
        List<RecipeHolder<?>> out = new java.util.ArrayList<>(recipes.size());
        for (Object o : recipes) out.add(o instanceof RecipeHolder<?> h ? h : AbstractGaps1201.recipeHolder((Recipe) o));
        return new net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket(out);
    }

    /** {@code ClientboundUpdateRecipesPacket.getRecipes()}: the recipes, not their holders. */
    public static List<Recipe<?>> updatedRecipes(net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket packet) {
        List<Recipe<?>> out = new java.util.ArrayList<>(packet.getRecipes().size());
        for (RecipeHolder<?> h : packet.getRecipes()) {
            rememberId(h.value(), h.id());
            out.add(h.value());
        }
        return out;
    }

    /** {@code ServerRecipeBook.addRecipes(Collection<Recipe>, player)}: the same conversion as {@link #awardRecipes}. */
    @SuppressWarnings("rawtypes")
    public static int addRecipes(net.minecraft.stats.ServerRecipeBook book, java.util.Collection recipes, net.minecraft.server.level.ServerPlayer player) {
        return book.addRecipes(holders(player, recipes), player);
    }

    /** {@code ServerRecipeBook.removeRecipes(Collection<Recipe>, player)}. */
    @SuppressWarnings("rawtypes")
    public static int removeRecipes(net.minecraft.stats.ServerRecipeBook book, java.util.Collection recipes, net.minecraft.server.level.ServerPlayer player) {
        return book.removeRecipes(holders(player, recipes), player);
    }

    /** {@code StonecutterMenu.getRecipes()}: the recipes, not their holders. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List stonecutterRecipes(net.minecraft.world.inventory.StonecutterMenu menu) {
        List out = new java.util.ArrayList();
        for (Object o : (List) menu.getRecipes()) out.add(o instanceof RecipeHolder holder ? unwrap(holder) : o);
        return out;
    }

    /** {@code CampfireBlockEntity.getCookableRecipe(stack)}: the recipe, not its holder. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Optional campfireRecipe(net.minecraft.world.level.block.entity.CampfireBlockEntity campfire, net.minecraft.world.item.ItemStack stack) {
        return ((Optional) campfire.getCookableRecipe(stack)).map(o -> o instanceof RecipeHolder holder ? unwrap(holder) : o);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static java.util.Collection<RecipeHolder<?>> holders(net.minecraft.world.entity.player.Player player, java.util.Collection recipes) {
        if (recipes == null || recipes.isEmpty()) return java.util.List.of();
        boolean allHolders = true;
        for (Object o : recipes) if (!(o instanceof RecipeHolder)) { allHolders = false; break; }
        if (allHolders) return recipes;
        java.util.Map<Object, RecipeHolder<?>> byValue = new java.util.IdentityHashMap<>();
        RecipeManager manager = player.level().getRecipeManager();
        for (RecipeHolder<?> h : manager.getRecipes()) byValue.put(h.value(), h);
        List<RecipeHolder<?>> out = new java.util.ArrayList<>(recipes.size());
        for (Object o : recipes) {
            if (o instanceof RecipeHolder<?> h) out.add(h);
            else if (o != null && byValue.get(o) != null) out.add(byValue.get(o));
        }
        return out;
    }

    public static boolean contains(net.minecraft.stats.RecipeBook book, Recipe recipe) {
        if (book == null || recipe == null) return false;
        net.minecraft.resources.ResourceLocation id = getId(recipe);
        return id != null && book.contains(id);
    }

    private static final ThreadLocal<Boolean> IN_OWN_ID = ThreadLocal.withInitial(() -> false);

    /**
     * Ids the layer has seen a recipe under while the manager is not the answer yet (the server's first data load, before it is "current"): the recipes a
     * legacy mod read from the manager's map ({@code Round6Compat.recipes}) or decoded from JSON ({@code Round6Compat.recipeFromJson}). Weak, by identity.
     */
    private static final java.util.Map<Object, net.minecraft.resources.ResourceLocation> KNOWN_IDS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Remembers the id a recipe was handed out or decoded under (see {@link #getId}). */
    public static void rememberId(Object recipe, net.minecraft.resources.ResourceLocation id) {
        // a read first: mods list every recipe of a type per item they show (thousands of times while a recipe viewer builds its lists at join), and the
        // read takes no lock where the write locks a segment and churns weak references
        if (recipe == null || id == null || id.equals(KNOWN_IDS.get(recipe))) return;
        if (KNOWN_IDS.put(recipe, id) == null) return;
        synchronized (LISTED) { // seen under another id: the next list says again which one the manager has
            otherIds++;
            LISTED.clear();
        }
    }

    /**
     * Post hook of a migrated 1.20.1 recipe super call ({@code super(id, category)} of a {@code CustomRecipe} or {@code SingleItemRecipe} subclass;
     * mc-calls.tsv {@code ;RecipeCompat.rememberId}): 1.21.1's constructor takes no id, so the one the mod passed is kept for {@link #getId}.
     */
    public static void rememberId(Object recipe, Object id) {
        if (id instanceof net.minecraft.resources.ResourceLocation rl) rememberId(recipe, rl);
    }

    /**
     * {@code Recipe.getId()}: recipes do not know their id in 1.21.1; it is found through the server's recipe manager, else an id the layer saw the
     * recipe under ({@link #rememberId}), else null.
     */
    public static net.minecraft.resources.ResourceLocation getId(net.minecraft.world.item.crafting.Recipe<?> recipe) {
        // a recipe class that declares its own getId() (1.20.1 recipes carried their id) answers it
        if (!IN_OWN_ID.get()) {
            IN_OWN_ID.set(true);
            try {
                net.minecraft.resources.ResourceLocation declared = ownId(recipe);
                if (declared != null && !isPlaceholder(declared)) return declared;
                // a recipe a legacy mod built in code with an id (the 1.21.1 constructor took none)
                net.minecraft.resources.ResourceLocation built = LegacyRecipeIds.of(recipe);
                if (built != null && !isPlaceholder(built)) return built;
            } finally {
                IN_OWN_ID.set(false);
            }
        }
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            net.minecraft.resources.ResourceLocation found = indexedId(server.getRecipeManager(), recipe);
            if (found != null) return found;
        }
        // a recipe the layer handed out or decoded under an id while the server was not current yet (a legacy mod rebuilding the manager's map: KubeJS)
        net.minecraft.resources.ResourceLocation known = KNOWN_IDS.get(recipe);
        if (known != null) return known;
        // a recipe that asks for its own id while its serializer still builds it (Mana and Artifice's pattern registers itself under it): the one being parsed
        net.minecraft.resources.ResourceLocation parsing = PARSING_ID.get();
        if (parsing != null) return parsing;
        // nothing better is known: the placeholder the recipe was built with, as before
        if (!IN_OWN_ID.get()) {
            IN_OWN_ID.set(true);
            try {
                net.minecraft.resources.ResourceLocation declared = ownId(recipe);
                if (declared != null) return declared;
                net.minecraft.resources.ResourceLocation built = LegacyRecipeIds.of(recipe);
                if (built != null) return built;
            } finally {
                IN_OWN_ID.set(false);
            }
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) { net.minecraft.resources.ResourceLocation id = ClientIds.find(recipe); return id != null ? id : UNKNOWN_ID; }
        return null;
    }

    /** The client's own recipe manager (a mod's info book reads recipes on the render thread, before or without an integrated server being current). */
    private static final class ClientIds {
        static net.minecraft.resources.ResourceLocation find(net.minecraft.world.item.crafting.Recipe<?> recipe) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            // no game instance yet (a mod asking while the client still loads)
            net.minecraft.client.multiplayer.ClientLevel level = mc == null ? null : mc.level;
            if (level == null) return null;
            return indexedId(level.getRecipeManager(), recipe);
        }
    }

    /** The recipes of one manager by identity, with the collection and size it was built from. */
    private record RecipeIndex(Object source, int size, java.util.Map<Object, net.minecraft.resources.ResourceLocation> ids) {}

    private static final java.util.Map<net.minecraft.world.item.crafting.RecipeManager, RecipeIndex> RECIPE_INDEXES =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * The id {@code manager} holds {@code recipe} under (by identity), or null. A mod asking for the ids of many recipes (CyclopsCore's info books, on the
     * render thread when the recipes arrive) made one walk over all of the pack's recipes per question, and the client sat for minutes after joining (ATM9
     * pack run). The index is rebuilt when the manager's recipe collection is another one (a reload, {@code replaceRecipes}) or changed size.
     */
    static net.minecraft.resources.ResourceLocation indexedId(net.minecraft.world.item.crafting.RecipeManager manager, Object recipe) {
        if (manager == null || recipe == null) return null;
        java.util.Collection<net.minecraft.world.item.crafting.RecipeHolder<?>> all = manager.getRecipes();
        RecipeIndex index = RECIPE_INDEXES.get(manager);
        if (index == null || index.source() != all || index.size() != all.size()) {
            java.util.Map<Object, net.minecraft.resources.ResourceLocation> ids = new java.util.IdentityHashMap<>(all.size() * 2);
            for (net.minecraft.world.item.crafting.RecipeHolder<?> h : all) ids.putIfAbsent(h.value(), h.id());
            index = new RecipeIndex(all, all.size(), ids);
            RECIPE_INDEXES.put(manager, index);
        }
        return index.ids().get(recipe);
    }

    // ---- recipe serializers: 1.20.1 JSON / FriendlyByteBuf form bridged to the codec pair of 1.21.1 -------------------------------

    /** The id of the recipe file the recipe manager is parsing on this thread (set by {@code RecipeManagerContextMixin}), null elsewhere. */
    private static final ThreadLocal<net.minecraft.resources.ResourceLocation> PARSING_ID = new ThreadLocal<>();

    /** Runs {@code parse} with {@code id} as the id of the recipe being read, so {@code fromJson(id, json)} gets the real id and not a placeholder. */
    public static <T> T parsingRecipe(net.minecraft.resources.ResourceLocation id, java.util.function.Supplier<T> parse) {
        net.minecraft.resources.ResourceLocation before = PARSING_ID.get();
        PARSING_ID.set(id);
        try {
            return parse.get();
        } finally {
            if (before == null) PARSING_ID.remove(); else PARSING_ID.set(before);
        }
    }

    /**
     * {@link #parsingRecipe} for a recipe file's codec. A legacy serializer that reaches a missing API ({@code SoftLinkException}), or lacks a method the
     * installed version of its library asks of it (a linkage error), fails only its recipe, as a malformed one does. So does a legacy mod's recipe that makes
     * the installed library's own serializer throw: a list whose entry names an unregistered item is still handed on, empty, by the codec, and the reader's
     * index error is none of the exceptions the recipe manager expects. Another mod's recipe keeps the game's own handling.
     */
    public static com.mojang.serialization.DataResult<?> parsingRecipeFile(net.minecraft.resources.ResourceLocation id,
            java.util.function.Supplier<com.mojang.serialization.DataResult<?>> parse) {
        try {
            return parsingRecipe(id, parse);
        } catch (SoftLinkException | LinkageError e) {
            return com.mojang.serialization.DataResult.error(e::toString);
        } catch (RuntimeException e) {
            if (!org.kylebeep.legacyconnector.core.problems.LegacyProblems.isLegacyNamespace(id.getNamespace())) throw e;
            return com.mojang.serialization.DataResult.error(e::toString);
        }
    }

    static net.minecraft.resources.ResourceLocation idForSerializer() {
        net.minecraft.resources.ResourceLocation id = PARSING_ID.get();
        return id != null ? id : UNKNOWN_ID;
    }

    static final net.minecraft.resources.ResourceLocation UNKNOWN_ID = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "unknown");

    /**
     * The ids the layer hands a recipe when it builds one without knowing the real id (a codec decoding a legacy recipe class whose constructor wants one):
     * {@link #getId} looks further for the real one before answering with such an id.
     */
    static boolean isPlaceholder(net.minecraft.resources.ResourceLocation id) {
        return UNKNOWN_ID.equals(id) || RoundCompat.UNKNOWN_RECIPE.equals(id) || Round16Compat.UNKNOWN_RECIPE_ID.equals(id);
    }

    private static java.lang.reflect.Method legacy(Object serializer, String name, Class<?>... params) {
        try {
            var m = Declared.publicMethod(serializer.getClass(), name, params);
            // a default method of a mod's own interface (Mantle's LoggingRecipeSerializer.fromNetwork) is the mod's legacy method too; one of the game's interfaces is not
            Class<?> owner = m.getDeclaringClass();
            if (owner.isInterface() && (owner.getName().startsWith("net.minecraft.") || owner.getName().startsWith("net.neoforged."))) return null;
            // a public method of a package-private serializer class (Botania's ArmorUpgradeRecipe.Serializer) cannot be invoked from here without this
            try {
                m.setAccessible(true);
            } catch (RuntimeException ignored) {
                // not ours to open: the call reports it
            }
            return m;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Object invoke(java.lang.reflect.Method m, Object target, Object... args) {
        try {
            return m.invoke(target, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Forge's {@code fromJson(id, json, IContext)}: a serializer that overrides this one (it reads tags through the context) leaves the two-argument method a stub
     * that returns null, because Forge only ever called the three-argument one.
     */
    private static java.lang.reflect.Method legacyWithContext(Object serializer) {
        return legacy(serializer, "fromJson", net.minecraft.resources.ResourceLocation.class, com.google.gson.JsonObject.class, net.neoforged.neoforge.common.conditions.ICondition.IContext.class);
    }

    /** {@code RecipeSerializer.fromJson(id, json)} on any serializer: the mod's legacy method, or the codec of a modern serializer. */
    public static Recipe fromJson(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
        return fromJson(serializer, id, json, net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY);
    }

    /**
     * Forge's {@code RecipeSerializer.fromJson(id, json, context)} on any serializer: a mod's legacy three-argument method gets the caller's context, otherwise
     * as the two-argument form. 1.21.1 has no such method: a mod that reads recipes through it (a recipe scripting mod reads every recipe of the pack so)
     * failed on each one ("Error parsing recipe", over 100,000 log lines in ATM9 client run 84) and fell back to its vanilla path.
     */
    public static Recipe fromJson(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json,
            net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        if (id == null) return fromJsonUnder(serializer, null, json, context);
        // a 1.20.1 recipe decoded from JSON carried the id it was read under: a mod that rebuilds the recipe map from them (KubeJS keys its recipes by
        // getId(), keeping one per id) needs that id back, not a placeholder (ATM9 run: 46,000 recipes collapsed onto two placeholder ids)
        Recipe recipe = parsingRecipe(id, () -> fromJsonUnder(serializer, id, json, context));
        rememberId(recipe, id);
        return recipe;
    }

    private static Recipe fromJsonUnder(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json,
            net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        if (reentered(serializer, json, true)) return superFromJson(serializer, json);
        var withContext = ofNativeMod(serializer.getClass()) ? null : legacyWithContext(serializer);
        if (withContext != null) {
            com.google.gson.JsonObject view = legacyView(json);
            return (Recipe) inLegacyCall(serializer, view, () -> invoke(withContext, serializer, id, view,
                    context != null ? context : net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY));
        }
        return fromJsonWithoutContext(serializer, id, json);
    }

    /**
     * Forge's default {@code RecipeSerializer.fromJson(id, json, context)}, reached by a mod's {@code RecipeSerializer.super.fromJson(id, json, context)} from
     * its own three-argument override: Forge's body calls the two-argument method. The general helper would find the mod's three-argument override
     * again and run it once more.
     */
    public static Recipe superFromJsonWithContext(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.resources.ResourceLocation id,
            com.google.gson.JsonObject json, net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        return fromJsonWithoutContext(serializer, id, json);
    }

    private static Recipe fromJsonWithoutContext(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.resources.ResourceLocation id,
            com.google.gson.JsonObject json) {
        var m = ofNativeMod(serializer.getClass()) ? null : legacy(serializer, "fromJson", net.minecraft.resources.ResourceLocation.class, com.google.gson.JsonObject.class);
        if (m != null) {
            com.google.gson.JsonObject view = legacyView(json);
            return (Recipe) inLegacyCall(serializer, view, () -> invoke(m, serializer, id, view));
        }
        // a modern (vanilla) serializer called by a hosted mod's wrapper (Mekanism's mek_data, a storage tier upgrade: RecipeSerializer.SHAPED_RECIPE.fromJson)
        // with the recipe as the mod wrote it: the 1.20.1 result {"item": ..} is read as the 1.21.1 stack {"id": ..}
        com.mojang.serialization.DataResult<Object> r = serializer.codec().codec().parse(MigrateContext.registries().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), modernForm(serializer, json));
        return (Recipe) r.getOrThrow(msg -> new com.google.gson.JsonParseException(String.valueOf(msg)));
    }

    // A mod serializer whose fromJson / fromNetwork / toNetwork reaches this class again for the same recipe (a super call the loader could not name more
    // precisely, a call through the RecipeSerializer interface on itself) would run its own override again, endlessly: one StackOverflowError per recipe.
    // Such a call is the mod asking for its parent's behaviour, so it reads (writes) with the codec of the nearest game superclass, as 1.20.1's inherited
    // method did; a serializer with no game superclass gets a plain error instead of the overflow.

    /** The legacy serializer calls running on this thread: {serializer, the JSON or buffer it was handed}. */
    private static final ThreadLocal<java.util.ArrayDeque<Object[]>> LEGACY_CALLS = ThreadLocal.withInitial(java.util.ArrayDeque::new);

    /** True when {@code serializer} is already reading or writing {@code data} on this thread ({@code byValue}: an equal copy of the JSON counts too). */
    static boolean reentered(Object serializer, Object data, boolean byValue) {
        for (Object[] f : LEGACY_CALLS.get()) {
            if (f[0] == serializer && (f[1] == data || byValue && f[1] != null && f[1].equals(data))) return true;
        }
        return false;
    }

    static Object inLegacyCall(Object serializer, Object data, java.util.function.Supplier<Object> call) {
        java.util.ArrayDeque<Object[]> calls = LEGACY_CALLS.get();
        calls.push(new Object[] {serializer, data});
        try {
            return call.get();
        } finally {
            calls.pop();
        }
    }

    private static Recipe superFromJson(Object serializer, com.google.gson.JsonObject json) {
        return (Recipe) RecipeSerializerCompat.readJson(superCodec(serializer, com.mojang.serialization.MapCodec.class, "fromJson"), json);
    }

    private static <T> T superCodec(Object serializer, Class<T> type, String method) {
        Class<?> game = RecipeSerializerCompat.nearestGameClass(serializer.getClass());
        T codec = game == null ? null : RecipeSerializerCompat.gameCodec(game, serializer, type);
        if (codec == null) {
            throw new com.google.gson.JsonParseException("The recipe serializer " + serializer.getClass().getName() + " called its own " + method
                    + " again for the same recipe, and has no game superclass whose " + type.getSimpleName() + " could stand in");
        }
        return codec;
    }

    /**
     * The JSON a 1.21.1 serializer reads for a recipe a hosted mod's wrapper hands it in its own (older) form: the result as {@code {"id": ..}}, and the
     * empty template slot of a 1.19.2 smithing upgrade (its serializer is the transform one now, which requires a template).
     */
    static com.google.gson.JsonObject modernForm(net.minecraft.world.item.crafting.RecipeSerializer<?> serializer, com.google.gson.JsonObject json) {
        com.google.gson.JsonObject out = RecipeSerializerCompat.legacyResult(json);
        if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SMITHING_TRANSFORM && !out.has("template")) {
            if (out == json) out = json.deepCopy();
            out.add("template", new com.google.gson.JsonArray());
        }
        return out;
    }

    /** {@code RecipeSerializer.fromNetwork(id, buf)}. */
    public static Recipe fromNetwork(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.resources.ResourceLocation id, net.minecraft.network.FriendlyByteBuf buf) {
        if (reentered(serializer, buf, false)) return (Recipe) RecipeSerializerCompat.readNetwork(superCodec(serializer, net.minecraft.network.codec.StreamCodec.class, "fromNetwork"), buf);
        var m = legacy(serializer, "fromNetwork", net.minecraft.resources.ResourceLocation.class, net.minecraft.network.FriendlyByteBuf.class);
        if (m != null) return (Recipe) inLegacyCall(serializer, buf, () -> invoke(m, serializer, id, buf));
        Recipe vanilla = VanillaWire.read(serializer, buf, callerWithCategory());
        if (vanilla != null) return vanilla;
        return (Recipe) serializer.streamCodec().decode(MigrateContext.registryBuf(buf));
    }

    /** {@code RecipeSerializer.toNetwork(buf, recipe)}. */
    public static void toNetwork(net.minecraft.world.item.crafting.RecipeSerializer serializer, net.minecraft.network.FriendlyByteBuf buf, Recipe recipe) {
        if (reentered(serializer, buf, false)) {
            RecipeSerializerCompat.writeNetwork(superCodec(serializer, net.minecraft.network.codec.StreamCodec.class, "toNetwork"), buf, recipe);
            return;
        }
        var m = legacy(serializer, "toNetwork", net.minecraft.network.FriendlyByteBuf.class, Recipe.class);
        if (m != null) {
            inLegacyCall(serializer, buf, () -> invoke(m, serializer, buf, recipe));
            return;
        }
        if (VanillaWire.write(serializer, buf, recipe, callerWithCategory())) return;
        serializer.streamCodec().encode(MigrateContext.registryBuf(buf), recipe);
    }

    /**
     * 1.20.1's network layout of the vanilla shaped, shapeless, cooking, stonecutting and smithing serializers, used when 1.20.1 code calls their {@code toNetwork} /
     * {@code fromNetwork}. Mods wrap these serializers and often write one side by hand in the 1.20.1 layout while the other side delegates (e.g. a
     * hand-written shaped {@code toNetwork} with a delegated {@code fromNetwork}); with 1.21.1's stream codec on the delegated side the recipe
     * packet misaligns and the client cannot join. Both directions of a delegating mod use this layout, so they stay symmetric too.
     * Up to 1.19.2 smithing had no template: base, addition, result.
     */
    static final class VanillaWire {
        static boolean write(net.minecraft.world.item.crafting.RecipeSerializer<?> serializer, net.minecraft.network.FriendlyByteBuf buf, Recipe<?> recipe, boolean v1193) {
            var registries = registries(buf);
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SHAPED_RECIPE && recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe r) {
                buf.writeVarInt(r.getWidth());
                buf.writeVarInt(r.getHeight());
                buf.writeUtf(r.getGroup());
                if (v1193) buf.writeEnum(r.category());
                for (net.minecraft.world.item.crafting.Ingredient i : r.getIngredients()) MiscCompat.ingredientToNetwork(i, buf);
                MiscCompat.writeItem(buf, r.getResultItem(registries));
                if (v1193) buf.writeBoolean(r.showNotification());
                return true;
            }
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SHAPELESS_RECIPE && recipe instanceof net.minecraft.world.item.crafting.ShapelessRecipe r) {
                buf.writeUtf(r.getGroup());
                if (v1193) buf.writeEnum(r.category());
                buf.writeVarInt(r.getIngredients().size());
                for (net.minecraft.world.item.crafting.Ingredient i : r.getIngredients()) MiscCompat.ingredientToNetwork(i, buf);
                MiscCompat.writeItem(buf, r.getResultItem(registries));
                return true;
            }
            if (cooking(serializer) && recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe r) {
                buf.writeUtf(r.getGroup());
                if (v1193) buf.writeEnum(r.category());
                MiscCompat.ingredientToNetwork(r.getIngredients().get(0), buf);
                MiscCompat.writeItem(buf, r.getResultItem(registries));
                buf.writeFloat(r.getExperience());
                buf.writeVarInt(r.getCookingTime());
                return true;
            }
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.STONECUTTER && recipe instanceof net.minecraft.world.item.crafting.StonecutterRecipe r) {
                buf.writeUtf(r.getGroup());
                MiscCompat.ingredientToNetwork(r.getIngredients().get(0), buf);
                MiscCompat.writeItem(buf, r.getResultItem(registries));
                return true;
            }
            if (smithing(serializer) && recipe instanceof net.minecraft.world.item.crafting.SmithingTransformRecipe r) {
                if (v1193) MiscCompat.ingredientToNetwork(r.template, buf);
                MiscCompat.ingredientToNetwork(r.base, buf);
                MiscCompat.ingredientToNetwork(r.addition, buf);
                MiscCompat.writeItem(buf, r.getResultItem(registries));
                return true;
            }
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SMITHING_TRIM && recipe instanceof net.minecraft.world.item.crafting.SmithingTrimRecipe r) {
                MiscCompat.ingredientToNetwork(r.template, buf);
                MiscCompat.ingredientToNetwork(r.base, buf);
                MiscCompat.ingredientToNetwork(r.addition, buf);
                return true;
            }
            return false;
        }

        static Recipe<?> read(net.minecraft.world.item.crafting.RecipeSerializer<?> serializer, net.minecraft.network.FriendlyByteBuf buf, boolean v1193) {
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SHAPED_RECIPE) {
                int width = buf.readVarInt();
                int height = buf.readVarInt();
                String group = buf.readUtf();
                var category = v1193 ? buf.readEnum(net.minecraft.world.item.crafting.CraftingBookCategory.class) : net.minecraft.world.item.crafting.CraftingBookCategory.MISC;
                net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> ingredients =
                        net.minecraft.core.NonNullList.withSize(width * height, net.minecraft.world.item.crafting.Ingredient.EMPTY);
                for (int i = 0; i < ingredients.size(); i++) ingredients.set(i, MiscCompat.ingredientFromNetwork(buf));
                ItemStack result = MiscCompat.readItem(buf);
                boolean notify = !v1193 || buf.readBoolean();
                return new net.minecraft.world.item.crafting.ShapedRecipe(group, category,
                        new net.minecraft.world.item.crafting.ShapedRecipePattern(width, height, ingredients, Optional.empty()), result, notify);
            }
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SHAPELESS_RECIPE) {
                String group = buf.readUtf();
                var category = v1193 ? buf.readEnum(net.minecraft.world.item.crafting.CraftingBookCategory.class) : net.minecraft.world.item.crafting.CraftingBookCategory.MISC;
                int n = buf.readVarInt();
                net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> ingredients =
                        net.minecraft.core.NonNullList.withSize(n, net.minecraft.world.item.crafting.Ingredient.EMPTY);
                for (int i = 0; i < n; i++) ingredients.set(i, MiscCompat.ingredientFromNetwork(buf));
                ItemStack result = MiscCompat.readItem(buf);
                return new net.minecraft.world.item.crafting.ShapelessRecipe(group, category, result, ingredients);
            }
            if (cooking(serializer)) {
                String group = buf.readUtf();
                var category = v1193 ? buf.readEnum(net.minecraft.world.item.crafting.CookingBookCategory.class) : net.minecraft.world.item.crafting.CookingBookCategory.MISC;
                var ingredient = MiscCompat.ingredientFromNetwork(buf);
                ItemStack result = MiscCompat.readItem(buf);
                float xp = buf.readFloat();
                int time = buf.readVarInt();
                if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SMELTING_RECIPE)
                    return new net.minecraft.world.item.crafting.SmeltingRecipe(group, category, ingredient, result, xp, time);
                if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.BLASTING_RECIPE)
                    return new net.minecraft.world.item.crafting.BlastingRecipe(group, category, ingredient, result, xp, time);
                if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SMOKING_RECIPE)
                    return new net.minecraft.world.item.crafting.SmokingRecipe(group, category, ingredient, result, xp, time);
                return new net.minecraft.world.item.crafting.CampfireCookingRecipe(group, category, ingredient, result, xp, time);
            }
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.STONECUTTER) {
                String group = buf.readUtf();
                var ingredient = MiscCompat.ingredientFromNetwork(buf);
                return new net.minecraft.world.item.crafting.StonecutterRecipe(group, ingredient, MiscCompat.readItem(buf));
            }
            if (smithing(serializer)) {
                var template = v1193 ? MiscCompat.ingredientFromNetwork(buf) : net.minecraft.world.item.crafting.Ingredient.EMPTY;
                var base = MiscCompat.ingredientFromNetwork(buf);
                var addition = MiscCompat.ingredientFromNetwork(buf);
                return new net.minecraft.world.item.crafting.SmithingTransformRecipe(template, base, addition, MiscCompat.readItem(buf));
            }
            if (serializer == net.minecraft.world.item.crafting.RecipeSerializer.SMITHING_TRIM) {
                var template = MiscCompat.ingredientFromNetwork(buf);
                var base = MiscCompat.ingredientFromNetwork(buf);
                return new net.minecraft.world.item.crafting.SmithingTrimRecipe(template, base, MiscCompat.ingredientFromNetwork(buf));
            }
            return null;
        }

        /** The transform serializer, and the one that stands under the id of 1.19.2's. */
        private static boolean smithing(net.minecraft.world.item.crafting.RecipeSerializer<?> s) {
            return s == net.minecraft.world.item.crafting.RecipeSerializer.SMITHING_TRANSFORM
                    || s == org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySmithingSerializer1192.INSTANCE;
        }

        private static boolean cooking(net.minecraft.world.item.crafting.RecipeSerializer<?> s) {
            return s == net.minecraft.world.item.crafting.RecipeSerializer.SMELTING_RECIPE || s == net.minecraft.world.item.crafting.RecipeSerializer.BLASTING_RECIPE
                    || s == net.minecraft.world.item.crafting.RecipeSerializer.SMOKING_RECIPE || s == net.minecraft.world.item.crafting.RecipeSerializer.CAMPFIRE_COOKING_RECIPE;
        }

        private static net.minecraft.core.HolderLookup.Provider registries(net.minecraft.network.FriendlyByteBuf buf) {
            return buf instanceof net.minecraft.network.RegistryFriendlyByteBuf r ? r.registryAccess() : MigrateContext.registries();
        }
    }

    /**
     * What a legacy serializer reads: the recipe as its mod wrote it, when the data converter reshaped it for a 1.21.1 serializer of that type
     * ({@code DataConverter1201.ORIGINAL_KEY}); else the recipe itself.
     */
    public static com.google.gson.JsonObject legacyView(com.google.gson.JsonObject json) {
        if (json != null && json.get(ORIGINAL_KEY) instanceof com.google.gson.JsonObject original) {
            com.google.gson.JsonObject view = original.deepCopy();
            if (!view.has("type") && json.has("type")) view.add("type", json.get("type"));
            return view;
        }
        return json;
    }

    /**
     * A converted recipe file in the shape its mod wrote it, for a mod that reads the file itself ({@code PackPaths1201}): the kept original where the
     * converter kept one ({@link #legacyView}); else the 1.21.1 result {@code {id, count, components}} back as {@code {item, count, nbt}} (custom data
     * is the stack's tag; other components have no 1.20.1 spelling and are dropped). The conditions go back under {@code conditions}, NeoForge's
     * condition types under Forge's names. Everything else is the file as converted.
     */
    public static com.google.gson.JsonObject legacyFile(com.google.gson.JsonObject json) {
        com.google.gson.JsonElement conditions = json.get("neoforge:conditions");
        com.google.gson.JsonObject out;
        if (json.get(ORIGINAL_KEY) instanceof com.google.gson.JsonObject) {
            out = legacyView(json);
        } else {
            out = json.deepCopy();
            out.remove("neoforge:conditions");
            if (out.get("result") instanceof com.google.gson.JsonObject result) out.add("result", legacyStack(result));
        }
        if (conditions != null && !out.has("conditions")) out.add("conditions", legacyConditions(conditions.deepCopy()));
        return out;
    }

    /** Hosted 1.20.1 mods are present (only they read recipe files in 1.20.1's shape). */
    public static boolean legacyReadersPresent() {
        return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.needed();
    }

    /**
     * Every recipe file's object result {@code {id, count, components}} also gets 1.20.1's keys: {@code item} (the id) and {@code nbt} (the custom data),
     * for 1.20.1 readers of the file (a recipe framework that loads recipes itself, pack tools reading outputs). The 1.21.1 keys stay; its codecs ignore
     * the added ones. Lists of results ({@code results: [...]}) get the same. A file's {@code neoforge:conditions} is also there under Forge's
     * {@code conditions} key with Forge's condition type names, as {@link #legacyFile} gives it: such a framework skipped a recipe whose conditions
     * fail only when the file had {@code conditions} (it asks {@code json.has("conditions")} before it tests them), and otherwise parsed recipes of
     * absent mods. NeoForge reads only its own key.
     */
    public static void addLegacyResultKeys(java.util.Map<net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement> files) {
        if (files == null) return;
        for (com.google.gson.JsonElement file : files.values()) {
            if (!(file instanceof com.google.gson.JsonObject recipe)) continue;
            if (recipe.get("neoforge:conditions") instanceof com.google.gson.JsonArray conditions && !recipe.has("conditions"))
                recipe.add("conditions", legacyConditions(conditions.deepCopy()));
            aliasResult(recipe.get("result"));
            if (recipe.get("results") instanceof com.google.gson.JsonArray results) for (com.google.gson.JsonElement r : results) aliasResult(r);
        }
    }

    /**
     * Every recipe file the converter reshaped for a 1.21.1 build of its mod ({@code DataConverter1201.ORIGINAL_KEY}) while the serializer of its type is
     * the hosted legacy mod's own: the file becomes the recipe as its mod wrote it (its type and NeoForge conditions kept). That serializer reads the
     * original anyway ({@link #legacyView}); a legacy reader of the recipe files (a recipe scripting mod that parses every recipe of the pack with its
     * own per-type readers) read the reshaped form and failed on each such recipe ("is not a valid result": a hosted 1.16 Create's fluid results).
     */
    public static void useHostedOriginals(java.util.Map<net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement> files) {
        useHostedOriginals(files, RecipeCompat::hostedSerializer);
    }

    static void useHostedOriginals(java.util.Map<net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement> files,
            java.util.function.Predicate<String> hostedType) {
        if (files == null) return;
        java.util.Map<String, Boolean> hosted = new java.util.HashMap<>();
        for (com.google.gson.JsonElement file : files.values()) {
            if (!(file instanceof com.google.gson.JsonObject recipe) || !(recipe.get(ORIGINAL_KEY) instanceof com.google.gson.JsonObject)) continue;
            if (!(recipe.get("type") instanceof com.google.gson.JsonPrimitive type) || !type.isString()) continue;
            if (!hosted.computeIfAbsent(type.getAsString(), hostedType::test)) continue;
            com.google.gson.JsonObject original = legacyView(recipe);
            com.google.gson.JsonElement conditions = recipe.get("neoforge:conditions");
            for (String k : new java.util.ArrayList<>(recipe.keySet())) {
                if (!k.equals(ConditionalChoices1201.CHOICES) && !k.equals(ConditionalChoices1201.CHOICE_OF)) recipe.remove(k);
            }
            for (var e : original.entrySet()) recipe.add(e.getKey(), e.getValue());
            if (conditions != null) recipe.add("neoforge:conditions", conditions);
        }
    }

    /**
     * A class of an installed mod that is neither a translated one nor the layer. Such a mod may still have the methods of the old serializers (a port kept its
     * {@code fromJson(id, json)} beside the codec), but it reads 1.21.1's recipe files: the old shape is never for it.
     */
    private static boolean ofNativeMod(Class<?> c) {
        return c.getModule().isNamed() && c.getModule() != RecipeCompat.class.getModule() && !org.kylebeep.legacyconnector.util.LegacyCallers.fromTranslatedJar(c);
    }

    /** Whether the serializer registered under {@code type} is a hosted legacy one (it has a legacy {@code fromJson}), not a 1.21.1 codec serializer. */
    static boolean hostedSerializer(String type) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(type);
        Object serializer = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.RECIPE_SERIALIZER.get(id);
        if (serializer == null) return false;
        return hostedSerializer(serializer, RecipeCompat::ofNativeMod);
    }

    static boolean hostedSerializer(Object serializer, java.util.function.Predicate<Class<?>> nativeMods) {
        if (nativeMods.test(serializer.getClass())) return false;
        return legacyWithContext(serializer) != null
                || legacy(serializer, "fromJson", net.minecraft.resources.ResourceLocation.class, com.google.gson.JsonObject.class) != null;
    }

    static void aliasResult(com.google.gson.JsonElement result) {
        if (!(result instanceof com.google.gson.JsonObject stack) || stack.has("item") || !(stack.get("id") instanceof com.google.gson.JsonPrimitive id)) return;
        // a fluid stack ({id, amount}) is no item stack: an "item" key made 1.20.1 readers take it for one ("... is not a valid result")
        if (stack.has("amount") && !stack.has("count")) return;
        stack.add("item", id);
        if (!stack.has("nbt") && stack.get("components") instanceof com.google.gson.JsonObject c && c.get("minecraft:custom_data") != null)
            stack.add("nbt", c.get("minecraft:custom_data"));
    }

    private static com.google.gson.JsonObject legacyStack(com.google.gson.JsonObject stack) {
        if (!stack.has("id") || stack.has("item")) return stack;
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        for (var e : stack.entrySet()) {
            switch (e.getKey()) {
                case "id" -> out.add("item", e.getValue());
                case "components" -> {
                    if (e.getValue() instanceof com.google.gson.JsonObject c && c.get("minecraft:custom_data") instanceof com.google.gson.JsonElement nbt) out.add("nbt", nbt);
                }
                default -> out.add(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    /** Forge's condition types ({@code forge:mod_loaded}, {@code forge:not} ...) under NeoForge's names, nested ones too: the reverse of {@link #legacyConditions}. */
    public static com.google.gson.JsonElement modernConditions(com.google.gson.JsonElement e) {
        if (e instanceof com.google.gson.JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, modernConditions(a.get(i)));
        } else if (e instanceof com.google.gson.JsonObject o) {
            for (String k : new java.util.ArrayList<>(o.keySet())) {
                com.google.gson.JsonElement v = o.get(k);
                if (k.equals("type") && v.isJsonPrimitive() && v.getAsString().startsWith("forge:")) {
                    o.addProperty("type", "neoforge:" + v.getAsString().substring("forge:".length()));
                } else {
                    o.add(k, modernConditions(v));
                }
            }
        }
        return e;
    }

    static final String NO_RECIPE = "The recipe serializer returned no recipe";

    /** Whether a recipe failed to decode only because its translated serializer answered null, 1.20.1's "no recipe here". */
    public static boolean answeredNoRecipe(com.mojang.serialization.DataResult<?> decoded) {
        return decoded.error().map(e -> e.message().equals(NO_RECIPE)).orElse(false);
    }

    /** NeoForge's condition types ({@code neoforge:mod_loaded}, {@code neoforge:not} ...) under Forge's names, nested ones too. */
    private static com.google.gson.JsonElement legacyConditions(com.google.gson.JsonElement e) {
        if (e instanceof com.google.gson.JsonArray one && one.size() == 1 && one.get(0) instanceof com.google.gson.JsonObject o
                && o.get("type") instanceof com.google.gson.JsonPrimitive type && type.getAsString().equals(ConditionsInOrder1201.ID)) {
            return legacyConditions(o.get("conditions")); // the list as the mod wrote it
        }
        if (e instanceof com.google.gson.JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, legacyConditions(a.get(i)));
        } else if (e instanceof com.google.gson.JsonObject o) {
            for (String k : new java.util.ArrayList<>(o.keySet())) {
                com.google.gson.JsonElement v = o.get(k);
                if (k.equals("type") && v.isJsonPrimitive() && v.getAsString().startsWith("neoforge:")) {
                    o.addProperty("type", "forge:" + v.getAsString().substring("neoforge:".length()));
                } else {
                    o.add(k, legacyConditions(v));
                }
            }
        }
        return e;
    }

    /** {@code DataConverter1201.ORIGINAL_KEY} (the loader's class is not on this side). */
    private static final String ORIGINAL_KEY = "legacyconnector:original";

    /** {@code codec()} of a class that declares the legacy serializer methods (added by the translator): the JSON form read through {@code JsonOps}. */
    public static com.mojang.serialization.MapCodec codec(Object serializer) {
        var m = legacy(serializer, "fromJson", net.minecraft.resources.ResourceLocation.class, com.google.gson.JsonObject.class);
        var withContext = legacyWithContext(serializer);
        return new com.mojang.serialization.MapCodec<Recipe>() {
            @Override
            public <T> java.util.stream.Stream<T> keys(com.mojang.serialization.DynamicOps<T> ops) {
                return java.util.stream.Stream.empty();
            }

            @Override
            public <T> com.mojang.serialization.DataResult<Recipe> decode(com.mojang.serialization.DynamicOps<T> ops, com.mojang.serialization.MapLike<T> input) {
                if (m == null && withContext == null) return com.mojang.serialization.DataResult.error(() -> "The recipe serializer has no fromJson");
                try {
                    com.google.gson.JsonObject obj = new com.google.gson.JsonObject();
                    input.entries().forEach(p -> {
                        String k = ops.getStringValue(p.getFirst()).result().orElse(null);
                        if (k != null) obj.add(k, ops.convertTo(com.mojang.serialization.JsonOps.INSTANCE, p.getSecond()));
                    });
                    com.google.gson.JsonObject legacyJson = legacyView(obj);
                    Recipe made;
                    if (withContext != null) {
                        // the reload's own condition context (it knows the tags), when the ops carry it
                        var context = net.neoforged.neoforge.common.conditions.ConditionalOps.retrieveContext().decode(ops, input).result().orElse(net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY);
                        made = (Recipe) invoke(withContext, serializer, idForSerializer(), legacyJson, context);
                    } else {
                        made = (Recipe) invoke(m, serializer, idForSerializer(), legacyJson);
                    }
                    // 1.20.1 skipped a recipe the serializer returned null for (a condition that does not hold); 1.21.1 would keep a holder of null and crash
                    return made == null ? com.mojang.serialization.DataResult.error(() -> NO_RECIPE) : com.mojang.serialization.DataResult.success(made);
                } catch (RuntimeException e) {
                    StackTraceElement top = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
                    return com.mojang.serialization.DataResult.error(() -> e.getMessage() != null ? e.getMessage() : e + (top == null ? "" : " at " + top));
                }
            }

            @Override
            public <T> com.mojang.serialization.RecordBuilder<T> encode(Recipe input, com.mojang.serialization.DynamicOps<T> ops, com.mojang.serialization.RecordBuilder<T> prefix) {
                return prefix.withErrorsFrom(com.mojang.serialization.DataResult.error(() -> "Legacy recipe serializers cannot write JSON"));
            }
        };
    }

    /** The server recipe collection {@link #SYNC_IDS} was built from (a reload replaces it). */
    private static volatile Object syncSource;
    private static volatile int syncSize = -1;
    private static volatile java.util.Map<Object, net.minecraft.resources.ResourceLocation> SYNC_IDS;

    /**
     * The id a recipe is sent under, for its legacy {@code fromNetwork} on the other side: an id the layer remembered, else the server recipe manager's (an
     * identity map built once per recipe set: the recipe packet sends every recipe), else {@link #getId}, else the placeholder.
     */
    static net.minecraft.resources.ResourceLocation networkId(Recipe<?> recipe) {
        net.minecraft.resources.ResourceLocation known = KNOWN_IDS.get(recipe);
        if (known != null && !isPlaceholder(known)) return known;
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            java.util.Collection<net.minecraft.world.item.crafting.RecipeHolder<?>> all = server.getRecipeManager().getRecipes();
            java.util.Map<Object, net.minecraft.resources.ResourceLocation> ids = SYNC_IDS;
            if (ids == null || syncSource != all || syncSize != all.size()) {
                ids = new java.util.IdentityHashMap<>();
                for (net.minecraft.world.item.crafting.RecipeHolder<?> h : all) ids.put(h.value(), h.id());
                SYNC_IDS = ids;
                syncSource = all;
                syncSize = all.size();
            }
            net.minecraft.resources.ResourceLocation id = ids.get(recipe);
            if (id != null) return id;
        }
        net.minecraft.resources.ResourceLocation id = getId(recipe);
        return id != null ? id : UNKNOWN_ID;
    }

    /** {@code ShapedRecipe.width} (opened by Forge): the pattern's width. */
    public static int shapedWidth(net.minecraft.world.item.crafting.ShapedRecipe recipe) {
        return recipe.getWidth();
    }

    /** {@code ShapedRecipe.height} (opened by Forge): the pattern's height. */
    public static int shapedHeight(net.minecraft.world.item.crafting.ShapedRecipe recipe) {
        return recipe.getHeight();
    }

    /** {@code ShapedRecipe.recipeItems} (opened by Forge): the pattern's ingredients, row by row. */
    public static net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> shapedItems(net.minecraft.world.item.crafting.ShapedRecipe recipe) {
        return recipe.getIngredients();
    }

    /**
     * 1.19.2/1.20.1 {@code ShapedRecipe.matches(inv, x, y, mirror)} (opened by Forge): whether the pattern, placed with its top left corner at
     * ({@code x}, {@code y}) and mirrored when asked, matches the grid; every grid slot outside the pattern must be empty. A subclass's own
     * {@code matches(inv, level)} calls it for each offset.
     */
    public static boolean shapedMatchesAt(net.minecraft.world.item.crafting.ShapedRecipe recipe, net.minecraft.world.inventory.CraftingContainer inv, int x, int y,
            boolean mirror) {
        int width = recipe.getWidth(), height = recipe.getHeight();
        net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> items = recipe.getIngredients();
        for (int i = 0; i < inv.getWidth(); i++) {
            for (int j = 0; j < inv.getHeight(); j++) {
                int k = i - x, l = j - y;
                net.minecraft.world.item.crafting.Ingredient ingredient = net.minecraft.world.item.crafting.Ingredient.EMPTY;
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    ingredient = mirror ? items.get(width - k - 1 + l * width) : items.get(k + l * width);
                }
                if (!ingredient.test(inv.getItem(i + j * inv.getWidth()))) return false;
            }
        }
        return true;
    }

    /** {@code streamCodec()}: the legacy {@code toNetwork} / {@code fromNetwork} pair over the registry-aware buffer. */
    public static net.minecraft.network.codec.StreamCodec streamCodec(Object serializer) {
        var to = legacy(serializer, "toNetwork", net.minecraft.network.FriendlyByteBuf.class, Recipe.class);
        var from = legacy(serializer, "fromNetwork", net.minecraft.resources.ResourceLocation.class, net.minecraft.network.FriendlyByteBuf.class);
        // a subclass of a vanilla serializer (SimpleCookingSerializer...) inherits its 1.20.1 toNetwork/fromNetwork, which 1.21.1's vanilla class no longer has:
        // the stream codec the vanilla superclass holds in a field does that job
        net.minecraft.network.codec.StreamCodec inherited = to == null || from == null ? inheritedField(serializer, net.minecraft.network.codec.StreamCodec.class) : null;
        return framed(serializer, (id, own) -> from == null ? (Recipe) requireInherited(inherited, serializer).decode(own) : (Recipe) invoke(from, serializer, id, own),
                (own, recipe) -> {
                    if (to != null) invoke(to, serializer, own, recipe);
                    else if (from != null && recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe cooking) cookingToNetwork(own, cooking, cookingWithCategory(serializer));
                    else requireInherited(inherited, serializer).encode(own, recipe);
                });
    }

    /**
     * The stream codec of a legacy serializer over its own reader (which gets the recipe's id) and writer.
     *
     * @param serializer what the reports name: the serializer, or the mod's factory behind one of the game's
     */
    static net.minecraft.network.codec.StreamCodec framed(Object serializer,
            java.util.function.BiFunction<net.minecraft.resources.ResourceLocation, net.minecraft.network.RegistryFriendlyByteBuf, Recipe> reader,
            java.util.function.BiConsumer<net.minecraft.network.RegistryFriendlyByteBuf, Recipe> writer) {
        // Each recipe goes as its length, its id and its legacy bytes: a legacy reader that reads less (or more) than its writer wrote stays within its own
        // recipe, so one serializer cannot corrupt the whole recipe packet (the client would be disconnected from the world, even its own singleplayer one).
        // The id is what Forge 1.20.1 handed fromNetwork (1.21.1's recipe codec carries none): a reader that looks its recipe up by id (Immersive
        // Engineering's generated recipe lists) failed on the placeholder and the client could not decode the recipe list (ATM9 pack run).
        return new net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, Recipe>() {
            @Override
            public Recipe decode(net.minecraft.network.RegistryFriendlyByteBuf buf) {
                int length = buf.readVarInt();
                io.netty.buffer.ByteBuf bytes = buf.readRetainedSlice(length);
                try {
                    var own = new net.minecraft.network.RegistryFriendlyByteBuf(bytes, buf.registryAccess(), buf.getConnectionType());
                    net.minecraft.resources.ResourceLocation id = own.readResourceLocation();
                    Recipe recipe;
                    try {
                        recipe = reader.apply(id, own);
                    } catch (RuntimeException e) {
                        // a singleplayer client of this game's own server: Forge 1.20.1 handed it the server's recipe and never ran the reader
                        Object local = isPlaceholder(id) ? null : LocalRecipes1201.fallback(id, serializer.getClass().getName(), LocalRecipes1201.localServer(), e);
                        if (local instanceof Recipe kept) return kept;
                        // the recipe and serializer by name: the packet error alone does not say which of thousands of recipes it was
                        // with the recipe's bytes as sent, so a writer/reader mismatch can be read off the report
                        throw new io.netty.handler.codec.DecoderException("Legacy recipe " + id + " (serializer " + serializer.getClass().getName()
                                + ") could not be read; its " + length + " byte(s): " + io.netty.buffer.ByteBufUtil.hexDump(bytes, 0, Math.min(length, 256)), e);
                    }
                    if (own.isReadable()) unevenStream(serializer, own.readableBytes());
                    if (recipe == null) {
                        // a reader that catches its own failure and answers no recipe (it logs its error and the recipe is left out): the same fallback
                        Object local = LocalRecipes1201.noRecipeRead(id, serializer.getClass().getName(), !isPlaceholder(id) && LocalRecipes1201.localServer());
                        if (local instanceof Recipe kept) return kept;
                        return null;
                    }
                    if (!isPlaceholder(id)) rememberId(recipe, id);
                    return recipe;
                } finally {
                    bytes.release();
                }
            }

            @Override
            public void encode(net.minecraft.network.RegistryFriendlyByteBuf buf, Recipe recipe) {
                io.netty.buffer.ByteBuf bytes = io.netty.buffer.Unpooled.buffer();
                try {
                    var own = new net.minecraft.network.RegistryFriendlyByteBuf(bytes, buf.registryAccess(), buf.getConnectionType());
                    net.minecraft.resources.ResourceLocation sentId = networkId(recipe);
                    own.writeResourceLocation(sentId);
                    if (!isPlaceholder(sentId)) LocalRecipes1201.written(sentId, recipe, LocalRecipes1201.localServer());
                    writer.accept(own, recipe);
                    buf.writeVarInt(bytes.readableBytes());
                    buf.writeBytes(bytes);
                } finally {
                    bytes.release();
                }
            }
        };
    }

    private static final java.util.Set<String> UNEVEN = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A legacy serializer whose fromNetwork left bytes its toNetwork wrote: said once per serializer (the recipe may miss what they held). */
    private static void unevenStream(Object serializer, int left) {
        if (UNEVEN.add(serializer.getClass().getName())) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes").warn("Recipe serializer {} read {} byte(s) fewer than it wrote; its recipes were kept apart from the others",
                    serializer.getClass().getName(), left);
        }
    }

    /**
     * The 1.20.1 vanilla {@code SimpleCookingSerializer.toNetwork} (a mod's subclass inherited it, 1.21.1's class has none), which the subclass's own {@code fromNetwork}
     * reads back: group, category, ingredient, result, experience, cooking time.
     */
    private static void cookingToNetwork(net.minecraft.network.RegistryFriendlyByteBuf buf, net.minecraft.world.item.crafting.AbstractCookingRecipe r, boolean withCategory) {
        buf.writeUtf(r.getGroup());
        if (withCategory) buf.writeEnum(r.category());
        MiscCompat.ingredientToNetwork(r.getIngredients().get(0), buf);
        MiscCompat.writeItem(buf, r.getResultItem(null));
        buf.writeFloat(r.getExperience());
        buf.writeVarInt(r.getCookingTime());
    }

    // --- ATM8 client gaps
    /**
     * Whether the vanilla cooking form a serializer inherited has the category: 1.19.3 added it. A 1.16.5-1.19.2 subclass's own {@code fromNetwork}
     * reads group, ingredient, result, experience, time; the category byte shifted the rest (Crayfish Furniture's cooking recipes read the result count as
     * the size of an NBT tag and the client could not decode the recipe list, pack client run 35).
     */
    static boolean cookingWithCategory(Object serializer) {
        return cookingWithCategory(org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(serializer.getClass()));
    }

    /**
     * The layout of the vanilla shaped, shapeless and cooking forms ({@link VanillaWire}) for the mod calling now: its version's own. A 1.16.5-1.19.2 mod
     * that writes one side by hand (group, ingredients, result: no category, no notification flag) and delegates the other read 1.20.1's layout back and
     * misaligned (a shapeless serializer, pack client run 36). The nearest frame of a translated jar decides; none (the layer's own calls) is 1.20.1's.
     */
    static boolean callerWithCategory() {
        Class<?> caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(st -> st.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(org.kylebeep.legacyconnector.util.LegacyCallers::fromTranslatedJar).findFirst().orElse(null));
        return caller == null || cookingWithCategory(org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(caller));
    }

    static boolean cookingWithCategory(String source) {
        if (source == null || source.isEmpty()) return true;
        String[] p = source.split("\\.");
        if (p.length < 2 || !"1".equals(p[0])) return true; // not a 1.x version: the form of the host's own version
        try {
            int minor = Integer.parseInt(p[1]);
            int patch = p.length > 2 ? Integer.parseInt(p[2]) : 0;
            return minor > 19 || (minor == 19 && patch >= 3);
        } catch (NumberFormatException e) {
            return true;
        }
    }
    // --- END ATM8 client gaps

    private static net.minecraft.network.codec.StreamCodec requireInherited(net.minecraft.network.codec.StreamCodec codec, Object serializer) {
        if (codec == null) throw new UnsupportedOperationException("The recipe serializer " + serializer.getClass().getName() + " has no toNetwork/fromNetwork and no inherited stream codec");
        return codec;
    }

    /**
     * The value of the first field of the given type declared by a superclass of the serializer (the codecs a vanilla serializer holds), or null. A vanilla
     * superclass may hold them as constants instead ({@code ShapedRecipe.Serializer.STREAM_CODEC}, {@code ShapelessRecipe.Serializer}'s): those count too,
     * a mod class's own static fields never do.
     */
    private static <T> T inheritedField(Object serializer, Class<T> type) {
        for (Class<?> c = serializer.getClass().getSuperclass(); c != null && c != Object.class; c = c.getSuperclass()) {
            T own = declaredField(serializer, c, type, false);
            if (own != null) return own;
            if (c.getName().startsWith("net.minecraft.")) {
                T constant = declaredField(serializer, c, type, true);
                if (constant != null) return constant;
            }
        }
        return null;
    }

    private static <T> T declaredField(Object serializer, Class<?> c, Class<T> type, boolean statics) {
        for (java.lang.reflect.Field f : Declared.fields(c)) {
            if (!type.isAssignableFrom(f.getType()) || java.lang.reflect.Modifier.isStatic(f.getModifiers()) != statics) continue;
            try {
                f.setAccessible(true);
                Object v = f.get(serializer);
                if (type.isInstance(v)) return type.cast(v);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // next field
            }
        }
        return null;
    }

    /**
     * {@code RecipeType.register(String)}: until 1.20.1 the name was a full id ({@code "libx:empty"}, parsed by {@code new ResourceLocation(id)});
     * 1.21.1 puts it under {@code minecraft:} as a path, where the colon fails. A name without a colon stays on {@code minecraft:}, as before. The
     * type answers its id from {@code toString}, as vanilla's does. Registered late when the registry is already frozen (1.18.2 did not freeze vanilla
     * registries; mods registered recipe types in common setup).
     */
    public static <T extends Recipe<?>> RecipeType<T> recipeTypeRegister(String name) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.parse(name);
        String text = id.toString();
        return MiscCompat.registerLate(net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE, id, new RecipeType<T>() {
            @Override
            public String toString() {
                return text;
            }
        });
    }

    /**
     * {@code ingredient.values} as a translated mod reads it ({@code mc-calls.tsv}). Forge 1.20.1's NBT ingredients ({@code forge:nbt},
     * {@code forge:partial_nbt}) handed their stacks to the vanilla constructor as item values, so a mod could read {@code values[0]}; on 1.21.1 such an
     * ingredient is a custom one (data components) whose values array is empty. A custom ingredient answers one item value per stack it matches; any
     * other ingredient its own values.
     */
    public static net.minecraft.world.item.crafting.Ingredient.Value[] legacyValues(net.minecraft.world.item.crafting.Ingredient ingredient) {
        if (!ingredient.isCustom()) return ingredient.getValues();
        // a 1.20.1 subclass made custom by the layer keeps the values it was built with: those are what its field read answered. Its own getItems() may
        // read them (Draconic Evolution's IngredientStack), so answering with getItems() recursed until the stack overflowed (ATM9 pack run, recipe sync)
        net.minecraft.world.item.crafting.Ingredient.Value[] own =
                legacyconnector.v1_20_1.net.minecraftforge.common.crafting.AbstractIngredient.Bridge.legacyValuesOf(ingredient);
        if (own != null) return own;
        // Forge's NBT ingredients: one item value per stack they match
        net.minecraft.world.item.ItemStack[] stacks = ingredient.getItems();
        net.minecraft.world.item.crafting.Ingredient.Value[] out = new net.minecraft.world.item.crafting.Ingredient.Value[stacks.length];
        for (int i = 0; i < stacks.length; i++) out[i] = new net.minecraft.world.item.crafting.Ingredient.ItemValue(stacks[i]);
        return out;
    }

    private static final org.slf4j.Logger INGREDIENT_LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes");
    private static final java.util.Set<Class<?>> BROKEN_INGREDIENTS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code recipe.getIngredients()} as a translated mod calls it ({@code mc-calls.tsv}). A legacy mod that walks every recipe of the pack (a JEI-like
     * index, a material scan at server start) reaches the recipes of every other mod, and some of those assume their own slots are never empty: their
     * {@code getIngredients()} throws on a null slot. Such a recipe counts as having no ingredients for the caller (logged once per recipe class) instead of
     * stopping the caller's whole walk, and a null slot in a returned list reads as {@link net.minecraft.world.item.crafting.Ingredient#EMPTY}.
     */
    public static net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> ingredients(Recipe<?> recipe) {
        if (recipe == null) throw new NullPointerException("recipe");
        return guardedIngredients(recipe.getClass(), recipe::getIngredients);
    }

    static net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> guardedIngredients(Class<?> owner,
            java.util.function.Supplier<net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient>> read) {
        net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> list;
        try {
            list = read.get();
        } catch (RuntimeException e) {
            if (BROKEN_INGREDIENTS.add(owner)) {
                INGREDIENT_LOG.warn("{}.getIngredients() threw {}; a legacy mod reading it sees no ingredients for recipes of this class (logged once)",
                        owner.getName(), e.toString());
            }
            return net.minecraft.core.NonNullList.create();
        }
        if (list == null) return net.minecraft.core.NonNullList.create();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == null) return withoutNulls(list);
        }
        return list;
    }

    private static net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> withoutNulls(List<net.minecraft.world.item.crafting.Ingredient> list) {
        net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> out = net.minecraft.core.NonNullList.create();
        for (net.minecraft.world.item.crafting.Ingredient in : list) out.add(in == null ? net.minecraft.world.item.crafting.Ingredient.EMPTY : in);
        return out;
    }

    /**
     * The key 1.20.1 code reads a data JSON's load conditions under ({@code ConditionsKey1201}): Forge's {@code conditions} moved to
     * {@code neoforge:conditions} when the data was converted; any other object keeps its own {@code conditions}.
     */
    public static String conditionsKey(com.google.gson.JsonObject json, String key) {
        return json != null && !json.has(key) && json.has("neoforge:conditions") ? "neoforge:conditions" : key;
    }

    private static volatile java.lang.reflect.Field conditionContext;

    /**
     * Forge's {@code RecipeManager.context} (1.17 to 1.20.1; a recipe mod's {@code @Accessor} reads it to test recipe conditions while recipes load, KubeJS's
     * {@code RecipeManagerAccessor.getContext}): NeoForge keeps the reload's condition context in {@code ContextAwareReloadListener}, which the recipe manager
     * extends. Forge set its field in the constructor, so a reader could keep what it read before the reload (KubeJS takes it when the server's resources
     * are created, then tests every recipe's {@code conditions} with it); NeoForge injects the context only when the reload starts. So the reader gets a
     * live view: each test asks the manager's context of that moment, or the running reload's while the manager still holds {@code IContext.EMPTY}
     * (a {@code tag_empty} test against the empty context dropped every recipe it guarded, also those of {@code minecraft:dirt}).
     */
    public static net.neoforged.neoforge.common.conditions.ICondition.IContext recipeManagerContext(RecipeManager manager) {
        if (manager == null) return net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY;
        return new LiveRecipeContext(manager);
    }

    /** The condition context a recipe manager holds now ({@link #recipeManagerContext}'s view). */
    private record LiveRecipeContext(RecipeManager manager) implements net.neoforged.neoforge.common.conditions.ICondition.IContext {
        @Override
        public <T> java.util.Map<net.minecraft.resources.ResourceLocation, java.util.Collection<net.minecraft.core.Holder<T>>> getAllTags(
                net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry) {
            net.neoforged.neoforge.common.conditions.ICondition.IContext now = heldContext(manager);
            if (now == net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY) {
                net.neoforged.neoforge.common.conditions.ICondition.IContext reload = org.kylebeep.legacyconnector.core.event.GuardedReloadListeners.reloadContext();
                if (reload != null) now = reload;
            }
            return now.getAllTags(registry);
        }
    }

    /** The context the manager holds at this moment: the reload's while recipes load, {@code IContext.EMPTY} before the first reload. */
    static net.neoforged.neoforge.common.conditions.ICondition.IContext heldContext(RecipeManager manager) {
        try {
            java.lang.reflect.Field f = conditionContext;
            if (f == null) {
                f = net.neoforged.neoforge.resource.ContextAwareReloadListener.class.getDeclaredField("conditionContext");
                org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setAccessible(f, true);
                conditionContext = f;
            }
            Object context = f.get(manager);
            return context instanceof net.neoforged.neoforge.common.conditions.ICondition.IContext c ? c : net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY;
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.LEGACY_CALL, "(layer)",
                    "RecipeManager.context", "the recipe manager's condition context is unreadable (" + e + "): conditions are tested with an empty context");
            return net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY;
        }
    }
}
