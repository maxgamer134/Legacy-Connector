package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import net.minecraft.world.entity.player.PlayerSkin;
import org.junit.jupiter.api.Test;

class SkinMapView1201Test {
    @Test
    void theRenderersAreFoundByTheOldNamesAndNothingCanBePut() {
        Map<String, Object> view = SkinMapView1201.of(Map.of(PlayerSkin.Model.WIDE, "wide", PlayerSkin.Model.SLIM, "narrow"));
        assertEquals(Map.of("default", "wide", "slim", "narrow"), view);
        assertThrows(UnsupportedOperationException.class, () -> view.put("other", "x"));
        assertNull(SkinMapView1201.of(null));
    }
}
