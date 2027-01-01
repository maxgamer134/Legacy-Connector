package org.kylebeep.legacyconnector.loader.transform.compat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.MethodRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EnderCore's own mixins ({@code @SimpleMixin}, not SpongePowered's). The original's coremod keeps a list of them and copies their methods into the classes
 * they name while those are loaded; the mods fill that list in the constructor of their {@code @Mod} class. Here every class has been through the coremods
 * before the first mod is constructed, so the list was still empty and no class got anything: Ender IO's powered items had no energy capability, its
 * dark steel gear none of the methods all of it shares, and its conduits were no hosts for Applied Energistics or OpenComputers.
 *
 * <p>The mixins of all jars of the set are read from the jars instead, and applied as {@code SimpleMixinPatcher} does it: to the named class, or, when an
 * interface is named, to every class that lists that interface itself; interfaces and the mixins themselves are never changed; new interfaces are added, and
 * each method the class does not declare; a mixin with {@code dependencies} waits for all of them (mod ids or {@code @API} ids).
 * In and out are untranslated classes, so the added members are translated and linked like the mod's own.</p>
 */
public final class AnnotationMixins1122 {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final List<String> ANNOTATIONS = List.of("com/enderio/core/common/mixin/SimpleMixin", "com/enderio/core/common/transform/SimpleMixin");
    private static final String API = "Lnet/minecraftforge/fml/common/API;";
    /** The sets without one, which are nearly all. */
    private static final AnnotationMixins1122 NONE = new AnnotationMixins1122(Map.of());

    /** By the class or interface each names. */
    private final Map<String, List<ClassNode>> byTarget;

    private AnnotationMixins1122(Map<String, List<ClassNode>> byTarget) {
        this.byTarget = byTarget;
    }

    /** The mixins of the set. {@code modPresent} answers for lower-case mod ids. */
    public static AnnotationMixins1122 of(Collection<LegacyJar> jars, Predicate<String> modPresent) {
        List<LegacyJar> set = jars.stream().filter(j -> j.version == LegacyVersion.V1_12_2).toList();
        Set<LegacyJar> libraries = new HashSet<>();
        Set<String> libraryIds = new HashSet<>();
        for (LegacyJar jar : set) {
            try (ZipFile zip = new ZipFile(jar.path.toFile())) {
                if (ANNOTATIONS.stream().noneMatch(a -> zip.getEntry(a + ".class") != null)) continue;
                libraries.add(jar);
                for (LegacyModDecl mod : jar.mods) if (mod.legacyId != null) libraryIds.add(mod.legacyId.toLowerCase(Locale.ROOT));
            } catch (IOException e) {
                LOG.debug("Legacy Connector: {} unreadable: {}", jar.fileName(), e.toString());
            }
        }
        if (libraries.isEmpty()) return NONE;
        List<ClassNode> sources = new ArrayList<>();
        for (LegacyJar jar : set) {
            // a mod that uses the library names it, or FML would not have loaded it first; the other jars of a pack need not be read
            if (!libraries.contains(jar) && jar.mods.stream().noneMatch(m -> names(m.dependencies, libraryIds))) continue;
            try (ZipFile zip = new ZipFile(jar.path.toFile())) {
                for (var entries = zip.entries(); entries.hasMoreElements(); ) {
                    ZipEntry entry = entries.nextElement();
                    if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/")) continue;
                    ClassNode node = new ClassNode();
                    try (var in = zip.getInputStream(entry)) {
                        ClassReader reader = new ClassReader(in.readAllBytes());
                        ClassNode head = new ClassNode();
                        reader.accept(head, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                        if (mixins(head).isEmpty()) continue;
                        reader.accept(node, 0);
                    } catch (RuntimeException e) {
                        continue; // reported when the jar itself is translated
                    }
                    sources.add(node);
                }
            } catch (IOException e) {
                LOG.debug("Legacy Connector: {} unreadable: {}", jar.fileName(), e.toString());
            }
        }
        if (sources.isEmpty()) return NONE;
        Set<String> apis = apis(set);
        AnnotationMixins1122 found = of(sources, id -> modPresent.test(id.toLowerCase(Locale.ROOT)) || apis.contains(id));
        LOG.info("Legacy Connector: {} annotation mixin(s) of this mod set, for {}", sources.size(),
                found.byTarget.keySet().stream().sorted().map(n -> n.replace('/', '.')).toList());
        return found;
    }

    /** {@code present}: whether a mod or an API of that id is there. */
    static AnnotationMixins1122 of(List<ClassNode> sources, Predicate<String> present) {
        Map<String, List<ClassNode>> byTarget = new LinkedHashMap<>();
        for (ClassNode source : sources) {
            for (AnnotationNode mixin : mixins(source)) {
                Object target = value(mixin, "value");
                if (!(target instanceof Type type)) continue;
                if (value(mixin, "dependencies") instanceof List<?> needs && !needs.stream().allMatch(id -> present.test((String) id))) continue;
                byTarget.computeIfAbsent(type.getInternalName(), k -> new ArrayList<>()).add(source);
            }
        }
        return new AnnotationMixins1122(byTarget);
    }

    public boolean isEmpty() {
        return byTarget.isEmpty();
    }

    /** The class with what the mixins give it, or {@code bytes} itself. */
    public byte[] apply(byte[] bytes) {
        if (isEmpty()) return bytes;
        ClassReader reader = new ClassReader(bytes);
        if ((reader.getAccess() & (Opcodes.ACC_INTERFACE | Opcodes.ACC_MODULE)) != 0) return bytes;
        List<ClassNode> sources = new ArrayList<>(byTarget.getOrDefault(reader.getClassName(), List.of()));
        for (String itf : reader.getInterfaces()) sources.addAll(byTarget.getOrDefault(itf, List.of()));
        if (sources.isEmpty()) return bytes;
        ClassNode into = new ClassNode();
        reader.accept(into, 0);
        if (!mixins(into).isEmpty()) return bytes;
        boolean changed = false;
        for (ClassNode source : sources) {
            for (String itf : source.interfaces) {
                if (into.interfaces.contains(itf)) continue;
                into.interfaces.add(itf);
                changed = true;
            }
            for (MethodNode method : source.methods) {
                if (method.name.equals("<init>") || (method.access & Opcodes.ACC_ABSTRACT) != 0
                        || into.methods.stream().anyMatch(own -> own.name.equals(method.name) && own.desc.equals(method.desc))) continue;
                into.methods.add(copy(source, method, into.name));
                changed = true;
            }
        }
        if (!changed) return bytes;
        ClassWriter w = new ClassWriter(0); // the copied frames stay valid: only the name of the class in them is another
        into.accept(w);
        return w.toByteArray();
    }

    private static MethodNode copy(ClassNode source, MethodNode method, String into) {
        MethodNode copy = new MethodNode(Opcodes.ASM9, method.access, method.name, method.desc, method.signature, method.exceptions.toArray(String[]::new)) {
            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                // a mixin may be an interface with default methods; in the class its calls of itself are calls of a class
                if (owner.equals(into)) super.visitMethodInsn(opcode == Opcodes.INVOKEINTERFACE ? Opcodes.INVOKEVIRTUAL : opcode, owner, name, desc, false);
                else super.visitMethodInsn(opcode, owner, name, desc, itf);
            }
        };
        method.accept(new MethodRemapper(copy, new SimpleRemapper(source.name, into)));
        return copy;
    }

    /** {@code required-after:id@[1.0,);after:other} names one of the ids. */
    private static boolean names(String dependencies, Set<String> ids) {
        if (dependencies == null) return false;
        for (String part : dependencies.split(";")) {
            String id = part.substring(part.indexOf(':') + 1);
            if (id.indexOf('@') >= 0) id = id.substring(0, id.indexOf('@'));
            if (ids.contains(id.trim().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    /** The ids of the {@code @API} packages in the set, as FML's ModAPIManager knows them. */
    private static Set<String> apis(List<LegacyJar> jars) {
        Set<String> ids = new HashSet<>();
        for (LegacyJar jar : jars) {
            try (ZipFile zip = new ZipFile(jar.path.toFile())) {
                for (var entries = zip.entries(); entries.hasMoreElements(); ) {
                    ZipEntry entry = entries.nextElement();
                    if (!entry.getName().endsWith("/package-info.class")) continue;
                    ClassNode node = new ClassNode();
                    try (var in = zip.getInputStream(entry)) {
                        new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_CODE);
                    } catch (RuntimeException e) {
                        continue;
                    }
                    for (AnnotationNode a : annotations(node)) if (a.desc.equals(API) && value(a, "provides") instanceof String id) ids.add(id);
                }
            } catch (IOException e) {
                LOG.debug("Legacy Connector: {} unreadable: {}", jar.fileName(), e.toString());
            }
        }
        return ids;
    }

    private static List<AnnotationNode> mixins(ClassNode node) {
        List<AnnotationNode> found = new ArrayList<>();
        for (AnnotationNode a : annotations(node)) {
            for (String name : ANNOTATIONS) {
                if (a.desc.equals("L" + name + ";")) found.add(a);
                // several on one class: the compiler puts them into the list annotation
                else if (a.desc.equals("L" + name + "$SimpleMixinList;") && value(a, "value") instanceof List<?> all)
                    for (Object one : all) if (one instanceof AnnotationNode mixin) found.add(mixin);
            }
        }
        return found;
    }

    private static List<AnnotationNode> annotations(ClassNode node) {
        List<AnnotationNode> all = new ArrayList<>();
        if (node.visibleAnnotations != null) all.addAll(node.visibleAnnotations);
        if (node.invisibleAnnotations != null) all.addAll(node.invisibleAnnotations);
        return all;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }
}
