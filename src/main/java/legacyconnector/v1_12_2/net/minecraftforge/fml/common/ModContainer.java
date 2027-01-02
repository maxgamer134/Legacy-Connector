package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import java.io.File;
import java.util.Map;

/** Subset of the legacy ModContainer interface that mods actually call. */
public interface ModContainer {
    /** FML asked each container to register its event handlers on its lifecycle bus; true when it did. */
    default boolean registerBus(com.google.common.eventbus.EventBus bus, LoadController controller) {
        return false;
    }

    /** What FML's containers answer for a mod that wrote no custom properties. */
    Map<String, String> EMPTY_PROPERTIES = com.google.common.collect.ImmutableMap.of();

    String getModId();

    String getName();

    String getVersion();

    File getSource();

    ModMetadata getMetadata();

    Object getMod();

    String getDisplayVersion();

    Map<String, String> getCustomModProperties();

    /** The mod as FML described it to other mod systems; null for a container without a mod. */
    default Map<String, String> getSharedModDescriptor() {
        return null;
    }

    default legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion getProcessedVersion() {
        return new legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.DefaultArtifactVersion(getModId(), getVersion());
    }

    default java.util.Set<legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion> getRequirements() {
        return new java.util.HashSet<>();
    }

    default java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion> getDependencies() {
        return new java.util.ArrayList<>();
    }

    default java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion> getDependants() {
        return new java.util.ArrayList<>();
    }

    /**
     * Enables or disables the mod. The layer loads every mod it discovered together, so a mod cannot be switched off after the fact: this
     * is accepted and ignored (a mod is disabled by removing its jar).
     */
    default void setEnabledState(boolean enabled) {
    }

    default String getSortingRules() {
        return "";
    }

    default boolean matches(Object mod) {
        return mod == getMod();
    }

    default boolean isImmutable() {
        return false;
    }

    default String getGuiClassName() {
        return null;
    }

    default java.util.List<String> getOwnedPackages() {
        return new java.util.ArrayList<>();
    }

    /** FML hands each container the jar's mcmod.info; the containers here already carry their metadata. */
    default void bindMetadata(MetadataCollection mc) {
    }

    /**
     * The resource pack class of the mod's files, made with the container as its only argument; null for a mod without one. FML asked it for every
     * mod; here the game serves the mods' files itself, so only {@code FMLClientHandler.addModAsResource} asks.
     */
    default Class<?> getCustomResourcePackClass() {
        return null;
    }

    /** The Minecraft versions the mod says it accepts; a container that says nothing accepts the version FML ran on. */
    default legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.VersionRange acceptableMinecraftVersionRange() {
        return legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.VersionParser.parseRange("[1.12.2]");
    }

    /** The certificate of the signed jar the mod came from; null for an unsigned one and for a container without a mod of its own. */
    default java.security.cert.Certificate getSigningCertificate() {
        return null;
    }

    /** The class file version of the mod's class, 0 where the container has no class. */
    default int getClassVersion() {
        return 0;
    }

    default void setClassVersion(int classVersion) {
    }

    default boolean shouldLoadInEnvironment() {
        return true;
    }

    /** Whether the mod can be turned off in the mod list: never (mods are not disabled at runtime). */
    default Disableable canBeDisabled() {
        return Disableable.NEVER;
    }

    /** Where the mod's update file is; null without one. */
    default java.net.URL getUpdateUrl() {
        return null;
    }

    enum Disableable {
        YES, RESTART, NEVER, DEPENDENCIES
    }
}
