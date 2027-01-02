package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge's {@code ForgeEventFactory.gatherCapabilities(type, provider[, parent])} (row 109a: Just Enough Resources' profiling level calls it when it is
 * made): the providers {@code AttachCapabilitiesEvent} listeners attach to the object, in a dispatcher with the parent; null when nothing was attached
 * and there is no parent, as Forge answered.
 */
class CapsGatherTest {
    /** A mod's own capability-holding object (a level or chunk class of its own). */
    static final class OwnLevel implements ICapabilityProvider {
        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }
    }

    /** One nobody attaches to. */
    static final class Plain implements ICapabilityProvider {
        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }
    }

    /** Answers every capability with the same object (an energy store: for energy, an object of another type is passed over). */
    static final class Answering implements ICapabilityProvider {
        final Object value = new net.neoforged.neoforge.energy.EnergyStorage(1);

        @Override
        @SuppressWarnings("unchecked")
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.of(() -> (T) value);
        }
    }

    static final Answering ATTACHED = new Answering();

    /** Whether the game bus was shut down before (unit tests: it starts shut down and posts nothing); restored afterwards. */
    private static boolean wasShutDown;

    private static java.lang.reflect.Field shutdownField() throws ReflectiveOperationException {
        java.lang.reflect.Field f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        f.setAccessible(true);
        return f;
    }

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        wasShutDown = shutdownField().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> event) -> {
            if (event.getObject() instanceof OwnLevel) event.addCapability(ResourceLocation.fromNamespaceAndPath("test", "gathered"), ATTACHED);
        });
    }

    @org.junit.jupiter.api.AfterAll
    static void restoreBus() throws ReflectiveOperationException {
        if (wasShutDown) shutdownField().setBoolean(NeoForge.EVENT_BUS, true);
    }

    @Test
    void theAttachedProvidersAnswer() {
        CapabilityDispatcher d = ForgeApi1201.gatherCapabilities(OwnLevel.class, new OwnLevel());
        assertNotNull(d);
        assertSame(ATTACHED.value, d.getCapability(ForgeCapabilities.ENERGY, null).orElse(null));
    }

    @Test
    void nothingAttachedNoParentIsNull() {
        assertNull(ForgeApi1201.gatherCapabilities(Plain.class, new Plain()));
    }

    @Test
    void aParentAloneGivesADispatcher() {
        Answering parent = new Answering();
        CapabilityDispatcher d = ForgeApi1201.gatherCapabilities(Plain.class, new Plain(), parent);
        assertNotNull(d);
        assertTrue(d.getCapability(ForgeCapabilities.ENERGY, null).isPresent());
    }

    /** Forge typed the event with the class that held the capabilities: a handler comparing the type with {@code Entity} (1.14 mods do) attaches to players. */
    @Test
    void theEventIsForForgesBaseClass() throws ReflectiveOperationException {
        java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
        assertSame(net.minecraft.world.entity.Entity.class, Caps1201.baseClass(unsafe.allocateInstance(net.minecraft.server.level.ServerPlayer.class)));
        assertSame(net.minecraft.world.level.block.entity.BlockEntity.class, Caps1201.baseClass(unsafe.allocateInstance(net.minecraft.world.level.block.entity.ChestBlockEntity.class)));
        assertSame(net.minecraft.world.level.Level.class, Caps1201.baseClass(unsafe.allocateInstance(net.minecraft.server.level.ServerLevel.class)));

        Class<?>[] type = new Class<?>[1];
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> event) -> {
            if (event.getObject() instanceof net.minecraft.world.entity.Entity) type[0] = event.getGenericType();
        });
        Caps1201.attach(unsafe.allocateInstance(net.minecraft.server.level.ServerPlayer.class));
        assertSame(net.minecraft.world.entity.Entity.class, type[0]);
    }
}
