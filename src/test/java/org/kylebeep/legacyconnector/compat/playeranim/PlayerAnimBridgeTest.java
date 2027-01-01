package org.kylebeep.legacyconnector.compat.playeranim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.api.IPlayable;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Pair;
import dev.kosmx.playerAnim.impl.Helper;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import io.github.kosmx.bendylib.ModelPartAccessor;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** playerAnimator 0.4's bending helper, one for each model part, over the one helper of the 2.x builds. */
class PlayerAnimBridgeTest {
    /** As a mod reads a bend: a helper of its own takes it over, and its protected fields are read. */
    private static final class Reader extends BendHelper {
        Reader() {
            super(new ModelPart(List.of(), Map.of()), false);
        }

        float[] read(org.kylebeep.legacyconnector.compat.playeranim.IBendHelper from) {
            copyBend(from);
            return new float[] {axis, angl};
        }
    }

    private static HumanoidModel<LivingEntity> model() {
        return new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0F), 64, 32).bakeRoot());
    }

    @AfterEach
    void reset() {
        Helper.bends = true;
        PlayerAnimationRegistry.ANIMATIONS.clear();
    }

    @Test
    void everyPartOfAModelBendsItself() {
        HumanoidModel<LivingEntity> m = model();
        PlayerAnimBridge.bend(PlayerAnimBridge.getTorso(m), new Pair<>(1F, 0.1F));
        PlayerAnimBridge.bend(PlayerAnimBridge.getRightArm(m), new Pair<>(2F, 0.2F));
        PlayerAnimBridge.bend(PlayerAnimBridge.getLeftArm(m), new Pair<>(3F, 0.3F));
        PlayerAnimBridge.bend(PlayerAnimBridge.getRightLeg(m), new Pair<>(4F, 0.4F));
        PlayerAnimBridge.getLeftLeg(m).bend(5F, 0.5F);
        assertArrayEquals(new float[] {1F, 0.1F}, PlayerAnimBridge.bendOf(m.body));
        assertArrayEquals(new float[] {2F, 0.2F}, PlayerAnimBridge.bendOf(m.rightArm));
        assertArrayEquals(new float[] {3F, 0.3F}, PlayerAnimBridge.bendOf(m.leftArm));
        assertArrayEquals(new float[] {4F, 0.4F}, PlayerAnimBridge.bendOf(m.rightLeg));
        assertArrayEquals(new float[] {5F, 0.5F}, PlayerAnimBridge.bendOf(m.leftLeg));
    }

    /** The library bends the player's parts itself, without the old object: a mod that reads the bend gets that one. */
    @Test
    void aModReadsTheBendTheLibraryMade() {
        HumanoidModel<LivingEntity> m = model();
        Reader reader = new Reader();
        IBendHelper.INSTANCE.bend(m.leftArm, 1.5F, 0.7F);
        assertArrayEquals(new float[] {1.5F, 0.7F}, reader.read(PlayerAnimBridge.getLeftArm(m)));
        IBendHelper.INSTANCE.bend(m.leftArm, 1.5F, 0F);
        assertArrayEquals(new float[] {0F, 0F}, reader.read(PlayerAnimBridge.getLeftArm(m)));
    }

    @Test
    void aSleeveTakesOverTheArmsBendAndItsDirection() {
        HumanoidModel<LivingEntity> m = model();
        ModelPart sleeve = new ModelPart(List.of(), Map.of());
        org.kylebeep.legacyconnector.compat.playeranim.IBendHelper bent = PlayerAnimBridge.create(sleeve, true, null);
        bent.addBendedCuboid(-1, -2, -2, 4, 12, 4, 0.25F, Direction.UP);
        assertEquals(Direction.UP, ModelPartAccessor.cube(sleeve).direction);
        PlayerAnimBridge.getLeftArm(m).bend(0.5F, 1F);
        bent.copyBend(PlayerAnimBridge.getLeftArm(m));
        assertArrayEquals(new float[] {0.5F, 1F}, PlayerAnimBridge.bendOf(sleeve));
    }

    @Test
    void aHelperPutOnAModelIsGivenBackForThatModelAndPartOnly() {
        HumanoidModel<LivingEntity> m = model(), other = model();
        var mine = PlayerAnimBridge.create(m.leftArm, null);
        PlayerAnimBridge.setLeftArm(m, mine);
        assertSame(mine, PlayerAnimBridge.getLeftArm(m));
        PlayerAnimBridge.getLeftLeg(m).bend(1F, 1F);
        PlayerAnimBridge.getLeftArm(other).bend(2F, 1F);
        mine.bend(3F, 1F);
        assertArrayEquals(new float[] {1F, 1F}, PlayerAnimBridge.bendOf(m.leftLeg));
        assertArrayEquals(new float[] {2F, 1F}, PlayerAnimBridge.bendOf(other.leftArm));
        assertArrayEquals(new float[] {3F, 1F}, PlayerAnimBridge.bendOf(m.leftArm));
    }

    @Test
    void withoutBendyLibEveryHelperIsADummy() {
        Helper.bends = false;
        HumanoidModel<LivingEntity> m = model();
        assertInstanceOf(org.kylebeep.legacyconnector.compat.playeranim.IBendHelper.DummyBendable.class, PlayerAnimBridge.create(m.leftArm, false, null));
        var dummy = assertInstanceOf(org.kylebeep.legacyconnector.compat.playeranim.IBendHelper.DummyBendable.class, PlayerAnimBridge.getLeftArm(m));
        PlayerAnimBridge.bend(dummy, new Pair<>(1F, 1F));
        Helper.bends = true;
        assertNull(ModelPartAccessor.optionalGetCuboid(m.leftArm, 0).orElse(null));
    }

    @Test
    void theRegistryAnswersKeyFrameAnimationsOnly() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "sit"), other = ResourceLocation.fromNamespaceAndPath("test", "other");
        KeyframeAnimation sit = new KeyframeAnimation();
        PlayerAnimationRegistry.ANIMATIONS.put(id, sit);
        PlayerAnimationRegistry.ANIMATIONS.put(other, new IPlayable() {});
        KeyframeAnimation old = (KeyframeAnimation) PlayerAnimData.getAnimation(id);
        assertSame(sit, old.copyOf);
        assertTrue(old.whole, "0.4 and 1.x held every axis of a part that the animation moves");
        assertSame(old, PlayerAnimData.getAnimation(id));
        assertNull(PlayerAnimData.getAnimation(other));
        assertNull(PlayerAnimData.getAnimation(ResourceLocation.fromNamespaceAndPath("test", "none")));
    }

    @Test
    void animationsAModReadsItselfAreWholeToo() throws java.io.IOException {
        List<Object> read = new java.util.ArrayList<>(PlayerAnimData.deserializeAnimation(new java.io.StringReader("{}")));
        read.addAll(PlayerAnimData.deserializeAnimation(new java.io.ByteArrayInputStream(new byte[] {1})));
        assertEquals(4, read.size());
        for (Object a : read) assertTrue(((KeyframeAnimation) a).whole);
        assertThrows(java.io.IOException.class, () -> PlayerAnimData.deserializeAnimation(new java.io.ByteArrayInputStream(new byte[0])));
    }

    @Test
    void theMatrixIsTurnedByTheLibrary() {
        PoseStack pose = new PoseStack();
        PlayerAnimBridge.rotateMatrixStack(pose, new Pair<>(2F, 3F));
        assertEquals(2F, pose.last().pose().m30());
        assertEquals(3F, pose.last().pose().m31());
    }
}
