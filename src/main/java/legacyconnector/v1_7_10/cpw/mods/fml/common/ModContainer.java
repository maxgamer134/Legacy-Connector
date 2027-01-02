package legacyconnector.v1_7_10.cpw.mods.fml.common;

import java.io.File;
import java.util.Map;

/** Subset of the legacy ModContainer interface that mods actually call. */
public interface ModContainer {
    /** FML asked each container to register its event handlers on the lifecycle bus; true when it did. */
    default boolean registerBus(com.google.common.eventbus.EventBus bus, LoadController controller) {
        return false;
    }

    /** What FML's containers answer for a mod that wrote no custom properties. */
    Map<String, String> EMPTY_PROPERTIES = com.google.common.collect.ImmutableMap.of();

    String getModId();

    /**
     * The class of the pack serving the mod's assets (constructed with the container); null for the default, the mod's
     * jar. A mod returns its own to serve more (Fisk's Heroes serves its downloaded sounds), see LegacyModPacks.
     */
    default Class<?> getCustomResourcePackClass() {
        return null;
    }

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

    default legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion getProcessedVersion() {
        return new legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.DefaultArtifactVersion(getModId(), getVersion());
    }

    default java.util.Set<legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion> getRequirements() {
        return new java.util.HashSet<>();
    }

    default java.util.List<legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion> getDependencies() {
        return new java.util.ArrayList<>();
    }

    default java.util.List<legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion> getDependants() {
        return new java.util.ArrayList<>();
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

    /** What the mods menu may do with the mod. */
    default Disableable canBeDisabled() {
        return Disableable.NEVER;
    }

    /** FML's answer to whether a mod can be switched off. */
    enum Disableable {
        YES, RESTART, RELOAD, NEVER, DEPENDENCIES
    }

    /** The Minecraft versions the mod says it accepts; a container that says nothing accepts the version FML ran on. */
    default legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.VersionRange acceptableMinecraftVersionRange() {
        return legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.VersionParser.parseRange("[1.7.10]");
    }

    /** The certificate of the signed jar the mod came from; null for an unsigned one and for a container without a mod of its own. */
    default java.security.cert.Certificate getSigningCertificate() {
        return null;
    }

    /** A container that cannot be switched off ignores this. The mods here are all loaded together, so nothing is unloaded by it. */
    default void setEnabledState(boolean enabled) {
    }

    /** FML handed each container its jar's mcmod.info; a container with metadata of its own takes nothing from it. */
    default void bindMetadata(MetadataCollection mc) {
    }

    default boolean shouldLoadInEnvironment() {
        return true;
    }
}
