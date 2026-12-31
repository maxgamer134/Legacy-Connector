package legacyconnector.v1_7_10.cpw.mods.fml.common.discovery;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.ModList;

/**
 * FML's annotation index over all mods, built from NeoForge's scan data. Legacy annotation names are accepted both
 * as written by the mod ("cpw.mods.fml.common.Mod$Instance") and as relocated into the shim.
 */
public class ASMDataTable {
    private static ASMDataTable instance;
    /** By annotation name, the shim's prefix left off: {@link #getAll} answers both spellings. FML's field of this name. */
    private final com.google.common.collect.SetMultimap<String, ASMData> globalAnnotationData = com.google.common.collect.LinkedHashMultimap.create();
    /** The annotations by the mod file they were found in, built on the first {@link #getAnnotationsFor} after a change (asked once per mod). */
    private Map<File, com.google.common.collect.SetMultimap<String, ASMData>> byFile;

    private synchronized void mcc$add(String annotation, ASMData data) {
        globalAnnotationData.put(mcc$plain(annotation), data);
        byFile = null;
    }
    private final Map<String, Set<ModCandidate>> byPackage = new HashMap<>();

    public static synchronized ASMDataTable mcc$get() {
        if (instance == null) {
            instance = new ASMDataTable(true);
            instance.mcc$ownApis();
        }
        return instance;
    }

    public ASMDataTable() {
    }

    /**
     * The {@code @API} notes of the packages the layer stands in for, as CoFHLib 1.0.13B2 has them on {@code cofh.api}: mods look the version up in FML's
     * list of APIs. A jar that brings such a package tells its own.
     */
    void mcc$ownApis() {
        String api = legacyconnector.v1_7_10.cpw.mods.fml.common.API.class.getName();
        Set<Object> told = new HashSet<>();
        for (ASMData data : getAll(api)) told.add(data.getAnnotationInfo().get("provides"));
        ModCandidate layer = new ModCandidate(null); // no file: Forge's own entries would count as mods that bring it
        for (String part : new String[] {"", "block", "core", "energy", "fluid", "inventory", "item", "tileentity", "transport", "world"}) {
            String provides = part.isEmpty() ? "CoFHAPI" : "CoFHAPI|" + part;
            String name = (part.isEmpty() ? "cofh.api" : "cofh.api." + part) + ".package-info";
            if (told.contains(provides)) continue;
            addASMData(layer, api, name, name, Map.of("apiVersion", "1.7.10R1.0.13B2", "owner", part.isEmpty() ? "CoFHLib" : "CoFHAPI", "provides", provides));
        }
    }

    private ASMDataTable(boolean scan) {
        Map<String, String> names = new HashMap<>(); // every annotation of a class is told with new copies of its names
        for (var scanData : ModList.get().getAllScanData()) {
            File file = null;
            try {
                if (!scanData.getIModInfoData().isEmpty()) file = scanData.getIModInfoData().get(0).getFile().getFilePath().toFile();
            } catch (RuntimeException ignored) {
                // file system without java.io.File paths
            }
            ModCandidate candidate = new ModCandidate(file);
            candidate.mcc$scanned(() -> scanData.getClasses().stream().map(c -> c.clazz().getInternalName()).filter(ASMDataTable::discovered));
            for (String pkg : candidate.getContainedPackages()) byPackage.computeIfAbsent(pkg, k -> new LinkedHashSet<>()).add(candidate);
            for (var a : scanData.getAnnotations()) {
                if (!discovered(a.clazz().getInternalName())) continue;
                String annotation = names.computeIfAbsent(a.annotationType().getClassName(), k -> k);
                String className = names.computeIfAbsent(a.clazz().getClassName(), k -> k);
                ASMData data = new ASMData(candidate, annotation, className, a.memberName(), convert(a.annotationData()));
                mcc$add(annotation, data);
            }
        }
    }

    /**
     * FML 1.7.10's class file pattern ({@code ModDiscoverer.classFile}): a Scala object's module class {@code Foo$.class} never matched it, so
     * FML's table had no annotations of module classes, only of their companion's static forwarders. Mods relied on that: LambdaLib calls
     * each {@code @RegPreInitCallback} method it finds with a null receiver, which only the static forwarder takes (AcademyCraft failed preInit).
     */
    private static final java.util.regex.Pattern CLASS_FILE = java.util.regex.Pattern.compile("[^\\s\\$]+(\\$[^\\s]+)?\\.class$");

    static boolean discovered(String internalName) {
        return internalName == null || CLASS_FILE.matcher(internalName + ".class").matches();
    }

    /** NeoForge's scan data holds its own enum holders; legacy code casts them to FML's (or to an accessor mixin of FML's). */
    static Map<String, Object> convert(Map<String, Object> data) {
        Map<String, Object> out = new HashMap<>();
        for (var e : data.entrySet()) {
            Object value = convertValue(e.getValue());
            // FML 1.7.10's ModAnnotation.addEnumProperty knew nothing of arrays: every enum of an array was put under the element's own name, which is
            // null, and the array stayed without it. Mods read "side = {CLIENT}" that way.
            if (value instanceof java.util.List<?> list && list.stream().anyMatch(ASMDataTable::isEnum)) {
                java.util.List<Object> rest = new java.util.ArrayList<>();
                for (Object o : list) {
                    if (isEnum(o)) out.put(null, o);
                    else rest.add(o);
                }
                value = rest;
            }
            out.put(e.getKey(), value);
        }
        return out;
    }

    private static boolean isEnum(Object o) {
        return o instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.asm.ModAnnotation.EnumHolder;
    }

    private static Object convertValue(Object v) {
        if (v instanceof net.neoforged.fml.loading.modscan.ModAnnotation.EnumHolder h) {
            return new legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.asm.ModAnnotation.EnumHolder(h.desc(), h.value());
        }
        if (v instanceof java.util.List<?> list) {
            java.util.List<Object> out = new java.util.ArrayList<>();
            for (Object o : list) out.add(convertValue(o));
            return out;
        }
        if (v instanceof Map<?, ?> map) {
            Map<Object, Object> out = new HashMap<>();
            for (var e : map.entrySet()) out.put(e.getKey(), convertValue(e.getValue()));
            return out;
        }
        return v;
    }

    /** The table's own set for the name, as FML's ({@code SetMultimap.get}): one a mod keeps shows what is added later. */
    public Set<ASMData> getAll(String annotation) {
        return globalAnnotationData.get(mcc$plain(annotation));
    }

    private static String mcc$plain(String annotation) {
        return annotation.startsWith("legacyconnector.v1_7_10.") ? annotation.substring("legacyconnector.v1_7_10.".length()) : annotation;
    }

    public com.google.common.collect.SetMultimap<String, ASMData> getAnnotationsFor(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer container) {
        File source = container == null ? null : container.getSource();
        // the candidates are the translated jars (cache), the container's source is the jar the user installed
        File translated = container instanceof org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710 c ? c.record().sourceFile().toFile() : null;
        return mcc$annotationsOf(source, translated);
    }

    /** The annotations found in {@code source} and in {@code translated}, the file the scan read when it is another one (either may be null). */
    com.google.common.collect.SetMultimap<String, ASMData> mcc$annotationsOf(File source, File translated) {
        com.google.common.collect.SetMultimap<String, ASMData> out = com.google.common.collect.LinkedHashMultimap.create();
        if (source == null) return out;
        Map<File, com.google.common.collect.SetMultimap<String, ASMData>> index;
        synchronized (this) {
            if (byFile == null) {
                index = new HashMap<>();
                for (ASMData d : globalAnnotationData.values()) {
                    File file = d.getCandidate() == null ? null : d.getCandidate().getModContainer();
                    if (file != null) index.computeIfAbsent(file, k -> com.google.common.collect.LinkedHashMultimap.create()).put(d.getAnnotationName(), d);
                }
                byFile = index;
            }
            index = byFile;
        }
        var own = index.get(source);
        if (own != null) out.putAll(own);
        var scanned = translated == null || translated.equals(source) ? null : index.get(translated);
        if (scanned != null) out.putAll(scanned);
        return out;
    }

    public Set<ModCandidate> getCandidatesFor(String pkg) {
        return new LinkedHashSet<>(byPackage.getOrDefault(pkg, Set.of()));
    }

    public void addASMData(ModCandidate candidate, String annotation, String className, String objectName, Map<String, Object> info) {
        mcc$add(annotation, new ASMData(candidate, annotation, className, objectName, info));
    }

    public static final class ASMData implements Cloneable {
        private final ModCandidate candidate;
        private final String annotationName;
        private final String className;
        private final String objectName;
        private final Map<String, Object> annotationInfo;

        public ASMData(ModCandidate candidate, String annotationName, String className, String objectName, Map<String, Object> info) {
            this.candidate = candidate;
            this.annotationName = annotationName;
            this.className = className;
            this.objectName = objectName;
            this.annotationInfo = info;
        }

        public ModCandidate getCandidate() {
            return candidate;
        }

        public String getAnnotationName() {
            return annotationName;
        }

        public String getClassName() {
            return className;
        }

        public String getObjectName() {
            return objectName;
        }

        public Map<String, Object> getAnnotationInfo() {
            return annotationInfo;
        }

        public ASMData copy(Map<String, Object> newInfo) {
            return new ASMData(candidate, annotationName, className, objectName, newInfo);
        }
    }
}
