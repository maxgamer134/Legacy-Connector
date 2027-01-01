package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;
import net.neoforged.neoforgespi.language.IConfigurable;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.apache.maven.artifact.versioning.VersionRange;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** Forge up to 1.16.5 told a mod which language loader a jar names and for which versions ({@code ModFileInfo.getModLoader}); NeoForge dropped both methods. */
class ModFileLoader1201Test {
    private static ModFileInfo file(Map<String, String> toml, IModFileInfo.LanguageSpec... loaders) throws Exception {
        IConfigurable config = new IConfigurable() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<T> getConfigElement(String... key) {
                return Optional.ofNullable((T) toml.get(String.join(".", key)));
            }

            @Override
            public List<? extends IConfigurable> getConfigList(String... key) {
                return List.of();
            }
        };
        ModFileInfo file = Allocated.of(ModFileInfo.class);
        Allocated.set(file, ModFileInfo.class, "config", config);
        Allocated.set(file, ModFileInfo.class, "languageSpecs", List.of(loaders));
        return file;
    }

    @Test
    void theJarsOwnFileIsRead() throws Exception {
        ModFileInfo file = file(Map.of("modLoader", "kotlinforforge", "loaderVersion", "[1.16,)"), new IModFileInfo.LanguageSpec("javafml", VersionRange.createFromVersionSpec("[1,)")));
        assertEquals("kotlinforforge", Early1201.modFileLoader(file));
        assertEquals("[1.16,)", Early1201.modFileLoaderVersion(file).toString());
    }

    @Test
    void withoutTheFileTheLoaderNeoForgeListsAnswers() throws Exception {
        assertEquals("javafml", Early1201.modFileLoader(file(Map.of(), new IModFileInfo.LanguageSpec("javafml", VersionRange.createFromVersionSpec("[1,)")))));
        assertNull(Early1201.modFileLoader(file(Map.of())));
    }

    @Test
    void theCallsOfOldModsLeadHere() throws Exception {
        String rows = Files.readString(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/forge-call-rewrites.tsv"), StandardCharsets.UTF_8);
        assertTrue(rows.contains("net/neoforged/fml/loading/moddiscovery/ModFileInfo.getModLoader()Ljava/lang/String;\tEarly.modFileLoader\n") || rows.contains("ModFileInfo.getModLoader()Ljava/lang/String;\tEarly.modFileLoader\r"));
    }
}
