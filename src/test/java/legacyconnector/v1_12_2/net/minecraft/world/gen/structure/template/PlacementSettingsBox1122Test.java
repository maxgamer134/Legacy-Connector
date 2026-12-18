package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox;
import org.junit.jupiter.api.Test;

/** Vanilla 1.12.2: the box from the settings' chunk is none without a chunk, so the whole template is placed. */
class PlacementSettingsBox1122Test {
    @Test
    void noChunkNoBox() {
        PlacementSettings settings = new PlacementSettings().setBoundingBox(new StructureBoundingBox(0, 0, 0, 15, 255, 15)).setChunk(null);
        settings.setBoundingBoxFromChunk();
        assertNull(settings.getBoundingBox());
    }
}
