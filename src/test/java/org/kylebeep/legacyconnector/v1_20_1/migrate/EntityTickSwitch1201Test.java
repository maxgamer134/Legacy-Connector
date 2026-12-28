package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Forge's per-entity tick switch (#659: a mod's time stop): stored, saved, and answered by a mod class's own methods where it has them. */
class EntityTickSwitch1201Test {
    static class Plain implements EntityTickSwitch1201.Holder {
        boolean off;

        @Override
        public boolean legacyconnector$canUpdate() {
            return !off;
        }

        @Override
        public void legacyconnector$canUpdate(boolean value) {
            off = !value;
        }
    }

    /** What the loader makes of a mod's overrides that call super: the redirected call is marked for the helper. */
    static class Overrides extends Plain {
        boolean bound;
        int asked;

        public boolean canUpdate() {
            asked++;
            if (bound) return true;
            SuperCalls.enter(this, "canUpdate()Z", Overrides.class.getName().replace('.', '/'));
            try {
                return EntityTickSwitch1201.get(this, this, GET);
            } finally {
                SuperCalls.exit();
            }
        }

        public void canUpdate(boolean value) {
            asked++;
            SuperCalls.enter(this, "canUpdate(Z)V", Overrides.class.getName().replace('.', '/'));
            try {
                EntityTickSwitch1201.set(this, this, value, SET);
            } finally {
                SuperCalls.exit();
            }
        }
    }

    /** A modern mod's method of the same name is something else. */
    static class Modern extends Plain {
        public boolean canUpdate() {
            return false;
        }
    }

    static final ClassValue<MethodHandle> GET = EntityTickSwitch1201.own(MethodType.methodType(boolean.class), c -> c == Overrides.class);
    static final ClassValue<MethodHandle> SET = EntityTickSwitch1201.own(MethodType.methodType(void.class, boolean.class), c -> c == Overrides.class);

    @Test
    void theSwitchIsStored() {
        Plain e = new Plain();
        assertTrue(EntityTickSwitch1201.get(e, e, GET));
        EntityTickSwitch1201.set(e, e, false, SET);
        assertFalse(EntityTickSwitch1201.get(e, e, GET));
        EntityTickSwitch1201.set(e, e, true, SET);
        assertTrue(EntityTickSwitch1201.get(e, e, GET));
    }

    @Test
    void aModsOwnMethodsAreAskedAndTheirSuperCallsReachTheSwitch() {
        Overrides e = new Overrides();
        EntityTickSwitch1201.set(e, e, false, SET);
        assertFalse(EntityTickSwitch1201.get(e, e, GET));
        e.bound = true;
        assertTrue(EntityTickSwitch1201.get(e, e, GET));
        assertTrue(e.off);
        assertTrue(e.asked == 3);
    }

    @Test
    void aModernModsMethodOfThatNameIsNotAsked() {
        Modern e = new Modern();
        assertTrue(EntityTickSwitch1201.get(e, e, GET));
    }

    @Test
    void onlyASwitchedOffEntityIsMarkedInItsSave() {
        Plain e = new Plain();
        CompoundTag tag = new CompoundTag();
        EntityTickSwitch1201.save(e, tag);
        assertTrue(tag.isEmpty());
        e.off = true;
        EntityTickSwitch1201.save(e, tag);
        assertTrue(tag.contains("CanUpdate"));
        assertFalse(tag.getBooleanOr("CanUpdate", false));
    }
}
