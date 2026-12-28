package org.kylebeep.legacyconnector.v1_20_1;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;

/**
 * A model a legacy model loader asks for by name while it reads its own model file ({@code ModelLoader.defaultModelGetter()} /
 * {@code ModelLoader.instance().getModel(name)} inside {@code IModelLoader.read}).
 * <p>
 * Forge 36 to 40's {@code ModelLoader} was the model bakery and read the model files in its own constructor, so such a call loaded the named model there
 * and then. 1.21.1's {@code ModelManager} reads every model file before any {@code ModelBakery} exists (on the first load there is none; on a reload only
 * the previous load's). This stand-in names the model as a dependency, so the bakery loads it with the others, and resolves it through the bakery's own
 * resolver and baker: what the mod gets is the model the current load read.
 */
public final class DeferredUnbakedModel1201 implements UnbakedModel {
    private static final ThreadLocal<int[]> READING = ThreadLocal.withInitial(() -> new int[1]);

    private final Identifier location;
    private volatile UnbakedModel target;

    public DeferredUnbakedModel1201(Identifier location) {
        this.location = location;
    }

    /** True while a translated mod's model loader reads a model file on this thread ({@link ContainedGeometry1201#read}, the 1.16 to 1.18 loader adapter). */
    public static boolean reading() {
        return READING.get()[0] > 0;
    }

    /** A legacy model loader starts reading on this thread (nests). */
    public static void enter() {
        READING.get()[0]++;
    }

    public static void exit() {
        READING.get()[0]--;
    }

    public Identifier location() {
        return location;
    }

    /** The model it stands for, once the bakery resolved it (null before). */
    public UnbakedModel target() {
        return target;
    }

    @Override
    public Collection<Identifier> getDependencies() {
        return List.of(location);
    }

    @Override
    public void resolveParents(Function<Identifier, UnbakedModel> resolver) {
        UnbakedModel model = resolver.apply(location);
        if (model == null || model == this) return;
        target = model;
        model.resolveParents(resolver);
    }

    @Override
    public BakedModel bake(ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state) {
        UnbakedModel model = target;
        if (model == null) {
            model = baker.getModel(location);
            target = model;
        }
        return model == this ? null : model.bake(baker, spriteGetter, state);
    }

    @Override
    public String toString() {
        return "DeferredUnbakedModel1201[" + location + "]";
    }
}
