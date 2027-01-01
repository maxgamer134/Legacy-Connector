package legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning;

/** A labelled version (a mod id and its version), or a labelled version range. */
public class DefaultArtifactVersion implements ArtifactVersion {
    private ComparableVersion comparableVersion;
    private String label;
    private boolean unbounded;
    private VersionRange range;

    public DefaultArtifactVersion(String versionNumber) {
        comparableVersion = new ComparableVersion(versionNumber);
        range = VersionRange.createFromVersion(versionNumber, this);
    }

    public DefaultArtifactVersion(String label, VersionRange range) {
        this.label = label;
        this.range = range;
    }

    public DefaultArtifactVersion(String label, String version) {
        this(version);
        this.label = label;
    }

    public DefaultArtifactVersion(String string, boolean unbounded) {
        this.label = string;
        this.unbounded = true;
    }

    /** As FML's: whether this one's range holds the other. The range of a plain version holds nothing, so two of them are never equal: compare them. */
    @Override
    public boolean equals(Object obj) {
        return containsVersion((DefaultArtifactVersion) obj);
    }

    @Override
    public int hashCode() {
        return super.hashCode();
    }

    @Override
    public int compareTo(ArtifactVersion o) {
        return unbounded ? 0 : comparableVersion.compareTo(((DefaultArtifactVersion) o).comparableVersion);
    }

    @Override
    public String getLabel() {
        return label;
    }

    @Override
    public boolean containsVersion(ArtifactVersion source) {
        // ids of 1.12.2 are all lower case and compared as written. Jars of 1.10.2 and older still name "Forge" or "IC2", which have a lower-case id here.
        if (source.getLabel() != null && !source.getLabel().equals(getLabel())
                && !(source.getLabel().equalsIgnoreCase(getLabel()) && org.kylebeep.legacyconnector.core.LegacyMods.hasJarsWithMixedCaseIds())) return false;
        return unbounded || range != null && range.containsVersion(source);
    }

    @Override
    public String getVersionString() {
        return comparableVersion == null ? "unknown" : comparableVersion.toString();
    }

    @Override
    public String getRangeString() {
        return range == null ? "any" : range.toString();
    }

    @Override
    public String toString() {
        return label == null ? getVersionString() : label + (unbounded ? "" : "@" + range);
    }

    public VersionRange getRange() {
        return range;
    }
}
