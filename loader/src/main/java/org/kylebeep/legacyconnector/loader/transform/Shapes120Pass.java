package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 1.20.2 to 1.20.4: methods of the game's and NeoForge's interfaces that changed their shape since. A mod's class implements the old one, so the class loads,
 * the link check is silent and the first call is an {@code AbstractMethodError} (a player's MCreator variables cannot be saved, so the world cannot be).
 * Each implementor gets today's method over its own; NeoForge's {@code INBTSerializable} (no registry provider up to 1.20.4) is replaced by the layer's
 * facade of the same shape, which is also a NeoForge one.
 */
final class Shapes120Pass {
    private static final String HELPERS = "org/kylebeep/legacyconnector/v1_20_1/migrate/Shapes120";
    static final String NEO_SERIALIZABLE = "net/neoforged/neoforge/common/util/INBTSerializable";
    static final String FACADE = "legacyconnector/v1_20_1/net/minecraftforge/common/util/INBTSerializable";
    private static final String NEO = "net/neoforged/neoforge/";
    private static final String TAG = "Lnet/minecraft/nbt/Tag;";
    private static final String PROVIDER = "Lnet/minecraft/core/HolderLookup$Provider;";
    private static final String HOLDER = "L" + NEO + "attachment/IAttachmentHolder;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String BUF = "Lnet/minecraft/network/FriendlyByteBuf;";
    private static final String REGISTRY_BUF = "Lnet/minecraft/network/RegistryFriendlyByteBuf;";
    private static final String CODEC = "()Lcom/mojang/serialization/Codec;";
    private static final String MAP_CODEC = "()Lcom/mojang/serialization/MapCodec;";
    private static final String STREAM_CODEC = "()Lnet/minecraft/network/codec/StreamCodec;";
    private static final String RECIPE_SERIALIZER = "net/minecraft/world/item/crafting/RecipeSerializer";
    private static final String ARROW = "net/minecraft/world/entity/projectile/AbstractArrow";
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String[] CODEC_TYPES = {NEO + "common/conditions/ICondition", NEO + "common/loot/IGlobalLootModifier", NEO + "common/world/BiomeModifier",
            NEO + "common/world/StructureModifier"};

    private Shapes120Pass() {}

    /** {@code neoForge}: a NeoForge jar, whose names are NeoForge's own (a Forge jar's already point at the layer's classes of the old shape). */
    static int apply(ClassNode node, Mc1201Hierarchy hierarchy, boolean neoForge) {
        int n = 0;
        boolean concrete = (node.access & Opcodes.ACC_INTERFACE) == 0;
        if (neoForge) {
            n += serializable(node);
            if (concrete) n += savedOverrides(node, hierarchy);
            if (is(node, NEO + "attachment/IAttachmentSerializer", hierarchy)) n += attachmentSerializer(node);
            if (is(node, NEO + "attachment/IAttachmentCopyHandler", hierarchy) && has(node, "copy", "(" + HOLDER + OBJECT + ")" + OBJECT)) {
                n += delegate(node, "copy", "(" + OBJECT + HOLDER + PROVIDER + ")" + OBJECT, "(" + HOLDER + OBJECT + ")" + OBJECT, 2, 1);
            }
            if (is(node, NEO + "entity/IEntityWithComplexSpawn", hierarchy)) {
                for (String name : new String[] {"writeSpawnData", "readSpawnData"}) {
                    if (has(node, name, "(" + BUF + ")V")) n += delegate(node, name, "(" + REGISTRY_BUF + ")V", "(" + BUF + ")V", 1);
                }
            }
            for (String type : CODEC_TYPES) {
                if (is(node, type, hierarchy)) n += mapCodec(node);
            }
        }
        if (is(node, RECIPE_SERIALIZER, hierarchy) && has(node, "codec", CODEC) && !has(node, "codec", MAP_CODEC)) {
            n += mapCodec(node);
            if (!has(node, "streamCodec", STREAM_CODEC)) {
                MethodNode m = method(node, "streamCodec", STREAM_CODEC);
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "streamCodec", "(" + OBJECT + ")Lnet/minecraft/network/codec/StreamCodec;", false));
                m.instructions.add(new InsnNode(Opcodes.ARETURN));
                n++;
            }
        }
        // 1.20.5 asks an arrow for the stack it is picked up as when nobody names one; up to 1.20.4 there was no such method
        // (one that overrides getPickupItem gets its own item there from the 1.20.1 bridge)
        if (concrete && ARROW.equals(node.superName) && !has(node, "getDefaultPickupItem", "()L" + STACK + ";") && !has(node, "getPickupItem", "()L" + STACK + ";")) {
            MethodNode m = method(node, "getDefaultPickupItem", "()L" + STACK + ";");
            m.instructions.add(new TypeInsnNode(Opcodes.NEW, STACK));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            m.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraft/world/item/Items", "ARROW", "Lnet/minecraft/world/item/Item;"));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, STACK, "<init>", "(Lnet/minecraft/world/level/ItemLike;)V", false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            m.maxStack = 3;
            n++;
        }
        return n;
    }

    /** The interface itself becomes the layer's; calls through NeoForge's name go to a helper that also takes NeoForge's own objects. */
    private static int serializable(ClassNode node) {
        int n = 0;
        int at = node.interfaces.indexOf(NEO_SERIALIZABLE);
        if (at >= 0) {
            node.interfaces.set(at, FACADE);
            if (node.signature != null) node.signature = node.signature.replace("L" + NEO_SERIALIZABLE + "<", "L" + FACADE + "<");
            n++;
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call) || !call.owner.equals(NEO_SERIALIZABLE) || call.getOpcode() != Opcodes.INVOKEINTERFACE) continue;
                if (call.name.equals("serializeNBT") && call.desc.equals("()" + TAG)) {
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "serializeNbt", "(" + OBJECT + ")" + TAG, false));
                    n++;
                } else if (call.name.equals("deserializeNBT") && call.desc.equals("(" + TAG + ")V")) {
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPERS, "deserializeNbt", "(" + OBJECT + TAG + ")V", false));
                    n++;
                }
            }
        }
        return n;
    }

    /**
     * A mod's {@code ItemStackHandler} or {@code EnergyStorage} that overrides the old {@code serializeNBT()}: NeoForge saves through the provider method the
     * base class already has, so the override would be passed over. Today's method calls it, and its own {@code super} call (already a helper that calls
     * today's method, which would loop) goes to the base class directly.
     */
    private static int savedOverrides(ClassNode node, Mc1201Hierarchy hierarchy) {
        boolean items = is(node, ClassShape1201.ITEM_HANDLER, hierarchy);
        if (!items && !is(node, ClassShape1201.ENERGY_STORAGE, hierarchy)) return 0;
        String tag = items ? "Lnet/minecraft/nbt/CompoundTag;" : TAG;
        int n = 0;
        for (MethodNode m : new ArrayList<>(node.methods)) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) continue;
            if (items) n += superDirect(node, m);
            if (m.name.equals("serializeNBT") && m.desc.equals("()" + tag) && !has(node, "serializeNBT", "(" + PROVIDER + ")" + tag)) {
                n += delegate(node, "serializeNBT", "(" + PROVIDER + ")" + tag, "()" + tag);
            } else if (m.name.equals("deserializeNBT") && m.desc.equals("(" + tag + ")V") && !has(node, "deserializeNBT", "(" + PROVIDER + tag + ")V")) {
                n += delegate(node, "deserializeNBT", "(" + PROVIDER + tag + ")V", "(" + tag + ")V", 2);
            }
        }
        return n;
    }

    private static int superDirect(ClassNode node, MethodNode m) {
        int n = 0;
        String compound = "Lnet/minecraft/nbt/CompoundTag;";
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.equals(ForgeApiRewrites1201.HELPERS)) continue;
            String registries = "()" + PROVIDER;
            if (call.name.equals("superItemHandlerSerialize")) {
                // handler on the stack: handler.super.serializeNBT(registries())
                m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, ForgeApiRewrites1201.HELPERS, "registries", registries, false));
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, "serializeNBT", "(" + PROVIDER + ")" + compound, false));
            } else if (call.name.equals("superItemHandlerDeserialize")) {
                // handler, tag: the provider goes between them
                m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, ForgeApiRewrites1201.HELPERS, "registries", registries, false));
                m.instructions.insertBefore(call, new InsnNode(Opcodes.SWAP));
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, "deserializeNBT", "(" + PROVIDER + compound + ")V", false));
            } else {
                continue;
            }
            m.maxStack += 1;
            n++;
        }
        return n;
    }

    private static int attachmentSerializer(ClassNode node) {
        int n = 0;
        if (has(node, "write", "(" + OBJECT + ")" + TAG)) n += delegate(node, "write", "(" + OBJECT + PROVIDER + ")" + TAG, "(" + OBJECT + ")" + TAG, 1);
        String read = "(" + HOLDER + TAG + PROVIDER + ")" + OBJECT;
        if (has(node, "read", "(" + HOLDER + TAG + ")" + OBJECT)) n += delegate(node, "read", read, "(" + HOLDER + TAG + ")" + OBJECT, 1, 2);
        else if (has(node, "read", "(" + TAG + ")" + OBJECT)) n += delegate(node, "read", read, "(" + TAG + ")" + OBJECT, 2);
        return n;
    }

    /** {@code codec()} answering a {@code MapCodec}, from the class's own {@code Codec} one. */
    private static int mapCodec(ClassNode node) {
        if (!has(node, "codec", CODEC) || has(node, "codec", MAP_CODEC)) return 0;
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        MethodNode m = method(node, "codec", MAP_CODEC);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, node.name, "codec", CODEC, itf));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/mojang/serialization/MapCodec", "assumeMapUnsafe",
                "(Lcom/mojang/serialization/Codec;)Lcom/mojang/serialization/MapCodec;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        return 1;
    }

    /**
     * Adds {@code name desc} calling the class's own {@code name target}. {@code params}: for each parameter of the target, which parameter of the new method
     * (counted from 1) it gets; none: the target takes nothing.
     */
    private static int delegate(ClassNode node, String name, String desc, String target, int... params) {
        if (has(node, name, desc)) return 0;
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        MethodNode m = method(node, name, desc);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int p : params) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, p));
        m.instructions.add(new MethodInsnNode(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, node.name, name, target, itf));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        return 1;
    }

    private static MethodNode method(ClassNode node, String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        int slots = Type.getArgumentsAndReturnSizes(desc) >> 2;
        m.maxStack = slots + 1;
        m.maxLocals = slots;
        node.methods.add(m);
        return m;
    }

    private static boolean is(ClassNode node, String ancestor, Mc1201Hierarchy hierarchy) {
        List<String> supers = new ArrayList<>(node.interfaces);
        if (node.superName != null) supers.add(node.superName);
        for (String s : supers) {
            if (s.equals(ancestor) || hierarchy != null && hierarchy.isSubclassOf(s, ancestor)) return true;
        }
        return false;
    }

    private static boolean has(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return true;
        return false;
    }
}
