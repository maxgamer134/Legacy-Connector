package legacyconnector.v1_12_2.net.minecraft.world.storage;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** 1.12's {@code SaveHandler} made its own template manager, so no later world saw the templates of an earlier one. */
class StructureTemplates1122Test {
    @TempDir
    File saves;

    private Object manager() {
        return new SaveHandler(saves, "world", true, null).getStructureTemplateManager();
    }

    @Test
    void oneManagerWhileTheWorldIsOpen() {
        assertSame(manager(), manager());
    }

    @Test
    void anotherAfterTheServerStopped() {
        Object first = manager();
        WorldStateReset.serverStopped();
        assertNotSame(first, manager());
    }

    @Test
    void anotherAfterTheClientLeft() {
        Object first = manager();
        WorldStateReset.clientLoggedOut();
        assertNotSame(first, manager());
    }
}
