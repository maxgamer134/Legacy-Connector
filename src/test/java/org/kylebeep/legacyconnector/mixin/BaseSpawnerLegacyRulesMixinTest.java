package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BaseSpawner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SpawnerRules;

/** The three questions of a spawner for one candidate, in its order: the box, the place, the event. */
class BaseSpawnerLegacyRulesMixinTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private final List<String> asked = new ArrayList<>();

    private void mods(boolean listen, boolean allow) {
        SpawnerRules.ask(new SpawnerRules.Question() {
            @Override
            public boolean listens() {
                return listen;
            }

            @Override
            public boolean allows(Mob mob, ServerLevel level, BaseSpawner spawner) {
                asked.add("old mods");
                return allow;
            }
        });
    }

    @AfterEach
    void nobody() {
        SpawnerRules.ask(null);
    }

    private static final class Flag implements LocalBooleanRef {
        private boolean value;

        @Override
        public boolean get() {
            return value;
        }

        @Override
        public void set(boolean value) {
            this.value = value;
        }
    }

    private final Flag refused = new Flag();

    private static boolean call(String name, Object... args) throws ReflectiveOperationException {
        for (Method m : BaseSpawnerLegacyRulesMixin.class.getDeclaredMethods()) {
            if (!m.getName().equals("legacyconnector$" + name)) continue;
            m.setAccessible(true);
            return (boolean) m.invoke(new BaseSpawnerLegacyRulesMixin() {}, args);
        }
        throw new NoSuchMethodException(name);
    }

    /** Whether the candidate becomes a mob; the game's own answers are given. */
    private boolean spawns(EntityType<?> type, boolean box, boolean place, boolean event) throws ReflectiveOperationException {
        asked.clear();
        Operation<Boolean> boxes = a -> box, places = a -> place, events = a -> {
            asked.add("everybody");
            return event;
        };
        return call("legacyBoxCheck", null, null, boxes, Optional.of(type), refused) && call("legacyPlacementCheck", type, null, null, null, null, places, refused)
                && call("legacyQuestion", null, null, null, null, null, events, null, refused);
    }

    @Test
    void aRefusedPlaceIsStillAskedAbout() throws ReflectiveOperationException {
        mods(true, true);
        assertEquals(true, spawns(EntityType.PIG, true, false, true));
        assertEquals(List.of("old mods"), asked);
        assertEquals(true, spawns(EntityType.PIG, false, false, true));
        assertEquals(List.of("old mods"), asked);
        // the next candidate stands well: everybody is asked, as without the old mods
        assertEquals(true, spawns(EntityType.PIG, true, true, true));
        assertEquals(List.of("everybody"), asked);
        assertEquals(false, spawns(EntityType.PIG, true, true, false));
    }

    @Test
    void withoutAYesTheRefusalStands() throws ReflectiveOperationException {
        mods(true, false);
        assertEquals(false, spawns(EntityType.PIG, true, false, true));
        assertEquals(List.of("old mods"), asked);
    }

    @Test
    void nothingChangesWhileNobodyListens() throws ReflectiveOperationException {
        mods(false, true);
        assertEquals(false, spawns(EntityType.PIG, true, false, true));
        assertEquals(false, spawns(EntityType.PIG, false, true, true));
        assertEquals(List.of(), asked);
    }

    /** The event is about mobs: an arrow or a stand in the wall is refused as before. */
    @Test
    void whatIsNoMobKeepsTheGamesAnswer() throws ReflectiveOperationException {
        mods(true, true);
        for (var type : List.of(EntityType.ARROW, EntityType.ARMOR_STAND)) assertEquals(false, spawns(type, false, true, true));
        assertEquals(List.of(), asked);
    }
}
