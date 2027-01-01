package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.VillagerProfession;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The job sites a villager without a job looks for, and {@code PoiType.ALL_JOBS}, which was the same question up to 1.18.2. */
class JobSites1182Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static PoiType type(ResourceKey<PoiType> key) {
        return BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(key);
    }

    private static Set<String> sites(VillagerProfession... professions) {
        Stream<Holder<PoiType>> types = BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders().map(h -> h);
        return JobSites1182.sites(List.of(professions), types).stream().map(Object::toString).collect(Collectors.toSet());
    }

    @Test
    void theSiteOfAProfessionIsNamed() {
        // a bell is no job site of the game's, so this one can only come from the profession
        VillagerProfession ringer = Villagers1182.newProfession("ringer", type(PoiTypes.MEETING), ImmutableSet.of(), ImmutableSet.of(), null);
        assertEquals(Set.of("minecraft:meeting"), sites(ringer));
        assertEquals(Set.of("minecraft:meeting", "minecraft:butcher"), sites(ringer, VillagerProfession.BUTCHER));
    }

    @Test
    void aProfessionWithoutASiteNamesNone() {
        assertEquals(Set.of(), sites(Villagers1182.newProfession("idler", null, ImmutableSet.of(), ImmutableSet.of(), null)));
        assertEquals(Set.of(), sites(VillagerProfession.NITWIT));
    }

    @Test
    void allJobsAreTheSitesOfTheRegisteredProfessions() {
        Predicate<Object> jobs = PoiTypes1182.allJobs();
        assertTrue(jobs.test(type(PoiTypes.BUTCHER)));
        assertTrue(jobs.test(BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolderOrThrow(PoiTypes.LIBRARIAN)));
        assertFalse(jobs.test(type(PoiTypes.HOME)));
        assertFalse(jobs.test(type(PoiTypes.MEETING)));
        assertFalse(jobs.test(null));
    }
}
