package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.core.problems.LegacyProblems;

/**
 * A translated mod's model loader or geometry that throws leaves the resource reload intact: what comes out is an {@code Exception} Minecraft's per-model
 * handling catches (the model is skipped or baked as the missing model), or nothing; a linkage error or a failure while parents are resolved, which would
 * fail the whole reload, never comes out. Each failure is recorded as a missing model of the mod. Native mods' loaders are not touched.
 */
class ContainedGeometry1201Test {
    private static final String MOD = "geomtestmod";
    private Function<Class<?>, String> before;

    /** Stands for a geometry class of the translated mod; the owner lookup below knows it by this marker. */
    private interface ModClass {}

    @BeforeEach
    void translatedModClasses() {
        before = ContainedGeometry1201.owner;
        ContainedGeometry1201.owner = c -> ModClass.class.isAssignableFrom(c) ? MOD : null;
        LegacyProblems.reset();
    }

    @AfterEach
    void restore() {
        ContainedGeometry1201.owner = before;
        LegacyProblems.reset();
    }

    private interface ModLoader extends IGeometryLoader<Geometry>, ModClass {}

    private abstract static class Geometry implements IUnbakedGeometry<Geometry>, ModClass {}

    @Test
    void aLoaderThatCannotLinkFailsOnlyItsModelFile() {
        ModLoader loader = (json, context) -> {
            throw new IllegalAccessError("DynamicFluidContainerModel.<init> is private");
        };
        JsonParseException e = assertThrows(JsonParseException.class, () -> ContainedGeometry1201.read(loader, new JsonObject(), null));
        assertTrue(e.getCause() instanceof IllegalAccessError);
        assertEquals(1, LegacyProblems.count(MOD, LegacyProblems.Kind.MISSING_MODEL));
    }

    @Test
    void aGeometryThatThrowsWhileParentsAreResolvedDoesNotStopTheReload() {
        Geometry geometry = new Geometry() {
            @Override
            public BakedModel bake(IGeometryBakingContext c, ModelBaker b, Function<Material, TextureAtlasSprite> s, ModelState m, ItemOverrides o) {
                throw new AssertionError("not baked here");
            }

            @Override
            public void resolveParents(Function<ResourceLocation, UnbakedModel> getter, IGeometryBakingContext context) {
                throw new ClassCastException("BlockModel cannot be cast to a 1.20.1 model class");
            }
        };
        ContainedGeometry1201.resolveParents(geometry, id -> null, null); // returns: the other models' parents go on resolving
        assertEquals(1, LegacyProblems.count(MOD, LegacyProblems.Kind.MISSING_MODEL));
    }

    @Test
    void aGeometryWhoseBakingCannotLinkFailsAsAnExceptionMinecraftCatches() {
        Geometry linkage = new Geometry() {
            @Override
            public BakedModel bake(IGeometryBakingContext c, ModelBaker b, Function<Material, TextureAtlasSprite> s, ModelState m, ItemOverrides o) {
                throw new NoSuchMethodError("a 1.20.1 member");
            }
        };
        RuntimeException e = assertThrows(RuntimeException.class, () -> ContainedGeometry1201.bake(linkage, null, null, null, null, null));
        assertTrue(e.getCause() instanceof NoSuchMethodError);

        Geometry runtime = new Geometry() {
            @Override
            public BakedModel bake(IGeometryBakingContext c, ModelBaker b, Function<Material, TextureAtlasSprite> s, ModelState m, ItemOverrides o) {
                throw new ClassCastException("cast");
            }
        };
        assertThrows(ClassCastException.class, () -> ContainedGeometry1201.bake(runtime, null, null, null, null, null));
        assertEquals(2, LegacyProblems.count(MOD, LegacyProblems.Kind.MISSING_MODEL));
    }

    @Test
    void aGeometryThatRecursesWithoutEndFailsOnlyItsModel() {
        Geometry recursing = new Geometry() {
            @Override
            public BakedModel bake(IGeometryBakingContext c, ModelBaker b, Function<Material, TextureAtlasSprite> s, ModelState m, ItemOverrides o) {
                return bake(c, b, s, m, o);
            }

            @Override
            public void resolveParents(Function<ResourceLocation, UnbakedModel> getter, IGeometryBakingContext context) {
                resolveParents(getter, context);
            }
        };
        ContainedGeometry1201.resolveParents(recursing, id -> null, null);
        RuntimeException e = assertThrows(RuntimeException.class, () -> ContainedGeometry1201.bake(recursing, null, null, null, null, null));
        assertTrue(e.getCause() instanceof StackOverflowError);
        assertEquals(2, LegacyProblems.count(MOD, LegacyProblems.Kind.MISSING_MODEL));
    }

    @Test
    void aModelThatReadsAndBakesIsUntouched() {
        Geometry fine = new Geometry() {
            @Override
            public BakedModel bake(IGeometryBakingContext c, ModelBaker b, Function<Material, TextureAtlasSprite> s, ModelState m, ItemOverrides o) {
                return null;
            }
        };
        ModLoader loader = (json, context) -> fine;
        assertSame(fine, ContainedGeometry1201.read(loader, new JsonObject(), null), "the mod gets its own geometry object back");
        assertEquals(0, LegacyProblems.count(MOD, LegacyProblems.Kind.MISSING_MODEL));
    }

    @Test
    void nativeLoadersKeepTheirOwnFailures() {
        IGeometryLoader<Geometry> nativeLoader = (json, context) -> {
            throw new IllegalAccessError("native");
        };
        assertThrows(IllegalAccessError.class, () -> ContainedGeometry1201.read(nativeLoader, new JsonObject(), null));
        assertEquals(0, LegacyProblems.count(MOD, LegacyProblems.Kind.MISSING_MODEL));
    }
}
