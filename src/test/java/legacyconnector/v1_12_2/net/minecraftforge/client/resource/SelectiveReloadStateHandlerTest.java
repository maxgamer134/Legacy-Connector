package legacyconnector.v1_12_2.net.minecraftforge.client.resource;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SelectiveReloadStateHandlerTest {
    @AfterEach void reset() {
        SelectiveReloadStateHandler.INSTANCE.endReload();
        ForgeModContainer.selectiveResourceReloadEnabled = false;
    }

    @Test void defaultAndDisabledSelectionReportAllIncludingModTypes() {
        IResourceType custom = new IResourceType() {};
        assertTrue(SelectiveReloadStateHandler.INSTANCE.get().test(custom));
        SelectiveReloadStateHandler.INSTANCE.beginReload(ReloadRequirements.include(VanillaResourceType.TEXTURES));
        assertTrue(SelectiveReloadStateHandler.INSTANCE.get().test(custom));
    }

    @Test void enabledSelectionAndListenerUseTheSamePredicate() {
        ForgeModContainer.selectiveResourceReloadEnabled = true;
        var handler = SelectiveReloadStateHandler.INSTANCE;
        handler.beginReload(ReloadRequirements.include(VanillaResourceType.TEXTURES));
        assertTrue(handler.get().test(VanillaResourceType.TEXTURES));
        assertFalse(handler.get().test(VanillaResourceType.MODELS));
        assertThrows(IllegalStateException.class, () -> handler.beginReload(ReloadRequirements.all()));
        AtomicInteger calls = new AtomicInteger();
        ISelectiveResourceReloadListener listener = (manager, predicate) -> {
            assertTrue(predicate.test(VanillaResourceType.TEXTURES));
            assertFalse(predicate.test(VanillaResourceType.MODELS));
            calls.incrementAndGet();
        };
        listener.onResourceManagerReload(null);
        assertEquals(1, calls.get());
        handler.endReload();
        assertTrue(handler.get().test(VanillaResourceType.MODELS));
    }

    /** Forge's order: a mod that walks the kinds or compares ordinals sees it. */
    @Test
    void theKindsComeInForgesOrder() {
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("MODELS", "TEXTURES", "SOUNDS", "LANGUAGES", "SHADERS"),
                java.util.Arrays.stream(VanillaResourceType.values()).map(Enum::name).toList());
    }
}
