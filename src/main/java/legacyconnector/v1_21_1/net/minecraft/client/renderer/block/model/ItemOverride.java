package legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;

/** One entry of the "overrides" list of an item model file, as in Minecraft 1.21.1 and older. */
public class ItemOverride {
    private final Identifier model;
    private final List<Predicate> predicates;

    public ItemOverride(Identifier model, List<Predicate> predicates) {
        this.model = model;
        this.predicates = List.copyOf(predicates);
    }

    public Identifier getModel() {
        return model;
    }

    public Stream<Predicate> getPredicates() {
        return predicates.stream();
    }

    public static class Predicate {
        private final Identifier property;
        private final float value;

        public Predicate(Identifier property, float value) {
            this.property = property;
            this.value = value;
        }

        public Identifier getProperty() {
            return property;
        }

        public float getValue() {
            return value;
        }
    }
}
