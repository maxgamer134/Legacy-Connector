package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPuzzlesCapabilities.CapabilityComponent;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPuzzlesCapabilities.PlayerRespawnCopyStrategy;

/** PuzzlesLib 8 (1.20.1) APIs its 21.1 build lost ({@link PuzzlesLibCompat}, {@link LegacyPuzzlesCapabilities}, {@link LegacyPuzzlesNetwork}). */
class PuzzlesLibCompatTest {
    /** Registry references are deferred holders, which look their registry up: the built-in registries must exist. */
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** PuzzlesLib's {@code ModLoader} as far as the filter reads it: enum constant names. */
    enum Loader { FORGE, FABRIC, NEOFORGE }

    static final class Counter implements CapabilityComponent {
        int value;

        @Override
        public void write(CompoundTag tag) {
            tag.putInt("value", value);
        }

        @Override
        public void read(CompoundTag tag) {
            value = tag.getIntOr("value", 0);
        }
    }

    private static int copied(PlayerRespawnCopyStrategy strategy, boolean returningFromEnd, boolean keepInventory) {
        Counter from = new Counter();
        from.value = 7;
        Counter to = new Counter();
        strategy.copy(from, to, returningFromEnd, keepInventory);
        return to.value;
    }

    @Test
    void respawnStrategiesCopyWhenPuzzlesLibDid() {
        assertEquals(7, copied(PlayerRespawnCopyStrategy.ALWAYS, false, false));
        assertEquals(0, copied(PlayerRespawnCopyStrategy.KEEP_INVENTORY, false, false));
        assertEquals(7, copied(PlayerRespawnCopyStrategy.KEEP_INVENTORY, false, true));
        assertEquals(7, copied(PlayerRespawnCopyStrategy.KEEP_INVENTORY, true, false));
        assertEquals(0, copied(PlayerRespawnCopyStrategy.RETURNING_FROM_END, false, true));
        assertEquals(7, copied(PlayerRespawnCopyStrategy.RETURNING_FROM_END, true, false));
        assertEquals(0, copied(PlayerRespawnCopyStrategy.NEVER, true, true));
    }

    /**
     * A translated mod runs as on Forge: {@code whenNotOn(FORGE)} skips the next registration (a placeholder comes back, the supplier never runs), and
     * the filter is spent after one registration, so the next one tries to register for real (here without a mod event bus, which it reports).
     */
    @Test
    void theLoaderFilterSkipsOnlyTheNextRegistration() {
        PuzzlesLibCompat.Manager manager = new PuzzlesLibCompat.Manager("example");
        AtomicInteger made = new AtomicInteger();
        assertSame(manager, PuzzlesLibCompat.whenNotOn(manager, new Object[] {Loader.FORGE}));
        PuzzlesLibCompat.RegistryReference<Item> skipped = manager.register(Registries.ITEM, "skipped", () -> {
            made.incrementAndGet();
            return null;
        });
        assertFalse(skipped.isPresent());
        assertEquals("example:skipped", skipped.getResourceLocation().toString());
        assertEquals(0, made.get());
        assertThrows(IllegalStateException.class, () -> manager.register(Registries.ITEM, "next", () -> null));

        PuzzlesLibCompat.whenOn(manager, new Object[] {Loader.FABRIC, Loader.NEOFORGE});
        assertFalse(manager.register(Registries.ITEM, "fabric_only", () -> null).isPresent());
        PuzzlesLibCompat.whenOn(manager, new Object[] {Loader.FORGE});
        assertThrows(IllegalStateException.class, () -> manager.register(Registries.ITEM, "forge_only", () -> null));
    }

    /** PuzzlesLib's environment as the helper reads it: the 21.1 build answers NEOFORGE. */
    public static final class Environment {
        public Loader getModLoader() {
            return Loader.NEOFORGE;
        }
    }

    @Test
    void aTranslatedModSeesForgeAsItsLoader() {
        assertSame(Loader.FORGE, PuzzlesLibCompat.modLoader(new Environment()));
    }

    @Test
    void messageIdsAreStablePerClassAndDistinctForFoldedNames() {
        var first = LegacyPuzzlesNetwork.idOf("example/play", Counter.class);
        assertEquals("legacyconnector", first.getNamespace());
        assertEquals(first, LegacyPuzzlesNetwork.idOf("example/play", Counter.class));
        assertEquals("puzzleslib/example/play/" + Counter.class.getName().toLowerCase().replace('$', '_'), first.getPath());
        assertNotEquals(first, LegacyPuzzlesNetwork.idOf("example/play", Loader.class));
    }
}
