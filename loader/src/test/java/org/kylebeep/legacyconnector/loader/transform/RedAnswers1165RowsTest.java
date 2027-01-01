package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Calls of 1.16.5 to 1.20.1 that the game answered differently or no longer has: the type of a point of interest, a piece as a tag, the shown statistics. */
class RedAnswers1165RowsTest implements Opcodes {
    private static final Mc1201Tables OLD = Mc1201Tables.loadChain(ForwardStage.chainFrom("1.16.5"));
    private static final String LAYER = "org/kylebeep/legacyconnector/";

    /** What an instance call without the owner's own class around it becomes: {@code owner.name desc}. */
    private static String called(Mc1201Tables tables, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Asker";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "ask", "(L" + owner + ";" + desc.substring(1), null, null);
        int args = Type.getArgumentTypes(m.desc).length;
        for (int i = 0; i < args; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, owner, name, desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = m.maxLocals = args;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), tables);
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) return c.owner + "." + c.name + " " + c.desc;
        return "none";
    }

    @Test
    void theTypeAtAPlaceIsATypeNotItsHolder() {
        String manager = "net/minecraft/world/entity/ai/village/poi/PoiManager", desc = "(Lnet/minecraft/core/BlockPos;)Ljava/util/Optional;";
        assertEquals(LAYER + "v1_18_2/migrate/PoiTypes1182.typeAt (L" + manager + ";" + desc.substring(1), called(OLD, manager, "getType", desc));
        assertEquals(manager + ".getType " + desc, called(Mc1201Tables.get(), manager, "getType", desc), "1.20.1 mods read the holder");
    }

    @Test
    void aPieceIsWrittenWithoutAContext() {
        String piece = "net/minecraft/world/level/levelgen/structure/StructurePiece", desc = "()Lnet/minecraft/nbt/CompoundTag;";
        assertEquals(LAYER + "v1_16_5/world/Structures1165.createTag (L" + piece + ";" + desc.substring(1), called(OLD, piece, "createTag", desc));
    }

    @Test
    void theShownStatisticsAreRead() {
        String screen = "net/minecraft/client/gui/screens/achievement/StatsScreen", desc = "()Lnet/minecraft/client/gui/components/ObjectSelectionList;";
        assertEquals(LAYER + "v1_20_1/migrate/StatsScreens1201.activeList (L" + screen + ";" + desc.substring(1), called(Mc1201Tables.get(), screen, "getActiveList", desc));
    }

    /** Forge 36 and 40 posted it when the atlases and the manager were ready; 1.21.1's event for that is BakingCompleted. */
    @Test
    void theBakeEventIsTheOneAfterTheUpload() {
        for (String v : new String[] {"1.13.2", "1.16.5", "1.17.1", "1.18.2"}) {
            assertEquals("net/minecraftforge/client/event/ModelEvent$BakingCompleted", Forge1201Transformer.forgeClasses(v).get("net/minecraftforge/client/event/ModelBakeEvent"), v);
            assertEquals(LAYER + "v1_18_2/client/model/BakedModelWrapper1182", Forge1201Transformer.forgeClasses(v).get("net/minecraftforge/client/model/BakedModelWrapper"), v);
        }
        String event = "net/neoforged/neoforge/client/event/ModelEvent$BakingCompleted", desc = "()Lnet/minecraft/client/resources/model/ModelBakery;";
        assertEquals(LAYER + "v1_16_5/client/model/Models1165.getModelLoader (L" + event + ";" + desc.substring(1), called(OLD, event, "getModelLoader", desc));
    }

    /** A mod's wrapper is still known as a model: its old methods get their bridges. */
    @Test
    void aWrapperOfTheLayersIsAModel() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Painted";
        n.superName = LAYER + "v1_18_2/client/model/BakedModelWrapper1182";
        MethodNode quads = new MethodNode(ACC_PUBLIC, "getQuads", "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Ljava/util/Random;"
                + "Lnet/neoforged/neoforge/client/model/data/ModelData;)Ljava/util/List;", null, null);
        quads.instructions.add(new InsnNode(ACONST_NULL));
        quads.instructions.add(new InsnNode(ARETURN));
        quads.maxStack = 1;
        quads.maxLocals = 5;
        n.methods.add(quads);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.forSource("1.18.2"));
        assertEquals(1L, n.methods.stream().filter(m -> m.name.equals("getQuads") && m.desc.contains("RenderType;)")).count());
    }

    @Test
    void thePacketsTagIsAskedFromTheLayer() {
        String packet = "net/minecraft/network/protocol/game/ClientboundBlockEntityDataPacket", desc = "()Lnet/minecraft/nbt/CompoundTag;";
        String wanted = LAYER + "v1_17_1/migrate/BlockEntities1171.getTag (L" + packet + ";" + desc.substring(1);
        assertEquals(wanted, called(OLD, packet, "getTag", desc));
        assertEquals(wanted, called(Mc1201Tables.loadChain(ForwardStage.chainFrom("1.18.1")), packet, "getTag", desc));
        assertEquals(LAYER + "v1_20_1/migrate/ApiCompat.blockEntityTag (L" + packet + ";" + desc.substring(1), called(Mc1201Tables.get(), packet, "getTag", desc),
                "1.18.2 and later name a type, no number");
    }

    @Test
    void aSavedStorageIsOnTheDisk() {
        String storage = "net/minecraft/world/level/storage/DimensionDataStorage";
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Saver";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "save", "(L" + storage + ";)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, storage, "save", "()V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.get());
        assertEquals("saveStorage", ((MethodInsnNode) m.instructions.get(1)).name);
    }
}
