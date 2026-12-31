package legacyconnector.v1_12_2.net.minecraftforge.fml.common.event;

import java.io.File;
import java.util.Set;

/**
 * Posted to a mod whose jar is not signed with the certificate its {@code certificateFingerprint} names, or that names none. The jar is
 * the one the user installed, not its translation, which nobody signed.
 */
public class FMLFingerprintViolationEvent extends FMLEvent {
    private final boolean isDirectory;
    private final Set<String> fingerprints;
    private final File source;
    private final String expectedFingerprint;

    public FMLFingerprintViolationEvent(boolean isDirectory, File source, com.google.common.collect.ImmutableSet<String> fingerprints, String expectedFingerprint) {
        this.isDirectory = isDirectory;
        this.source = source;
        this.fingerprints = fingerprints;
        this.expectedFingerprint = expectedFingerprint;
    }

    public boolean isDirectory() {
        return isDirectory;
    }

    public Set<String> getFingerprints() {
        return fingerprints;
    }

    public File getSource() {
        return source;
    }

    public String getExpectedFingerprint() {
        return expectedFingerprint;
    }
}
