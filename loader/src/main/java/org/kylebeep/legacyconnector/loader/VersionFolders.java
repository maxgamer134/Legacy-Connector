package org.kylebeep.legacyconnector.loader;

/**
 * The version folders of {@code mods/} that jars are sorted into. A class of its own: {@link LegacyJarInspector} asks for them, and the offline tools that
 * run it (the gap reports) do not have the mod loader's service interfaces that {@link LegacyModLocator} implements.
 */
final class VersionFolders {
    static final java.util.Set<String> ALL = java.util.stream.Stream.concat(org.kylebeep.legacyconnector.loader.transform.NeighbourNames.FOLDERS.stream(), java.util.stream.Stream.of("1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6", "1.2.1", "1.2.2", "1.2.3", "1.2.4", "1.3.1", "1.0", "1.1", "1.2.5", "1.3.2", "1.4.7", "1.5.2", "1.6.4", "1.7.10", "1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.8.9", "1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1", "b1.7.3")).collect(java.util.stream.Collectors.toUnmodifiableSet());

    private VersionFolders() {}
}
