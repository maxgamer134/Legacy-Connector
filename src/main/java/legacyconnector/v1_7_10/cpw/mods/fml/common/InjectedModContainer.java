package legacyconnector.v1_7_10.cpw.mods.fml.common;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion;

/** A coremod's mod container as FML listed it: the container the coremod made, and the jar it came from. */
public class InjectedModContainer implements ModContainer {
    private File source;
    public final ModContainer wrappedContainer;

    public InjectedModContainer(ModContainer mc, File source) {
        this.source = source != null ? source : new File("minecraft.jar");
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
    public Set<ArtifactVersion> getRequirements() {
        return wrappedContainer.getRequirements();
    }

    @Override
    public List<ArtifactVersion> getDependencies() {
        return wrappedContainer.getDependencies();
    }

    @Override
    public List<ArtifactVersion> getDependants() {
        return wrappedContainer.getDependants();
    }

    @Override
    public String getSortingRules() {
        return wrappedContainer.getSortingRules();
    }

    @Override
    public boolean registerBus(com.google.common.eventbus.EventBus bus, LoadController controller) {
        return wrappedContainer.registerBus(bus, controller);
    }

    @Override
    public boolean matches(Object mod) {
        return wrappedContainer.matches(mod);
    }

    @Override
    public Object getMod() {
        return wrappedContainer.getMod();
    }

    @Override
    public ArtifactVersion getProcessedVersion() {
        return wrappedContainer.getProcessedVersion();
    }

    @Override
    public boolean isImmutable() {
        return true;
    }

    @Override
    public String getDisplayVersion() {
        return wrappedContainer.getDisplayVersion();
    }

    /** The wrapped container when it keeps data of its own in {@code level.dat}, else null. */
    public WorldAccessContainer getWrappedWorldAccessContainer() {
        return wrappedContainer instanceof WorldAccessContainer access ? access : null;
    }

    @Override
    public String toString() {
        return "Wrapped{" + wrappedContainer + "}";
    }

    @Override
    public Map<String, String> getCustomModProperties() {
        return wrappedContainer.getCustomModProperties();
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
    public String getGuiClassName() {
        return wrappedContainer.getGuiClassName();
    }

    @Override
    public List<String> getOwnedPackages() {
        return wrappedContainer.getOwnedPackages();
    }

    @Override
    public boolean shouldLoadInEnvironment() {
        return wrappedContainer.shouldLoadInEnvironment();
    }

    @Override
    public legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.VersionRange acceptableMinecraftVersionRange() {
        return wrappedContainer.acceptableMinecraftVersionRange();
    }

    @Override
    public java.security.cert.Certificate getSigningCertificate() {
        return wrappedContainer.getSigningCertificate();
    }

    @Override
    public void setEnabledState(boolean enabled) {
        wrappedContainer.setEnabledState(enabled);
    }

    @Override
    public void bindMetadata(MetadataCollection mc) {
        wrappedContainer.bindMetadata(mc);
    }
}
