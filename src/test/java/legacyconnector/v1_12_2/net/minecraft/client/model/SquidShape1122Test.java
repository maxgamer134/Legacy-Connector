package legacyconnector.v1_12_2.net.minecraft.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's squid model: a 12x16x12 body and a ring of eight 2x18x2 tentacles. */
class SquidShape1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void box(ModelRenderer part, float x1, float y1, float z1, float x2, float y2, float z2) {
        assertEquals(1, part.cubeList.size());
        ModelBox box = part.cubeList.get(0);
        assertEquals(x1, box.posX1);
        assertEquals(y1, box.posY1);
        assertEquals(z1, box.posZ1);
        assertEquals(x2, box.posX2);
        assertEquals(y2, box.posY2);
        assertEquals(z2, box.posZ2);
    }

    @Test
    void theBodyAndItsPivot() {
        ModelSquid squid = new ModelSquid();
        box(squid.squidBody, -6, -8, -6, 6, 8, 6);
        assertEquals(8.0F, squid.squidBody.rotationPointY);
    }

    @Test
    void theTentaclesStandInARing() {
        ModelSquid squid = new ModelSquid();
        assertEquals(8, squid.squidTentacles.length);
        for (int i = 0; i < 8; i++) {
            ModelRenderer tentacle = squid.squidTentacles[i];
            box(tentacle, -1, 0, -1, 1, 18, 1);
            double angle = i * Math.PI * 2.0D / 8.0D;
            assertEquals((float) Math.cos(angle) * 5.0F, tentacle.rotationPointX, 1.0e-5F);
            assertEquals(15.0F, tentacle.rotationPointY);
            assertEquals((float) Math.sin(angle) * 5.0F, tentacle.rotationPointZ, 1.0e-5F);
            assertEquals((float) (i * Math.PI * -2.0D / 8.0D + Math.PI / 2.0D), tentacle.rotateAngleY, 1.0e-5F);
        }
    }

    /** 1.12: every tentacle's x angle is the third argument, the tentacle angle. */
    @Test
    void everyTentacleSwaysByTheThirdArgument() {
        ModelSquid squid = new ModelSquid();
        squid.setRotationAngles(1.0F, 2.0F, 0.75F, 4.0F, 5.0F, 6.0F, null);
        for (ModelRenderer tentacle : squid.squidTentacles) assertEquals(0.75F, tentacle.rotateAngleX);
    }
}
