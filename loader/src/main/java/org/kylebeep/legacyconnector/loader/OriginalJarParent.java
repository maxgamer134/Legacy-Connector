package org.kylebeep.legacyconnector.loader;

import cpw.mods.jarhandling.SecureJar;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.neoforged.fml.loading.moddiscovery.ModFile;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/**
 * The installed jar as the parent of a mod that is read from two files ({@link OverlayJars#contents}). {@code IModFile.getFilePath()} names only the translated
 * one; a mod that lists a file's archive itself instead of asking its filesystem would miss everything the installed jar serves (textures, sounds). A file with
 * a parent is not an archive of its own, as with a jar inside a jar. The game names the parent in messages, so they show the player's file too.
 * Everything but the path is answered by the mod file itself.
 */
record OriginalJarParent(IModFile file, Path original, ModFileDiscoveryAttributes attributes) implements IModFile {
    /** Names {@code original} as the parent of {@code file}. */
    static void name(IModFile file, Path original) {
        ModFileDiscoveryAttributes own = file.getDiscoveryAttributes();
        if (file instanceof ModFile mod && own.parent() == null) mod.setDiscoveryAttributes(own.withParent(new OriginalJarParent(file, original, own)));
    }

    @Override public Path getFilePath() { return original; }
    @Override public String getFileName() { return original.getFileName().toString(); }
    @Override public ModFileDiscoveryAttributes getDiscoveryAttributes() { return attributes; }
    @Override public Path findResource(String... path) { return file.findResource(path); }
    @Override public Supplier<Map<String, Object>> getSubstitutionMap() { return file.getSubstitutionMap(); }
    @Override public Type getType() { return file.getType(); }
    @Override public SecureJar getSecureJar() { return file.getSecureJar(); }
    @Override public void setSecurityStatus(SecureJar.Status status) { file.setSecurityStatus(status); }
    @Override public List<IModInfo> getModInfos() { return file.getModInfos(); }
    @Override public ModFileScanData getScanResult() { return file.getScanResult(); }
    @Override public IModFileInfo getModFileInfo() { return file.getModFileInfo(); }
    /** Not the record's own: the file's text names its parent. */
    @Override public String toString() { return original.toString(); }
    @Override public boolean equals(Object other) { return this == other; }
    @Override public int hashCode() { return System.identityHashCode(this); }
}
