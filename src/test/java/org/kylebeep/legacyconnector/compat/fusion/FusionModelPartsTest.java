package org.kylebeep.legacyconnector.compat.fusion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

/** A block model's parts with offsets of their own, and the upload of an interpolated frame: the member shapes of Fusion 1.3 as stand-ins. */
class FusionModelPartsTest {
    private static final String MOD = "com.supermartijn642.fusion.";

    public interface PartModel extends BakedModel {
        Vector3fc getOffset();
    }

    public interface ModifierModel extends BakedModel {
        void collectByOffset(Collector parts, BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data);
    }

    public static class Collector {
        static int resets;
        final List<PartModel> parts = new ArrayList<>();
        Vec3 blockOffset;

        public void setContext(BlockPos pos, Vec3 offset) {
            blockOffset = offset;
        }

        public void foreach(Consumer<PartModel> each) {
            parts.forEach(each);
        }

        public void reset() {
            resets++;
            parts.clear();
        }
    }

    public interface Upload {
        void bypassSodiumUploadInterpolatedFrameOverwrite(int x, int y, Object ticker);
    }

    private static PartModel part(Vec3 offset) {
        return (PartModel) Proxy.newProxyInstance(PartModel.class.getClassLoader(), new Class<?>[] {PartModel.class},
                (self, method, args) -> method.getName().equals("getOffset") ? new Vector3f((float) offset.x, (float) offset.y, (float) offset.z) : null);
    }

    /** One part at the block's offset, one at an offset of its own. */
    private static ModifierModel modifier() {
        return (ModifierModel) Proxy.newProxyInstance(ModifierModel.class.getClassLoader(), new Class<?>[] {ModifierModel.class}, (self, method, args) -> {
            if (method.getName().equals("collectByOffset")) {
                Collector parts = (Collector) args[0];
                parts.parts.add(part(parts.blockOffset));
                parts.parts.add(part(new Vec3(0.25, 0, -0.5)));
            }
            return null;
        });
    }

    private static FusionModelParts.Parts parts() throws ReflectiveOperationException {
        return FusionModelParts.Parts.of(name -> switch (name) {
            case MOD + "model.modifiers.block.BlockModelModifierBakedModel" -> ModifierModel.class;
            case MOD + "model.modifiers.block.ModelsByRandomOffset" -> Collector.class;
            case MOD + "model.modifiers.block.ModelsByRandomOffset$Entry" -> PartModel.class;
            default -> null;
        });
    }

    @Test
    void everyPartIsDrawnOnceWithItsOwnOffset() throws ReflectiveOperationException {
        FusionModelParts.Parts mod = parts();
        int resets = Collector.resets;
        for (int block = 0; block < 2; block++) { // the collector is used again for the next block
            List<Vec3> drawn = new ArrayList<>();
            FusionModelParts.draw(mod, modifier(), null, null, BlockPos.ZERO, new Vec3(0.125, 0, 0), ModelData.EMPTY, part -> drawn.add(mod.offset(part)));
            assertEquals(List.of(new Vec3(0.125, 0, 0), new Vec3(0.25, 0, -0.5)), drawn);
        }
        assertEquals(resets + 2, Collector.resets);
    }

    /** Embeddium's {@code BlockRenderContext}: the block being drawn. */
    private static class Context {
        private final Vector3f origin = new Vector3f(3, 4, 5);
        private BakedModel model;
    }

    @Test
    void inEmbeddiumsContextEveryPartIsDrawnAtItsOwnPlace() throws ReflectiveOperationException {
        FusionModelParts.Parts mod = parts();
        Context context = new Context();
        BakedModel whole = context.model = modifier();
        Vec3 blockOffset = new Vec3(0.125, 0, 0);
        List<Vec3> places = new ArrayList<>();
        FusionModelParts.drawInContext(mod, context, whole, null, null, BlockPos.ZERO, blockOffset, ModelData.EMPTY, () -> {
            assertTrue(context.model instanceof PartModel);
            places.add(new Vec3(context.origin).add(blockOffset)); // as the renderer adds it
        });
        assertEquals(List.of(new Vec3(3.125, 4, 5), new Vec3(3.25, 4, 4.5)), places);
        assertEquals(new Vector3f(3, 4, 5), context.origin);
        assertTrue(context.model == whole);
    }

    @Test
    void aPartThatThrowsLeavesTheContextAsItWas() throws ReflectiveOperationException {
        FusionModelParts.Parts mod = parts();
        Context context = new Context();
        BakedModel whole = context.model = modifier();
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> FusionModelParts.drawInContext(mod, context, whole, null, null, BlockPos.ZERO, Vec3.ZERO,
                ModelData.EMPTY, () -> {
                    throw new IllegalStateException("a model");
                }));
        assertEquals(new Vector3f(3, 4, 5), context.origin);
        assertTrue(context.model == whole);
    }

    @Test
    void aFailureLeavesTheCollectorEmpty() throws ReflectiveOperationException {
        FusionModelParts.Parts mod = parts();
        int resets = Collector.resets;
        assertThrows(NoSuchFieldException.class, () -> FusionModelParts.draw(mod, modifier(), null, null, BlockPos.ZERO, Vec3.ZERO, ModelData.EMPTY, part -> {
            throw new NoSuchFieldException("posOffset");
        }));
        assertEquals(resets + 1, Collector.resets);
    }

    @Test
    void aBuildWithoutModifiersHasNoParts() throws ReflectiveOperationException {
        assertNull(FusionModelParts.Parts.of(name -> null));
        assertNull(FusionModelParts.Uploads.of(name -> null));
        assertNull(FusionModelParts.level(null));
    }

    @Test
    void theModsOwnUploadIsFound() throws ReflectiveOperationException {
        FusionModelParts.Uploads uploads = FusionModelParts.Uploads.of(name -> name.equals(MOD + "texture.FusionSpriteContents$SodiumBypassingInterpolationData")
                ? Upload.class : null);
        assertNotNull(uploads);
        int[] asked = new int[2];
        Upload own = (x, y, ticker) -> {
            asked[0] = x;
            asked[1] = y;
        };
        assertTrue(uploads.type().isInstance(own));
        uploads.upload().invoke(own, 3, 4, "ticker");
        assertEquals(3, asked[0]);
        assertEquals(4, asked[1]);
    }
}
