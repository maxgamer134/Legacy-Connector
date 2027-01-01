package legacyconnector.v1_6_4.net.minecraft.src;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper;
import org.junit.jupiter.api.Test;

/**
 * ModLoader 1.0 to 1.2.5 let NoSuchFieldException out of get/setPrivateValue (read in the bytecode of 1.0, 1.1 and 1.2.5), and mods catch it to try the
 * field's next name (SDK's Mods, IndustrialCraft 2). The ModLoader of Forge 1.3.2 and later has the exceptions of FML's helper.
 */
class ModLoaderPrivateValueTest {
    static class Holder {
        int count = 3;
    }

    private static RuntimeException failed(String name) {
        return assertThrows(RuntimeException.class, () -> ReflectionHelper.getPrivateValue(Holder.class, new Holder(), name));
    }

    @Test
    void anOldModHearsThatTheFieldIsNotThere() {
        RuntimeException helper = failed("nothing");
        for (String version : List.of("1.0", "1.1", "1.2.5")) assertThrows(NoSuchFieldException.class, () -> { throw ModLoader.mcc$asModLoader(helper, version); }, version);
    }

    @Test
    void aWrongValueIsTheReflectionsOwnError() {
        RuntimeException helper = assertThrows(RuntimeException.class, () -> ReflectionHelper.setPrivateValue(Holder.class, new Holder(), "text", "count"));
        assertThrows(IllegalArgumentException.class, () -> { throw ModLoader.mcc$asModLoader(helper, "1.2.5"); });
    }

    @Test
    void laterModsGetTheHelpersOwn() {
        RuntimeException helper = failed("nothing");
        for (String version : List.of("1.3.2", "1.4.7", "1.5.2", "1.6.4")) assertSame(helper, ModLoader.mcc$asModLoader(helper, version), version);
        assertSame(helper, ModLoader.mcc$asModLoader(helper, null), "no mod on the stack");
    }

    @Test
    void aFieldThatIsThereIsReadAndWritten() {
        Holder holder = new Holder();
        assertEquals(3, (int) ModLoader.<Integer, Holder>getPrivateValue(Holder.class, holder, "count"));
        ModLoader.setPrivateValue(Holder.class, holder, "count", 5);
        assertEquals(5, holder.count);
    }
}
