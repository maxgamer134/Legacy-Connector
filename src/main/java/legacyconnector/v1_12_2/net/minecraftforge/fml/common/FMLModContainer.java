package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import com.google.common.base.Strings;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipFile;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ModCandidate;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.DependencyParser;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.VersionParser;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.VersionRange;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;

/**
 * Forge's container of an {@code @Mod} class; mods cast the active container to it. The layer's own mods have a subclass; mods also make one
 * themselves for a file that is no mod, to hand its assets to the client as a mod's ({@code addModAsResource}). Such a container describes
 * the file; nothing constructs a mod for it, so {@link #getMod} is null.
 */
public class FMLModContainer implements ModContainer {
    private String className;
    private File source;
    private ModCandidate candidate;
    private Map<String, Object> descriptor;
    private ModMetadata modMetadata;
    private String internalVersion;
    private boolean overridesMetadata;
    private String annotationDependencies;
    private VersionRange minecraftAccepted;
    private java.net.URL updateJSONUrl;
    private int classVersion;

    /** For the layer's containers, which answer everything themselves. */
    public FMLModContainer() {
    }

    /**
     * @param modDescriptor the {@code @Mod} annotation's values ({@code modid}, {@code version}, {@code dependencies}, ...)
     */
    public FMLModContainer(String className, ModCandidate container, Map<String, Object> modDescriptor) {
        this.className = className;
        this.source = container.getModContainer();
        this.candidate = container;
        this.descriptor = modDescriptor;
        sanityCheckModId();
    }

    private void sanityCheckModId() {
        String modId = (String) descriptor.get("modid");
        if (Strings.isNullOrEmpty(modId)) {
            modId = (String) descriptor.get("value");
            if (Strings.isNullOrEmpty(modId)) throw new IllegalArgumentException("The modId is null or empty");
            FMLLog.bigWarning("The mod {} has been identified as a probable 1.13 or greater mod. Things will not work well.", modId);
            descriptor.put("acceptedMinecraftVersions", "[1.13,)");
            descriptor.put("modid", modId);
        }
        if (modId.length() > 64) throw new IllegalArgumentException(String.format("The modId %s is longer than the maximum of 64 characters.", modId));
        if (!modId.equals(modId.toLowerCase(Locale.ENGLISH))) throw new IllegalArgumentException(String.format("The modId %s must be all lowercase.", modId));
    }

    @Override
    public String getModId() {
        return (String) descriptor.get("modid");
    }

    @Override
    public String getName() {
        return modMetadata.name;
    }

    @Override
    public String getVersion() {
        return internalVersion;
    }

    @Override
    public File getSource() {
        return source;
    }

    /** Null until {@link #bindMetadata}. */
    @Override
    public ModMetadata getMetadata() {
        return modMetadata;
    }

    @Override
    public Object getMod() {
        return null;
    }

    @Override
    public String getDisplayVersion() {
        return modMetadata.version;
    }

    @Override
    public Map<String, String> getCustomModProperties() {
        return EMPTY_PROPERTIES;
    }

    /** Takes the file's {@code mcmod.info} entry and works out the version and dependencies from it and the descriptor. */
    @Override
    public void bindMetadata(MetadataCollection mc) {
        modMetadata = mc.getMetadataForId(getModId(), descriptor);
        if (descriptor.containsKey("useMetadata")) overridesMetadata = !(Boolean) descriptor.get("useMetadata");
        if (overridesMetadata || !modMetadata.useDependencyInformation) {
            annotationDependencies = (String) descriptor.get("dependencies");
            DependencyParser.DependencyInfo info = new DependencyParser(getModId(), FMLCommonHandler.instance().getSide()).parseDependencies(annotationDependencies);
            ModMetadata.mcc$set$requiredMods(modMetadata, info.requirements);
            modMetadata.dependencies = info.dependencies;
            modMetadata.dependants = info.dependants;
        }
        if (Strings.isNullOrEmpty(modMetadata.name)) {
            FMLLog.log.info("Mod {} is missing the required element 'name'. Substituting {}", getModId(), getModId());
            modMetadata.name = getModId();
        }
        internalVersion = (String) descriptor.get("version");
        if (Strings.isNullOrEmpty(internalVersion)) {
            Properties versions = searchForVersionProperties();
            if (versions != null) internalVersion = versions.getProperty(getModId() + ".version");
        }
        if (Strings.isNullOrEmpty(internalVersion) && !Strings.isNullOrEmpty(modMetadata.version)) {
            FMLLog.log.warn("Mod {} is missing the required element 'version' and a version.properties file could not be found. Falling back to metadata version {}",
                    getModId(), modMetadata.version);
            internalVersion = modMetadata.version;
        }
        if (Strings.isNullOrEmpty(internalVersion)) {
            FMLLog.log.warn("Mod {} is missing the required element 'version' and no fallback can be found. Substituting '1.0'.", getModId());
            modMetadata.version = internalVersion = "1.0";
        }
        String accepted = (String) descriptor.get("acceptedMinecraftVersions");
        if ("[1.12]".equals(accepted) || "[1.12.1]".equals(accepted) || "[1.12,1.12.1]".equals(accepted)) accepted = "[1.12,1.12.2]";
        minecraftAccepted = VersionParser.parseRange(Strings.isNullOrEmpty(accepted) ? "[1.12,1.12.2]" : accepted);
        String updates = (String) descriptor.get("updateJSON");
        if (!Strings.isNullOrEmpty(updates)) {
            try {
                updateJSONUrl = java.net.URI.create(updates).toURL();
            } catch (java.net.MalformedURLException | IllegalArgumentException e) {
                FMLLog.log.debug("Specified json URL for mod '{}' is invalid: {}", getModId(), updates);
            }
        }
    }

    /** The {@code version.properties} at the root of the mod's file, null when it has none. */
    public Properties searchForVersionProperties() {
        try {
            if (getSource().isFile()) {
                try (ZipFile zip = new ZipFile(getSource())) {
                    var entry = zip.getEntry("version.properties");
                    if (entry == null) return null;
                    try (InputStream in = zip.getInputStream(entry)) {
                        return load(in);
                    }
                }
            }
            File file = new File(getSource(), "version.properties");
            if (!getSource().isDirectory() || !file.isFile()) return null;
            try (InputStream in = new FileInputStream(file)) {
                return load(in);
            }
        } catch (IOException e) {
            FMLLog.log.trace("Failed to find a usable version.properties file for mod {}", getModId());
            return null;
        }
    }

    private static Properties load(InputStream in) throws IOException {
        Properties out = new Properties();
        out.load(in);
        return out;
    }

    // The layer's own containers have no descriptor: for them these keep the interface's answers.

    @Override
    public Set<ArtifactVersion> getRequirements() {
        return modMetadata == null ? ModContainer.super.getRequirements() : ModMetadata.mcc$get$requiredMods(modMetadata);
    }

    @Override
    public List<ArtifactVersion> getDependencies() {
        return modMetadata == null ? ModContainer.super.getDependencies() : modMetadata.dependencies;
    }

    @Override
    public List<ArtifactVersion> getDependants() {
        return modMetadata == null ? ModContainer.super.getDependants() : modMetadata.dependants;
    }

    @Override
    public String getSortingRules() {
        return Strings.nullToEmpty(annotationDependencies);
    }

    @Override
    public Map<String, String> getSharedModDescriptor() {
        Map<String, String> out = new java.util.HashMap<>();
        out.put("modsystem", "FML");
        out.put("id", getModId());
        out.put("version", getDisplayVersion());
        out.put("name", getName());
        ModMetadata metadata = getMetadata();
        out.put("url", metadata == null ? "" : metadata.url);
        out.put("authors", metadata == null ? "" : metadata.getAuthorList());
        out.put("description", metadata == null ? "" : metadata.description);
        return out;
    }

    /** The Minecraft versions the descriptor accepts. */
    public VersionRange acceptableMinecraftVersionRange() {
        return minecraftAccepted == null ? ModContainer.super.acceptableMinecraftVersionRange() : minecraftAccepted;
    }

    @Override
    public java.security.cert.Certificate getSigningCertificate() {
        return org.kylebeep.legacyconnector.core.JarCertificates.first(getSource());
    }

    @Override
    public String getGuiClassName() {
        return descriptor == null ? ModContainer.super.getGuiClassName() : (String) descriptor.get("guiFactory");
    }

    @Override
    public List<String> getOwnedPackages() {
        return candidate == null ? ModContainer.super.getOwnedPackages() : candidate.getContainedPackages();
    }

    @Override
    public boolean shouldLoadInEnvironment() {
        if (descriptor == null) return ModContainer.super.shouldLoadInEnvironment();
        boolean client = Boolean.TRUE.equals(descriptor.get("clientSideOnly")), server = Boolean.TRUE.equals(descriptor.get("serverSideOnly"));
        if (client && server) throw new RuntimeException("Mod annotation claims to be both client and server side only!");
        Side side = FMLCommonHandler.instance().getSide();
        return !(client && side != Side.CLIENT || server && side != Side.SERVER);
    }

    @Override
    public java.net.URL getUpdateUrl() {
        return updateJSONUrl;
    }

    public void setClassVersion(int classVersion) {
        this.classVersion = classVersion;
    }

    public int getClassVersion() {
        if (classVersion == 0 && getMod() != null) classVersion = mcc$classVersion(getMod().getClass());
        return classVersion;
    }

    /** The major version in the class's own file; 0 when it cannot be read. */
    private static int mcc$classVersion(Class<?> type) {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            byte[] head = in == null ? new byte[0] : in.readNBytes(8);
            return head.length < 8 ? 0 : (head[6] & 0xFF) << 8 | head[7] & 0xFF;
        } catch (IOException e) {
            return 0;
        }
    }

    @Override
    public String toString() {
        return "FMLMod:" + getModId() + "{" + getVersion() + "}";
    }

    /** Mods (Pulsar) register their own listeners on a container's lifecycle bus. */
    private final com.google.common.eventbus.EventBus eventBus = new com.google.common.eventbus.EventBus();

    public com.google.common.eventbus.EventBus mcc$bus() {
        return eventBus;
    }

    /** FML's pack over the mod's folder or jar (by name: the classes are the client's). */
    @Override
    public Class<?> getCustomResourcePackClass() {
        if (getSource() == null) return null;
        try {
            String pack = "legacyconnector.v1_12_2.net.minecraftforge.fml.client.FML" + (getSource().isDirectory() ? "Folder" : "File") + "ResourcePack";
            return Class.forName(pack, true, FMLModContainer.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null; // a server has no such classes
        }
    }

    /**
     * FML's table of lifecycle handler methods by event class; mods (InfinityLib) read it by reflection and add their own handlers, which the
     * platform then calls next to the {@code @Mod.EventHandler} methods.
     */
    private final com.google.common.collect.ListMultimap<Class<?>, java.lang.reflect.Method> eventMethods = com.google.common.collect.ArrayListMultimap.create();

    public com.google.common.collect.ListMultimap<Class<?>, java.lang.reflect.Method> mcc$eventMethods() {
        return eventMethods;
    }

    /**
     * Up to 1.12.1: calls the mod's handlers of exactly this lifecycle event, for mods that send one themselves (a missing mapping of a saved
     * blueprint). A failing handler is reported and does not stop the caller.
     */
    public void handleModStateEvent(legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLEvent event) {
        try {
            for (java.lang.reflect.Method m : mcc$handlers()) if (m.getParameterTypes()[0] == event.getClass()) mcc$call(m, event);
            for (java.lang.reflect.Method m : new java.util.ArrayList<>(eventMethods.get(event.getClass()))) mcc$call(m, event);
        } catch (java.lang.reflect.InvocationTargetException e) {
            FMLLog.log(org.apache.logging.log4j.Level.ERROR, e.getCause(), "Caught exception from %s", getModId());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            FMLLog.log(org.apache.logging.log4j.Level.ERROR, e, "Caught exception from %s", getModId());
        }
    }

    private void mcc$call(java.lang.reflect.Method m, Object event) throws ReflectiveOperationException {
        m.setAccessible(true);
        m.invoke(java.lang.reflect.Modifier.isStatic(m.getModifiers()) ? null : getMod(), event);
    }

    /** The {@code @Mod.EventHandler} methods of the mod's class, each with one parameter. */
    protected java.util.List<java.lang.reflect.Method> mcc$handlers() {
        return java.util.List.of();
    }
}
