package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Forge 28 to 47 gathered an entity's capabilities in the last line of {@code Entity}'s constructor. A mob that asks for its own in
 * {@code defineSynchedData}, which that constructor calls, got nothing then and set itself up later; with an answer it equipped itself before
 * {@code Mob} had made its slots, and no such mob could be made.
 */
class CapsUnderConstruction1201Test {
    private static int attached;
    private static final Object VALUE = new net.neoforged.neoforge.energy.EnergyStorage(1);

    /** An entity as the layer's mixin makes it. */
    private static class Base implements Caps1201.Holder1201, ICapabilityProvider {
        private Object caps;
        private boolean built;

        Base() {
            define();
            built = true;
        }

        public void define() {}

        @Override
        public Object legacyconnector$caps() {
            return caps;
        }

        @Override
        public void legacyconnector$caps(Object to) {
            caps = to;
        }

        @Override
        public boolean legacyconnector$built() {
            return built;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return Caps1201.objectGetCapability(this, cap, side);
        }
    }

    private static final class Mob extends Base {
        boolean early;
        int eventsEarly;
        private Object[] slots = new Object[4];

        @Override
        public void define() {
            Caps1201.attach(this);
            assertNull(Caps1201.gather(this, null));
            early = getCapability(ForgeCapabilities.ENERGY, null).isPresent() || Caps1201.superGetCapability(this, ForgeCapabilities.ENERGY).isPresent();
            eventsEarly = attached;
            if (early) slots[0] = VALUE; // no slots yet
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> event) -> {
            if (!(event.getObject() instanceof Base)) return;
            attached++;
            event.addCapability(ResourceLocation.fromNamespaceAndPath("test", "own"), new ICapabilityProvider() {
                @Override
                @SuppressWarnings("unchecked")
                public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    return LazyOptional.of(() -> (T) VALUE);
                }
            });
        });
    }

    @Test
    void anEntityHasNoCapabilitiesUntilItsBaseConstructorIsDone() {
        attached = 0;
        Mob mob = new Mob();
        assertEquals(0, mob.eventsEarly, "nothing is attached to an unfinished entity");
        Object own = mob.getCapability(ForgeCapabilities.ENERGY, null).resolve().orElseThrow();
        assertSame(VALUE, own);
        mob.getCapability(ForgeCapabilities.ENERGY, null);
        assertEquals(1, attached, "attached once, afterwards");
    }

    /** Every other holder (stacks, block entities, chunks, levels) is asked as before. */
    @Test
    void otherObjectsCountAsBuilt() {
        assertFalse(!new Caps1201.Holder1201() {
            @Override
            public Object legacyconnector$caps() {
                return null;
            }

            @Override
            public void legacyconnector$caps(Object caps) {}
        }.legacyconnector$built());
    }
}
