package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HeadPlaces1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookedPlace;

/**
 * Every place at the head of a method that answers true or false, with every way a coremod uses its hook's answer there: the place does what the patched method
 * did. {@code returned} is what that method returned, null when it went on.
 */
class HeadHookTable1122Test {
    public static class Hooks {
        static boolean says;
        public static final Hooks HANDLER = new Hooks();

        public static boolean says() {
            return says;
        }

        public static Hooks get() {
            return HANDLER;
        }

        public boolean handlerSays() {
            return says;
        }
    }

    private static final String OWNER = Hooks.class.getName().replace('.', '/');
    private static final String GETTER = "instance:" + OWNER + ".get()L" + OWNER + ";", FIELD = "instance:" + OWNER + ".HANDLER:L" + OWNER + ";";

    /** What the method returned on true and on false. */
    private static final Map<String, Boolean[]> USES = new TreeMap<>(Map.of("answers:itself", new Boolean[] {true, false}, "answers:true:0", new Boolean[] {false, null},
            "answers:true:1", new Boolean[] {true, null}, "answers:false:0", new Boolean[] {null, false}, "answers:false:1", new Boolean[] {null, true},
            "answers:true:0,false:1", new Boolean[] {false, true}));

    enum Place {
        NAME_SHOWN(CoremodSites1122.NAME_SHOWN, null, false, (returned, wrong) -> same(returned, CoremodSites1122.nameShown((Object) null), wrong)),
        TARGET_HIDDEN(CoremodSites1122.TARGET_HIDDEN, false, null, (returned, wrong) -> same(returned, CoremodSites1122.targetSuits((Object) null, null), wrong)),
        MAY_PLACE(CoremodSitesMore1122.MAY_PLACE, null, false, (returned, wrong) -> same(returned, CoremodSitesMore1122.mayPlace((Object) null, null, null), wrong)),
        ADVANCEMENT_DONE(CoremodSitesGame1122b.ADVANCEMENT_DONE, true, false,
                (returned, wrong) -> same(returned, CoremodSitesGame1122b.advancementDone(new net.minecraft.advancements.AdvancementProgress()), wrong)),
        FURNACE_INPUT(CoremodSites1122.FURNACE_INPUT, null, false, (returned, wrong) -> {
            for (boolean game : new boolean[] {true, false}) {
                same(returned == null ? game : returned, CoremodSites1122.furnaceInput((legacyconnector.v1_12_2.net.minecraft.item.ItemStack) null, game), wrong);
            }
        }),
        BLOCK_DESTRUCTION(CoremodSites.Client.BLOCK_DESTRUCTION, false, null, (returned, wrong) -> same(returned, CoremodSites.Client.blockDestruction(), wrong)),
        IN_BED(CoremodSites.IN_BED, true, null, (returned, wrong) -> {
            same(Boolean.TRUE.equals(returned) ? true : null, HeadPlaces1710.staysAsleep(BedSleepingProblem.NOT_POSSIBLE_HERE, false), wrong);
            same(Boolean.FALSE.equals(returned) ? false : null, HeadPlaces1710.staysAsleep(null, true), wrong);
            same(null, HeadPlaces1710.staysAsleep(BedSleepingProblem.NOT_POSSIBLE_NOW, false), wrong); // the daylight wakes all the same
        }),
        AGGRO(CoremodSitesWorld.AGGRO, null, false, (returned, wrong) -> same(returned == null, HeadPlaces1710.turnsOn(), wrong));

        final CoremodSites.Site site;
        /** What the place takes the method to return on true and false of a hook whose use the loader did not read. */
        final Boolean[] unread;
        final BiConsumer<Boolean, List<String>> check;

        Place(CoremodSites.Site site, Boolean onTrue, Boolean onFalse, BiConsumer<Boolean, List<String>> check) {
            this.site = site;
            this.unread = new Boolean[] {onTrue, onFalse};
            this.check = check;
        }
    }

    private static void same(Boolean expected, Boolean actual, List<String> wrong) {
        if (!java.util.Objects.equals(expected, actual)) wrong.add(expected + " expected, but " + actual);
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.entities();
    }

    private static void row(Place place, String name, String op, Boolean[] returned, List<String> out) throws Exception {
        HookedPlace.with("1.12.2", place.site, Hooks.class, name, "()Z", op, () -> {
            for (boolean says : new boolean[] {true, false}) {
                Hooks.says = says;
                List<String> wrong = new ArrayList<>();
                place.check.accept(returned[says ? 0 : 1], wrong);
                for (String w : wrong) out.add(op.replace(OWNER, "Hooks") + " says " + says + ": " + w);
            }
        });
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void aStaticHook(Place place) throws Exception {
        List<String> wrong = new ArrayList<>();
        for (var use : USES.entrySet()) row(place, "says", use.getKey(), use.getValue(), wrong);
        row(place, "says", "", place.unread, wrong);
        assertEquals("", String.join("\n", wrong));
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void aMethodOfTheModsOwnObject(Place place) throws Exception {
        List<String> wrong = new ArrayList<>();
        for (String object : List.of(GETTER, FIELD)) {
            for (var use : USES.entrySet()) row(place, "handlerSays", object + " " + use.getKey(), use.getValue(), wrong);
            row(place, "handlerSays", object, place.unread, wrong);
        }
        assertEquals("", String.join("\n", wrong));
    }
}
