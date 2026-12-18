package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Forge's {@code VanillaGuiOverlay} is an enum ({@code HOTBAR}, {@code id()}, {@code type()}); the curated alias maps it to NeoForge's
 * {@code VanillaGuiLayers}, an interface of {@code ResourceLocation} constants. Code that only compares overlays ({@code event.getOverlay() ==
 * VanillaGuiOverlay.HOTBAR.type()}, {@code .id()}) keeps the enum's shape after the rename and references members the native class does not have (the
 * constants typed as the enum, {@code id()}, {@code type()}). What is still typed as the enum after the dedicated adapters ran is pointed back at the shim's
 * enum, whose constants carry the NeoForge layer ids and whose {@code type()} is what {@code RenderGuiLayerEvent.getOverlay()} answers (see
 * {@code ForgeApiTailClient1201.layerOverlay}). Uses the adapters already turned into {@code ResourceLocation} layer ids are untouched.
 *
 * <p>Of the five Forge names that are both a shim class and a curated rename, this is the only one a pass points back after the class mapping chose the
 * native side: RegistryBuilder and MobSpawnEvent$AllowDespawn keep the shim facade everywhere ({@code Forge1201Transformer.mapClass}), INameMappingService
 * (and $Domain) is renamed to the shim itself, RenderGuiOverlayEvent is native everywhere. So the move has to reach every place a type can stand: a value
 * typed as the enum by one method and as the native class by a lambda's call site that captures it (Zeta) was a VerifyError. Every position is moved:
 * descriptors and signatures of fields and methods, field and method instructions, casts and arrays, {@code invokedynamic} descriptors and bootstrap
 * arguments, {@code ldc} method types and local variable tables ({@code Forge1201DualNamesTest} keeps all five names to one target each).
 */
final class VanillaOverlayLeftovers1201 {
    private VanillaOverlayLeftovers1201() {}

    private static final String NATIVE = "net/neoforged/neoforge/client/gui/VanillaGuiLayers";
    private static final String SHIM = "legacyconnector/v1_20_1/net/minecraftforge/client/gui/overlay/VanillaGuiOverlay";
    private static final String NATIVE_DESC = "L" + NATIVE + ";";
    private static final String SHIM_DESC = "L" + SHIM + ";";

    /** @return the number of references pointed at the shim enum */
    static int apply(ClassNode node) {
        int n = 0;
        for (FieldNode f : node.fields) {
            if (f.desc.contains(NATIVE_DESC)) {
                f.desc = f.desc.replace(NATIVE_DESC, SHIM_DESC);
                n++;
            }
            if (f.signature != null) f.signature = f.signature.replace(NATIVE_DESC, SHIM_DESC);
        }
        for (MethodNode m : node.methods) {
            if (m.desc.contains(NATIVE_DESC)) {
                m.desc = m.desc.replace(NATIVE_DESC, SHIM_DESC);
                n++;
            }
            if (m.signature != null) m.signature = m.signature.replace(NATIVE_DESC, SHIM_DESC);
            if (m.localVariables != null) {
                for (org.objectweb.asm.tree.LocalVariableNode v : m.localVariables) {
                    v.desc = v.desc.replace(NATIVE_DESC, SHIM_DESC);
                    if (v.signature != null) v.signature = v.signature.replace(NATIVE_DESC, SHIM_DESC);
                }
            }
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof FieldInsnNode f) {
                    // HOTBAR typed as the enum (the native constants are ResourceLocations and stay)
                    boolean constant = f.owner.equals(NATIVE) && f.desc.equals(NATIVE_DESC);
                    if (constant) f.owner = SHIM;
                    if (f.desc.contains(NATIVE_DESC)) {
                        f.desc = f.desc.replace(NATIVE_DESC, SHIM_DESC);
                        n++;
                    } else if (constant) {
                        n++;
                    }
                } else if (in instanceof MethodInsnNode c) {
                    boolean touched = false;
                    if (c.owner.equals(NATIVE) && (c.getOpcode() != Opcodes.INVOKESTATIC || c.name.equals("values") || c.name.equals("valueOf"))) {
                        c.owner = SHIM;
                        touched = true;
                    }
                    if (c.desc.contains(NATIVE_DESC)) {
                        c.desc = c.desc.replace(NATIVE_DESC, SHIM_DESC);
                        touched = true;
                    }
                    if (touched) n++;
                } else if (in instanceof TypeInsnNode t && t.desc.equals(NATIVE)) {
                    t.desc = SHIM;
                    n++;
                } else if (in instanceof TypeInsnNode t && t.desc.contains(NATIVE_DESC)) {
                    t.desc = t.desc.replace(NATIVE_DESC, SHIM_DESC);  // an array of overlays
                    n++;
                } else if (in instanceof org.objectweb.asm.tree.MultiANewArrayInsnNode a && a.desc.contains(NATIVE_DESC)) {
                    a.desc = a.desc.replace(NATIVE_DESC, SHIM_DESC);
                    n++;
                } else if (in instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof Type t && t.getDescriptor().contains(NATIVE_DESC)) {
                    ldc.cst = t.getSort() == Type.METHOD ? Type.getMethodType(t.getDescriptor().replace(NATIVE_DESC, SHIM_DESC))
                            : Type.getType(t.getDescriptor().replace(NATIVE_DESC, SHIM_DESC));
                    n++;
                } else if (in instanceof InvokeDynamicInsnNode indy) {
                    // a lambda capturing an overlay (Zeta: guessGuiOverlayFromClassName(...) captured by the event consumer): its call site and the
                    // implementation's descriptor must say the same as the method that produced the value, or the JVM rejects the call (VerifyError)
                    boolean touched = false;
                    if (indy.desc.contains(NATIVE_DESC)) {
                        indy.desc = indy.desc.replace(NATIVE_DESC, SHIM_DESC);
                        touched = true;
                    }
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        Object arg = indy.bsmArgs[i];
                        if (arg instanceof Type t && t.getSort() == Type.METHOD && t.getDescriptor().contains(NATIVE_DESC)) {
                            indy.bsmArgs[i] = Type.getMethodType(t.getDescriptor().replace(NATIVE_DESC, SHIM_DESC));
                            touched = true;
                        } else if (arg instanceof Handle h && h.getDesc().contains(NATIVE_DESC)) {
                            indy.bsmArgs[i] = new Handle(h.getTag(), h.getOwner(), h.getName(), h.getDesc().replace(NATIVE_DESC, SHIM_DESC), h.isInterface());
                            touched = true;
                        }
                    }
                    if (touched) n++;
                }
            }
        }
        return n;
    }
}
