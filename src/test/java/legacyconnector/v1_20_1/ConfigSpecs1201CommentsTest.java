package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.OneCall1201;

/** The comments of a mod's config file as Forge 36, 40, 43 and 47 wrote them: a range is named without a leading blank, the default is not. */
class ConfigSpecs1201CommentsTest {
    private static final String BUILDER = "net/neoforged/neoforge/common/ModConfigSpec$Builder";

    private static CommentedConfig written(ModConfigSpec spec) {
        CommentedConfig file = CommentedConfig.inMemory();
        spec.correct(file);
        return file;
    }

    private static ModConfigSpec.Builder values() {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("How many").defineInRange("count", 7, 1, 20);
        b.defineInRange("plain", 0.5, 0, 1);
        b.push("inner").comment("Two", "lines").defineInRange("most", 3L, 0L, 9L);
        b.pop().comment("No range").define("name", "a");
        return b;
    }

    private static void forges(CommentedConfig file) {
        assertEquals("How many\nRange: 1 ~ 20", file.getComment("count"));
        assertEquals("Range: 0.0 ~ 1.0", file.getComment("plain"));
        assertEquals("Two\nlines\nRange: 0 ~ 9", file.getComment("inner.most"));
        assertEquals("No range", file.getComment("name"));
        assertEquals(7, file.getInt("count"));
    }

    @Test
    void aBuiltSpec() {
        for (String version : new String[] {"1.16.5", "1.18.2", "1.19.2", "1.20.1"}) {
            forges(written((ModConfigSpec) OneCall1201.forge(version, BUILDER, "build", "()Lnet/neoforged/neoforge/common/ModConfigSpec;", values())));
        }
    }

    @Test
    void aConfiguredSpec() {
        java.util.function.Function<ModConfigSpec.Builder, String> own = b -> "made";
        var pair = (org.apache.commons.lang3.tuple.Pair<?, ?>) OneCall1201.forge("1.16.5", BUILDER, "configure",
                "(Ljava/util/function/Function;)Lorg/apache/commons/lang3/tuple/Pair;", values(), own);
        assertEquals("made", pair.getLeft());
        forges(written((ModConfigSpec) pair.getRight()));
    }

    @Test
    void anotherCommentStays() {
        assertEquals("Range: 1 ~ 2", ConfigSpecs1201.forgeRangeComment("Range: 1 ~ 2", "1", "1 ~ 2"));
        assertEquals("a\nRange: 1 ~ 2", ConfigSpecs1201.forgeRangeComment("a\n Default: 1\n Range: 1 ~ 2", "1", "1 ~ 2"));
    }
}
