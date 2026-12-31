package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.ImmutableMap;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.CapabilityAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IAnimationStateMachine;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJoint;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.client.ModelClips1122Test;

/** What an animated item draws: the model in the pose of the stack's state machine. */
class AnimatedItemModel1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        ModelClips1122Test.boot(dir);
    }

    /** A machine a quarter into the clip, whose events nobody may read. */
    private static IAnimationStateMachine machine(ModelLoader.VanillaModelWrapper joints) {
        IModelState pose = part -> part.isPresent() && part.get() instanceof IJoint j
                ? Optional.of(joints.getClip("c").get().apply(j).apply(0.25F)) : Optional.empty();
        Iterable<Event> events = () -> {
            throw new AssertionError("an item's events are thrown away");
        };
        return new IAnimationStateMachine() {
            @Override
            public Pair<IModelState, Iterable<Event>> apply(float time) {
                return Pair.of(pose, events);
            }

            @Override
            public void transition(String newState) {
            }

            @Override
            public String currentState() {
                return "on";
            }

            @Override
            public void shouldHandleSpecialEvents(boolean value) {
            }
        };
    }

    private static ItemStack animated(IAnimationStateMachine asm) {
        return new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new CapabilityAnimation.DefaultItemAnimationCapabilityProvider(asm);
            }
        });
    }

    private static ModelLoader.VanillaModelWrapper joints() throws Exception {
        return ModelClips1122Test.model(ModelClips1122Test.armature(false, "", ModelClips1122Test.move("offset_y", "linear", "0,0.4")));
    }

    private static final IModelState REST = part -> part.isPresent() && part.get() == TransformType.GUI
            ? Optional.of(TRSRTransformation.blockCenterToCorner(new TRSRTransformation(new javax.vecmath.Vector3f(0.25F, 0, 0), null, null, null)))
            : Optional.empty();

    @Test
    void theBakedModelMovesForAStackWithAMachine() throws Exception {
        var joints = joints();
        var sprite = ModelClips1122Test.sprite();
        var still = joints.bake(REST, DefaultVertexFormats.ITEM, n -> sprite);
        var overrides = still.getOverrides();

        assertSame(still, overrides.handleItemState(still, new ItemStack(new Item()), null, null));
        var moved = overrides.handleItemState(still, animated(machine(joints)), null, null);
        assertEquals(List.of(0.6F), ModelClips1122Test.heights(moved.getQuads(null, null, 0)));
        assertArrayEquals(matrix(still, TransformType.GUI), matrix(moved, TransformType.GUI), 1.0E-5F);
    }

    @Test
    void theAnimatedModelOfAPlainBakeMovesItsItemToo() throws Exception {
        var joints = joints();
        var sprite = ModelClips1122Test.sprite();
        var baked = joints.bake(TRSRTransformation.identity(), DefaultVertexFormats.ITEM, n -> sprite);
        // display transforms the rest state does not know: they are the still model's and must stay
        var shown = new PerspectiveMapWrapper(baked, ImmutableMap.of(TransformType.GUI,
                TRSRTransformation.blockCenterToCorner(new TRSRTransformation(new javax.vecmath.Vector3f(0, 0.5F, 0), null, null, null))));
        var model = new AnimatedModel1122(shown, joints, null, DefaultVertexFormats.ITEM, n -> sprite);
        var overrides = model.getOverrides();

        assertNotNull(overrides);
        assertSame(model, overrides.handleItemState(model, new ItemStack(new Item()), null, null));
        var moved = overrides.handleItemState(model, animated(machine(joints)), null, null);
        assertEquals(List.of(0.6F), ModelClips1122Test.heights(moved.getQuads(null, null, 0)));
        assertArrayEquals(matrix(shown, TransformType.GUI), matrix(moved, TransformType.GUI), 1.0E-5F);
    }

    private static float[] matrix(IBakedModel model, TransformType type) {
        var m = model.handlePerspective(type).getRight();
        return new float[] {m.m00, m.m01, m.m02, m.m03, m.m10, m.m11, m.m12, m.m13, m.m20, m.m21, m.m22, m.m23};
    }
}
