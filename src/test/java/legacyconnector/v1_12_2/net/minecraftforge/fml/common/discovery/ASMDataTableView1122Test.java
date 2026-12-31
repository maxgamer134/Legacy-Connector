package legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@code getAll} is the table's own set for the name, as FML's {@code SetMultimap.get}. */
class ASMDataTableView1122Test {
    @Test
    void aKeptSetShowsWhatIsAddedUnderEitherSpelling() {
        ASMDataTable table = new ASMDataTable();
        var kept = table.getAll("example.Marker");
        var relocated = table.getAll("legacyconnector.v1_12_2.example.Marker");
        assertTrue(kept.isEmpty());
        table.addASMData(new ModCandidate(new File("a.jar")), "example.Marker", "a.Mod", "A", Map.of());
        table.addASMData(new ModCandidate(new File("b.jar")), "legacyconnector.v1_12_2.example.Marker", "b.Mod", "B", Map.of());
        assertEquals(2, kept.size());
        assertEquals(2, relocated.size());
        kept.removeIf(data -> data.getClassName().equals("a.Mod"));
        assertEquals(1, table.getAll("example.Marker").size());
    }
}
