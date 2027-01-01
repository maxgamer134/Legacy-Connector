package legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning;

import com.google.common.base.Splitter;
import com.google.common.base.Strings;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.LoaderException;

/** Parses dependency strings ("modid@[1.0,)") and checks versions against them. */
public class VersionParser {
    private static final Splitter SEPARATOR = Splitter.on('@').omitEmptyStrings().trimResults();

    public static ArtifactVersion parseVersionReference(String reference) {
        if (Strings.isNullOrEmpty(reference)) throw new RuntimeException(String.format("Empty reference %s", reference));
        List<String> parts = SEPARATOR.splitToList(reference);
        if (parts.size() > 2) throw new RuntimeException(String.format("Invalid versioned reference %s", reference));
        if (parts.size() == 1) return new DefaultArtifactVersion(parts.get(0), true);
        return new DefaultArtifactVersion(parts.get(0), parseRange(parts.get(1)));
    }

    public static boolean satisfies(ArtifactVersion target, ArtifactVersion source) {
        return target.containsVersion(source);
    }

    public static VersionRange parseRange(String range) {
        try {
            return VersionRange.createFromVersionSpec(range);
        } catch (InvalidVersionSpecificationException e) {
            throw new LoaderException("Unable to parse a version range specification successfully " + range, e);
        }
    }
}
