package modernmod;

import net.minecraft.client.gui.screens.Screen;
import org.kylebeep.legacyconnector.Allocated;

/** A screen of a modern mod: a class outside the game's packages and the layer's. */
public class ModernScreenForTests extends Screen {
    private ModernScreenForTests() {
        super(null);
    }

    /** Without the constructor, which asks the running game for its font. */
    public static Screen make() throws ReflectiveOperationException {
        return Allocated.of(ModernScreenForTests.class);
    }
}
