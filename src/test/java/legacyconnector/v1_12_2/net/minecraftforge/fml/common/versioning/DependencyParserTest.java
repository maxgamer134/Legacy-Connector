package legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collection;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.Test;

/** Forge 1.12.2's DependencyParser: the words of an instruction in any order, "*" as an entry of its own, entries of the other side passed over. */
class DependencyParserTest {
    private static String parsed(Side side, String text) {
        var info = new DependencyParser("mod", side).parseDependencies(text);
        return labels(info.requirements) + " " + labels(info.dependencies) + " " + labels(info.dependants);
    }

    private static List<String> labels(Collection<ArtifactVersion> versions) {
        return versions.stream().map(ArtifactVersion::getLabel).toList();
    }

    @Test
    void everythingIsAnEntry() {
        assertEquals("[] [*] []", parsed(Side.CLIENT, "after:*"));
        assertEquals("[] [] [*]", parsed(Side.CLIENT, "before:*"));
        assertEquals("[] [] []", parsed(Side.CLIENT, "required-after:*")); // FML refused the mod
    }

    @Test
    void aRequirementNeedsNoOrder() {
        assertEquals("[x] [] []", parsed(Side.CLIENT, "required:x@[1.0,)"));
        assertEquals("[x] [] []", parsed(Side.CLIENT, "required-client:x;required-server:y"));
        assertEquals("[y] [] []", parsed(Side.SERVER, "required-client:x;required-server:y"));
    }

    @Test
    void theWordsComeInAnyOrder() {
        assertEquals("[jei] [jei] []", parsed(Side.SERVER, "after-required:jei"));
        assertEquals("[ctm] [ctm] []", parsed(Side.CLIENT, "required-after-client:ctm"));
        assertEquals("[] [] []", parsed(Side.SERVER, "required-after-client:ctm"));
        assertEquals("[] [a, c] [b]", parsed(Side.CLIENT, "after-client:a, before:b, client-after:c"));
    }

    @Test
    void combinationsWithoutSenseAreLeftOut() {
        assertEquals("[] [ok] []", parsed(Side.CLIENT, "client:x;after-before:x;client-server-after:x;soon:x;after:ok"));
    }
}
