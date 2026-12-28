package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * {@code codec()} of an abstract 1.20.1 condition base (the generated method cannot name {@code getID()}, which only its subclasses declare) reads the id
 * from the condition's own class: the subclass's {@code getID()} runs and its id is the one looked up.
 */
class ConditionCodecOfCondition1201Test {
    public abstract static class Base {
    }

    public static final class Concrete extends Base {
        public Identifier getID() {
            return Identifier.fromNamespaceAndPath("lctest", "tag_present");
        }
    }

    public static final class NoId extends Base {
    }

    @Test
    void theSubclassesIdIsLookedUp() {
        var e = assertThrows(IllegalStateException.class, () -> CraftingHelper.conditionCodecOfCondition(new Concrete()));
        assertTrue(e.getMessage().contains("lctest:tag_present"), e.getMessage());
    }

    @Test
    void aConditionWithoutGetIdSaysSo() {
        var e = assertThrows(IllegalStateException.class, () -> CraftingHelper.conditionCodecOfCondition(new NoId()));
        assertTrue(e.getMessage().contains("has no getID()"), e.getMessage());
    }
}
