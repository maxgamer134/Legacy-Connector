package org.kylebeep.legacyconnector.v1_19_2.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;

/**
 * A mod model's {@code super.getMaterials(...)} of the 1.19.2 shape goes to {@link UnbakedModels1192#callGetMaterials} inside {@code SuperCalls.enter/exit}
 * (as the loader emits it). The helper must answer as the super class: its own 1.19.2 method, or the 1.21.1 resolveParents of a native super class; it
 * dispatched back into the override before (ATM8 client runs 13 and 16: StackOverflowError, then AbstractMethodError).
 */
class RedirectedModelSuperCallTest {
    private static final String KEY = "getMaterials(Ljava/util/function/Function;Ljava/util/Set;)Ljava/util/Collection;";

    /** A 1.21.1 model of the game (no getMaterials). */
    public static class NativeModel implements UnbakedModel {
        int resolved;

        @Override
        public Collection<Identifier> getDependencies() {
            return List.of();
        }

        @Override
        public void resolveParents(Function<Identifier, UnbakedModel> resolver) {
            resolved++;
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state) {
            return null;
        }
    }

    /** A mod model over a native one, with the 1.19.2 getMaterials calling super. */
    public static class ModOverNative extends NativeModel implements UnbakedModels1192.Materials {
        int calls;

        @Override
        public Collection<SpriteId> getMaterials(Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> errors) {
            if (++calls > 3) throw new AssertionError("dispatched back into the override");
            SuperCalls.enter(this, KEY, ModOverNative.class.getName().replace('.', '/'));
            try {
                return UnbakedModels1192.callGetMaterials(this, modelGetter, errors);
            } finally {
                SuperCalls.exit();
            }
        }
    }

    static final Collection<SpriteId> BASE_RESULT = List.of();

    /** A mod model with its own 1.19.2 getMaterials. */
    public static class ModBase extends NativeModel implements UnbakedModels1192.Materials {
        @Override
        public Collection<SpriteId> getMaterials(Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> errors) {
            return BASE_RESULT;
        }
    }

    /** A mod model over another mod model, calling super. */
    public static class ModOverMod extends ModBase {
        int calls;

        @Override
        public Collection<SpriteId> getMaterials(Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> errors) {
            if (++calls > 3) throw new AssertionError("dispatched back into the override");
            SuperCalls.enter(this, KEY, ModOverMod.class.getName().replace('.', '/'));
            try {
                return UnbakedModels1192.callGetMaterials(this, modelGetter, errors);
            } finally {
                SuperCalls.exit();
            }
        }
    }

    @Test
    void superCallOverANativeModelResolvesItsParents() {
        ModOverNative model = new ModOverNative();
        Collection<SpriteId> out = model.getMaterials(id -> null, new HashSet<>());
        assertTrue(out.isEmpty());
        assertEquals(1, model.calls, "the override ran once");
        assertEquals(1, model.resolved, "the native super class resolved its parents");
    }

    @Test
    void superCallOverAModModelRunsItsOldMethod() {
        ModOverMod model = new ModOverMod();
        assertSame(BASE_RESULT, model.getMaterials(id -> null, new HashSet<>()));
        assertEquals(1, model.calls);
    }

    @Test
    void aPlainCallStillReachesTheOverride() {
        ModBase model = new ModBase();
        assertSame(BASE_RESULT, UnbakedModels1192.callGetMaterials(model, id -> null, new HashSet<>()));
    }
}
