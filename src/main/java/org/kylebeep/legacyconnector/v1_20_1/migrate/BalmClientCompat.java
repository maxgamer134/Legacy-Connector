package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.InvocationTargetException;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Client side of Balm 7 (1.20.1) API that Balm 21 (1.21.1) changed (kept apart from {@link BalmCompat}: these types do not exist on a dedicated server).
 * Balm 7 named models by {@code ResourceLocation} and loaded each on first use; 1.21.1 bakes only models registered before the bake, named by
 * {@code ModelResourceLocation}. A plain location becomes a standalone model ({@code ModelResourceLocation.standalone}), and the models a dynamic model's
 * function can name are found by asking that function for every block state once the bake registers its extra models.
 */
public final class BalmClientCompat {
    private BalmClientCompat() {}

    /** {@code BalmModels.loadDynamicModel(base, modelFunction, textureMapFunction, transformFunction)}. */
    public static Object loadDynamicModel(Object models, ResourceLocation base, Function<BlockState, ResourceLocation> modelFunction,
            Function<BlockState, Map<String, String>> textureMapFunction, BiConsumer<BlockState, ?> transformFunction) {
        return invoke(models, "loadDynamicModel", new Class<?>[] {ModelResourceLocation.class, Set.class, Function.class, Function.class, BiConsumer.class},
                ModelResourceLocation.standalone(base), modelsOf(base, modelFunction), standalone(modelFunction), textureMapFunction, transformFunction);
    }

    /** {@code BalmModels.loadDynamicModel(base, modelFunction, textureMapFunction, transformFunction, renderTypes)}. */
    public static Object loadDynamicModel(Object models, ResourceLocation base, Function<BlockState, ResourceLocation> modelFunction,
            Function<BlockState, Map<String, String>> textureMapFunction, BiConsumer<BlockState, ?> transformFunction, List<?> renderTypes) {
        return invoke(models, "loadDynamicModel", new Class<?>[] {ModelResourceLocation.class, Set.class, Function.class, Function.class, BiConsumer.class,
                List.class}, ModelResourceLocation.standalone(base), modelsOf(base, modelFunction), standalone(modelFunction), textureMapFunction,
                transformFunction, renderTypes);
    }

    /** {@code BalmModels.retexture(model, textures)}. */
    public static Object retexture(Object models, ResourceLocation model, Map<String, String> textures) {
        return invoke(models, "retexture", new Class<?>[] {ModelResourceLocation.class, Map.class}, ModelResourceLocation.standalone(model), textures);
    }

    /** {@code BalmModels.retexture(bakery, model, textures)}. */
    public static Object retexture(Object models, Object bakery, ResourceLocation model, Map<String, String> textures) {
        return invoke(models, "retexture", new Class<?>[] {net.minecraft.client.resources.model.ModelBakery.class, ModelResourceLocation.class, Map.class},
                bakery, ModelResourceLocation.standalone(model), textures);
    }

    private static Function<BlockState, ModelResourceLocation> standalone(Function<BlockState, ResourceLocation> modelFunction) {
        return state -> {
            ResourceLocation id = modelFunction.apply(state);
            return id == null ? null : ModelResourceLocation.standalone(id);
        };
    }

    /** The models a dynamic model can name: computed when first iterated (the bake registering extra models), from every block state of the game. */
    static Set<ModelResourceLocation> modelsOf(ResourceLocation base, Function<BlockState, ResourceLocation> modelFunction) {
        return new AbstractSet<>() {
            private Set<ModelResourceLocation> found;

            private synchronized Set<ModelResourceLocation> found() {
                if (found == null) {
                    Set<ModelResourceLocation> out = new LinkedHashSet<>();
                    out.add(ModelResourceLocation.standalone(base));
                    for (Block block : BuiltInRegistries.BLOCK) {
                        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                            try {
                                ResourceLocation id = modelFunction.apply(state);
                                if (id != null) out.add(ModelResourceLocation.standalone(id));
                            } catch (RuntimeException notForThisBlock) {
                                // a function written for its own blocks may fail on others: those never use the model
                            }
                        }
                    }
                    found = out;
                }
                return found;
            }

            @Override
            public Iterator<ModelResourceLocation> iterator() {
                return found().iterator();
            }

            @Override
            public int size() {
                return found().size();
            }

            @Override
            public boolean contains(Object o) {
                return found().contains(o);
            }
        };
    }

    /**
     * {@code ImageButtonAccessor.getResourceLocation()}: a 1.20.1 image button named its texture sheet, a 1.21.1 one names sprites. Vanilla's recipe book
     * button answers the sheet it used ({@code textures/gui/recipe_button.png}: mods find that button by it), other buttons their enabled sprite.
     */
    public static ResourceLocation imageButtonTexture(Object button) {
        if (!(button instanceof net.minecraft.client.gui.components.ImageButton)) return null;
        Object sprites = invoke(button, "getSprites", new Class<?>[0]);
        if (!(sprites instanceof net.minecraft.client.gui.components.WidgetSprites s)) return null;
        if (s.enabled().equals(RECIPE_BOOK_BUTTON)) return RECIPE_BUTTON_TEXTURE;
        return s.enabled();
    }

    private static final ResourceLocation RECIPE_BOOK_BUTTON = ResourceLocation.withDefaultNamespace("recipe_book/button");
    private static final ResourceLocation RECIPE_BUTTON_TEXTURE = ResourceLocation.withDefaultNamespace("textures/gui/recipe_button.png");

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) {
        try {
            var m = Declared.publicMethod(target.getClass(), name, types);
            m.setAccessible(true);
            return m.invoke(target, args);
        } catch (InvocationTargetException e) {
            Throwable c = e.getCause();
            if (c instanceof RuntimeException r) throw r;
            if (c instanceof Error err) throw err;
            throw new IllegalStateException(c);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Balm 21 " + name + " is not available on " + target.getClass().getName(), e);
        }
    }
}
