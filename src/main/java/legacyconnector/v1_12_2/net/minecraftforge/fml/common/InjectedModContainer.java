package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import java.io.File;
import java.util.Map;

/** A coremod's mod container as FML listed it: the container the coremod made, and the jar it came from. */
public class InjectedModContainer implements ModContainer {
    private final File source;
    public final ModContainer wrappedContainer;

    public InjectedModContainer(ModContainer mc, File source) {
        this.source = source != null ? source : mc.getSource();
        this.wrappedContainer = mc;
    }

    @Override
    public String getModId() {
        return wrappedContainer.getModId();
    }

    @Override
    public String getName() {
        return wrappedContainer.getName();
    }

    @Override
    public String getVersion() {
        return wrappedContainer.getVersion();
    }

    @Override
    public File getSource() {
        return source;
    }

    @Override
    public ModMetadata getMetadata() {
        return wrappedContainer.getMetadata();
    }

    @Override
    public Object getMod() {
        return wrappedContainer.getMod();
    }

    @Override
    public String getDisplayVersion() {
        return wrappedContainer.getDisplayVersion();
    }

    @Override
    public Map<String, String> getCustomModProperties() {
        return wrappedContainer.getCustomModProperties();
    }

    @Override
    public String getGuiClassName() {
        return wrappedContainer.getGuiClassName();
    }

    @Override
    public java.util.List<String> getOwnedPackages() {
        return wrappedContainer.getOwnedPackages();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.VersionRange acceptableMinecraftVersionRange() {
        return wrappedContainer.acceptableMinecraftVersionRange();
    }

    @Override
    public java.security.cert.Certificate getSigningCertificate() {
        return wrappedContainer.getSigningCertificate();
    }

    @Override
    public int getClassVersion() {
        return wrappedContainer.getClassVersion();
    }

    @Override
    public void setClassVersion(int classVersion) {
        wrappedContainer.setClassVersion(classVersion);
    }

    @Override
    public java.util.Set<legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion> getRequirements() {
        return wrappedContainer.getRequirements();
    }

    @Override
    public java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion> getDependencies() {
        return wrappedContainer.getDependencies();
    }

    @Override
    public java.util.List<legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion> getDependants() {
        return wrappedContainer.getDependants();
    }

    @Override
    public String getSortingRules() {
        return wrappedContainer.getSortingRules();
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning.ArtifactVersion getProcessedVersion() {
        return wrappedContainer.getProcessedVersion();
    }

    @Override
    public Map<String, String> getSharedModDescriptor() {
        return wrappedContainer.getSharedModDescriptor();
    }

    @Override
    public Class<?> getCustomResourcePackClass() {
        return wrappedContainer.getCustomResourcePackClass();
    }

    @Override
    public Disableable canBeDisabled() {
        return wrappedContainer.canBeDisabled();
    }

    @Override
    public boolean shouldLoadInEnvironment() {
        return wrappedContainer.shouldLoadInEnvironment();
    }

    @Override
    public boolean matches(Object mod) {
        return wrappedContainer.matches(mod);
    }
}
