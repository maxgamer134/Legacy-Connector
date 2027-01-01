package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.level.BaseSpawner;

/**
 * Which spawner pre-checks apply to an entity type. 1.21.1's {@code BaseSpawner.serverTick} rejects a candidate position before the mob exists
 * when the type's box collides ({@code noCollision}) or its registered spawn placement says no; the spawners of 1.4.7 to 1.12.2 made the mob,
 * put it at the candidate position and asked only the mob's own rule ({@code getCanSpawnHere}, which a mod's mob may override to allow a spot
 * inside blocks: OreSpawn's worms next to their buried spawners). For a hosted legacy entity type the layer's mob host asks that rule after the
 * creation ({@code checkSpawnRules}), so the pre-checks are skipped; vanilla and modern mods' types keep the game's rules.
 *
 * <p>Forge 1.12.2 asked the mods about every mob a spawner had made ({@code CheckSpawn}), before the mob's own rule: one could allow a pig on bare stone. So while
 * such a mod listens, a refused place still gets its mob, and only the old mods are asked about it ({@link Question}): without a yes it is not spawned.
 */
public final class SpawnerRules {
    private SpawnerRules() {}

    /** Replaceable in tests. */
    static Predicate<EntityType<?>> hosted = SpawnerRules::hostedLegacy;

    private static boolean hostedLegacy(EntityType<?> type) {
        try {
            if (org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.info(type) != null) return true;
        } catch (LinkageError | RuntimeException ignored) {
            // the 1.7.10 host is not usable: not hosted by it
        }
        try {
            return org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.info(type) != null;
        } catch (LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    /** Whether the game's pre-creation checks (box collision, spawn placement predicate) apply to a spawner spawning this type. */
    public static boolean preChecksApply(EntityType<?> type) {
        return type == null || !hosted.test(type);
    }

    /** The mods of a version whose spawners asked about every mob. */
    public interface Question {
        boolean listens();

        /** Whether a mod allows a mob the game's own rules refuse. */
        boolean allows(Mob mob, ServerLevel level, BaseSpawner spawner);
    }

    /** Forge 1.7.10's spawners asked nobody, so there is one version at most. */
    private static volatile Question question;

    public static void ask(Question asked) {
        question = asked;
    }

    /** Whether a place the game refuses is asked about: for mobs alone, the event is about them. */
    public static boolean asked(EntityType<?> type) {
        Question q = question;
        return q != null && q.listens() && type != EntityType.ARMOR_STAND && type != EntityType.PLAYER && DefaultAttributes.hasSupplier(type);
    }

    public static boolean allowed(Mob mob, ServerLevel level, BaseSpawner spawner) {
        Question q = question;
        return q != null && q.allows(mob, level, spawner);
    }
}
