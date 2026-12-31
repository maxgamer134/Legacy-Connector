package org.kylebeep.legacyconnector.loader.transform;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * A mod class that extends Forge 1.20.1's {@code ModConfig} (to move its server config file out of the world folder through its own
 * {@code ConfigFileTypeHandler}) cannot link on NeoForge 1.21.1, where {@code ModConfig} is final. Such a class moves to
 * {@code LegacyModConfig}, which holds the constructor arguments and registers them with FML when the mod adds the object to its container:
 * <ul>
 *   <li>{@code super(...)} calls and calls on {@code this} that name ModConfig go to {@code LegacyModConfig};</li>
 *   <li>{@code ModContainer.addConfig(x)} becomes {@code LegacyModConfig.addTo(container, x)};</li>
 *   <li>{@code instanceof X} / {@code checkcast X} first map the value through {@code LegacyModConfig.wrapperOf}, so the real config of a
 *       {@code ModConfigEvent} finds the mod's object;</li>
 *   <li>in every class, {@code IConfigEvent.loading/reloading/unloading(ModConfig)} takes {@code Object} (the facade's factories), so a moved subclass
 *       can be passed.</li>
 * </ul>
 * Runs on the names after the Forge to NeoForge renames.
 */
final class ModConfigSubclass1201 {
    private ModConfigSubclass1201() {}

    private static final String MOD_CONFIG = "net/neoforged/fml/config/ModConfig";
    private static final String LEGACY = "legacyconnector/v1_20_1/net/minecraftforge/fml/config/LegacyModConfig";
    private static final String CONTAINER = "net/neoforged/fml/ModContainer";
    private static final String ADD_CONFIG_HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/RoundCompat";
    /** Forge's {@code IConfigEvent} facade: its factories take the config as {@code Object}, since a mod's own config object is no {@code ModConfig} here. */
    private static final String CONFIG_EVENT = "legacyconnector/v1_20_1/net/minecraftforge/fml/config/IConfigEvent";

    /** Whether that is a super call of a config method {@code LegacyModConfig} has itself: {@link #apply} moves it there with the class. */
    static boolean standInHas(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(MOD_CONFIG)
                && (call.name.equals("save") && call.desc.equals("()V") || call.name.equals("getConfigData") && call.desc.startsWith("()"));
    }

    /** Returns the number of classes moved. */
    static int apply(List<ClassNode> nodes) {
        Set<String> subclasses = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (ClassNode n : nodes) {
                if (subclasses.contains(n.name)) continue;
                if (MOD_CONFIG.equals(n.superName) || subclasses.contains(n.superName)) {
                    subclasses.add(n.name);
                    changed = true;
                }
            }
        }
        boolean addConfigCalls = false;
        for (ClassNode n : nodes) {
            boolean sub = subclasses.contains(n.name);
            if (sub && MOD_CONFIG.equals(n.superName)) n.superName = LEGACY;
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof MethodInsnNode mi) {
                        if (mi.owner.equals(CONFIG_EVENT) && mi.getOpcode() == Opcodes.INVOKESTATIC && mi.desc.startsWith("(L" + MOD_CONFIG + ";)")) {
                            // IConfigEvent.loading(config) / reloading / unloading: the config may be a moved subclass (the verifier would reject it as a ModConfig)
                            mi.desc = "(Ljava/lang/Object;)" + mi.desc.substring(mi.desc.indexOf(')') + 1);
                        } else if (sub && mi.owner.equals(MOD_CONFIG) && (mi.getOpcode() == Opcodes.INVOKESPECIAL || mi.getOpcode() == Opcodes.INVOKEVIRTUAL)) {
                            mi.owner = LEGACY;
                        } else if (mi.name.equals("addConfig") // also without a subclass in this jar: a config class of another jar (Ars Nouveau ANModConfig) may be a facade
                                && (mi.owner.equals(CONTAINER) && mi.desc.equals("(L" + MOD_CONFIG + ";)V")
                                        // the call table already moved it to a no-op helper (the config of a real ModConfig is tracked when it is made)
                                        || mi.owner.equals(ADD_CONFIG_HELPER) && mi.desc.equals("(L" + CONTAINER + ";L" + MOD_CONFIG + ";)V"))) {
                            m.instructions.set(mi, new MethodInsnNode(Opcodes.INVOKESTATIC, LEGACY, "addTo", "(L" + CONTAINER + ";Ljava/lang/Object;)V", false));
                            addConfigCalls = true;
                        }
                    } else if (in instanceof TypeInsnNode t && (t.getOpcode() == Opcodes.INSTANCEOF || t.getOpcode() == Opcodes.CHECKCAST) && subclasses.contains(t.desc)) {
                        m.instructions.insertBefore(t, new MethodInsnNode(Opcodes.INVOKESTATIC, LEGACY, "wrapperOf", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                    }
                }
            }
        }
        if (!subclasses.isEmpty()) {
            widenOwnConfigParameters(nodes);
            convertConfigReturns(nodes);
        }
        return subclasses.size();
    }

    /**
     * The jar's methods that return a {@code ModConfig} (a library's factory that makes its own config object, adds it to the container and returns
     * it) return the FML config of the value ({@code LegacyModConfig.modConfigOf}: the registered config, or one with the same type, spec and file).
     * A moved subclass is no {@code ModConfig}, and the verifier rejected the method ("Bad return type"). A real {@code ModConfig} passes unchanged.
     */
    static void convertConfigReturns(List<ClassNode> nodes) {
        String ret = ")L" + MOD_CONFIG + ";";
        for (ClassNode n : nodes) {
            for (MethodNode m : n.methods) {
                if (m.instructions == null || !m.desc.endsWith(ret)) continue;
                for (AbstractInsnNode in : m.instructions.toArray()) {
                    if (in.getOpcode() == Opcodes.ARETURN) {
                        m.instructions.insertBefore(in, new MethodInsnNode(Opcodes.INVOKESTATIC, LEGACY, "modConfigOf", "(Ljava/lang/Object;)L" + MOD_CONFIG + ";", false));
                    }
                }
            }
        }
    }

    /**
     * The jar's own static and private methods with a {@code ModConfig} parameter (ResourcefulConfig's copy of Forge's {@code setupConfigFile(ModConfig, Path,
     * ConfigFormat)}, called with the mod's own config object) take it as {@code Object} and turn it into the FML config on entry
     * ({@code LegacyModConfig.modConfigOf}: the registered config, or one with the same type, spec and file). Their calls and method handles in the jar
     * follow. A moved subclass is no {@code ModConfig}, and the verifier rejected the call. Overridable methods keep their descriptor.
     */
    static void widenOwnConfigParameters(List<ClassNode> nodes) {
        String param = "L" + MOD_CONFIG + ";";
        java.util.Map<String, String> renamed = new java.util.HashMap<>();   // owner.name.oldDesc -> newDesc
        for (ClassNode n : nodes) {
            for (MethodNode m : n.methods) {
                if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0 || m.name.startsWith("<")) continue;
                org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(m.desc);
                boolean any = false;
                for (org.objectweb.asm.Type a : args) any |= a.getDescriptor().equals(param);
                if (!any || m.instructions == null || m.instructions.size() == 0) continue;
                String old = m.desc;
                org.objectweb.asm.tree.InsnList entry = new org.objectweb.asm.tree.InsnList();
                int slot = (m.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
                for (int i = 0; i < args.length; i++) {
                    if (args[i].getDescriptor().equals(param)) {
                        args[i] = org.objectweb.asm.Type.getType(Object.class);
                        entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, slot));
                        entry.add(new MethodInsnNode(Opcodes.INVOKESTATIC, LEGACY, "modConfigOf", "(Ljava/lang/Object;)L" + MOD_CONFIG + ";", false));
                        entry.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, slot));
                    }
                    slot += args[i].getSize();
                }
                m.desc = org.objectweb.asm.Type.getMethodDescriptor(org.objectweb.asm.Type.getReturnType(old), args);
                if (m.signature != null) m.signature = null;
                if (m.localVariables != null) m.localVariables.clear();
                m.instructions.insert(entry);
                renamed.put(n.name + "." + m.name + old, m.desc);
            }
        }
        if (renamed.isEmpty()) return;
        for (ClassNode n : nodes) {
            for (MethodNode m : n.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode mi) {
                        String d = renamed.get(mi.owner + "." + mi.name + mi.desc);
                        if (d != null) mi.desc = d;
                    } else if (in instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                        for (int i = 0; i < indy.bsmArgs.length; i++) {
                            if (indy.bsmArgs[i] instanceof org.objectweb.asm.Handle h) {
                                String d = renamed.get(h.getOwner() + "." + h.getName() + h.getDesc());
                                if (d != null) indy.bsmArgs[i] = new org.objectweb.asm.Handle(h.getTag(), h.getOwner(), h.getName(), d, h.isInterface());
                            }
                        }
                    }
                }
            }
        }
    }
}
