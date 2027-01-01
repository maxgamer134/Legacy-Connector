package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import zone.rong.mixinbooter.IEarlyMixinLoader;

/** {@link EarlyMixinLoaders1122}: a plugin is asked for its configs and about each, as the booter did. */
class EarlyMixinLoaders1122Test {
    static class Plugin implements IEarlyMixinLoader {
        @Override
        public List<String> getMixinConfigs() {
            return List.of("always.json", "off.json", "broken.json", "last.json");
        }

        @Override
        public boolean shouldMixinConfigQueue(String config) {
            if (config.startsWith("broken")) throw new IllegalStateException("its settings cannot be read");
            return !config.startsWith("off");
        }
    }

    static final class Child extends Plugin {}

    @Test
    void theConfigsThePluginWantsAreNamed() {
        for (Object plugin : new Object[] {new Plugin(), new Child()}) {
            List<String> wanted = new ArrayList<>();
            EarlyMixinLoaders1122.queued(plugin, wanted::add);
            assertEquals(List.of("always.json", "last.json"), wanted);
        }
        EarlyMixinLoaders1122.queued("no loader", c -> {
            throw new AssertionError(c);
        });
    }
}
