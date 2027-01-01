package legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning;

import org.kylebeep.legacyconnector.core.ForgeMessages;

/** One interval of a version range. */
public class Restriction {
    private final ArtifactVersion lowerBound;
    private final boolean lowerBoundInclusive;
    private final ArtifactVersion upperBound;
    private final boolean upperBoundInclusive;
    public static final Restriction EVERYTHING = new Restriction(null, false, null, false);

    public Restriction(ArtifactVersion lower, boolean lowerInclusive, ArtifactVersion upper, boolean upperInclusive) {
        this.lowerBound = lower;
        this.lowerBoundInclusive = lowerInclusive;
        this.upperBound = upper;
        this.upperBoundInclusive = upperInclusive;
    }

    public ArtifactVersion getLowerBound() {
        return lowerBound;
    }

    public boolean isLowerBoundInclusive() {
        return lowerBoundInclusive;
    }

    public ArtifactVersion getUpperBound() {
        return upperBound;
    }

    public boolean isUpperBoundInclusive() {
        return upperBoundInclusive;
    }

    public boolean containsVersion(ArtifactVersion version) {
        if (lowerBound != null) {
            int c = lowerBound.compareTo(version);
            if (c == 0 && !lowerBoundInclusive || c > 0) return false;
        }
        if (upperBound != null) {
            int c = upperBound.compareTo(version);
            if (c == 0 && !upperBoundInclusive || c < 0) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        int result = 13;
        result = lowerBound == null ? result + 1 : result + lowerBound.hashCode();
        result *= lowerBoundInclusive ? 1 : 2;
        result = upperBound == null ? result - 3 : result - upperBound.hashCode();
        return result * (upperBoundInclusive ? 2 : 3);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Restriction r && lowerBoundInclusive == r.lowerBoundInclusive && upperBoundInclusive == r.upperBoundInclusive
                && (lowerBound == null ? r.lowerBound == null : lowerBound.equals(r.lowerBound))
                && (upperBound == null ? r.upperBound == null : upperBound.equals(r.upperBound));
    }

    @Override
    public String toString() {
        return (lowerBoundInclusive ? "[" : "(") + (lowerBound == null ? "" : lowerBound.toString()) + ","
                + (upperBound == null ? "" : upperBound.toString()) + (upperBoundInclusive ? "]" : ")");
    }

    /** The game's texts for these have the numbered places of today. */
    private static String words(String key, Object... versions) {
        return ForgeMessages.FROM_1_16_5.parseMessage(key, versions);
    }

    /** The range in the words of the player's language. */
    public String toStringFriendly() {
        String key = "fml.messages.version.restriction.";
        if (lowerBound == null && upperBound == null) return words(key + "any");
        if (lowerBound == null) return words(key + (upperBoundInclusive ? "upper.inclusive" : "upper.exclusive"), upperBound);
        if (upperBound == null) return words(key + (lowerBoundInclusive ? "lower.inclusive" : "lower.exclusive"), lowerBound);
        if (lowerBound.getVersionString().equals(upperBound.getVersionString())) return lowerBound.getVersionString();
        String kind = lowerBoundInclusive ? upperBoundInclusive ? "inclusive" : "upperexclusive" : upperBoundInclusive ? "lowerexclusive" : "exclusive";
        return words(key + "bounded." + kind, lowerBound, upperBound);
    }
}
