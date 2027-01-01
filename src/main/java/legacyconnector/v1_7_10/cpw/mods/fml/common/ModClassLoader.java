package legacyconnector.v1_7_10.cpw.mods.fml.common;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

/**
 * FML's class loader of mods. Legacy mods are loaded by the game's class loader here, so this one delegates to it;
 * files added to it (libraries a mod downloads) are searched after the game's classes. FML added every mod's jar to the
 * launch class loader, whose files are the "parent sources" (CodeChickenCore's class discoverer looks through them for
 * NEI's plug-ins): here the hosted mods' jars as the user installed them, then the added files. Minecraft's own is no legacy jar.
 */
public class ModClassLoader extends URLClassLoader {
    private static final List<String> STANDARD_LIBRARIES = List.of("jinput.jar", "lwjgl.jar", "lwjgl_util.jar", "rt.jar");
    private final List<File> mcc$added = new ArrayList<>();

    public ModClassLoader(ClassLoader parent) {
        super(new URL[0], parent);
    }

    public void addFile(File modFile) throws MalformedURLException {
        if (modFile == null) return;
        mcc$added.add(modFile);
        addURL(modFile.toURI().toURL());
    }

    @Override
    public Class<?> loadClass(String name) throws ClassNotFoundException {
        Class<?> loaded = super.loadClass(name);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LoadedClassTransformers.loaded(loaded);
        return loaded;
    }

    public File[] getParentSources() {
        var files = new java.util.LinkedHashSet<File>();
        for (ModContainer mod : Loader.instance().getModList()) {
            if (mod instanceof org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710 hosted) files.add(hosted.getSource());
        }
        files.addAll(mcc$added);
        return files.toArray(new File[0]);
    }

    public List<String> getDefaultLibraries() {
        return STANDARD_LIBRARIES;
    }

    public boolean isDefaultLibrary(File file) {
        return file != null && STANDARD_LIBRARIES.contains(file.getName());
    }

    public void clearNegativeCacheFor(java.util.Set<String> classList) {
    }

    public URL[] getParentURLs() {
        return new URL[0];
    }
}
