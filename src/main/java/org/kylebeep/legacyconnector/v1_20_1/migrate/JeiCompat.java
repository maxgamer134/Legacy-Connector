package org.kylebeep.legacyconnector.v1_20_1.migrate;

import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.util.Declared;

/** JEI 15 (1.20.1) calls against JEI 19 (1.21.1): fluids are holders with component patches, item NBT is the custom data component. */
public final class JeiCompat {
    private JeiCompat() {
    }

    /** {@code IPlatformFluidHelper.create(Fluid, long)} took the fluid; the new one takes its holder. */
    public static Object createFluid(IPlatformFluidHelper<?> helper, Fluid fluid, long amount) {
        return helper.create(shownFluid(fluid).builtInRegistryHolder(), amount);
    }

    /** The tag version: the NBT becomes the stack's custom data. */
    public static Object createFluid(IPlatformFluidHelper<?> helper, Fluid fluid, long amount, CompoundTag tag) {
        Fluid shown = shownFluid(fluid);
        if (tag == null || tag.isEmpty()) return helper.create(shown.builtInRegistryHolder(), amount);
        DataComponentPatch patch = DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(tag.copy())).build();
        return helper.create(shown.builtInRegistryHolder(), amount, patch);
    }

    /** The custom data of a 1.20.1 fluid stack's tag, or none for no tag. */
    private static DataComponentPatch fluidPatch(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return DataComponentPatch.EMPTY;
        return DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(tag.copy())).build();
    }

    /** JEI 15's {@code IIngredientAcceptor.addFluidStack(Fluid, long, CompoundTag)}: JEI 19 takes the stack's components in place of the tag. */
    public static mezz.jei.api.gui.builder.IRecipeSlotBuilder addFluidStack(mezz.jei.api.gui.builder.IRecipeSlotBuilder slot, Fluid fluid, long amount, CompoundTag tag) {
        return slot.addFluidStack(shownFluid(fluid), amount, fluidPatch(tag));
    }

    /** The same, as mods compiled with the acceptor type as the answer call it. */
    public static mezz.jei.api.gui.builder.IIngredientAcceptor<?> acceptFluidStack(mezz.jei.api.gui.builder.IIngredientAcceptor<?> acceptor, Fluid fluid, long amount, CompoundTag tag) {
        return acceptor.addFluidStack(shownFluid(fluid), amount, fluidPatch(tag));
    }

    /** The same for any ingredient acceptor (an ingredient list, a focus link). */
    public static Object addFluidStack(mezz.jei.api.gui.builder.IIngredientAcceptor<?> acceptor, Fluid fluid, long amount, CompoundTag tag) {
        return acceptor.addFluidStack(shownFluid(fluid), amount, fluidPatch(tag));
    }

    /**
     * The fluid JEI 19 can show for {@code fluid}: a flowing fluid as its source. JEI 15 took any non-empty fluid stack; JEI 19 also requires a source
     * fluid ({@code FluidIngredientHelper.isValidIngredient}) and answers no typed ingredient for a flowing one. Mods that list every fluid of a tag
     * (which holds the flowing variants too) then got nothing back and failed the whole recipe page (a null clickable ingredient). The source is
     * the same liquid, shown as JEI 15 showed it.
     */
    static Fluid shownFluid(Fluid fluid) {
        if (fluid instanceof net.minecraft.world.level.material.FlowingFluid flowing && !fluid.isSource(fluid.defaultFluidState())) {
            Fluid source = flowing.getSource();
            if (source != null && source != net.minecraft.world.level.material.Fluids.EMPTY) return source;
        }
        return fluid;
    }

    /**
     * The custom data of a stack as its mod wrote it, null for none. A part no old key names can wait in there under the layer's key (an older release saved the
     * item so); it makes no subtype, as no recipe of the mod has it.
     */
    private static CustomData ownData(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty()) return null;
        if (!data.contains(ItemTagKeys.UNSAID.name)) return data;
        var tag = ItemTagKeys.withoutUnsaid(data.copyTag());
        return tag == null ? null : CustomData.of(tag);
    }

    /** {@code ISubtypeRegistration.useNbtForSubtypes(Item...)}: the subtype of these items is their NBT, i.e. the custom data component. */
    public static void useNbtForSubtypes(ISubtypeRegistration registration, Item[] items) {
        for (Item item : items) {
            registration.registerSubtypeInterpreter(item, new ISubtypeInterpreter<ItemStack>() {
                @Override
                public Object getSubtypeData(ItemStack stack, UidContext context) {
                    return ownData(stack);
                }

                @Override
                public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                    CustomData data = ownData(stack);
                    return data == null ? "" : data.copyTag().toString();
                }
            });
        }
    }

    /**
     * JEI 19's vanilla recipe types (crafting, smelting, stonecutting, smithing...) hold {@code RecipeHolder}s; a 1.20.1 plugin passes the recipes
     * themselves, as JEI 15 took them, and JEI rejects the list ("RecipeType ... recipeClass ..."). Each recipe that is not a holder already becomes the
     * holder of its id: the one the recipe manager knows it by (one identity map per call, not a scan per recipe), else the id the layer knows, else a
     * stable id of its own (JEI uses the holder id as the recipe's uid; holders compare by id).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static java.util.List<Object> holders(mezz.jei.api.recipe.RecipeType<?> type, java.util.Collection<?> recipes) {
        java.util.List<Object> out = new java.util.ArrayList<>(recipes.size());
        if (type.getRecipeClass() != net.minecraft.world.item.crafting.RecipeHolder.class) {
            out.addAll(recipes);
            return out;
        }
        java.util.Map<Object, net.minecraft.resources.ResourceLocation> known = null;
        int n = 0;
        for (Object o : recipes) {
            if (o instanceof net.minecraft.world.item.crafting.RecipeHolder<?> || !(o instanceof net.minecraft.world.item.crafting.Recipe<?> r)) {
                out.add(o);
                continue;
            }
            if (known == null) known = managerIds();
            net.minecraft.resources.ResourceLocation id = known.get(r);
            if (id == null) id = RecipeCompat.getId(r);
            if (id == null || RecipeCompat.isPlaceholder(id)) {
                id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector",
                        "jei/" + type.getUid().getNamespace() + "/" + type.getUid().getPath() + "/" + n++);
            }
            out.add(new net.minecraft.world.item.crafting.RecipeHolder(id, r));
        }
        return out;
    }

    private static java.util.Map<Object, net.minecraft.resources.ResourceLocation> managerIds() {
        return ids(manager());
    }

    private static net.minecraft.world.item.crafting.RecipeManager manager() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.getRecipeManager();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return ClientRecipes.manager();
        return null;
    }

    private static java.util.Map<Object, net.minecraft.resources.ResourceLocation> ids(net.minecraft.world.item.crafting.RecipeManager manager) {
        java.util.Map<Object, net.minecraft.resources.ResourceLocation> ids = new java.util.IdentityHashMap<>();
        if (manager != null) for (var h : manager.getRecipes()) ids.put(h.value(), h.id());
        return ids;
    }

    /**
     * One recipe as {@link #holders} answers it for a list: the holder of its id when the type holds {@code RecipeHolder}s (a 1.20.1 mod handing JEI 19 a
     * recipe it got from {@link #lookupStream}), else the object unchanged. {@link RecipeCompat#indexedId} keeps the ids of a manager's recipes, so a caller
     * going through every recipe does not walk over all of them each time, also on a client whose server has reloaded.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static Object holder(mezz.jei.api.recipe.RecipeType<?> type, Object recipe) {
        if (type == null || type.getRecipeClass() != net.minecraft.world.item.crafting.RecipeHolder.class
                || recipe instanceof net.minecraft.world.item.crafting.RecipeHolder<?> || !(recipe instanceof net.minecraft.world.item.crafting.Recipe<?> r)) {
            return recipe;
        }
        net.minecraft.resources.ResourceLocation id = RecipeCompat.indexedId(manager(), r);
        if (id == null) return holders(type, java.util.List.of(recipe)).get(0);
        return new net.minecraft.world.item.crafting.RecipeHolder(id, r);
    }

    /** Client side only: the connection's recipe manager. */
    private static final class ClientRecipes {
        static net.minecraft.world.item.crafting.RecipeManager manager() {
            var conn = net.minecraft.client.Minecraft.getInstance().getConnection();
            return conn == null ? null : conn.getRecipeManager();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addRecipes(mezz.jei.api.registration.IRecipeRegistration registration, mezz.jei.api.recipe.RecipeType type, java.util.List recipes) {
        registration.addRecipes(type, holders(type, recipes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addRecipes(mezz.jei.api.recipe.IRecipeManager manager, mezz.jei.api.recipe.RecipeType type, java.util.List recipes) {
        manager.addRecipes(type, holders(type, recipes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void hideRecipes(mezz.jei.api.recipe.IRecipeManager manager, mezz.jei.api.recipe.RecipeType type, java.util.Collection recipes) {
        manager.hideRecipes(type, holders(type, recipes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void unhideRecipes(mezz.jei.api.recipe.IRecipeManager manager, mezz.jei.api.recipe.RecipeType type, java.util.Collection recipes) {
        manager.unhideRecipes(type, holders(type, recipes));
    }

    /**
     * {@code IRecipeLookup.get()}: JEI 19's vanilla recipe types list {@code RecipeHolder}s, JEI 15's listed the recipes themselves, and a 1.20.1
     * plugin casts each element to its recipe class. A 1.20.1 mod never sees a holder (the class did not exist), so each holder is answered as its
     * recipe; {@link #hideRecipes} and the other calls wrap them again by identity.
     */
    public static java.util.stream.Stream<?> lookupStream(mezz.jei.api.recipe.IRecipeLookup<?> lookup) {
        return lookup.get().map(o -> o instanceof net.minecraft.world.item.crafting.RecipeHolder<?> h ? h.value() : o);
    }

    /**
     * JEI 15's {@code Constants.RECIPE_GUI_VANILLA}, the recipe background sheet JEI 19 no longer has (its art moved to sprites; the field is gone, so
     * a category read null and JEI refused it, and the categories registered after it never were). LOSS: the sheet held copies of vanilla GUI art,
     * which the layer does not ship; this is a plain panel of the same size, so the category's background regions draw as that panel.
     */
    public static net.minecraft.resources.ResourceLocation recipeGuiVanilla() {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "textures/jei/gui_vanilla.png");
    }

    /**
     * A 1.20.1 subtype interpreter, asked by JEI 19 also about stacks JEI 15 never showed it (the plain members of a tag in the tag-information pages,
     * with no data): a throw or null there is "no subtype", as for any stack the interpreter does not tell apart. What 1.20.1's tag had no key for is not shown
     * to it: one that makes a text of the whole tag would find a subtype no recipe of the mod has.
     */
    static <I> mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<I> tolerant(mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<I> f) {
        return (ingredient, context) -> {
            try {
                @SuppressWarnings("unchecked")
                I asked = ingredient instanceof ItemStack stack ? (I) ItemTagKeys.withoutUnsaid(stack) : ingredient;
                String s = f.apply(asked, context);
                return s == null ? mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE : s;
            } catch (RuntimeException e) {
                return mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE;
            }
        };
    }

    public static <B, I> void registerSubtypeInterpreter(mezz.jei.api.registration.ISubtypeRegistration r,
            mezz.jei.api.ingredients.IIngredientTypeWithSubtypes<B, I> type, B base, mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<I> f) {
        r.registerSubtypeInterpreter(type, base, tolerant(f));
    }

    public static void registerSubtypeInterpreter(mezz.jei.api.registration.ISubtypeRegistration r, net.minecraft.world.item.Item item,
            mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<net.minecraft.world.item.ItemStack> f) {
        r.registerSubtypeInterpreter(item, tolerant(f));
    }

    /**
     * {@code createFocusLink(acceptors...)}: JEI 19 drops empty ingredients from an acceptor (an entity without a spawn egg shown as air), which JEI 15
     * kept as placeholders, so the linked slots can differ in size and the link throws. The link only couples the slots' cycling: without it the
     * recipe still shows.
     */
    public static void createFocusLink(mezz.jei.api.gui.builder.IRecipeLayoutBuilder builder, mezz.jei.api.gui.builder.IIngredientAcceptor<?>... acceptors) {
        try {
            builder.createFocusLink(acceptors);
        } catch (IllegalArgumentException e) {
            // unequal slots: shown unlinked
        }
    }

    private static volatile java.lang.invoke.MethodHandle createUnvalidated;

    /**
     * {@code ITypedIngredient.normalize(helper)} (abstract in JEI 19) for a 1.20.1 implementation: what JEI's own typed ingredient answers, the helper's
     * normalized ingredient of the same type ({@code TypedIngredient.createUnvalidated}); without that class a plain typed ingredient of the layer.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object normalizeTyped(Object self, Object helper) {
        mezz.jei.api.ingredients.ITypedIngredient typed = (mezz.jei.api.ingredients.ITypedIngredient) self;
        Object normalized = ((mezz.jei.api.ingredients.IIngredientHelper) helper).normalizeIngredient(typed.getIngredient());
        mezz.jei.api.ingredients.IIngredientType type = typed.getType();
        java.lang.invoke.MethodHandle h = createUnvalidated;
        if (h == null) {
            try {
                Class<?> c = Class.forName("mezz.jei.common.ingredients.TypedIngredient", false, mezz.jei.api.ingredients.ITypedIngredient.class.getClassLoader());
                h = java.lang.invoke.MethodHandles.publicLookup().findStatic(c, "createUnvalidated", java.lang.invoke.MethodType.methodType(
                        mezz.jei.api.ingredients.ITypedIngredient.class, mezz.jei.api.ingredients.IIngredientType.class, Object.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                h = java.lang.invoke.MethodHandles.constant(Object.class, null);
            }
            createUnvalidated = h;
        }
        if (h.type().parameterCount() == 2) {
            try {
                return h.invoke(type, normalized);
            } catch (Throwable e) {
                // fall through to the layer's own
            }
        }
        return new Typed(type, normalized);
    }

    /** A typed ingredient of the layer, as JEI's own: type and ingredient; normalizing it again gives the same. */
    record Typed<T>(mezz.jei.api.ingredients.IIngredientType<T> getType, T getIngredient) implements mezz.jei.api.ingredients.ITypedIngredient<T> {
        @Override
        public mezz.jei.api.ingredients.ITypedIngredient<T> normalize(mezz.jei.api.ingredients.IIngredientHelper<T> helper) {
            return new Typed<>(getType, helper.normalizeIngredient(getIngredient));
        }
    }

    /**
     * {@code IJeiBrewingRecipe.getUid()} (abstract in JEI 19; JEI gives its own recipes an id) for a 1.20.1 recipe: an id from its contents, so equal
     * recipes share it, as they were equal to JEI 15: {@code legacyconnector:brewing/<output item path>_<hash of inputs, ingredients, output, steps>}.
     */
    public static net.minecraft.resources.ResourceLocation brewingUid(Object self) {
        mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe r = (mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe) self;
        ItemStack output = r.getPotionOutput();
        int hash = 31 * stacksHash(r.getPotionInputs()) + stacksHash(r.getIngredients());
        hash = 31 * hash + (output == null ? 0 : ItemStack.hashItemAndComponents(output));
        hash = 31 * hash + r.getBrewingSteps();
        String item = output == null || output.isEmpty() ? "empty" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(output.getItem()).getPath();
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "brewing/" + item + "_" + Integer.toHexString(hash));
    }

    private static int stacksHash(java.util.List<ItemStack> stacks) {
        if (stacks == null) return 0;
        int h = 1;
        for (ItemStack s : stacks) h = 31 * h + (s == null ? 0 : ItemStack.hashItemAndComponents(s));
        return h;
    }

    /**
     * A JEI {@code ITooltipBuilder} that writes into a tooltip's line list: the argument a handler of 1.20.1 JEI's Forge
     * {@code FluidHelper.getTooltip(ITooltipBuilder, FluidStack, TooltipFlag)} gets where JEI 19 hands the list over (mixin-targets.tsv). Text lines are
     * appended; what a list cannot hold (tooltip components, key hints, the ingredient) is ignored. A proxy, so JEI versions that add methods still link.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object tooltipBuilder(java.util.List lines) {
        java.lang.reflect.InvocationHandler h = (proxy, method, args) -> {
            switch (method.getName()) {
                case "add" -> {
                    if (args != null && args.length == 1 && args[0] instanceof net.minecraft.network.chat.Component c) lines.add(c);
                    else if (args != null && args.length == 1 && args[0] instanceof net.minecraft.network.chat.FormattedText t) lines.add(net.minecraft.network.chat.Component.literal(t.getString()));
                    return null;
                }
                case "addAll" -> {
                    for (Object o : (java.util.Collection<?>) args[0]) {
                        if (o instanceof net.minecraft.network.chat.Component c) lines.add(c);
                        else if (o instanceof net.minecraft.network.chat.FormattedText t) lines.add(net.minecraft.network.chat.Component.literal(t.getString()));
                    }
                    return null;
                }
                case "toLegacyToComponents" -> { return new java.util.ArrayList<>(lines); }
                case "getLines" -> {
                    java.util.List out = new java.util.ArrayList<>();
                    for (Object o : lines) out.add(com.mojang.datafixers.util.Either.left(o));
                    return out;
                }
                case "removeAll" -> { lines.removeAll((java.util.Collection<?>) args[0]); return null; }
                case "clear" -> { lines.clear(); return null; }
                case "hashCode" -> { return System.identityHashCode(proxy); }
                case "equals" -> { return proxy == args[0]; }
                case "toString" -> { return "LegacyTooltipBuilder" + lines; }
                default -> { return null; }
            }
        };
        return java.lang.reflect.Proxy.newProxyInstance(JeiCompat.class.getClassLoader(), new Class<?>[]{mezz.jei.api.gui.builder.ITooltipBuilder.class}, h);
    }

    private static volatile java.lang.reflect.Method supplierHelper;
    private static final java.util.Map<Class<?>, java.lang.reflect.Method> SUPPLIER_INGREDIENTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * JEI 15's {@code IngredientSupplierHelper.getIngredientSupplier(recipe, category, ingredientManager)}, which answered its
     * {@code IIngredientSupplier} (an interface JEI 19 removed): JEI 19's helper answers a {@code RecipeIngredientSupplier}, read with
     * {@link #supplierIngredients}; a recipe of a vanilla type goes in as its holder ({@link #holder}), as JEI 19's categories take it. The helper is a
     * JEI internal (not its API), reached by name; {@code null} when it is missing or fails, which callers
     * treat as "no supplier", as JEI 15's helper answered when a category could not build the recipe.
     */
    public static Object ingredientSupplier(Object recipe, mezz.jei.api.recipe.category.IRecipeCategory<?> category,
            mezz.jei.api.runtime.IIngredientManager ingredientManager) {
        try {
            java.lang.reflect.Method m = supplierHelper;
            if (m == null) {
                Class<?> helper = Class.forName("mezz.jei.library.util.IngredientSupplierHelper", true, category.getClass().getClassLoader());
                supplierHelper = m = helper.getMethod("getIngredientSupplier", Object.class, mezz.jei.api.recipe.category.IRecipeCategory.class,
                        mezz.jei.api.runtime.IIngredientManager.class);
            }
            return m.invoke(null, holder(category.getRecipeType(), recipe), category, ingredientManager);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** JEI 15's {@code IIngredientSupplier.getIngredients(role)} on what {@link #ingredientSupplier} answered: the recipe's typed ingredients in that role. */
    public static java.util.Collection<?> supplierIngredients(Object supplier, mezz.jei.api.recipe.RecipeIngredientRole role) {
        try {
            java.lang.reflect.Method m = SUPPLIER_INGREDIENTS.get(supplier.getClass());
            if (m == null) {
                m = Declared.publicMethod(supplier.getClass(), "getIngredients", mezz.jei.api.recipe.RecipeIngredientRole.class);
                SUPPLIER_INGREDIENTS.put(supplier.getClass(), m);
            }
            return (java.util.Collection<?>) m.invoke(supplier, role);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("JEI's ingredient supplier has no getIngredients(RecipeIngredientRole)", e);
        }
    }
}
