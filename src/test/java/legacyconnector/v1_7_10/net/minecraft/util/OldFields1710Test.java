package legacyconnector.v1_7_10.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import legacyconnector.v1_7_10.net.minecraft.server.management.PlayerProfileCache;
import org.junit.jupiter.api.Test;

/** Fields of 1.7.10's classes that no method of ours needs, and mods read. */
class OldFields1710Test {
    /** Private in the original: mods read it by reflection, for the face of a side number. */
    @Test
    void theFacesAreListedByTheirSideNumber() throws ReflectiveOperationException {
        var field = EnumFacing.class.getDeclaredField("faceList");
        assertTrue(Modifier.isStatic(field.getModifiers()));
        field.setAccessible(true);
        var faces = (EnumFacing[]) field.get(null);
        assertEquals(6, faces.length);
        for (EnumFacing face : EnumFacing.values()) assertSame(face, faces[face.getIndex()]);
    }

    /** The format of usercache.json's dates. */
    @Test
    void theProfileCacheHasItsDateFormat() throws ReflectiveOperationException {
        var field = PlayerProfileCache.class.getField("dateFormat");
        assertEquals("yyyy-MM-dd HH:mm:ss Z", ((java.text.SimpleDateFormat) field.get(null)).toPattern());
    }
}
