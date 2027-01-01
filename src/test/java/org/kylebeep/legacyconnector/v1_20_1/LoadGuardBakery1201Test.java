package org.kylebeep.legacyconnector.v1_20_1;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class LoadGuardBakery1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Forge 36's bake event is the one after the bake: a handler that bakes with a bakery it took by mixin needs the event's there too. */
    @Test
    void aHandlerAfterTheBakeHasTheBakery() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var bakery = (net.minecraft.client.resources.model.ModelBakery) ((sun.misc.Unsafe) unsafe.get(null))
                .allocateInstance(net.minecraft.client.resources.model.ModelBakery.class);
        Object[] seen = new Object[2];
        java.util.function.Consumer<net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted> handler = e -> {
            seen[0] = org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.bakery();
            seen[1] = org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.current();
        };
        LoadGuard1201.legacyListener("some_old_mod", handler, true).accept(new net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted(null, java.util.Map.of(), bakery));
        org.junit.jupiter.api.Assertions.assertSame(bakery, seen[0]);
        org.junit.jupiter.api.Assertions.assertNull(seen[1], "the atlases are installed then");
        org.junit.jupiter.api.Assertions.assertNull(org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures.bakery(), "forgotten after the event");
    }
}
