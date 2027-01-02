package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Gameplay gaps on the shim lanes (1.2.5 to 1.12.2 and Beta): notes when the game reaches a mod's override of a shim method it should call on an
 * action ({@code core.degraded.Gaps}), its event listeners and its lifecycle and IMC handlers. The mark is a constant and a static call, which any class file version takes. Only the
 * named methods are marked: a coremod's transformer runs while the jar is translated, where the runtime is not there to be called.
 */
final class GapMarksShim {
    /** The legacy names of {@code Gaps.Trigger}'s table (a test holds the two together). */
    static final Set<String> NAMES = Set.of("onBlockActivated", "onUse", "onBlockClicked", "onBlockBreakStart", "breakBlock", "removedByPlayer",
            "onBlockDestroyedByPlayer", "onBlockHarvested", "onPlayerDestroy", "harvestBlock", "onBreak", "onBlockPlaced", "onBlockPlacedBy",
            "onBlockAdded", "onPlaced", "use", "onItemRightClick", "useOn", "onItemUseFirst", "onItemUse", "useOnBlock", "onLeftClickEntity",
            "hitEntity", "postHit", "onBlockDestroyed", "postMine", "onUpdate", "addInformation", "tick", "onLivingUpdate", "onEntityUpdate",
            "updateAITasks", "attackEntityFrom", "damage", "onDeath", "onKilledBy", "interact", "processInteract", "processInitialInteract",
            "interactFirst", "update", "updateEntity", "canInteractWith", "detectAndSendChanges", "canUse", "sendContentUpdates", "init", "render",
            "initGui", "drawScreen", "drawGuiContainerBackgroundLayer", "drawGuiContainerForegroundLayer", "drawBackground", "drawForeground",
            "processCommand", "execute", "onMessage", "onPacketData", "tickStart", "tickEnd", "keyDown", "keyUp",
            "HandleCommand", "HandlePacket", "OnTickInGame");
    private static final String REACH = "org/kylebeep/legacyconnector/core/degraded/Reach";
    private static final int NOT_OVERRIDABLE = Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL;

    private final Hierarchy hierarchy;
    private final String modId;
    private final StringBuilder manifest = new StringBuilder();

    private final Set<String> otherVersions;

    /** {@code otherVersions}: name + descriptor of shim methods that are hooks only for jars of another version ({@code BridgeMethods.formsOfOtherVersions}). */
    GapMarksShim(Hierarchy hierarchy, String modId, Set<String> otherVersions) {
        this.hierarchy = hierarchy;
        this.modId = modId;
        this.otherVersions = otherVersions;
    }

    /** The flag of a mark; the runtime computes the same ({@code Reach.flag}). */
    static int flag(String key) {
        return key.hashCode() * 0x9E3779B9 >>> 10;
    }

    /** The list for {@code GapHooks1201.MANIFEST}, or null when nothing was marked. */
    String manifest() {
        return manifest.isEmpty() ? null : manifest.toString();
    }

    /** {@code node} as translated, every name final. */
    void apply(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || isMixin(node)) return;
        // FML calls the lifecycle and IMC handlers of a @Mod class alone
        boolean mod = has(node.visibleAnnotations, "/common/Mod;");
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_STATIC)) != 0 || m.name.startsWith("<")) continue;
            String kind = null, detail = null;
            Type[] args = Type.getArgumentTypes(m.desc);
            if (args.length == 1 && args[0].getSort() == Type.OBJECT && (annotated(m, "/SubscribeEvent;") || annotated(m, "/ForgeSubscribe;") || mod && handler(m))) {
                kind = "listener";
                detail = args[0].getInternalName();
            } else if (NAMES.contains(m.name) && (m.access & Opcodes.ACC_PRIVATE) == 0 && !otherVersions.contains(m.name + m.desc)) {
                String shim = shimDeclares(node, m.name + m.desc);
                if (shim != null) {
                    kind = "override";
                    detail = shim;
                }
            }
            if (kind == null) continue;
            InsnList mark = new InsnList();
            mark.add(new LdcInsnNode(flag(node.name + "#" + m.name + m.desc)));
            mark.add(new MethodInsnNode(Opcodes.INVOKESTATIC, REACH, "h", "(I)V", false));
            m.instructions.insert(mark);
            m.maxStack = Math.max(m.maxStack, 1);
            manifest.append(node.name).append('\t').append(m.name).append('\t').append(m.desc).append('\t').append(kind).append('\t').append(detail)
                    .append('\t').append(modId).append('\n');
        }
    }

    /** The shim class or interface above {@code node} that declares the method, or null. */
    private String shimDeclares(ClassNode node, String key) {
        ArrayDeque<String> todo = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        if (node.superName != null) todo.add(node.superName);
        todo.addAll(node.interfaces);
        while (!todo.isEmpty()) {
            String name = todo.poll();
            if (name.equals("java/lang/Object") || !seen.add(name)) continue;
            ClassInfo c = hierarchy.find(name);
            if (c == null) continue;
            if (hierarchy.isShim(name)) {
                Integer access = c.methods.get(key);
                if (access != null) return (access & NOT_OVERRIDABLE) != 0 ? null : name;
            }
            if (c.superName != null) todo.add(c.superName);
            todo.addAll(c.interfaces);
        }
        return null;
    }

    private static boolean annotated(MethodNode m, String ending) {
        return has(m.visibleAnnotations, ending) || has(m.invisibleAnnotations, ending);
    }

    /**
     * {@code @Mod.EventHandler}, {@code @Mod.IMCCallback} and 1.4.7's {@code @Mod.PreInit} and its like. One of one side only is left out: it may
     * rightly never run on the side that writes the report.
     */
    private static boolean handler(MethodNode m) {
        if (has(m.visibleAnnotations, "/SideOnly;") || has(m.invisibleAnnotations, "/SideOnly;")) return false;
        if (m.visibleAnnotations != null) for (AnnotationNode a : m.visibleAnnotations) if (a.desc.contains("/common/Mod$")) return true;
        return false;
    }

    private static boolean isMixin(ClassNode c) {
        return has(c.visibleAnnotations, "/Mixin;") || has(c.invisibleAnnotations, "/Mixin;");
    }

    private static boolean has(List<AnnotationNode> annotations, String ending) {
        if (annotations != null) for (AnnotationNode a : annotations) if (a.desc.endsWith(ending)) return true;
        return false;
    }
}
