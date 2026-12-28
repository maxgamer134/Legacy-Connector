package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's {@code invalidateCaps()} when a block entity or entity leaves the world: the mod's override and the attached providers' listeners. */
class CapsInvalidation1201Test {
    private static boolean wasShutDown;

    private static java.lang.reflect.Field shutdownField() throws ReflectiveOperationException {
        java.lang.reflect.Field f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        f.setAccessible(true);
        return f;
    }

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        wasShutDown = shutdownField().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> event) -> {
            if (!(event.getObject() instanceof Machine m)) return;
            event.addCapability(Identifier.fromNamespaceAndPath("test", "attached"), new ICapabilityProvider() {
                @Override
                public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    return m.attached.cast();
                }
            });
            event.addListener(m.attached::invalidate);
        });
    }

    @AfterAll
    static void restoreBus() throws ReflectiveOperationException {
        if (wasShutDown) shutdownField().setBoolean(NeoForge.EVENT_BUS, true);
    }

    static class Machine {
        final LazyOptional<Object> own = LazyOptional.of(Object::new);
        final LazyOptional<Object> attached = LazyOptional.of(Object::new);

        /** Protected, as 1.16's was. */
        protected void invalidateCaps() {
            own.invalidate();
        }
    }

    static final class Child extends Machine {}

    static class NoOverride {}

    static class Broken {
        public void invalidateCaps() {
            throw new IllegalStateException("half built");
        }
    }

    /** As a translated mod's: its super call is {@link ApiCompat#invalidateEntityCaps}. */
    static final class CallsSuper extends Machine {
        int own;

        @Override
        protected void invalidateCaps() {
            own++;
            ApiCompat.invalidateEntityCaps(this);
        }
    }

    static final class Helper {
        static void invalidateCaps() {}
    }

    @Test
    void aModsOverrideIsFoundAlsoInASuperclassAndRuns() {
        Child machine = new Child();
        boolean[] told = {false};
        machine.own.addListener(o -> told[0] = true);
        var override = CapsInvalidation1201.find(Child.class, c -> true);
        assertNotNull(override);
        CapsInvalidation1201.run(override, machine);
        assertFalse(machine.own.isPresent());
        assertTrue(told[0], "a neighbour that kept the optional learns of it");
    }

    @Test
    void classesOfOtherModsAreLeftAlone() {
        assertNull(CapsInvalidation1201.find(Child.class, c -> false), "a method of that name in a mod that is not translated");
        assertNull(CapsInvalidation1201.find(NoOverride.class, c -> true));
        assertNull(CapsInvalidation1201.find(Helper.class, c -> true));
        Child notTranslated = new Child();
        CapsInvalidation1201.removed(notTranslated);
        assertTrue(notTranslated.own.isPresent());
    }

    @Test
    void theListenersOfAttachedProvidersRunOnceTheObjectGoes() {
        Child machine = new Child();
        Caps1201.attach(machine);
        assertTrue(machine.attached.isPresent());
        CapsInvalidation1201.removed(machine);
        assertFalse(machine.attached.isPresent());
        assertEquals(1, Caps1201.gather(machine, null) == null ? 0 : 1, "the providers themselves stay with the object");
    }

    /** Forge invalidated the attached ones in the method a mod overrides: once, through its super call. */
    @Test
    void anOverridesSuperCallTellsTheListeners() {
        CallsSuper machine = new CallsSuper();
        Caps1201.attach(machine);
        CapsInvalidation1201.run(CapsInvalidation1201.find(CallsSuper.class, c -> true), machine);
        assertEquals(1, machine.own);
        assertFalse(machine.attached.isPresent());
    }

    @Test
    void aFailureDoesNotStopTheRemoval() {
        CapsInvalidation1201.run(CapsInvalidation1201.find(Broken.class, c -> true), new Broken());
    }

    @Test
    void anObjectNobodyAskedHasNothingToInvalidate() {
        Child machine = new Child();
        CapsInvalidation1201.removed(machine);
        assertTrue(machine.attached.isPresent());
    }
}
