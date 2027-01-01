package legacyconnector.v1_7_10.com.gtnewhorizon.gtnhmixins.builders;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** GTNH Mixins' description of a mod (or class) a mixin set needs or must not run beside. */
public interface ITargetMod {
    TargetModBuilder getBuilder();

    /** Tests of a mod's names and version, for {@link TargetModBuilder#testModAnnotation} and its kin. */
    class Predicates {
        public static Predicate<String> equals(String s) {
            return s::equals;
        }

        public static Predicate<String> contains(String s) {
            return v -> v.contains(s);
        }

        public static Predicate<String> endsWith(String s) {
            return v -> v.endsWith(s);
        }

        public static Predicate<String> startsWith(String s) {
            return v -> v.startsWith(s);
        }

        public static Predicate<String> matches(String regex) {
            return v -> v.matches(regex);
        }

        public static Predicate<String> versionGreater(String than) {
            return v -> new DefaultArtifactVersion(v).compareTo(new DefaultArtifactVersion(than)) > 0;
        }

        public static Predicate<String> versionLower(String than) {
            return v -> new DefaultArtifactVersion(v).compareTo(new DefaultArtifactVersion(than)) < 0;
        }

        /** Every given test holds for its value of the class's {@code @Mod} annotation (a value that is not there is empty). */
        public static Predicate<ClassNode> testModAnnotation(Predicate<String> id, Predicate<String> name, Predicate<String> version) {
            if (id == null && name == null && version == null) throw new IllegalArgumentException("At least one of the Mod Annotation test predicates must be non null");
            return node -> {
                if (node.visibleAnnotations != null) for (AnnotationNode a : node.visibleAnnotations) {
                    if (!a.desc.endsWith("cpw/mods/fml/common/Mod;") || a.values == null) continue;
                    Map<String, String> values = new HashMap<>();
                    for (int i = 0; i + 1 < a.values.size(); i += 2) if (a.values.get(i + 1) instanceof String s) values.put((String) a.values.get(i), s);
                    return (id == null || id.test(values.getOrDefault("modid", ""))) && (name == null || name.test(values.getOrDefault("name", "")))
                            && (version == null || version.test(values.getOrDefault("version", "")));
                }
                return false;
            };
        }
    }
}
