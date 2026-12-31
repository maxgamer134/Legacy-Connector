package org.kylebeep.legacyconnector.loader;

import java.util.List;

/**
 * Before Minecraft 1.3 client and server were separate games, and a mod came as one build for each with the same mod id and version. Of the jars that hold one mod id,
 * the builds for the other side do not count where one for the running side is there.
 */
final class SideBuilds {
    private SideBuilds() {}

    /** The jars of one mod id without the builds for the other side; all of them when none is for the running side ("CLIENT" or "SERVER"). */
    static List<LegacyJar> forSide(List<LegacyJar> sameId, String side) {
        boolean server = "SERVER".equals(side);
        List<LegacyJar> here = sameId.stream().filter(j -> twoGames(j) && isServerBuild(j) == server).toList();
        if (here.isEmpty()) return sameId;
        // a build for the other side of another game (b1.7.3 beside 1.2.5) stays: the versions are compared elsewhere
        return sameId.stream().filter(j -> !twoGames(j) || isServerBuild(j) == server || here.stream().noneMatch(h -> h.version == j.version)).toList();
    }

    private static boolean twoGames(LegacyJar jar) {
        return jar.version == LegacyVersion.VB1_7_3 || jar.sourceVersion != null && jar.sourceVersion.isPre13();
    }

    private static boolean isServerBuild(LegacyJar jar) {
        return jar.version == LegacyVersion.VB1_7_3 ? BetaJars.side(jar) == org.kylebeep.legacyconnector.loader.mapping.BetaMappings.Side.SERVER : jar.notchSide == 's';
    }
}
