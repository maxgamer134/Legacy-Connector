package legacyconnector.v1_20_1.net.minecraftforge.common.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An object of a mod's own that holds capabilities ({@code extends CapabilityProvider}): what listeners attach to it is asked, saved and read again. */
class CapabilityProviderSaveTest {
    static class Own extends CapabilityProvider<Own> {
        Own(boolean lazy) {
            super(Own.class, lazy);
        }
    }

    /** The event names the class given to the constructor, not this one. */
    static final class Special extends Own {
        Special() {
            super(false);
        }
    }

    static final class Number implements ICapabilitySerializable<CompoundTag> {
        int value;

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("value", value);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            value = tag.getInt("value");
        }
    }

    private static final ResourceLocation KEY = ResourceLocation.fromNamespaceAndPath("test", "number");
    private static boolean wasShutDown;
    private static Number last;
    private static Object type;
    private static int fired;
    private static int ended;

    private static java.lang.reflect.Field shutdownField() throws ReflectiveOperationException {
        java.lang.reflect.Field f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        f.setAccessible(true);
        return f;
    }

    @BeforeAll
    static void start() throws ReflectiveOperationException {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        wasShutDown = shutdownField().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> event) -> {
            if (!(event.getObject() instanceof Own)) return;
            fired++;
            type = event.getGenericType();
            event.addCapability(KEY, last = new Number());
            event.addListener(() -> ended++);
        });
    }

    @AfterAll
    static void restoreBus() throws ReflectiveOperationException {
        if (wasShutDown) shutdownField().setBoolean(NeoForge.EVENT_BUS, true);
    }

    private static CompoundTag saved(int value) {
        CompoundTag inner = new CompoundTag(), tag = new CompoundTag();
        inner.putInt("value", value);
        tag.put(KEY.toString(), inner);
        return tag;
    }

    @Test
    void whatIsAttachedIsSavedAndReadAgain() {
        Own own = new Own(false);
        own.gatherCapabilities();
        last.value = 7;
        assertEquals(saved(7), own.serializeCaps());
        own.deserializeCaps(saved(9));
        assertEquals(9, last.value);
    }

    @Test
    void aLazyOneKeepsItsDataUntilItIsAsked() {
        Own own = new Own(true);
        int before = fired;
        own.gatherCapabilities();
        own.deserializeCaps(saved(5));
        assertEquals(saved(5), own.serializeCaps(), "given back as it came");
        assertEquals(before, fired, "nothing was gathered for that");
        own.getCapabilities();
        assertEquals(before + 1, fired);
        assertEquals(5, last.value);
    }

    @Test
    void withoutGatheringThereIsNothing() {
        Own own = new Own(false);
        assertNull(own.serializeCaps());
        own.deserializeCaps(saved(1));
    }

    @Test
    void theEventNamesTheClassGivenToTheConstructor() {
        new Special().gatherCapabilities();
        assertSame(Own.class, type);
    }

    @Test
    void twoAreAlikeOnlyWithTheSameData() {
        Own a = new Own(false), b = new Own(false);
        a.gatherCapabilities();
        last.value = 1;
        b.gatherCapabilities();
        assertFalse(a.areCapsCompatible(b));
        last.value = 1;
        assertTrue(a.areCapsCompatible(b));
    }

    @Test
    void theListenersHearOfTheEnd() {
        Own own = new Own(false);
        own.gatherCapabilities();
        int before = ended;
        own.invalidateCaps();
        assertEquals(before + 1, ended);
    }
}
