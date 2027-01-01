package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** 1.20.1 members that had no answer: a mod's override or call of each reaches the layer, with the real tables. */
class Gaps1201RowsTest implements Opcodes {
    private static final String MIGRATE = "org/kylebeep/legacyconnector/v1_20_1/migrate/";

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    private static void apply(ClassNode n) {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
    }

    private static ClassNode overriding(String owner, String name, String desc, int ret) {
        ClassNode n = cls("test/Mod_" + name, owner);
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new InsnNode(ret == IRETURN ? ICONST_0 : ACONST_NULL));
        m.instructions.add(new InsnNode(ret));
        n.methods.add(m);
        return n;
    }

    /** The calls left in a method that loads its parameter and runs the instruction. */
    private static List<MethodInsnNode> run(String parameter, AbstractInsnNode instruction) {
        ClassNode n = cls("test/Caller", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "(L" + parameter + ";)V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        m.instructions.add(instruction);
        m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2;
        m.maxLocals = 1;
        n.methods.add(m);
        apply(n);
        List<MethodInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c);
        return out;
    }

    private static void goesTo(String helper, String name, String owner, int op, String member, String desc) {
        List<MethodInsnNode> calls = run(owner, new MethodInsnNode(op, owner, member, desc, op == INVOKEINTERFACE));
        assertTrue(calls.stream().anyMatch(c -> c.owner.equals(MIGRATE + helper) && c.name.equals(name)), owner + "." + member + " -> " + helper + "." + name);
    }

    @Test
    void aListenersRegistryAccessOverrideKeepsRunning() {
        String owner = "net/minecraft/client/multiplayer/ClientPacketListener";
        ClassNode n = overriding(owner, "registryAccess", "()Lnet/minecraft/core/RegistryAccess;", ARETURN);
        apply(n);
        MethodNode bridge = n.methods.stream().filter(m -> m.name.equals("registryAccess") && m.desc.equals("()Lnet/minecraft/core/RegistryAccess$Frozen;"))
                .findFirst().orElse(null);
        assertNotNull(bridge);
        boolean frozen = false;
        for (AbstractInsnNode in : bridge.instructions) if (in instanceof MethodInsnNode c && c.name.equals("frozen")) frozen = true;
        assertTrue(frozen);
    }

    @Test
    void aPlayerClassWithItsOwnSkinGettersIsMarked() {
        String location = "()Lnet/minecraft/resources/ResourceLocation;";
        String[][] cases = {{"getSkinTextureLocation", location, "LegacySkinTexture1201"}, {"getCloakTextureLocation", location, "LegacyCloakTexture1201"},
                {"isCapeLoaded", "()Z", "LegacyCapeLoaded1201"}, {"getModelName", "()Ljava/lang/String;", "LegacyModelName1201"}};
        for (String[] c : cases) {
            ClassNode n = overriding("net/minecraft/client/player/LocalPlayer", c[0], c[1], c[1].equals("()Z") ? IRETURN : ARETURN);
            apply(n);
            assertTrue(n.interfaces.contains(MIGRATE + c[2]), c[0]);
        }
    }

    @Test
    void aSuperCallOfASkinGetterAsksTheGame() {
        goesTo("LegacyPlayerSkin1201", "gameTexture", "net/minecraft/client/player/AbstractClientPlayer", INVOKESPECIAL,
                "getSkinTextureLocation", "()Lnet/minecraft/resources/ResourceLocation;");
        goesTo("LegacyPlayerSkin1201", "gameCapeLoaded", "net/minecraft/client/player/AbstractClientPlayer", INVOKESPECIAL, "isCapeLoaded", "()Z");
    }

    @Test
    void removedPredicateAndCodecCallsGoToHelpers() {
        goesTo("EntitySubPredicateCompat1201", "type", "net/minecraft/advancements/critereon/EntitySubPredicate", INVOKEINTERFACE, "type",
                "()L" + MIGRATE + "LegacyEntitySubPredicate1201$Type;");
        goesTo("EntitySubPredicateCompat1201", "serializeCustomData", "net/minecraft/advancements/critereon/EntitySubPredicate", INVOKEINTERFACE,
                "serializeCustomData", "()Lcom/google/gson/JsonObject;");
        String codec = "()Lcom/mojang/serialization/Codec;";
        goesTo("LootGaps1201", "modifierCodec", "net/neoforged/neoforge/common/loot/IGlobalLootModifier", INVOKEINTERFACE, "codec", codec);
        goesTo("LootGaps1201", "particleCodec", "net/minecraft/core/particles/ParticleType", INVOKEVIRTUAL, "codec", codec);
        goesTo("LootGaps1201", "simpleParticleCodec", "net/minecraft/core/particles/SimpleParticleType", INVOKESPECIAL, "codec", codec);
    }

    /** The one call left of {@code super.name()} in a class whose parent belongs to a library nobody has. */
    private static MethodInsnNode superThroughUnknown(String name, String desc) {
        List<MethodInsnNode> calls = supersThroughUnknown("1.20.1", name, desc);
        assertEquals(1, calls.size(), name);
        return calls.get(0);
    }

    private static List<MethodInsnNode> supersThroughUnknown(String source, String name, String desc) {
        ClassNode n = cls("test/OfALibrary", "absent/library/Base");
        MethodNode m = new MethodNode(ACC_PUBLIC, "ask", "()V", null, null);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        int parameters = org.objectweb.asm.Type.getArgumentTypes(desc).length; // objects only
        for (int i = 0; i < parameters; i++) m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, "absent/library/Base", name, desc, false));
        if (desc.endsWith("D")) m.instructions.add(new InsnNode(POP2));
        else if (!desc.endsWith("V")) m.instructions.add(new InsnNode(POP));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 2 + parameters;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n), Mc1201Tables.forSource(source));
        List<MethodInsnNode> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c);
        return calls;
    }

    /** Rows for one class of the game, by helper or by renaming the call where it stands: a library's own class may well have these methods, and has them by the old name. */
    @Test
    void aSuperCallIntoAnUnknownLibraryIsNotRenamedInPlace() {
        String tag = "Lnet/minecraft/nbt/CompoundTag;";
        for (String[] c : new String[][] {{"1.17.1", "save", "(" + tag + ")" + tag}, {"1.18.1", "save", "(" + tag + ")" + tag}, {"1.15.2", "load", "(" + tag + ")V"},
                {"1.16.5", "getItem", "()Lnet/minecraft/world/item/Item;"}, {"1.16.5", "load", "(" + tag + ")V"},
                {"1.16.5", "getBlock", "()Lnet/minecraft/world/level/block/Block;"}, {"1.16.5", "getStack", "()Lnet/minecraft/world/item/ItemStack;"},
                {"1.16.5", "isValid", "(Lnet/minecraft/world/level/block/Block;)Z"}, {"1.14.4", "tick", "(Lnet/minecraft/world/entity/LivingEntity;)Z"}}) {
            List<MethodInsnNode> calls = supersThroughUnknown(c[0], c[1], c[2]);
            assertEquals(List.of("absent/library/Base." + c[1] + c[2]), calls.stream().map(x -> x.owner + "." + x.name + x.desc).toList(), c[0]);
        }
    }

    /** Methods only a block, an item or a block entity has: the unknown parent has them too, in 1.21.1's shape. */
    @Test
    void aTooltipSuperCallIntoAnUnknownLibraryTakesTheNewShape() {
        String stack = "(Lnet/minecraft/world/item/ItemStack;", rest = "Ljava/util/List;Lnet/minecraft/world/item/TooltipFlag;)V";
        for (String level : new String[] {"Level", "BlockGetter"}) {
            MethodInsnNode call = supersThroughUnknown("1.20.1", "appendHoverText", stack + "Lnet/minecraft/world/level/" + level + ";" + rest).getLast();
            assertEquals(INVOKESPECIAL, call.getOpcode());
            assertEquals("absent/library/Base", call.owner);
            assertEquals(stack + "Lnet/minecraft/world/item/Item$TooltipContext;" + rest, call.desc);
        }
        assertEquals("(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/nbt/CompoundTag;",
                supersThroughUnknown("1.20.1", "getUpdateTag", "()Lnet/minecraft/nbt/CompoundTag;").getLast().desc);
    }

    /** Whoever asks for a super call's rule by name and descriptor alone calls its helper: an in-place row has none ({@code =args} is no class). */
    @Test
    void theRuleOfAnyOwnerIsAHelper() {
        for (String source : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"}) {
            Mc1201Tables t = Mc1201Tables.forSource(source);
            for (String key : t.calls.keySet()) {
                if (!key.endsWith("@special")) continue;
                int dot = key.indexOf('.'), paren = key.indexOf('(');
                Mc1201Tables.Call rule = t.specialRuleFor(key.substring(dot + 1, paren), key.substring(paren, key.length() - "@special".length()));
                assertTrue(rule == null || !rule.helper().startsWith("="), source + " " + key);
            }
        }
    }

    @Test
    void aSuperCallIntoAnUnknownLibraryStaysItsOwnWhenAnyClassMayHaveTheMethod() {
        for (String[] c : new String[][] {{"codec", "()Lcom/mojang/serialization/Codec;"}, {"toString", "()Ljava/lang/String;"}, {"init", "()V"},
                {"getModelName", "()Ljava/lang/String;"}, {"isCapeLoaded", "()Z"}}) {
            MethodInsnNode call = superThroughUnknown(c[0], c[1]);
            assertEquals(INVOKESPECIAL, call.getOpcode(), c[0]);
            assertEquals("absent/library/Base", call.owner, c[0]);
        }
        assertEquals(INVOKESTATIC, superThroughUnknown("getMyRidingOffset", "()D").getOpcode());
        assertEquals("superThrowableGravity", superThroughUnknown("getGravity", "()F").name);
    }

    /** The game's plants have Forge's {@code IPlantable} only at run time: a mod's {@code super.getPlantType} found nothing and threw. */
    @Test
    void aPlantsSuperCallsAsPlantableAreAnswered() {
        String at = "(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)";
        String type = at + "Llegacyconnector/v1_20_1/net/minecraftforge/common/PlantType;", state = at + "Lnet/minecraft/world/level/block/state/BlockState;";
        for (String plant : new String[] {"BushBlock", "CropBlock", "StemBlock", "FlowerBlock", "CactusBlock", "SugarCaneBlock"}) {
            String owner = "net/minecraft/world/level/block/" + plant;
            goesTo("PlantTypes1201", "superType", owner, INVOKESPECIAL, "getPlantType", type);
            goesTo("PlantTypes1201", "type", owner, INVOKEVIRTUAL, "getPlantType", type);
            goesTo("PlantTypes1201", "superPlant", owner, INVOKESPECIAL, "getPlant", state);
            goesTo("PlantTypes1201", "plant", owner, INVOKEVIRTUAL, "getPlant", state);
        }
        for (String source : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2"}) {
            assertTrue(Mc1201Tables.forSource(source).calls.containsKey("net/minecraft/world/level/block/BushBlock.getPlantType" + type + "@special"), source);
        }
    }

    @Test
    void anItemsOldGettersAskTheItemAndSuperCallsDoNot() {
        String material = "()L" + MIGRATE + "LegacyArmorMaterial;", items = "net/minecraft/world/item/";
        String[][] cases = {{"MiscCompat", "askSwordDamage", "swordDamage", "SwordItem", "getDamage", "()F"},
                {"MiscCompat", "askDiggerDamage", "diggerDamage", "DiggerItem", "getAttackDamage", "()F"},
                {"MiscCompat", "askDiggerDamage", "diggerDamage", "AxeItem", "getAttackDamage", "()F"},
                {"ArmorCompat", "askMaterial", "getMaterial", "ArmorItem", "getMaterial", material}};
        for (String[] c : cases) {
            goesTo(c[0], c[1], items + c[3], INVOKEVIRTUAL, c[4], c[5]);
            goesTo(c[0], c[2], items + c[3], INVOKESPECIAL, c[4], c[5]);
        }
    }

    @Test
    void removedFieldsAreReadThroughHelpers() {
        String bolt = "net/minecraft/advancements/critereon/LightningBoltPredicate";
        String sequence = "net/minecraft/world/level/storage/loot/functions/SequenceFunction";
        String[][] cases = {{bolt, "blocksSetOnFire", "Lnet/minecraft/advancements/critereon/MinMaxBounds$Ints;"},
                {bolt, "entityStruck", "Lnet/minecraft/advancements/critereon/EntityPredicate;"},
                {sequence, "functions", "[Lnet/minecraft/world/level/storage/loot/functions/LootItemFunction;"}};
        for (String[] c : cases) {
            List<MethodInsnNode> calls = run(c[0], new FieldInsnNode(GETFIELD, c[0], c[1], c[2]));
            assertTrue(calls.stream().anyMatch(x -> x.owner.equals(MIGRATE + "LootGaps1201") && x.name.equals(c[1])), c[1]);
        }
    }

    @Test
    void theClassesAModNamesExist() {
        Mc1201Tables t = Mc1201Tables.get();
        assertEquals("net/minecraft/advancements/critereon/LightningBoltPredicate",
                t.classes.get("net/minecraft/advancements/critereon/LighthingBoltPredicate"));
        assertEquals("net/minecraft/world/level/storage/loot/functions/SequenceFunction",
                t.classes.get("net/minecraft/world/level/storage/loot/LootDataManager$FunctionSequence"));
        assertEquals(MIGRATE + "LegacyEnchantmentCategory$6", t.classes.get("net/minecraft/world/item/enchantment/EnchantmentCategory$6"));
        assertEquals(MIGRATE + "EntityTypeView1201$Type", t.classes.get("net/minecraft/advancements/critereon/EntityTypePredicate$TypePredicate"));
    }

    @Test
    void entityTypeSubclassTestsAskTheView() {
        String view = MIGRATE + "EntityTypeView1201";
        for (String type : new String[] {view + "$Type", "net/minecraft/advancements/critereon/EntityTypePredicate$TypePredicate"}) {
            ClassNode n = cls("test/Asks", "java/lang/Object");
            MethodNode m = new MethodNode(ACC_STATIC, "run", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new TypeInsnNode(INSTANCEOF, type));
            m.instructions.add(new InsnNode(POP));
            m.instructions.add(new VarInsnNode(ALOAD, 0));
            m.instructions.add(new TypeInsnNode(CHECKCAST, type));
            m.instructions.add(new FieldInsnNode(GETFIELD, type, "type", "Lnet/minecraft/world/entity/EntityType;"));
            m.instructions.add(new InsnNode(ARETURN));
            m.maxStack = 2;
            m.maxLocals = 1;
            n.methods.add(m);
            apply(n);
            List<String> seen = new ArrayList<>();
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode c) seen.add(c.owner + "." + c.name);
                if (in instanceof FieldInsnNode f) seen.add(f.owner + "." + f.name);
            }
            assertEquals(List.of(view + ".isType", view + ".asType", view + "$Type.type"), seen, type);
        }
    }

    private static final String WRAPPER = "net.minecraftforge.registries.NamespacedWrapper";

    private static ClassNode wrapperMixin(String selector, String marker) {
        ClassNode n = cls("test/WrapperMixin", "net/minecraft/core/MappedRegistry");
        AnnotationNode mixin = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        mixin.values = new ArrayList<>(List.of("targets", new ArrayList<>(List.of(WRAPPER))));
        n.invisibleAnnotations = new ArrayList<>(List.of(mixin));
        MethodNode m = new MethodNode(ACC_PRIVATE, "hook", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        AnnotationNode a = new AnnotationNode(marker);
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selector))));
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        n.methods.add(m);
        return n;
    }

    @Test
    void theRegistryWrappersIdHooksMoveToTheRegistry() {
        String modify = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
        ClassNode n = wrapperMixin("getHolder(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;", modify);
        assertTrue(Mixin1201.retargetNamespacedWrapper(n));
        assertEquals(List.of("net.minecraft.core.MappedRegistry"), n.invisibleAnnotations.get(0).values.get(1));
        assertEquals("net/neoforged/neoforge/registries/BaseMappedRegistry", n.superName);
        assertEquals(List.of("Lnet/minecraft/core/MappedRegistry;getHolder(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"),
                n.methods.get(0).visibleAnnotations.get(0).values.get(1));
    }

    @Test
    void aWrapperMixinWithAnythingElseStaysAsItIs() {
        String modify = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
        for (ClassNode n : new ClassNode[] {wrapperMixin("freeze()Lnet/minecraft/core/Registry;", modify),
                wrapperMixin("getHolder(I)Ljava/util/Optional;", "Lorg/spongepowered/asm/mixin/Overwrite;")}) {
            assertFalse(Mixin1201.retargetNamespacedWrapper(n));
            assertEquals(List.of(WRAPPER), n.invisibleAnnotations.get(0).values.get(1));
            assertEquals("net/minecraft/core/MappedRegistry", n.superName);
        }
    }

    private static final String CROSSBOW_MOB = "net/minecraft/world/entity/monster/CrossbowAttackMob";

    private static List<MethodInsnNode> invoke(int opcode, String owner, String name, String desc, boolean itf) {
        ClassNode n = cls("test/Caller", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "run", "()V", null, null);
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, itf));
        m.instructions.add(new InsnNode(RETURN));
        n.methods.add(m);
        apply(n);
        List<MethodInsnNode> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c);
        return out;
    }

    private static void rowGoesTo(String helper, String name, int opcode, String owner, String member, String desc, boolean itf) {
        List<MethodInsnNode> calls = invoke(opcode, owner, member, desc, itf);
        assertTrue(calls.stream().anyMatch(c -> c.owner.equals(MIGRATE + helper) && c.name.equals(name)),
                owner + "." + member + " -> " + helper + "." + name + ", got " + calls.stream().map(c -> c.owner + "." + c.name).toList());
    }

    /** 1.20.1 asked the mob: a mod's crossbow reaches the mob's own method; the mob's own super call does not come back to it. */
    @Test
    void aCrossbowsCallAsksTheMobAndASuperCallDoesNot() {
        String living = "Lnet/minecraft/world/entity/LivingEntity;", projectile = "Lnet/minecraft/world/entity/projectile/Projectile;";
        String shot = "(" + living + "Lnet/minecraft/world/item/ItemStack;" + projectile + "F)V";
        String aim = "(" + living + living + projectile + "FF)V";
        rowGoesTo("Round13Compat", "askCrossbowShot", INVOKEINTERFACE, CROSSBOW_MOB, "shootCrossbowProjectile", shot, true);
        rowGoesTo("Round13Compat", "askCrossbowAim", INVOKEINTERFACE, CROSSBOW_MOB, "shootCrossbowProjectile", aim, true);
        rowGoesTo("Round13Compat", "shootCrossbowProjectile", INVOKESPECIAL, CROSSBOW_MOB, "shootCrossbowProjectile", shot, true);
        rowGoesTo("Round13Compat", "shootCrossbowProjectile", INVOKESPECIAL, CROSSBOW_MOB, "shootCrossbowProjectile", aim, true);
    }

    @Test
    void aTriggersIdIsAskedOfTheTriggerButNotBySuper() {
        String trigger = "net/minecraft/advancements/CriterionTrigger", desc = "()Lnet/minecraft/resources/ResourceLocation;";
        rowGoesTo("Round5Compat", "triggerId", INVOKEINTERFACE, trigger, "getId", desc, true);
        rowGoesTo("Round5Compat", "superTriggerId", INVOKESPECIAL, "net/minecraft/advancements/critereon/PlayerTrigger", "getId", desc, false);
    }

    /** The calls of the four-argument renderBackground the loader adds to a class below {@code sup}; empty when it adds none. */
    private static List<String> background(String sup) {
        ClassNode n = cls("test/ModScreen", sup);
        apply(n);
        List<String> out = new ArrayList<>();
        for (MethodNode m : n.methods) {
            if (!m.name.equals("renderBackground") || !m.desc.equals("(Lnet/minecraft/client/gui/GuiGraphics;IIF)V")) continue;
            for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.owner + "." + c.name);
        }
        return out;
    }

    /** 1.20.1's ConfirmScreen.render (and the others) called renderBackground(graphics), so a subclass's own ran; 1.21.1's asks the four-argument one. */
    @Test
    void aScreenBelowOneThatAskedForItsBackgroundRunsItsOwn() {
        String screens = "net/minecraft/client/gui/screens/";
        String own = MIGRATE + "ClientCompat.ownOldBackground";
        for (String sup : new String[] {"ConfirmScreen", "ConfirmLinkScreen", "options/VideoSettingsScreen", "inventory/BookViewScreen", "NoticeWithLinkScreen"}) {
            assertEquals(List.of(own, screens + sup + ".renderBackground"), background(screens + sup), sup);
        }
        // the options base class itself drew none
        assertTrue(background(screens + "options/OptionsSubScreen").isEmpty());
        assertEquals(own, background(screens + "inventory/CraftingScreen").get(0), "a container window's own render asked too");
        assertFalse(background(screens + "inventory/AbstractContainerScreen").contains(own), "the container base did not");
    }

    /** 1.20.1's dispenser took a source's x(), y() and z(); 1.21.1's takes center(). */
    @Test
    void aModsBlockSourceAnswersTheCentreWithItsOwnCoordinates() {
        ClassNode n = cls("test/Source", "java/lang/Object");
        n.interfaces = new ArrayList<>(List.of(ClassShape1201.BLOCK_SOURCE));
        new ClassShape1201().apply(n);
        MethodNode center = n.methods.stream().filter(m -> m.name.equals("center")).findFirst().orElseThrow();
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : center.instructions) if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name);
        assertEquals(List.of("test/Source.x", "test/Source.y", "test/Source.z", "net/minecraft/world/phys/Vec3.<init>"), calls);
    }
}
