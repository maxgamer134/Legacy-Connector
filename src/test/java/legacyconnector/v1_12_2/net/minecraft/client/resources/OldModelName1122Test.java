package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the resource manager adds when no pack and no jar has the file. */
class OldModelName1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static List<IResource> asked(String path) {
        List<IResource> out = new ArrayList<>();
        SimpleReloadableResourceManager.oldName(new ResourceLocation("minecraft", path), path, out);
        return out;
    }

    @Test
    void aVanillaModelByItsOldNameIsAFile() throws Exception {
        var found = asked("models/block/half_slab.json");
        assertEquals(1, found.size());
        assertEquals("{\"parent\":\"minecraft:block/slab\"}", new String(found.get(0).getInputStream().readAllBytes(), StandardCharsets.UTF_8).replaceAll("\\s", ""));
        assertEquals(0, asked("models/block/no_such_model.json").size());
    }
}
