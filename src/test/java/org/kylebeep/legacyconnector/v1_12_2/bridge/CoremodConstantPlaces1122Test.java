package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/**
 * A 1.12.2 coremod puts its hook right after a gravity number is loaded ({@code motionY -= Hooks.gravity(0.04, this)}): the hook list keys it by that load
 * ({@code #after:ldc 0.03999999910593033}), and the hook takes the number. Every gravity place asks for that key and offers the number.
 */
class CoremodConstantPlaces1122Test {
    @ParameterizedTest
    @CsvSource({
        "GRAVITY_LIVING, true, EntityLivingBase.func_191986_a(FFF)V#after:ldc 0.08, double",
        "GRAVITY_ITEM, true, entity/item/EntityItem.func_70071_h_()V#after:ldc 0.03999999910593033, double",
        "GRAVITY_FALLING_BLOCK, false, entity/item/EntityFallingBlock.func_70071_h_()V#after:ldc 0.03999999910593033, double",
        "GRAVITY_TNT, false, entity/item/EntityTNTPrimed.func_70071_h_()V#after:ldc 0.03999999910593033, double",
        "GRAVITY_ARROW, false, entity/projectile/EntityArrow.func_70071_h_()V#after:ldc 0.05000000074505806, double",
        "GRAVITY_THROWABLE, false, entity/projectile/EntityThrowable.func_70185_h()F#after:ldc 0.03, float",
    })
    void thePlaceTakesAHookAfterTheNumber(String site, boolean first, String key, String number) throws Exception {
        CoremodSites.Site s = (CoremodSites.Site) (first ? CoremodSites1122.class : CoremodSitesMore1122.class).getField(site).get(null);
        assertTrue(Arrays.stream(CoremodSiteView.keys(s)).anyMatch(k -> k.endsWith(key)), () -> Arrays.toString(CoremodSiteView.keys(s)));
        assertEquals(List.of("Entity", number), Arrays.stream(CoremodSiteView.offered(s)).map(Class::getSimpleName).toList());
    }

    @Test
    void theSpawnerTestIsAPlace() {
        assertTrue(Arrays.asList(CoremodSiteView.keys(CoremodSitesMore1122.SPAWNER_ACTIVE))
                .contains("net/minecraft/tileentity/MobSpawnerBaseLogic.func_98279_f()Z#tail"));
        // the method begins with aload_0, and so does a hook that gets the spawner: that is the key of one at its head
        assertTrue(Arrays.asList(CoremodSiteView.keys(CoremodSitesMore1122.SPAWNER_ASKED))
                .contains("net/minecraft/tileentity/MobSpawnerBaseLogic.func_98279_f()Z#after:aload 0"));
    }

    /** What a place was made with. */
    private static final class CoremodSiteView {
        static String[] keys(CoremodSites.Site s) {
            return (String[]) read(s, String[].class);
        }

        static Class<?>[] offered(CoremodSites.Site s) {
            return (Class<?>[]) read(s, Class[].class);
        }

        private static Object read(CoremodSites.Site s, Class<?> type) {
            try {
                for (Field f : CoremodSites.Site.class.getDeclaredFields()) {
                    if (f.getType() != type) continue;
                    f.setAccessible(true);
                    return f.get(s);
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            throw new AssertionError("no field of " + type);
        }
    }
}
