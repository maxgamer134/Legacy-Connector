package legacyconnector.v1_12_2.net.minecraftforge.fml.common.versioning;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;

/**
 * FML's parser of a {@code @Mod(dependencies = "required-after:x@[1.0,);before:y")} string. A mod that has addons (Animania) parses their
 * dependency strings itself.
 */
public class DependencyParser {
    private final String modId;
    private final Side side;

    public DependencyParser(String modId, Side side) {
        this.modId = modId;
        this.side = side;
    }

    public DependencyInfo parseDependencies(String dependencyString) {
        return mcc$parse(dependencyString, (entry, e) -> {
            throw e;
        });
    }

    /** As {@link #parseDependencies}, but an entry with a version text FML refuses is told to {@code refused} and left out. */
    public DependencyInfo mcc$parse(String dependencyString, java.util.function.BiConsumer<String, RuntimeException> refused) {
        DependencyInfo info = new DependencyInfo();
        if (dependencyString == null || dependencyString.isEmpty()) return info;
        // ';' separates entries; a comma that starts another instruction does too (mods wrote "required-after:a, after:b", which loaded)
        for (String dep : dependencyString.split(";|,(?=\\s*(?:(?:client|server|required|after|before)-?)+\\s*:)")) {
            String[] parts = dep.trim().split(":", 2);
            if (parts.length != 2 || parts[1].isEmpty()) continue;
            String target = parts[1].trim();
            boolean all = target.startsWith("*");
            if (all && target.length() > 1) continue;
            // the words of an instruction come in any order ("after-required", "required-after-client"); FML refused the mod over one it did not
            // know and over a combination without sense, here that entry is left out
            boolean required = false;
            Side only = null;
            String order = null;
            boolean valid = true;
            for (String word : parts[0].split("-")) {
                word = word.trim();
                switch (word) {
                    case "" -> {
                    }
                    case "client", "server" -> {
                        valid &= only == null;
                        only = word.equals("client") ? Side.CLIENT : Side.SERVER;
                    }
                    case "required" -> {
                        valid &= !required && !all;
                        required = true;
                    }
                    case "before", "after" -> {
                        valid &= order == null;
                        order = word;
                    }
                    default -> valid = false;
                }
            }
            if (!valid || !required && order == null || only != null && only != side) continue;
            ArtifactVersion ref;
            try {
                ref = VersionParser.parseVersionReference(target);
            } catch (RuntimeException e) {
                refused.accept(dep.trim(), e);
                continue;
            }
            if (required) info.requirements.add(ref);
            if ("before".equals(order)) info.dependants.add(ref);
            else if ("after".equals(order)) info.dependencies.add(ref);
        }
        return info;
    }

    public static class DependencyInfo {
        public Set<ArtifactVersion> requirements = new LinkedHashSet<>();
        public List<ArtifactVersion> dependencies = new ArrayList<>();
        public List<ArtifactVersion> dependants = new ArrayList<>();
    }
}
