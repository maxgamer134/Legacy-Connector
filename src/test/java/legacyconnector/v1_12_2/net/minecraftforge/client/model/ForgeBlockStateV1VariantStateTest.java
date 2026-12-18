package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import org.junit.jupiter.api.Test;

/** A blockstate variant's {@code "transform"} becomes the model state Forge 1.12's variant loader baked its model with. */
class ForgeBlockStateV1VariantStateTest {
    @Test
    void perspectiveKeysBecomeTheirPerspectivesTransforms() {
        // an OBJ item made in large units, shrunk per perspective (a speedster blade's blockstate)
        var json = JsonParser.parseString("{\"thirdperson_righthand\":{\"rotation\":[{\"x\":-90},{\"y\":0},{\"z\":0}],"
                + "\"translation\":[0.08,-0.12,0.0],\"scale\":0.0005},\"gui\":{\"scale\":0.0007}}");
        var state = ForgeBlockStateV1.mcc$variantState(json).orElseThrow();
        var tp = state.apply(Optional.of(TransformType.THIRD_PERSON_RIGHT_HAND)).orElseThrow();
        assertEquals(0.0005F, tp.getScale().x, 1e-7);
        assertEquals(0.0007F, state.apply(Optional.of(TransformType.GUI)).orElseThrow().getScale().y, 1e-7);
        assertTrue(state.apply(Optional.of(TransformType.FIRST_PERSON_LEFT_HAND)).isEmpty());
        // no whole-model keys: the model itself is not moved
        assertEquals(1.0F, state.apply(Optional.empty()).orElseThrow().getScale().z, 1e-6);
    }

    @Test
    void namedAndMissingTransforms() {
        assertTrue(ForgeBlockStateV1.mcc$variantState(null).isEmpty());
        assertTrue(ForgeBlockStateV1.mcc$variantState(JsonParser.parseString("\"forge:default-tool\"")).isPresent());
        assertTrue(ForgeBlockStateV1.mcc$variantState(JsonParser.parseString("{\"bogus\":1}")).isEmpty());
    }
}
