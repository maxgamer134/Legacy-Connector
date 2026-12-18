package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A legacy block entity renderer that cannot be built (ATM8 client run 24: a model part made in a form 1.21.1 lacks) draws nothing instead of failing
 * vanilla's renderer reload listener; the route through vanilla's static {@code BlockEntityRenderers.register} is guarded like the event's.
 */
class GuardedBlockEntityRendererTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aRendererThatCannotBeBuiltDrawsNothing() {
        BlockEntityRendererProvider broken = context -> {
            throw new IncompatibleClassChangeError("a model part 1.21.1 lacks");
        };
        BlockEntityRendererProvider guarded = ForgeApiTailClient1201.guardedBlockEntityRenderer(BlockEntityType.CHEST, broken);
        BlockEntityRenderer renderer = assertDoesNotThrow(() -> guarded.create(null));
        assertNotNull(renderer);
        assertDoesNotThrow(() -> renderer.render(null, 0f, null, null, 0, 0));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void anEntityRendererThatCannotBeBuiltIsCaught() {
        net.minecraft.client.renderer.entity.EntityRendererProvider broken = context -> {
            throw new java.util.NoSuchElementException("Can't find part water_patch");
        };
        var guarded = ForgeApiTailClient1201.guardedEntityRenderer(net.minecraft.world.entity.EntityType.BOAT, broken);
        // the stand-in NoopRenderer needs a real context; with none, the guard still caught the mod's failure (the NPE is the stand-in's)
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class, () -> guarded.create(null));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aWorkingRendererIsKept() {
        BlockEntityRenderer own = (be, partialTick, pose, buffers, light, overlay) -> { };
        BlockEntityRendererProvider guarded = ForgeApiTailClient1201.guardedBlockEntityRenderer(BlockEntityType.CHEST, context -> own);
        assertSame(own, guarded.create(null));
    }
}
