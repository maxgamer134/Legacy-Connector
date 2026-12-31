package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelLoaderRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.ExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IUnlistedProperty;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The state of the moving part gets the model of its own blockstate variant, turned as the variant says. */
class AnimatedVariants1122Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        ModelClips1122Test.boot(dir);
    }

    private static final class Pump extends Block {
        Pump() {
            super(Material.ROCK);
            setRegistryName(new ResourceLocation("testanim", "pump"));
        }

        @Override
        public BlockStateContainer createBlockState() {
            return new ExtendedBlockState(this, new IProperty<?>[] {Properties.StaticProperty}, new IUnlistedProperty<?>[] {Properties.AnimationProperty});
        }
    }

    /** Gives a json model the joints its armature file would. */
    private static void joint(String model) throws Exception {
        Object loaded = ModelLoaderRegistry.getModel(new ResourceLocation("testanim", "block/" + model));
        var field = loaded.getClass().getDeclaredField("jointed");
        field.setAccessible(true);
        field.set(loaded, ModelClips1122Test.model(ModelClips1122Test.armature(false, "", ModelClips1122Test.move("offset_y", "nearest", "1"))));
    }

    private static void noJoints(String model) throws Exception {
        Object loaded = ModelLoaderRegistry.getModel(new ResourceLocation("testanim", "block/" + model));
        var none = loaded.getClass().getDeclaredField("NO_JOINTS");
        none.setAccessible(true);
        var field = loaded.getClass().getDeclaredField("jointed");
        field.setAccessible(true);
        field.set(loaded, none.get(null));
    }

    @Test
    void eachStateHasItsOwnVariant(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("assets/testanim/blockstates/pump.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{'variants':{'static=true':{'model':'testanim:pump'},'static=false':{'model':'testanim:pump_head','y':90}}}".replace('\'', '"'));
        ClassLoader before = Thread.currentThread().getContextClassLoader();
        try (var files = new URLClassLoader(new URL[] {dir.toUri().toURL()}, before)) {
            Thread.currentThread().setContextClassLoader(files);
            joint("pump_head");
            noJoints("pump");
            var state = new Pump().getDefaultState();
            var sprite = ModelClips1122Test.sprite();
            IBakedModel still = ModelClips1122Test.model(ModelClips1122Test.armature(false, "")).bake(TRSRTransformation.identity(),
                    legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats.ITEM, n -> sprite);
            assertSame(still, AnimatedVariants1122.of(state.withProperty(Properties.StaticProperty, true), still), "the body has no joints");
            IBakedModel moving = AnimatedVariants1122.of(state.withProperty(Properties.StaticProperty, false), still);
            assertNotSame(still, moving);
            var rest = moving.getClass().getDeclaredField("rest");
            rest.setAccessible(true);
            assertEquals(ModelRotation.X0_Y90, rest.get(moving));
            assertSame(moving, AnimatedVariants1122.of(state.withProperty(Properties.StaticProperty, false), still), "kept for the next frame");
            var plain = new Block(Material.ROCK).getDefaultState();
            assertSame(still, AnimatedVariants1122.of(plain, still));
        } finally {
            Thread.currentThread().setContextClassLoader(before);
            ModelLoaderRegistry.clearModelCache(null);
        }
    }
}
