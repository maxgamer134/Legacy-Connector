package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** {@link ValueAdapters1201}: a holder that reaches a {@code Supplier} slot and a reader that reaches a {@code Function} slot are adapted; other uses stay. */
class ValueAdapters1201Test implements Opcodes {
    private static final String REF = "Lnet/minecraft/core/Holder$Reference;";
    private static final String SUP = "Ljava/util/function/Supplier;";

    private static FieldInsnNode click() {
        return new FieldInsnNode(GETSTATIC, "net/minecraft/sounds/SoundEvents", "UI_BUTTON_CLICK", REF);
    }

    private static boolean wrappedAfter(MethodNode m, AbstractInsnNode producer) {
        return producer.getNext() instanceof MethodInsnNode c && c.owner.endsWith("/HolderCompat") && c.name.equals("supplier");
    }

    @Test
    void aHolderStoredInASupplierFieldIsWrapped() {
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        FieldInsnNode get = click();
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(get);
        m.instructions.add(new FieldInsnNode(PUTFIELD, "mod/Button", "clickSound", SUP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        assertEquals(1, ValueAdapters1201.apply("mod/Button", m));
        assertTrue(wrappedAfter(m, get));
    }

    @Test
    void aHolderPassedAsASupplierArgumentIsWrapped() {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "sounds", "(Lmod/Builder;)V", null, null);
        FieldInsnNode get = click();
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(get);
        m.instructions.add(new org.objectweb.asm.tree.LdcInsnNode(1f));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Builder", "playExisting", "(" + SUP + "F)Lmod/Builder;", false));
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 3;
        m.maxLocals = 1;
        assertEquals(1, ValueAdapters1201.apply("mod/Sounds", m));
        assertTrue(wrappedAfter(m, get));
    }

    @Test
    void aHolderUsedAsAHolderOrCopiedStays() {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "keep", "(Lmod/Builder;)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(click());
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Builder", "holder", "(Lnet/minecraft/core/Holder;)V", false));
        // a copy (stored, loaded back) that reaches a Supplier slot: its source is the load, not the field read
        m.instructions.add(click());
        m.instructions.add(new VarInsnNode(ASTORE, 1));
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Builder", "sup", "(" + SUP + ")V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        assertEquals(0, ValueAdapters1201.apply("mod/Keep", m));
    }

    @Test
    void aHolderReturnedAsASupplierIsWrapped() {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "sound", "()" + SUP, null, null);
        FieldInsnNode get = click();
        m.instructions.add(get);
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 0;
        assertEquals(1, ValueAdapters1201.apply("mod/Sounds", m));
        assertTrue(wrappedAfter(m, get));
    }

    @Test
    void aReaderParameterKeptAsAFunctionIsAdapted() {
        // createMessageType(int id, Class type, Reader reader) { return new MessageType(id, type, reader); } with MessageType(int, Class, Function)
        String dec = "Lnet/minecraft/network/codec/StreamDecoder;";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "create", "(ILjava/lang/Class;" + dec + ")Lmod/MessageType;", null, null);
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(NEW, "mod/MessageType"));
        m.instructions.add(new InsnNode(DUP));
        m.instructions.add(new VarInsnNode(ILOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        VarInsnNode reader = new VarInsnNode(ALOAD, 2);
        m.instructions.add(reader);
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "mod/MessageType", "<init>", "(ILjava/lang/Class;Ljava/util/function/Function;)V", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 5;
        m.maxLocals = 3;
        assertEquals(1, ValueAdapters1201.apply("mod/Network", m));
        assertTrue(reader.getNext() instanceof MethodInsnNode c && c.name.equals("readerAsFunction"));
    }

    @Test
    void aReaderPassedAsAReaderStays() {
        String dec = "Lnet/minecraft/network/codec/StreamDecoder;";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "read", "(Lnet/minecraft/network/FriendlyByteBuf;" + dec + ")Ljava/util/List;", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "net/minecraft/network/FriendlyByteBuf", "readList", "(" + dec + ")Ljava/util/List;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        assertEquals(0, ValueAdapters1201.apply("mod/Network", m));
    }

    @Test
    void aWriterKeptAsABiConsumerIsAdapted() {
        String enc = "Lnet/minecraft/network/codec/StreamEncoder;";
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "(" + enc + ")V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        VarInsnNode writer = new VarInsnNode(ALOAD, 1);
        m.instructions.add(writer);
        m.instructions.add(new FieldInsnNode(PUTFIELD, "mod/MessageType", "writer", "Ljava/util/function/BiConsumer;"));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 2;
        assertEquals(1, ValueAdapters1201.apply("mod/MessageType", m));
        assertTrue(writer.getNext() instanceof MethodInsnNode c && c.name.equals("writerAsBiConsumer"));
    }

    /** {@code stacks.filter(input)} of a command: 1.20.1's input was the predicate. The same with a text of 1.15.2 as the iterable of its parts. */
    @Test
    void anItemInputAndATextBecomeWhatTheyWere() {
        for (String[] row : new String[][] {{"net/minecraft/commands/arguments/item/ItemInput", "java/util/function/Predicate", "itemInputPredicate"},
                {"net/minecraft/network/chat/Component", "java/lang/Iterable", "iterable"}}) {
            MethodNode m = new MethodNode(ACC_PRIVATE | ACC_STATIC, "lambda$remove$7", "(Lmod/Stacks;L" + row[0] + ";)V", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            VarInsnNode input = new VarInsnNode(ALOAD, 1);
            m.instructions.add(input);
            m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, "mod/Stacks", "take", "(L" + row[1] + ";)V", false));
            m.instructions.add(new InsnNode(RETURN));
            m.maxStack = 2;
            m.maxLocals = 2;
            assertEquals(1, ValueAdapters1201.apply("mod/Command", m), row[0]);
            assertTrue(input.getNext() instanceof MethodInsnNode c && c.name.equals(row[2]) && c.desc.equals("(Ljava/lang/Object;)L" + row[1] + ";"), row[0]);
        }
    }
}
