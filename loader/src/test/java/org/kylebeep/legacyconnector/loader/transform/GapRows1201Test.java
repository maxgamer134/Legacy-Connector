package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Rows for members the offline check found soft-linked in mods: where each call goes. */
class GapRows1201Test {
    private static final String MOD = "x/Mod";

    private static String translated(String source, int opcode, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.name = MOD;
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "test", "()V", null, null);
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 8;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        ForgeApiRewrites1201.apply(n, ForgeApiRewrites1201.table(source));
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        return String.join(", ", calls);
    }

    @Test
    void theFieldOfViewHookAsksWithTheSetting() {
        String hooks = "net/neoforged/neoforge/client/ClientHooks", args = "(Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/Camera;DD";
        assertEquals(hooks + ".getFieldOfView" + args + "Z)D", translated("1.18.2", Opcodes.INVOKESTATIC, hooks, "getFieldOfView", args + ")D"));
    }

    @Test
    void updateBurnsBuildsTheFuelTableAgain() {
        assertEquals("net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.invalidateCache()V",
                translated("1.18.2", Opcodes.INVOKESTATIC, "net/neoforged/neoforge/common/CommonHooks", "updateBurns", "()V"));
    }

    @Test
    void theBossBarHooksUnderTheir118Names() {
        String hooks = "net/neoforged/neoforge/client/ClientHooks", helper = "org/kylebeep/legacyconnector/v1_16_5/client/BossBar1165";
        String desc = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/platform/Window;)V";
        assertEquals(helper + ".bossBarRenderPost" + desc, translated("1.18.2", Opcodes.INVOKESTATIC, hooks, "renderBossEventPost", desc));
    }

    @Test
    void theBiomesOfAnAreaIn113() {
        String source = "net/minecraft/world/level/biome/BiomeSource", biome = "Lnet/minecraft/world/level/biome/Biome;";
        String helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/";
        assertEquals(helpers + "Biomes1132.biomes(L" + source + ";IIII)[" + biome,
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, source, "func_201535_a", "(IIII)[" + biome));
    }

    @Test
    void moveRelativeIn113() {
        String helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/";
        assertEquals(helpers + "Entity1132.moveRelative(Lnet/minecraft/world/entity/Entity;FFFF)V",
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, "net/minecraft/world/entity/Entity", "func_191958_b", "(FFFF)V"));
    }

    @Test
    void saveAllWorldsIn113() {
        String helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/";
        assertEquals(helpers + "World1132.saveAllWorlds(Lnet/minecraft/server/MinecraftServer;Z)V",
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, "net/minecraft/server/MinecraftServer", "func_71267_a", "(Z)V"));
    }

    @Test
    void theFieldOfViewHooksBefore118() {
        for (String source : List.of("1.14.4", "1.15.2", "1.16.5", "1.17.1")) {
            assertEquals("getFieldOfView", Forge1201Transformer.forgeMembers(source).get("net/minecraftforge/client/ForgeHooksClient.getFOVModifier"), source);
            assertEquals("getFieldOfViewModifier", Forge1201Transformer.forgeMembers(source).get("net/minecraftforge/client/ForgeHooksClient.getOffsetFOV"), source);
        }
    }

    @Test
    void theCollisionCheckAndMoveStateOf113() {
        String helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/World1132.";
        String desc = "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)Z";
        assertEquals(helpers + "unobstructed(Lnet/minecraft/world/level/CollisionGetter;" + desc,
                translated("1.13.2", Opcodes.INVOKEINTERFACE, "net/minecraft/world/level/CollisionGetter", "func_195584_a", "(" + desc));
        assertEquals(helpers + "updateMoveState(Lnet/minecraft/client/player/Input;)V",
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, "net/minecraft/client/player/Input", "func_78898_a", "()V"));
    }

    private static String translatedField(String source, int opcode, String owner, String name, String desc) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.name = MOD;
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>();
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "test", "()V", null, null);
        m.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(opcode, owner, name, desc));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 8;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        return String.join(", ", calls);
    }

    @Test
    void theEnchantmentSeedFieldOf113() {
        String menu = "net/minecraft/world/inventory/EnchantmentMenu", helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/World1132.";
        assertEquals(helpers + "enchantmentSeed(L" + menu + ";)I", translatedField("1.13.2", Opcodes.GETFIELD, menu, "enchantmentSeed", "I"));
        assertEquals(helpers + "setEnchantmentSeed(L" + menu + ";I)V", translatedField("1.13.2", Opcodes.PUTFIELD, menu, "enchantmentSeed", "I"));
    }

    @Test
    void theListEntriesFieldOf113() {
        String list = "net/minecraft/client/gui/components/AbstractSelectionList";
        assertEquals("org/kylebeep/legacyconnector/v1_13_2/migrate/World1132.listEntries(L" + list + ";)Ljava/util/List;",
                translatedField("1.13.2", Opcodes.GETFIELD, list, "field_195087_v", "Ljava/util/List;"));
    }

    @Test
    void theRenderersDispatcherReadThroughTheModsOwnClass() {
        String dispatcher = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;";
        String standIn = "org/kylebeep/legacyconnector/v1_16_5/migrate/BlockEntityRenderer1165";
        for (String source : List.of("1.13.2", "1.14.4")) {
            ClassNode n = new ClassNode();
            n.version = Opcodes.V17;
            n.name = MOD;
            n.superName = standIn;
            n.interfaces = new ArrayList<>();
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "test", "()V", null, null);
            org.objectweb.asm.tree.FieldInsnNode read = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, MOD, "blockEntityRenderDispatcher", dispatcher);
            m.instructions.add(read);
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 8;
            m.maxLocals = 1;
            n.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(n);
            Mc1201Migration.apply(n, h, Mc1201Tables.forSource(source));
            assertEquals("renderer", read.name, source);
        }
    }

    @Test
    void anyListEntryOf113HasAPlace() {
        for (String entry : List.of("AbstractSelectionList$Entry", "ObjectSelectionList$Entry", "ContainerObjectSelectionList$Entry")) {
            assertEquals("org/kylebeep/legacyconnector/v1_13_2/migrate/Gui1132.entryY(Ljava/lang/Object;)I",
                    translated("1.13.2", Opcodes.INVOKEVIRTUAL, "net/minecraft/client/gui/components/" + entry, "func_195001_c", "()I"), entry);
        }
    }

    @Test
    void thePortalFrameOf114() {
        String block = "net/minecraft/world/level/block/NetherPortalBlock";
        String desc = "Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/portal/PortalShape;";
        for (String source : List.of("1.13.2", "1.14.4")) {
            assertEquals("org/kylebeep/legacyconnector/v1_14_4/migrate/Leftovers1144.emptyPortal(L" + block + ";" + desc,
                    translated(source, Opcodes.INVOKEVIRTUAL, block, "isPortal", "(" + desc), source);
        }
    }

    @Test
    void theChunkQuestionsOf113() {
        String helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/World1132.";
        assertEquals(helpers + "chunk(Lnet/minecraft/server/level/ServerChunkCache;IIZZ)Lnet/minecraft/world/level/chunk/LevelChunk;", translated("1.13.2",
                Opcodes.INVOKEVIRTUAL, "net/minecraft/server/level/ServerChunkCache", "func_186025_d", "(IIZZ)Lnet/minecraft/world/level/chunk/LevelChunk;"));
        assertEquals(helpers + "chunkLoaded(Lnet/minecraft/world/level/LevelReader;IIZ)Z",
                translated("1.13.2", Opcodes.INVOKEINTERFACE, "net/minecraft/world/level/LevelAccessor", "func_175680_a", "(IIZ)Z"));
        assertEquals(helpers + "chunkExists(Lnet/minecraft/world/level/LevelReader;II)Z",
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, "net/minecraft/server/level/WorldGenRegion", "func_201678_a", "(II)Z"));
    }

    @Test
    void theAreaLightAndPlayerQuestionsOf113() {
        String helpers = "org/kylebeep/legacyconnector/v1_13_2/migrate/World1132.";
        String level = "net/minecraft/world/level/Level";
        assertEquals(helpers + "areaLoaded(Lnet/minecraft/world/level/LevelReader;IIIIIIZ)Z",
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, level, "func_175663_a", "(IIIIIIZ)Z"));
        String light = "Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I";
        assertEquals(helpers + "lightFor(Lnet/minecraft/world/level/BlockAndTintGetter;" + light,
                translated("1.13.2", Opcodes.INVOKEVIRTUAL, level, "func_175705_a", "(" + light));
        String player = "Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;";
        assertEquals(helpers + "closestPlayer(Lnet/minecraft/world/level/EntityGetter;" + player,
                translated("1.13.2", Opcodes.INVOKEINTERFACE, "net/minecraft/world/level/LevelAccessor", "func_72890_a", "(" + player));
    }

    @Test
    void theLitItemDrawOf114() {
        String hooks = "net/neoforged/neoforge/client/ClientHooks";
        String desc = "(Lnet/minecraft/client/renderer/entity/ItemRenderer;Lnet/minecraft/client/resources/model/BakedModel;ILnet/minecraft/world/item/ItemStack;)V";
        assertEquals("org/kylebeep/legacyconnector/v1_14_4/migrate/Draw1144.renderLitItem" + desc,
                translated("1.14.4", Opcodes.INVOKESTATIC, hooks, "renderLitItem", desc));
    }

    @Test
    void theCompositeModelsPartDataOf115() {
        String data = "net/neoforged/neoforge/client/model/CompositeModel$Data";
        String desc = "(Ljava/lang/String;Lnet/neoforged/neoforge/client/model/data/ModelData;)V";
        assertEquals("org/kylebeep/legacyconnector/v1_15_2/client/Submodels1152.put(L" + data + ";" + desc.substring(1),
                translated("1.15.2", Opcodes.INVOKEVIRTUAL, data, "putSubmodelData", desc));
    }

    @Test
    void mobsMadeWithTheWorldAloneIn113() {
        String level = "(Lnet/minecraft/world/level/Level;)V";
        String made = translated("1.13.2", Opcodes.INVOKESPECIAL, "net/minecraft/world/entity/animal/Chicken", "<init>", level);
        assertEquals("org/kylebeep/legacyconnector/v1_13_2/migrate/MobTypes1132.chicken()Lnet/minecraft/world/entity/EntityType;, "
                + "net/minecraft/world/entity/animal/Chicken.<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V", made);
    }
}
