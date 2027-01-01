package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.Callable;
import net.neoforged.fml.CrashReportCallables;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's line in a crash report when it has nothing to say or fails: {@code CrashReportCategory.addDetail} of 1.12.2. */
class CrashLine1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static String line(String label, Callable<String> text) {
        FMLCommonHandler.instance().registerCrashCallable(new ICrashCallable() {
            @Override
            public String getLabel() {
                return label;
            }

            @Override
            public String call() throws Exception {
                return text.call();
            }
        });
        return CrashReportCallables.allCrashCallables().stream().filter(c -> c.getLabel().equals(label)).findFirst().orElseThrow().get();
    }

    @Test
    void nothingAndAnError() {
        assertEquals("~~NULL~~", line("lctest nothing", () -> null));
        assertEquals("~~ERROR~~ IllegalStateException: broken", line("lctest error", () -> {
            throw new IllegalStateException("broken");
        }));
        assertEquals("fine", line("lctest text", () -> "fine"));
    }
}
