package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Two copies of one library (its own jar and a copy shaded into another mod) both create its channel: only the first is registered with NeoForge. */
class SimpleChannelDuplicateTest {
    @Test
    void aSecondChannelOfTheSameNameIsLeftOut() {
        Identifier id = Identifier.fromNamespaceAndPath("dupetest", "main");
        SimpleChannel first = new SimpleChannel(id, () -> "1", v -> true, v -> true);
        SimpleChannel second = new SimpleChannel(id, () -> "1", v -> true, v -> true);
        List<SimpleChannel> out = SimpleChannel.toRegister();
        assertTrue(out.contains(first));
        assertTrue(!out.contains(second));
        assertEquals(1, out.stream().filter(c -> c.getName().equals(id)).count());
    }
}
