package legacyconnector.v1_7_10.cpw.mods.fml.common;

import java.io.File;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.DefaultArtifactVersion;

/** A mod container without a mod class (coremods register these to appear as mods). */
public class DummyModContainer implements ModContainer {
    private final ModMetadata md;
    private String label;
    /** The coremod's jar (FML's coremod containers reported it; mods map jars to mods with it). */
    public File mcc$source;

    public DummyModContainer(ModMetadata md) {
        this.md = md == null ? new ModMetadata() : md;
    }

    public DummyModContainer() {
        this(new ModMetadata());
    }

    public DummyModContainer(String label) {
        this();
        this.label = label;
    }

    @Override
    public String getModId() {
        return md.modId;
    }

    @Override
    public String getName() {
        return md.name;
    }

    @Override
    public String getVersion() {
        return md.version;
    }

    @Override
    public File getSource() {
        return mcc$source;
    }

    @Override
    public ModMetadata getMetadata() {
        return md;
    }

    @Override
    public Object getMod() {
        return null;
    }

    @Override
    public String getDisplayVersion() {
        return getVersion();
    }

    private ArtifactVersion processedVersion;

    /** Made once, when it is first asked for. */
    @Override
    public ArtifactVersion getProcessedVersion() {
        if (processedVersion == null) processedVersion = new DefaultArtifactVersion(getModId(), getVersion());
        return processedVersion;
    }

    @Override
    public Map<String, String> getCustomModProperties() {
        return EMPTY_PROPERTIES;
    }

    private boolean enabled = true;

    /** Whether this container's mod is switched on (FML's dummy containers could be turned off by their coremod). */
    public void setEnabledState(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String toString() {
        return md.modId + (label == null ? "" : ":" + label);
    }
}
