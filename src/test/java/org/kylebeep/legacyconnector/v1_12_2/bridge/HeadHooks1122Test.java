package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/** A hook at the head of a method that answers true or false: its answer is a condition ({@code if (Hooks.disabled(this)) return false;}), not the method's. */
class HeadHooks1122Test {
    private static boolean says;
    private static int asked;

    public static class Hooks {
        public static boolean condition(MobSpawnerBaseLogic logic) {
            asked++;
            return says;
        }

        public static boolean changes(boolean answer, MobSpawnerBaseLogic logic) {
            asked++;
            return !answer;
        }

        public static boolean hurt(EntityItem item, DamageSource source, float amount) {
            asked++;
            return says;
        }
    }

    private static final String LOGIC = "Lnet/minecraft/tileentity/MobSpawnerBaseLogic;";
    private static MobSpawnerBaseLogic logic;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.entities();
        logic = new Spawner();
    }

    private static final class Spawner extends MobSpawnerBaseLogic {
        @Override
        public void broadcastEvent(int id) {}

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.World getSpawnerWorld() {
            return null;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getSpawnerPosition() {
            return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN;
        }
    }

    private static void atTheHead(String op, HookedPlace.Body body) throws Exception {
        asked = 0;
        HookedPlace.with("1.12.2", CoremodSitesMore1122.SPAWNER_ASKED, Hooks.class, "condition", "(" + LOGIC + ")Z", op, body);
    }

    @Test
    void aSpawnerThatIsNotDisabledGoesOnAsTheGameDecides() throws Exception {
        atTheHead("answers:true:0", () -> {
            says = false;
            assertTrue(CoremodSitesMore1122.spawnerActive(logic, true), "a player is near");
            assertFalse(CoremodSitesMore1122.spawnerActive(logic, false), "nobody is near");
            assertEquals(2, asked);
        });
    }

    @Test
    void aDisabledSpawnerStops() throws Exception {
        atTheHead("answers:true:0", () -> {
            says = true;
            assertFalse(CoremodSitesMore1122.spawnerActive(logic, true));
            assertFalse(CoremodSitesMore1122.spawnerActive(logic, false));
        });
    }

    @Test
    void aHookMayAlsoKeepOneRunningOrAnswerItself() throws Exception {
        atTheHead("answers:true:1", () -> {
            says = true;
            assertTrue(CoremodSitesMore1122.spawnerActive(logic, false), "runs without a player");
            says = false;
            assertFalse(CoremodSitesMore1122.spawnerActive(logic, false));
        });
        atTheHead("answers:itself", () -> {
            says = true;
            assertTrue(CoremodSitesMore1122.spawnerActive(logic, false));
            says = false;
            assertFalse(CoremodSitesMore1122.spawnerActive(logic, true));
        });
    }

    @Test
    void aHookAtTheEndChangesTheAnswer() throws Exception {
        asked = 0;
        HookedPlace.with("1.12.2", CoremodSitesMore1122.SPAWNER_ACTIVE, Hooks.class, "changes", "(Z" + LOGIC + ")Z", "", () -> {
            assertFalse(CoremodSitesMore1122.spawnerActive(logic, true));
            assertTrue(CoremodSitesMore1122.spawnerActive(logic, false));
            assertEquals(2, asked);
            atTheHead("answers:true:0", () -> {
                says = true;
                assertFalse(CoremodSitesMore1122.spawnerActive(logic, false), "the method returned before its end");
                assertEquals(1, asked);
                says = false;
                assertTrue(CoremodSitesMore1122.spawnerActive(logic, false), "it went on to its end");
            });
        });
    }

    @Test
    void anItemIsHurtUnlessTheHookEndsIt() throws Exception {
        var item = Allocated.of(ItemEntity.class);
        var view = Allocated.of(EntityItem.class);
        Allocated.set(view, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", item);
        var remember = EntityBridge1122.class.getDeclaredMethod("remember", net.minecraft.world.entity.Entity.class, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        remember.setAccessible(true);
        remember.invoke(null, item, view);
        String desc = "(Lnet/minecraft/entity/item/EntityItem;Lnet/minecraft/util/DamageSource;F)Z";
        // if (!mayHurt(this, source, amount)) return false;
        HookedPlace.with("1.12.2", CoremodSitesMore1122.ITEM_ENTITY_HURT, Hooks.class, "hurt", desc, "answers:false:0", () -> {
            says = true;
            assertNull(CoremodSitesMore1122.itemEntityHurt(item, null, 1), "it may be hurt");
            says = false;
            assertEquals(false, CoremodSitesMore1122.itemEntityHurt(item, null, 1));
        });
        // if (protectedItem(this, source, amount)) return false;
        HookedPlace.with("1.12.2", CoremodSitesMore1122.ITEM_ENTITY_HURT, Hooks.class, "hurt", desc, "answers:true:0", () -> {
            says = true;
            assertEquals(false, CoremodSitesMore1122.itemEntityHurt(item, null, 1));
            says = false;
            assertNull(CoremodSitesMore1122.itemEntityHurt(item, null, 1));
        });
        assertNull(CoremodSitesMore1122.itemEntityHurt(item, null, 1), "no hook");
    }
}
