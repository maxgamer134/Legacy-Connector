package legacyconnector.v1_7_10.cpw.mods.fml.common;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ASMDataTable;
import legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ModCandidate;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.ArtifactVersion;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.DefaultArtifactVersion;
import legacyconnector.v1_7_10.cpw.mods.fml.common.versioning.VersionParser;
import org.kylebeep.legacyconnector.core.ForgeContainers;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * Which {@code @API} packages (named "Owner|part") are available. Mods ask before enabling an integration. The shim provides
 * the CoFH energy/block/item APIs itself (RF is backed by NeoForge energy); other APIs are present when the mod that owns
 * them is loaded.
 */
public class ModAPIManager {
    public static final ModAPIManager INSTANCE = new ModAPIManager();

    private static final Set<String> PROVIDED = Set.of("cofhapi", "cofhapi|energy", "cofhapi|block", "cofhapi|item", "cofhapi|core", "cofhapi|transport",
            "cofhapi|tileentity", "cofhapi|inventory", "cofhapi|world", "cofhapi|fluid", "cofhapi|audio", "cofhapi|render", "cofhapi|client");

    private Map<String, APIContainer> apiContainers;

    /** Forge's container of one API: its file is the jar the {@code @API} package was found in. */
    private static class APIContainer extends DummyModContainer {
        private final List<ArtifactVersion> referredMods = new ArrayList<>();
        private final ArtifactVersion ownerMod;
        private final ArtifactVersion ourVersion;
        private final String providedAPI;
        private final File source;
        private final String version;
        private final Set<String> currentReferents = new HashSet<>();
        private final Set<String> packages = new HashSet<>();
        private boolean selfReferenced;

        APIContainer(String providedAPI, String apiVersion, File source, ArtifactVersion ownerMod) {
            super(mcc$metadata(providedAPI, apiVersion, ownerMod));
            this.providedAPI = providedAPI;
            this.version = apiVersion;
            this.ownerMod = ownerMod;
            this.ourVersion = new DefaultArtifactVersion(providedAPI, apiVersion);
            this.source = source;
        }

        private static ModMetadata mcc$metadata(String providedAPI, String apiVersion, ArtifactVersion ownerMod) {
            ModMetadata md = new ModMetadata();
            md.modId = providedAPI;
            md.name = "API: " + providedAPI;
            md.version = apiVersion;
            md.parent = ownerMod.getLabel();
            return md;
        }

        @Override
        public File getSource() {
            return source;
        }

        @Override
        public String getVersion() {
            return version;
        }

        @Override
        public String getName() {
            return "API: " + providedAPI;
        }

        @Override
        public String getModId() {
            return providedAPI;
        }

        @Override
        public List<ArtifactVersion> getDependants() {
            return referredMods;
        }

        @Override
        public List<ArtifactVersion> getDependencies() {
            return selfReferenced ? List.of() : List.of(ownerMod);
        }

        @Override
        public ArtifactVersion getProcessedVersion() {
            return ourVersion;
        }

        @Override
        public String toString() {
            return "APIContainer{" + providedAPI + ":" + version + "}";
        }

        void addAPIReference(String embedded) {
            if (currentReferents.add(embedded)) referredMods.add(VersionParser.parseVersionReference(embedded));
        }
    }

    /** Makes one container per API of the mods' annotations; the first package that names an API gives its version, owner and file. */
    public synchronized void registerDataTableAndParseAPI(ASMDataTable dataTable) {
        Map<String, APIContainer> apis = new LinkedHashMap<>();
        for (ASMDataTable.ASMData data : dataTable.getAll(API.class.getName())) {
            Map<String, Object> info = data.getAnnotationInfo();
            int packageInfo = data.getClassName().indexOf(".package-info");
            if (packageInfo < 0 || !(info.get("provides") instanceof String provided) || !(info.get("owner") instanceof String owner)) continue;
            APIContainer container = apis.computeIfAbsent(provided, k -> new APIContainer(provided, String.valueOf(info.get("apiVersion")),
                    mcc$installed(data.getCandidate(), data.getClassName()), VersionParser.parseVersionReference(owner)));
            container.packages.add(data.getClassName().substring(0, packageInfo));
            for (ModContainer mod : data.getCandidate().getContainedMods()) {
                if (!owner.equals(mod.getModId())) container.addAPIReference(mod.getModId());
            }
        }
        for (APIContainer container : apis.values()) {
            for (String pkg : container.packages) {
                for (ModCandidate candidate : dataTable.getCandidatesFor(pkg)) {
                    List<String> ids = new ArrayList<>();
                    for (ModContainer mod : candidate.getContainedMods()) ids.add(mod.getModId());
                    if (!ids.contains(container.ownerMod.getLabel())) ids.forEach(container::addAPIReference);
                }
            }
            // an API owned by an API: up to the mod above them, which then is no reference of its own
            Set<String> climbed = new HashSet<>();
            for (APIContainer parent = apis.get(container.ownerMod.getLabel()); parent != null && climbed.add(parent.providedAPI); parent = apis.get(parent.ownerMod.getLabel())) {
                if (parent == container) {
                    container.selfReferenced = true;
                    break;
                }
                String above = parent.ownerMod.getLabel();
                container.currentReferents.remove(above);
                container.referredMods.removeIf(v -> v.getLabel().equals(above));
            }
        }
        apiContainers = apis;
    }

    /** The jar the user installed, not the translated copy the scan has read; never a folder (a development build's classes), which Forge's was not either. */
    private static File mcc$installed(ModCandidate candidate, String className) {
        File found = candidate == null ? null : candidate.getModContainer();
        if (found == null) return ForgeContainers.forge();
        for (LegacyModRecord mod : LegacyMods.all()) {
            if (mod.container != null && found.equals(mod.sourceFile().toFile())) return mod.originalFile().toFile();
        }
        // a package several jars have is kept in a file the layer made: the first of the installed jars with it
        String entry = className.replace('.', '/') + ".class";
        for (LegacyModRecord mod : LegacyMods.all()) {
            File jar = mod.container == null ? null : mod.originalFile().toFile();
            if (jar != null && jar.isFile() && mcc$has(jar, entry)) return jar;
        }
        File installed = org.kylebeep.legacyconnector.core.InstalledJars.of(found); // a jar with an API and no mod
        if (installed != null) return installed;
        return found.isFile() ? found : ForgeContainers.forge();
    }

    static boolean mcc$has(File jar, String entry) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar)) {
            return zip.getEntry(entry) != null;
        } catch (java.io.IOException e) {
            return false; // not a jar that can be read
        }
    }

    public boolean hasAPI(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        if (PROVIDED.contains(lower)) return true;
        if (Loader.isModLoaded(name)) return true;
        int bar = name.indexOf('|');
        return bar > 0 && Loader.isModLoaded(name.substring(0, bar));
    }

    /** FML's: adds the containers to the lists the caller sorts the mods by. The layer's own loader sorts without them. */
    public synchronized void injectAPIModContainers(List<ModContainer> mods, Map<String, ModContainer> nameLookup) {
        getAPIList();
        mods.addAll(apiContainers.values());
        nameLookup.putAll(apiContainers);
    }

    /** FML's: takes them out again. */
    public synchronized void cleanupAPIContainers(List<ModContainer> mods) {
        getAPIList();
        mods.removeAll(apiContainers.values());
    }

    /** One container per API package present, as FML listed them. */
    public synchronized Iterable<? extends ModContainer> getAPIList() {
        if (apiContainers == null) registerDataTableAndParseAPI(ASMDataTable.mcc$get());
        return apiContainers.values();
    }
}
