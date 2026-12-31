package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.common.collect.ImmutableMap;
import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.AnimationStateMachine;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.client.ModelClips1122Test;

/** What an animated block's renderer draws: the model moved by the state machine's answer in the block state. */
class AnimatedModel1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        ModelClips1122Test.boot(dir);
    }

    private static IExtendedBlockState state(IModelState by) {
        var container = new ExtendedBlockState(new Block(Material.ROCK), new IProperty<?>[] {Properties.StaticProperty},
                new IUnlistedProperty<?>[] {Properties.AnimationProperty});
        return ((IExtendedBlockState) container.getBaseState()).withProperty(Properties.AnimationProperty, by);
    }

    @Test
    void theMachineMovesThePart() throws Exception {
        var armature = ModelClips1122Test.armature(false, "", ModelClips1122Test.move("offset_y", "linear", "0,0.4"));
        var joints = ModelClips1122Test.model(armature);
        var sprite = ModelClips1122Test.sprite();
        var still = joints.bake(TRSRTransformation.identity(), DefaultVertexFormats.ITEM, n -> sprite);
        var model = new AnimatedModel1122(still, joints, null, DefaultVertexFormats.ITEM, n -> sprite);
        var machine = AnimationStateMachine.mcc$read(new StringReader(("{'parameters':{'cycle':4},'clips':{'on':['apply','test:block/m@c',['/','#cycle']]},"
                + "'states':['on'],'transitions':{},'start_state':'on'}").replace('\'', '"')), ImmutableMap.of(), (m, name) -> joints.getClip(name));

        assertSame(still.getQuads(null, EnumFacing.DOWN, 0), model.getQuads(null, EnumFacing.DOWN, 0));
        assertEquals(List.of(0.0F, 0.5F), ModelClips1122Test.heights(model.getQuads(state(null), EnumFacing.DOWN, 0)), "at rest");
        var one = state(machine.apply(1).getLeft());
        assertEquals(List.of(0.0F), ModelClips1122Test.heights(model.getQuads(one, EnumFacing.DOWN, 0)));
        assertEquals(List.of(0.6F), ModelClips1122Test.heights(model.getQuads(one, null, 0)), "a quarter of the clip");
        assertEquals(List.of(0.7F), ModelClips1122Test.heights(model.getQuads(state(machine.apply(2).getLeft()), null, 0)), "half of it");
    }

    @Test
    void aPartThatDoesNotMoveIsStillItsOwn() throws Exception {
        var joints = ModelClips1122Test.model(ModelClips1122Test.armature(false, ""));
        var sprite = ModelClips1122Test.sprite();
        var body = new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.SimpleBakedModel(List.of(), java.util.Map.of(), true, true, null, null, null) {
            @Override
            public List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad> getQuads(
                    legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, EnumFacing side, long rand) {
                throw new AssertionError("the metadata's model, which is not this part");
            }
        };
        var model = new AnimatedModel1122(body, joints, null, DefaultVertexFormats.ITEM, n -> sprite);
        IModelState by = part -> part.isPresent() && part.get() instanceof legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJoint
                ? Optional.of(TRSRTransformation.identity()) : Optional.empty();
        assertEquals(List.of(0.0F, 0.5F), ModelClips1122Test.heights(model.getQuads(state(by), EnumFacing.DOWN, 0)));
    }

    @Test
    void theBlocksOwnTurnComesFirst() throws Exception {
        var joints = ModelClips1122Test.model(ModelClips1122Test.armature(false, "", ModelClips1122Test.move("offset_y", "nearest", "-1")));
        var sprite = ModelClips1122Test.sprite();
        var still = joints.bake(ModelRotation.X90_Y0, DefaultVertexFormats.ITEM, n -> sprite);
        var model = new AnimatedModel1122(still, joints, ModelRotation.X90_Y0, DefaultVertexFormats.ITEM, n -> sprite);
        IModelState by = part -> part.isPresent() && part.get() instanceof legacyconnector.v1_12_2.net.minecraftforge.common.model.animation.IJoint j
                ? Optional.of(joints.getClip("c").get().apply(j).apply(0)) : Optional.empty();
        var sides = model.getQuads(state(by), EnumFacing.SOUTH, 0);
        assertEquals(2, sides.size());
        assertEquals(1.5F, Float.intBitsToFloat(sides.get(1).getVertexData()[2]), 1.0E-4F, "down before the turn is south after it");
    }
}
