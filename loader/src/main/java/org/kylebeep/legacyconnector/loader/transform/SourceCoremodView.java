package org.kylebeep.legacyconnector.loader.transform;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.mapping.ForwardRenames;
import org.kylebeep.legacyconnector.loader.mapping.McpMappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * One of 1.12.2's classes under the names a coremod of an older version (1.8.9 to 1.11.2) looks for: the class names of that version ({@code VertexBuffer} for
 * {@code BufferBuilder}), the old SRG id of a method that only got a new one, and, for a coremod that was told it runs in a development environment
 * ({@link LegacyCoreModTransformers#obfuscatedNames}), that version's MCP names. What the coremod makes of it is read back into 1.12.2's SRG names.
 */
final class SourceCoremodView {
    private record Member(String owner, String name, String desc) {}

    final byte[] bytes;
    /** The names to show the class under, internal names: the old one first, then 1.12.2's. */
    final List<String> names;
    private final Map<String, String> newClasses = new HashMap<>();
    private final Map<Member, String> newMembers = new HashMap<>();
    /** By name and descriptor alone, for calls the coremod adds on a subclass or superclass; null where two ids share one. */
    private final Map<Member, String> anyOwner = new HashMap<>();
    private final McpMappings mcp;

    private SourceCoremodView(LegacyVersion source, String className, byte[] srg, boolean mcpNames) {
        Map<String, String> oldClasses = ForwardRenames.oldNames(source);
        Map<String, String> oldIds = ForwardRenames.oldMethodIds(source);
        this.mcp = mcpNames ? McpMappings.ownNames(source) : null;
        Remapper older = new Remapper() {
            @Override
            public String map(String name) {
                String old = oldClasses.get(name);
                if (old == null) return name;
                newClasses.put(old, name);
                return old;
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                String id = oldIds.getOrDefault(name, name);
                return member(mapType(owner), name, mcp == null ? id : mcp.method(id), mapMethodDesc(desc));
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                return member(mapType(owner), name, mcp == null ? name : mcp.field(name), mapDesc(desc));
            }
        };
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(srg).accept(new ClassRemapper(writer, older), 0);
        this.bytes = writer.toByteArray();
        Set<String> shown = new LinkedHashSet<>();
        shown.add(older.map(className));
        shown.add(className);
        this.names = List.copyOf(shown);
    }

    static SourceCoremodView of(LegacyVersion source, String className, byte[] srg, boolean mcpNames) {
        return new SourceCoremodView(source, className, srg, mcpNames);
    }

    /**
     * The views of the class that is being shown. Every coremod of one version that names the game the same way sees the same view, and a class is shown several
     * times in a row (by its obfuscated and its own name). Only the last class is kept: the next one never needs it again. For one thread at a time; a view
     * itself does not change after it was made.
     */
    static final class Views {
        private record Key(LegacyVersion source, boolean mcpNames) {}

        private final Map<Key, SourceCoremodView> views = new HashMap<>();
        private String className;
        private byte[] srg;

        SourceCoremodView of(LegacyVersion source, String className, byte[] srg, boolean mcpNames) {
            if (!className.equals(this.className) || !Arrays.equals(srg, this.srg)) {
                views.clear();
                this.className = className;
                this.srg = srg;
            }
            return views.computeIfAbsent(new Key(source, mcpNames), k -> SourceCoremodView.of(source, className, srg, mcpNames));
        }
    }

    /** The shown name of a member, remembered for the way back; its own name when another member of the class already took the shown one. */
    private String member(String owner, String name, String shown, String desc) {
        String known = newMembers.putIfAbsent(new Member(owner, shown, desc), name);
        if (known != null && !known.equals(name)) {
            newMembers.put(new Member(owner, name, desc), name);
            return name;
        }
        anyOwner.merge(new Member("", shown, desc), name, (a, b) -> a.equals(b) ? a : "");
        return shown;
    }

    /** What a transformer made of {@link #bytes}, in 1.12.2's names. */
    byte[] back(byte[] after) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(after).accept(new ClassRemapper(writer, new Remapper() {
            @Override
            public String map(String name) {
                return newClasses.getOrDefault(name, name);
            }

            @Override
            public String mapMethodName(String owner, String name, String desc) {
                return original(owner, name, desc);
            }

            @Override
            public String mapFieldName(String owner, String name, String desc) {
                return original(owner, name, desc);
            }
        }), 0);
        return writer.toByteArray();
    }

    private String original(String owner, String name, String desc) {
        String exact = newMembers.get(new Member(owner, name, desc));
        if (exact != null) return exact;
        if (!owner.startsWith("net/minecraft/")) return name; // a hook of the mod may have the name of a game method
        String any = anyOwner.get(new Member("", name, desc));
        return any == null || any.isEmpty() ? name : any;
    }

    /**
     * Whether {@code after} only adds to {@code before}: every member is still there and no method lost code. A coremod that renames or replaces methods (Render
     * Player API wraps each of RenderPlayer's) changes more than calls that can be placed elsewhere.
     */
    static boolean onlyAdds(byte[] before, byte[] after) {
        ClassNode a = node(before);
        ClassNode b = node(after);
        Map<String, Integer> sizes = new HashMap<>();
        for (MethodNode m : b.methods) sizes.put(m.name + m.desc, code(m));
        for (MethodNode m : a.methods) {
            Integer size = sizes.get(m.name + m.desc);
            if (size == null || size < code(m)) return false;
        }
        Set<String> fields = new HashSet<>();
        b.fields.forEach(f -> fields.add(f.name + f.desc));
        return a.fields.stream().allMatch(f -> fields.contains(f.name + f.desc)) && java.util.Objects.equals(a.superName, b.superName);
    }

    /**
     * Whether {@code after} still has every body of {@code before}: a method is unchanged, only grew, or moved as it was into an added method with the same
     * parameters while its old name got a new body (Render Player API: {@code setRotationAngles} asks the mods, {@code localSetRotationAngles} is the game's).
     * Such a change can be swapped in place on the shim class ({@link CoremodInPlaceSwaps}). A constructor may have moved into one with more parameters
     * ({@link CoremodConstructorTails}).
     */
    static boolean keepsBodies(byte[] before, byte[] after) {
        ClassNode a = node(before);
        ClassNode b = node(after);
        if (!java.util.Objects.equals(a.superName, b.superName)) return false;
        Set<String> fields = new HashSet<>();
        b.fields.forEach(f -> fields.add(f.name + f.desc));
        if (!a.fields.stream().allMatch(f -> fields.contains(f.name + f.desc))) return false;
        Map<String, MethodNode> now = new HashMap<>();
        for (MethodNode m : b.methods) now.put(m.name + m.desc, m);
        Set<String> old = new HashSet<>();
        for (MethodNode m : a.methods) old.add(m.name + m.desc);
        for (MethodNode m : a.methods) {
            MethodNode same = now.get(m.name + m.desc);
            if (same == null) return false;
            if (code(same) >= code(m)) continue;
            boolean constructor = m.name.equals("<init>");
            List<String> text = CoremodHookDiscovery.text(m);
            boolean moved = false;
            for (MethodNode other : b.methods) {
                if (old.contains(other.name + other.desc)) continue;
                if (constructor ? other.name.equals("<init>") && other.desc.startsWith(m.desc.substring(0, m.desc.indexOf(')'))) && code(other) >= code(m)
                        : !other.name.startsWith("<") && other.desc.equals(m.desc) && CoremodHookDiscovery.text(other).equals(text)) {
                    moved = true;
                    break;
                }
            }
            if (!moved) return false;
        }
        return true;
    }

    private static int code(MethodNode m) {
        int n = 0;
        for (var i : m.instructions) if (i.getOpcode() >= 0) n++;
        return n;
    }

    private static ClassNode node(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }
}
