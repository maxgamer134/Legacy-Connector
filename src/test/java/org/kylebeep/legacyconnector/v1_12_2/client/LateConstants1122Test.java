package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Method;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyEnums;
import org.kylebeep.legacyconnector.GameForTests;

/** Constants a mod adds to a 1.12.2 enum after the layer has worked with the enum already. They are built here, not added, for the other tests' sake. */
class LateConstants1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T> T late(Class<T> type, T[] had, Object... values) throws Exception {
        Class<?>[] types = new Class<?>[values.length];
        for (int i = 0; i < values.length; i++) types[i] = values[i].getClass();
        return LegacyEnums.make(type, "LCTEST_LATE", had.length, types, values);
    }

    @Test
    void aLayerAddedByAModHasNoRenderTypeOfTheGame() throws Exception {
        assertSame(RenderType.solid(), CompiledChunk.mcc$type(BlockRenderLayer.SOLID));
        assertSame(RenderType.cutoutMipped(), CompiledChunk.mcc$type(BlockRenderLayer.CUTOUT_MIPPED));
        assertSame(RenderType.cutout(), CompiledChunk.mcc$type(BlockRenderLayer.CUTOUT));
        assertSame(RenderType.translucent(), CompiledChunk.mcc$type(BlockRenderLayer.TRANSLUCENT));
        assertNull(CompiledChunk.mcc$type(null));
        assertNull(CompiledChunk.mcc$type(late(BlockRenderLayer.class, BlockRenderLayer.values(), "Late")));
    }

    @Test
    void aSoundCategoryAddedByAModFollowsTheMasterVolume() throws Exception {
        Method source = World.class.getDeclaredMethod("source", SoundCategory.class);
        source.setAccessible(true);
        for (SoundCategory category : SoundCategory.values()) {
            if (category.ordinal() < SoundSource.values().length) assertEquals(category.name(), ((SoundSource) source.invoke(null, category)).name());
        }
        assertSame(SoundSource.MASTER, source.invoke(null, late(SoundCategory.class, SoundCategory.values(), "late")));
    }

    @Test
    void anArmPoseAddedByAModIsAnEmptyHand() throws Exception {
        assertSame(HumanoidModel.ArmPose.EMPTY, ClientEvents1122.modernPose(ModelBiped.ArmPose.EMPTY));
        assertSame(HumanoidModel.ArmPose.ITEM, ClientEvents1122.modernPose(ModelBiped.ArmPose.ITEM));
        assertSame(HumanoidModel.ArmPose.BLOCK, ClientEvents1122.modernPose(ModelBiped.ArmPose.BLOCK));
        assertSame(HumanoidModel.ArmPose.BOW_AND_ARROW, ClientEvents1122.modernPose(ModelBiped.ArmPose.BOW_AND_ARROW));
        assertSame(HumanoidModel.ArmPose.EMPTY, ClientEvents1122.modernPose(late(ModelBiped.ArmPose.class, ModelBiped.ArmPose.values())));
    }
}
