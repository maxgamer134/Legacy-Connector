package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The rows of {@code forward/fabric-1.20.1}, {@code -1.19.2}, {@code -1.18.2} and {@code -1.16.5}: Fabric API callbacks and calls of an old mod in the shape of the 1.21.1 API. */
class FabricApiRows1201Test {
    private static final String HELPERS = "org/kylebeep/legacyconnector/fabric/v1_20_1/";
    private static final Mc1201Tables OWN = Mc1201Tables.load(ForwardStage.F_1201);
    private static final Mc1201Tables CHAIN = Mc1201Tables.forSource("fabric-1.20.1");
    private static final Mc1201Tables OWN_1192 = Mc1201Tables.load(ForwardStage.F_1192);
    private static final Mc1201Tables CHAIN_1192 = Mc1201Tables.forSource("fabric-1.19.2");
    private static final Mc1201Tables OWN_1182 = Mc1201Tables.load(ForwardStage.F_1182);
    private static final Mc1201Tables CHAIN_1182 = Mc1201Tables.forSource("fabric-1.18.2");
    private static final Mc1201Tables CHAIN_1165 = Mc1201Tables.forSource("fabric-1.16.5");
    private static final Handle METAFACTORY = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                    + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    private static ClassNode cls(String... interfaces) {
        ClassNode n = new ClassNode();
        n.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "my/mod/Main", null, "java/lang/Object", interfaces);
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        n.methods.add(m);
        return m;
    }

    private static void migrate(ClassNode n, ClassNode... library) {
        migrate(CHAIN, n, library);
    }

    private static void migrate(Mc1201Tables chain, ClassNode n, ClassNode... library) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode l : library) h.add(l);
        h.add(n);
        Mc1201Migration.apply(n, h, chain);
    }

    private static void body(MethodNode m) {
        Type r = Type.getReturnType(m.desc);
        if (r.getSort() == Type.OBJECT) m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        else if (r.getSort() != Type.VOID) m.instructions.add(new InsnNode(Opcodes.ICONST_0));
        m.instructions.add(new InsnNode(r.getOpcode(Opcodes.IRETURN)));
    }

    private static boolean calls(MethodNode m, String owner, String name) {
        for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && c.owner.equals(owner) && c.name.equals(name)) return true;
        return false;
    }

    @Test
    void theShaderIdRewriteAnswersAStringAgain() {
        ClassNode n = cls();
        MethodNode m = method(n, Opcodes.ACC_STATIC, "run", "()V");
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "net/fabricmc/fabric/impl/client/rendering/FabricShaderProgram", "rewriteAsId",
                "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        migrate(n);
        assertTrue(calls(m, HELPERS + "FabricRemoved", "rewriteAsId"));
    }

    @Test
    void everyLambdaRowGivesTheNewShape() {
        everyLambdaRowGivesTheNewShape(OWN, CHAIN);
        everyLambdaRowGivesTheNewShape(OWN_1192, CHAIN_1192);
        everyLambdaRowGivesTheNewShape(OWN, CHAIN_1192);
        everyLambdaRowGivesTheNewShape(OWN_1192, CHAIN_1182);
        everyLambdaRowGivesTheNewShape(OWN_1192, CHAIN_1165);
    }

    private static void everyLambdaRowGivesTheNewShape(Mc1201Tables own, Mc1201Tables chain) {
        assertFalse(own.lambdas.isEmpty());
        for (String[] row : own.lambdas.values()) {
            ClassNode n = cls();
            body(method(n, Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "listener", row[2]));
            MethodNode init = method(n, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "init", "()L" + row[0] + ";");
            var lambda = new InvokeDynamicInsnNode(row[1], "()L" + row[0] + ";", METAFACTORY, Type.getMethodType(row[2]),
                    new Handle(Opcodes.H_INVOKESTATIC, n.name, "listener", row[2], false), Type.getMethodType(row[2]));
            init.instructions.add(lambda);
            init.instructions.add(new InsnNode(Opcodes.ARETURN));
            migrate(chain, n);
            int shape = row[3].indexOf('(');   // "newName(desc)": the interface's method got another name too
            assertEquals(Type.getMethodType(row[3].substring(shape)), lambda.bsmArgs[0], row[0]);
            assertEquals(shape > 0 ? row[3].substring(0, shape) : row[1], lambda.name, row[0]);
            Handle adapter = (Handle) lambda.bsmArgs[1];
            MethodNode made = n.methods.stream().filter(m -> m.name.equals(adapter.getName()) && m.desc.equals(adapter.getDesc())).findFirst().orElse(null);
            assertNotNull(made, row[0]);
            assertTrue(calls(made, n.name, "listener"), row[0]);
        }
    }

    @Test
    void aClassImplementingACallbackGetsTheNewMethod() {
        aClassImplementingACallbackGetsTheNewMethod(OWN, CHAIN);
        aClassImplementingACallbackGetsTheNewMethod(OWN_1192, CHAIN_1192);
        aClassImplementingACallbackGetsTheNewMethod(OWN_1182, CHAIN_1182);
    }

    private static void aClassImplementingACallbackGetsTheNewMethod(Mc1201Tables own, Mc1201Tables chain) {
        java.util.Set<String> interfaces = new java.util.HashSet<>();
        for (Mc1201Tables.Bridge b : own.bridges) {
            if (b.owner().startsWith("net/minecraft/")) continue;
            interfaces.add(b.owner());
            ClassNode n = cls(b.owner());
            body(method(n, Opcodes.ACC_PUBLIC, b.oldName(), b.oldDesc()));
            migrate(chain, n);
            MethodNode made = n.methods.stream().filter(m -> m.name.equals(b.newName()) && m.desc.equals(b.newDesc())).findFirst().orElse(null);
            assertNotNull(made, b.owner());
            if (b.ret() != null && b.ret().startsWith("self:")) { // answered by a helper that calls the old method through the interface the class gets
                String[] self = b.ret().split(":");
                int dot = self[1].lastIndexOf('.');
                assertTrue(calls(made, self[1].substring(0, dot), self[1].substring(dot + 1)), b.owner());
                assertTrue(n.interfaces.contains(self[2]), b.owner());
            } else {
                assertTrue(calls(made, n.name, b.oldName()), b.owner());
            }
        }
        for (String[] row : own.lambdas.values()) assertTrue(interfaces.contains(row[0]), "implemented by lambdas and by classes, a row in both tables: " + row[0]);
    }

    @Test
    void blocksAndItemsOf1192SayMaterialAndGroupInTheirSettings() {
        String block = "net/fabricmc/fabric/api/object/builder/v1/block/FabricBlockSettings", item = "net/fabricmc/fabric/api/item/v1/FabricItemSettings";
        String group = "net/minecraft/world/item/CreativeModeTab", material = "net/minecraft/world/level/material/Material";
        assertEquals("org/kylebeep/legacyconnector/fabric/v1_20_1/LegacyFabricItemSettings", CHAIN_1192.classes.get(item));
        ClassNode n = cls();
        MethodNode m = method(n, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "make", "(L" + material + ";L" + item + ";L" + group + ";)V");
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, block, "of", "(L" + material + ";)L" + block + ";", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        for (int i = 1; i < 3; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, item, "group", "(L" + group + ";)L" + item + ";", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        ClassNode renamed = new ClassNode();
        n.accept(new org.objectweb.asm.commons.ClassRemapper(renamed, new org.objectweb.asm.commons.SimpleRemapper(CHAIN_1192.classes)));
        migrate(CHAIN_1192, renamed);
        String helpers = "org/kylebeep/legacyconnector/fabric/v1_19_2/FabricObjects1192";
        assertTrue(calls(renamed.methods.get(0), helpers, "of"));
        assertTrue(calls(renamed.methods.get(0), helpers, "group"));
    }

    @Test
    void theApisDeprecatedBefore1201HaveStandInsInEveryLane() {
        for (Mc1201Tables chain : List.of(CHAIN, CHAIN_1192, CHAIN_1182, CHAIN_1165)) {
            assertEquals(HELPERS + "LegacyLootLoadingCallback", chain.classes.get("net/fabricmc/fabric/api/loot/v1/event/LootTableLoadingCallback"));
            assertEquals(HELPERS + "LegacyCommandCallback", chain.classes.get("net/fabricmc/fabric/api/command/v1/CommandRegistrationCallback"));
            assertEquals(HELPERS + "LegacyServerPacketRegistry", chain.classes.get("net/fabricmc/fabric/api/network/ServerSidePacketRegistry"));
            // ((FabricLootPool) pool).getEntries(): the interface is the pool itself, the method a helper
            String pool = chain.classes.get("net/fabricmc/fabric/api/loot/v1/FabricLootPool");
            ClassNode n = cls();
            MethodNode m = method(n, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "entries", "(L" + pool + ";)Ljava/util/List;");
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, pool, "getEntries", "()Ljava/util/List;", true));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            migrate(chain, n);
            assertTrue(calls(n.methods.get(0), HELPERS + "FabricLoot", "getEntries"));
        }
    }

    @Test
    void aFluidStorageOf1182KeepsItsOwnMethods() {
        String api = "net/fabricmc/fabric/api/transfer/v1/", storage = api + "fluid/base/SingleFluidStorage", variant = "L" + api + "fluid/FluidVariant;";
        ClassNode n = cls();
        n.superName = storage;
        body(method(n, Opcodes.ACC_PROTECTED, "getCapacity", "(" + variant + ")J"));
        MethodNode m = method(n, Opcodes.ACC_PUBLIC, "stored", "()" + variant);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, n.name, "fluidVariant", variant));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        migrate(CHAIN_1182, n);
        assertTrue(calls(m, "org/kylebeep/legacyconnector/fabric/v1_18_2/FabricTransfer1182", "variant"));
        assertTrue(n.methods.stream().anyMatch(b -> b.name.equals("getCapacity") && b.desc.equals("(L" + api + "storage/TransferVariant;)J")));
    }

    @Test
    void aBlockEntityOf1165WithClientDataSendsAndReadsIt() {
        String tag = "Lnet/minecraft/nbt/CompoundTag;", helpers = "org/kylebeep/legacyconnector/fabric/v1_16_5/";
        ClassNode n = cls(CHAIN_1165.classes.get("net/fabricmc/fabric/api/block/entity/BlockEntityClientSerializable"));
        assertEquals(List.of(helpers + "ClientSerializable"), n.interfaces);
        n.superName = "net/minecraft/world/level/block/entity/BlockEntity";
        body(method(n, Opcodes.ACC_PUBLIC, "toClientTag", "(" + tag + ")" + tag));
        body(method(n, Opcodes.ACC_PUBLIC, "fromClientTag", "(" + tag + ")V"));
        migrate(CHAIN_1165, n);
        for (String[] added : new String[][] {{"getUpdatePacket", "updatePacket"}, {"getUpdateTag", "updateTag"}, {"handleUpdateTag", "handleUpdateTag"}, {"onDataPacket", "dataPacket"}}) {
            assertTrue(n.methods.stream().anyMatch(m -> m.name.equals(added[0]) && calls(m, helpers + "FabricObjects1165", added[1])), added[0]);
        }
        ClassNode plain = cls();
        plain.superName = n.superName;
        migrate(CHAIN_1165, plain);
        assertTrue(plain.methods.isEmpty(), "a block entity without client data stays as it is");
    }

    @Test
    void aMessageByChannelIdGoesThroughTheHelper() {
        String api = "net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking";
        String send = "(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)V";
        ClassNode n = cls();
        MethodNode m = method(n, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tell", send);
        for (int i = 0; i < 3; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, api, "send", send, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        migrate(n);
        assertTrue(calls(m, HELPERS + "FabricNetworking", "send"));
        assertFalse(calls(m, api, "send"));
    }

    @Test
    void aComponentIsReadWithTheRegistries() {
        ClassNode synced = new ClassNode(); // the installed library's, whose class names the jar has by now
        synced.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, "org/ladysnake/cca/api/v3/component/sync/AutoSyncedComponent",
                null, "java/lang/Object", new String[] {"org/ladysnake/cca/api/v3/component/Component"});
        ClassNode n = cls(synced.name);
        String old = "(Lnet/minecraft/nbt/CompoundTag;)V";
        body(method(n, Opcodes.ACC_PUBLIC, "readFromNbt", old));
        body(method(n, Opcodes.ACC_PUBLIC, "writeToNbt", old));
        migrate(n, synced);
        for (String name : List.of("readFromNbt", "writeToNbt")) {
            MethodNode made = n.methods.stream().filter(m -> m.name.equals(name) && m.desc.contains("HolderLookup")).findFirst().orElse(null);
            assertNotNull(made, name);
            assertTrue(calls(made, n.name, name), name);
        }
    }

    @Test
    void theStageKeepsItsClassNamesForAnOlderOneInFront() {
        // a class moved: to a stand-in of this stage, or to the class of the same library or of Minecraft that has its shape now
        for (var row : OWN.classes.entrySet()) {
            String target = row.getValue();
            assertTrue(target.startsWith(HELPERS) || target.startsWith("org/ladysnake/cca/") || row.getKey().startsWith("net/fabricmc/")
                    && (target.startsWith("net/fabricmc/") || target.startsWith("net/minecraft/")), target);
            assertFalse(OWN.classes.containsKey(target), "a row's target is no other row's old name: " + target);
        }
        assertEquals(HELPERS + "ServerChannelHandler",
                CHAIN.classes.get("net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking$PlayChannelHandler"));
        assertEquals(List.of("fabric-1.20.1", "1.20.1"), ForwardStage.chainFrom("fabric-1.20.1").stream().map(ForwardStage::source).toList());
    }
}
