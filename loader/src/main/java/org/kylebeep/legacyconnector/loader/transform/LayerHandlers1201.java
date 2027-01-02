package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Injectors into a call on a Minecraft class the layer migrated in mod code ({@code Enchantment} is {@code LegacyEnchantment} there): the game's code still
 * makes the call with its own type, so Mixin refuses the handler ("unexpected argument type", and the target class then fails to load). The handler keeps
 * the mod's types under a new name, and a handler with the game's types takes its place, converting the call's object, arguments and result
 * ({@link CoremodHookBridges1201#CONVERSIONS}); the {@code Operation} of a {@code @WrapOperation} is handed on as one that converts back.
 */
final class LayerHandlers1201 implements Opcodes {
    private static final String WRAP = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String OPERATION = "com/llamalad7/mixinextras/injector/wrapoperation/Operation";
    static final String OPERATIONS = "org/kylebeep/legacyconnector/v1_20_1/migrate/LayerOperations1201";

    private LayerHandlers1201() {}

    /** Returns the handlers given the game's types. */
    static int apply(ClassNode node) {
        List<MethodNode> added = new ArrayList<>();
        for (MethodNode m : node.methods) {
            MethodNode bridge = bridge(node, m);
            if (bridge != null) added.add(bridge);
        }
        node.methods.addAll(added);
        return added.size();
    }

    private static MethodNode bridge(ClassNode node, MethodNode m) {
        AnnotationNode injector = null;
        if (m.visibleAnnotations != null) for (AnnotationNode a : m.visibleAnnotations) if (a.desc.equals(WRAP) || a.desc.equals(REDIRECT)) injector = a;
        if (injector == null) return null;
        Object at = value(injector, "at");
        if (at instanceof List<?> list) at = list.size() == 1 ? list.get(0) : null;
        if (!(at instanceof AnnotationNode point) || !"INVOKE".equals(value(point, "value")) || !(value(point, "target") instanceof String target)) return null;
        int semi = target.indexOf(';'), paren = target.indexOf('(');
        if (!target.startsWith("L") || semi < 0 || paren < semi) return null;
        String owner = target.substring(1, semi);
        Type[] call = Type.getArgumentTypes(target.substring(paren));
        Type returns = Type.getReturnType(target.substring(paren));

        Type[] handler = Type.getArgumentTypes(m.desc);
        boolean wrap = injector.desc.equals(WRAP);
        // the handler starts with the call's parameters, after the object for a call of an instance
        int operands = -1;
        if (wrap) {
            for (int i = 0; i < handler.length; i++) if (handler[i].getDescriptor().equals("L" + OPERATION + ";")) operands = i;
            if (operands < 0) return null;
        }
        boolean instance = wrap ? operands == call.length + 1
                : handler.length > call.length && (handler[0].equals(Type.getObjectType(owner)) || layerOf(owner) != null && handler[0].equals(layerOf(owner)));
        List<Type> game = new ArrayList<>();
        if (instance) game.add(Type.getObjectType(owner));
        game.addAll(List.of(call));
        if (wrap && operands != game.size() || !wrap && handler.length < game.size()) return null;

        Type[] params = handler.clone();
        CoremodHookBridges1201.Conversion[] convert = new CoremodHookBridges1201.Conversion[handler.length];
        boolean any = false, operandsConverted = false;
        for (int i = 0; i < game.size(); i++) {
            CoremodHookBridges1201.Conversion c = conversion(handler[i], game.get(i));
            if (c == null) continue;
            params[i] = game.get(i);
            convert[i] = c;
            any = operandsConverted = true;
        }
        Type out = Type.getReturnType(m.desc);
        CoremodHookBridges1201.Conversion result = conversion(out, returns);
        any |= result != null;
        if (!any) return null;

        return bridge(node, m, params, convert, result, result != null ? returns : out, wrap && (operandsConverted || result != null) ? operands : -1, OPERATIONS);
    }

    /**
     * The same for one injector whose points are known to hand out the game's type: every parameter and the answer of the layer's type, whatever the kind of
     * injector ({@code @ModifyArg}, {@code @ModifyVariable}, {@code @WrapWithCondition}, parameters of the method around the call...). {@code operations} has
     * the static {@code layer(Operation)} that converts what the mod passes on. Returns the handler with the game's type, null when none is needed.
     */
    static MethodNode bridge(ClassNode node, MethodNode m, CoremodHookBridges1201.Conversion c, String operations) {
        Type layer = Type.getObjectType(c.layer()), game = Type.getObjectType(c.vanilla()), out = Type.getReturnType(m.desc);
        Type[] params = Type.getArgumentTypes(m.desc);
        CoremodHookBridges1201.Conversion[] convert = new CoremodHookBridges1201.Conversion[params.length];
        boolean any = out.equals(layer);
        int operation = -1;
        for (int i = 0; i < params.length; i++) {
            if (params[i].equals(layer)) {
                params[i] = game;
                convert[i] = c;
                any = true;
            } else if (params[i].getDescriptor().equals("L" + OPERATION + ";")) {
                operation = i;
            }
        }
        if (!any) return null;
        return bridge(node, m, params, convert, out.equals(layer) ? c : null, out.equals(layer) ? game : out, operation, operations);
    }

    private static MethodNode bridge(ClassNode node, MethodNode m, Type[] params, CoremodHookBridges1201.Conversion[] convert,
            CoremodHookBridges1201.Conversion result, Type answer, int operation, String operations) {
        boolean isStatic = (m.access & ACC_STATIC) != 0;
        MethodNode b = new MethodNode(m.access, m.name, Type.getMethodDescriptor(answer, params), null,
                m.exceptions.toArray(String[]::new));
        int slot = 0;
        if (!isStatic) b.instructions.add(new VarInsnNode(ALOAD, slot++));
        for (int i = 0; i < params.length; i++) {
            b.instructions.add(new VarInsnNode(params[i].getOpcode(ILOAD), slot));
            slot += params[i].getSize();
            if (convert[i] != null) {
                b.instructions.add(new MethodInsnNode(INVOKESTATIC, convert[i].toLayerOwner(), convert[i].toLayer(),
                        "(L" + convert[i].vanilla() + ";)L" + convert[i].layer() + ";", false));
            } else if (i == operation) {
                b.instructions.add(new MethodInsnNode(INVOKESTATIC, operations, "layer", "(L" + OPERATION + ";)L" + OPERATION + ";", false));
            }
        }
        // the handler's own body, under another name and without what made it an injector
        String kept = m.name + "$legacyconnector$layer";
        b.instructions.add(new MethodInsnNode(isStatic ? INVOKESTATIC : INVOKESPECIAL, node.name, kept, m.desc, (node.access & ACC_INTERFACE) != 0));
        if (result != null) {
            b.instructions.add(new MethodInsnNode(INVOKESTATIC, result.toVanillaOwner(), result.toVanilla(),
                    "(L" + result.layer() + ";)L" + result.vanilla() + ";", false));
        }
        b.instructions.add(new InsnNode(answer.getOpcode(IRETURN)));
        b.maxLocals = slot;
        b.maxStack = slot + 2;
        b.visibleAnnotations = m.visibleAnnotations;
        b.invisibleAnnotations = m.invisibleAnnotations;
        b.visibleParameterAnnotations = m.visibleParameterAnnotations;
        b.invisibleParameterAnnotations = m.invisibleParameterAnnotations;
        b.visibleAnnotableParameterCount = m.visibleAnnotableParameterCount;
        b.invisibleAnnotableParameterCount = m.invisibleAnnotableParameterCount;
        m.name = kept;
        m.access = m.access & ~(ACC_PUBLIC | ACC_PROTECTED) | ACC_PRIVATE;
        m.visibleAnnotations = null;
        m.invisibleAnnotations = null;
        m.visibleParameterAnnotations = null;
        m.invisibleParameterAnnotations = null;
        return b;
    }

    /** The layer type the mod's code has for the game's {@code owner}, or null. */
    private static Type layerOf(String owner) {
        for (var c : CoremodHookBridges1201.CONVERSIONS) if (c.vanilla().equals(owner)) return Type.getObjectType(c.layer());
        return null;
    }

    private static CoremodHookBridges1201.Conversion conversion(Type handler, Type game) {
        if (handler.getSort() != Type.OBJECT || game.getSort() != Type.OBJECT) return null;
        for (var c : CoremodHookBridges1201.CONVERSIONS) if (c.layer().equals(handler.getInternalName()) && c.vanilla().equals(game.getInternalName())) return c;
        return null;
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }
}
