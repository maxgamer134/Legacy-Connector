package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoader;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.AnimationItemOverrideList;
import legacyconnector.v1_12_2.net.minecraftforge.common.animation.Event;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.CapabilityAnimation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IAnimationStateMachine;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJoint;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The model the game draws for an animated item whose json it baked itself. */
class AnimatedItems1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        ModelClips1122Test.boot(dir);
    }

    /** A still model that remembers it was asked for its transform. */
    private static final class Still implements BakedModel {
        ItemDisplayContext asked;

        @Override
        public List<BakedQuad> getQuads(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side,
                net.minecraft.util.RandomSource rand) {
            return List.of();
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            asked = context;
            return this;
        }

        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() { return null; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }

    private static ModelLoader.VanillaModelWrapper joints() throws Exception {
        return ModelClips1122Test.model(ModelClips1122Test.armature(false, "", ModelClips1122Test.move("offset_y", "linear", "0,0.4")));
    }

    private static AnimationItemOverrideList list(ModelLoader.VanillaModelWrapper joints) throws Exception {
        var sprite = ModelClips1122Test.sprite();
        return new AnimationItemOverrideList(joints, TRSRTransformation.identity(), DefaultVertexFormats.ITEM, n -> sprite,
                com.google.common.collect.ImmutableList.of());
    }

    @Test
    void aStackWithoutAMachineKeepsTheStillModel() throws Exception {
        assertNull(AnimatedItems1122.moved(new Still(), list(joints()), new ItemStack(new Item()), null, null));
    }

    @Test
    void aStackWithAMachineGetsTheMovedQuadsAndTheStillTransform() throws Exception {
        var joints = joints();
        IModelState pose = part -> part.isPresent() && part.get() instanceof IJoint j
                ? Optional.of(joints.getClip("c").get().apply(j).apply(0.25F)) : Optional.empty();
        IAnimationStateMachine asm = new IAnimationStateMachine() {
            @Override
            public Pair<IModelState, Iterable<Event>> apply(float time) {
                return Pair.of(pose, List.of());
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
        var stack = new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new CapabilityAnimation.DefaultItemAnimationCapabilityProvider(asm);
            }
        });
        var still = new Still();
        BakedModel moved = AnimatedItems1122.moved(still, list(joints), stack, null, null);
        assertNotNull(moved);
        var quads = moved.getQuads(null, null, net.minecraft.util.RandomSource.create(0));
        assertEquals(1, quads.size());
        assertEquals(0.6F, Float.intBitsToFloat(quads.get(0).getVertices()[1]), 1.0E-4F);
        assertSame(moved, moved.applyTransform(ItemDisplayContext.GROUND, new PoseStack(), false));
        assertEquals(ItemDisplayContext.GROUND, still.asked);
    }

    @Test
    void theViewOfAModelBakedForOneDrawDoesNotKeepIt() throws Exception {
        var model = viewOfNewModel(joints());
        for (int i = 0; i < 200 && model.get() != null; i++) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(model.get());
    }

    private static WeakReference<Object> viewOfNewModel(ModelLoader.VanillaModelWrapper joints) throws Exception {
        var sprite = ModelClips1122Test.sprite();
        var baked = joints.bake(TRSRTransformation.identity(), DefaultVertexFormats.ITEM, n -> sprite);
        assertSame(Models1122.modern(baked), Models1122.modern(baked), "the same view while it is held");
        return new WeakReference<>(baked);
    }
}
