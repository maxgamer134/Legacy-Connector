package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Proxy;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.Test;

/**
 * Template's second pass (neighbour updates, tile entities marked changed) runs only on a live level on its own thread: a generation
 * region or any other non-level accessor gets none, so placing a template during generation does no work outside the region.
 */
class TemplateSecondPass1122Test {
    @Test
    void noAccessorNoPass() {
        assertFalse(Template.mcc$liveThread(null));
    }

    @Test
    void anAccessorThatIsNotALevelGetsNoPass() {
        // a generation region is a LevelAccessor but not a Level; nothing may be called on it
        LevelAccessor region = (LevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> {
                    throw new AssertionError("second pass touched the accessor: " + method.getName());
                });
        assertFalse(Template.mcc$liveThread(region));
    }
}
