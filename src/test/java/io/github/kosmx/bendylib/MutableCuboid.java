package io.github.kosmx.bendylib;

import io.github.kosmx.bendylib.impl.BendableCuboid;
import net.minecraft.core.Direction;
import net.minecraft.util.Tuple;

/** Stand-in for the tests: the members of bendy-lib 4.0.0 that the bridge calls, by their real names and signatures. */
public interface MutableCuboid {
    Tuple<String, ?> getActiveMutator();

    final class Cube implements MutableCuboid {
        public Direction direction;
        private BendableCuboid active;

        /** As the library: an angle next to none makes the part straight again, and its bend is forgotten. */
        public void bend(float axis, float angle) {
            active = Math.abs(angle) >= 1.0E-4F ? new BendableCuboid(axis, angle) : null;
        }

        @Override
        public Tuple<String, ?> getActiveMutator() {
            return active == null ? null : new Tuple<>("bend", active);
        }
    }
}
