package legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning;

import com.google.common.base.Joiner;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

/**
 * A Maven-syntax version range ("[1.0,2.0)", "[1.0,]", several of them, or "1.5": a recommended version that takes any). The range of a plain version
 * ({@link #createFromVersion}) has no restrictions and so holds no version at all, also not its own.
 */
public class VersionRange {
    private final ArtifactVersion recommendedVersion;
    private final List<Restriction> restrictions;

    private VersionRange(ArtifactVersion recommended, List<Restriction> restrictions) {
        this.recommendedVersion = recommended;
        this.restrictions = restrictions;
    }

    public ArtifactVersion getRecommendedVersion() {
        return recommendedVersion;
    }

    public List<Restriction> getRestrictions() {
        return restrictions;
    }

    public VersionRange cloneOf() {
        return new VersionRange(recommendedVersion, restrictions == null ? null : new ArrayList<>(restrictions));
    }

    public static VersionRange newRange(ArtifactVersion version, List<Restriction> restrictions) {
        return new VersionRange(version, restrictions);
    }

    public static VersionRange createFromVersion(String version) {
        return createFromVersion(version, null);
    }

    public static VersionRange createFromVersion(String version, ArtifactVersion existing) {
        return new VersionRange(existing == null ? new DefaultArtifactVersion(version) : existing, Collections.emptyList());
    }

    public static VersionRange createFromVersionSpec(String spec) throws InvalidVersionSpecificationException {
        if (spec == null) return null;
        List<Restriction> restrictions = new ArrayList<>();
        String process = spec;
        ArtifactVersion recommended = null;
        ArtifactVersion upper = null;
        while (process.startsWith("[") || process.startsWith("(")) {
            int index1 = process.indexOf(")");
            int index2 = process.indexOf("]");
            int index = index2;
            if ((index2 < 0 || index1 < index2) && index1 >= 0) index = index1;
            if (index < 0) throw new InvalidVersionSpecificationException("Unbounded range: " + spec);
            Restriction restriction = parseRestriction(process.substring(0, index + 1));
            if (upper != null && (restriction.getLowerBound() == null || restriction.getLowerBound().compareTo(upper) < 0)) {
                throw new InvalidVersionSpecificationException("Ranges overlap: " + spec);
            }
            restrictions.add(restriction);
            upper = restriction.getUpperBound();
            process = process.substring(index + 1).trim();
            if (process.startsWith(",")) process = process.substring(1).trim();
        }
        if (!process.isEmpty()) {
            if (!restrictions.isEmpty()) throw new InvalidVersionSpecificationException("Only fully-qualified sets allowed in multiple set scenario: " + spec);
            recommended = new DefaultArtifactVersion(process);
            restrictions.add(Restriction.EVERYTHING);
        }
        return new VersionRange(recommended, restrictions);
    }

    private static Restriction parseRestriction(String spec) throws InvalidVersionSpecificationException {
        boolean lowerInclusive = spec.startsWith("[");
        boolean upperInclusive = spec.endsWith("]");
        String inner = spec.substring(1, spec.length() - 1).trim();
        int comma = inner.indexOf(",");
        if (comma < 0) {
            if (!lowerInclusive || !upperInclusive) throw new InvalidVersionSpecificationException("Single version must be surrounded by []: " + spec);
            ArtifactVersion version = new DefaultArtifactVersion(inner);
            return new Restriction(version, true, version, true);
        }
        String lowerText = inner.substring(0, comma).trim();
        String upperText = inner.substring(comma + 1).trim();
        if (lowerText.equals(upperText)) throw new InvalidVersionSpecificationException("Range cannot have identical boundaries: " + spec);
        ArtifactVersion lower = lowerText.isEmpty() ? null : new DefaultArtifactVersion(lowerText);
        ArtifactVersion upper = upperText.isEmpty() ? null : new DefaultArtifactVersion(upperText);
        if (upper != null && lower != null && upper.compareTo(lower) < 0) {
            throw new InvalidVersionSpecificationException("Range defies version ordering: " + spec);
        }
        return new Restriction(lower, lowerInclusive, upper, upperInclusive);
    }

    /** What both ranges hold, with this one's recommended version if it is in there, else the other's. */
    public VersionRange restrict(VersionRange other) {
        List<Restriction> both = restrictions.isEmpty() || other.restrictions.isEmpty() ? Collections.emptyList() : intersection(restrictions, other.restrictions);
        ArtifactVersion version = null;
        if (both.isEmpty()) {
            version = recommendedVersion != null ? recommendedVersion : other.recommendedVersion;
        } else {
            for (Restriction r : both) {
                if (recommendedVersion != null && r.containsVersion(recommendedVersion)) {
                    version = recommendedVersion;
                    break;
                }
                if (version == null && other.recommendedVersion != null && r.containsVersion(other.recommendedVersion)) version = other.recommendedVersion;
            }
        }
        return new VersionRange(version, both);
    }

    private List<Restriction> intersection(List<Restriction> first, List<Restriction> second) {
        List<Restriction> out = new ArrayList<>(first.size() + second.size());
        Iterator<Restriction> i1 = first.iterator();
        Iterator<Restriction> i2 = second.iterator();
        Restriction r1 = i1.next();
        Restriction r2 = i2.next();
        while (true) {
            boolean nextOfFirst;
            if (r1.getLowerBound() != null && r2.getUpperBound() != null && r1.getLowerBound().compareTo(r2.getUpperBound()) > 0) {
                nextOfFirst = false; // the second one ends before the first begins
            } else if (r1.getUpperBound() != null && r2.getLowerBound() != null && r1.getUpperBound().compareTo(r2.getLowerBound()) < 0) {
                nextOfFirst = true;
            } else {
                ArtifactVersion lower;
                boolean lowerInclusive;
                int c = r1.getLowerBound() == null ? -1 : r2.getLowerBound() == null ? 1 : r1.getLowerBound().compareTo(r2.getLowerBound());
                if (c < 0) {
                    lower = r2.getLowerBound();
                    lowerInclusive = r2.isLowerBoundInclusive();
                } else {
                    lower = r1.getLowerBound();
                    lowerInclusive = r1.isLowerBoundInclusive() && (c > 0 || r2.isLowerBoundInclusive());
                }
                ArtifactVersion upper;
                boolean upperInclusive;
                c = r1.getUpperBound() == null ? 1 : r2.getUpperBound() == null ? -1 : r1.getUpperBound().compareTo(r2.getUpperBound());
                if (c > 0) {
                    upper = r2.getUpperBound();
                    upperInclusive = r2.isUpperBoundInclusive();
                } else {
                    upper = r1.getUpperBound();
                    upperInclusive = r1.isUpperBoundInclusive() && (c < 0 || r2.isUpperBoundInclusive());
                }
                if (lower == null || upper == null || lower.compareTo(upper) != 0 || lowerInclusive && upperInclusive) {
                    out.add(new Restriction(lower, lowerInclusive, upper, upperInclusive));
                }
                nextOfFirst = upper != r2.getUpperBound();
            }
            Iterator<Restriction> next = nextOfFirst ? i1 : i2;
            if (!next.hasNext()) return out;
            if (nextOfFirst) r1 = next.next();
            else r2 = next.next();
        }
    }

    @Override
    public String toString() {
        return recommendedVersion != null ? recommendedVersion.getVersionString() : Joiner.on(',').join(restrictions);
    }

    public String toStringFriendly() {
        if (recommendedVersion != null) return recommendedVersion.getVersionString();
        List<String> all = new ArrayList<>(restrictions.size());
        for (Restriction r : restrictions) all.add(r.toStringFriendly());
        return Joiner.on(", ").join(all);
    }
    /** The newest of these versions that is in the range, null when none is. */
    public ArtifactVersion matchVersion(List<ArtifactVersion> versions) {
        ArtifactVersion matched = null;
        for (ArtifactVersion version : versions) {
            if (containsVersion(version) && (matched == null || version.compareTo(matched) > 0)) matched = version;
        }
        return matched;
    }

    public boolean containsVersion(ArtifactVersion version) {
        for (Restriction r : restrictions) if (r.containsVersion(version)) return true;
        return false;
    }

    public boolean hasRestrictions() {
        return !restrictions.isEmpty() && recommendedVersion == null;
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof VersionRange other && Objects.equals(recommendedVersion, other.recommendedVersion)
                && Objects.equals(restrictions, other.restrictions);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * 7 + Objects.hashCode(recommendedVersion)) + Objects.hashCode(restrictions);
    }

    /** Whether it is one restriction without an end, written with a round bracket. */
    public boolean isUnboundedAbove() {
        return restrictions.size() == 1 && restrictions.get(0).getUpperBound() == null && !restrictions.get(0).isUpperBoundInclusive();
    }

    public String getLowerBoundString() {
        return restrictions.size() == 1 ? restrictions.get(0).getLowerBound().getVersionString() : "";
    }
}
