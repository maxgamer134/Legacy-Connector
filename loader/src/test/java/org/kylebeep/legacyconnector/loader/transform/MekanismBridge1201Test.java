package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.NativeLibraries1201;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The Mekanism library bridge: 10.4 (1.20.1) chemical types over the native 10.7 (1.21.1) build, whose four chemical
 * registries merged into one. A 1.20.1 mod registering a slurry (DeferredRegister.create(MekanismAPI.SLURRY_REGISTRY_NAME),
 * new Slurry(SlurryBuilder.dirty()...)) must link against the merged Chemical API instead of dying in its integration
 * class's static initializer with NoSuchFieldError.
 */
class MekanismBridge1201Test implements Opcodes {
    @Test
    void chemicalTypesAndBuildersAreRenamedToTheMergedOnes() {
        Mc1201Tables t = Mc1201Tables.load();
        for (String old : new String[] {"gas/Gas", "infuse/InfuseType", "pigment/Pigment", "slurry/Slurry"}) {
            assertEquals("mekanism/api/chemical/Chemical", t.classes.get("mekanism/api/chemical/" + old), old);
            assertEquals("mekanism/api/chemical/ChemicalBuilder", t.classes.get("mekanism/api/chemical/" + old + "Builder"), old + "Builder");
        }
        assertTrue(NativeLibraries1201.table().containsKey("mekanism"), "the native build replaces a 1.20.1 Mekanism jar");
    }

    @Test
    void slurryRegistryNameReadGoesToTheHelper() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Integration";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", "()Ljava/lang/Object;", null, null);
        m.instructions.add(new FieldInsnNode(GETSTATIC, "mekanism/api/MekanismAPI", "SLURRY_REGISTRY_NAME",
                "Lnet/minecraft/resources/ResourceKey;"));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 0;
        n.methods.add(m);
        Mc1201Migration.Counts c = Mc1201Migration.apply(n, new Mc1201Hierarchy());
        assertEquals(1, c.fields);
        LdcInsnNode name = (LdcInsnNode) m.instructions.get(0);
        assertEquals("SLURRY_REGISTRY_NAME", name.cst);
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(1);
        assertEquals("org/kylebeep/legacyconnector/compat/mekanism/MekanismCompat", call.owner);
        assertEquals("registryName", call.name);
        assertEquals("(Ljava/lang/String;)Lnet/minecraft/resources/ResourceKey;", call.desc);
    }

    @Test
    void slurryBuilderFactoriesAreRenamed() {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "mod/Integration";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", "()Ljava/lang/Object;", null, null);
        // the owner is already renamed by lib-classes.tsv when the migration pass runs
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "mekanism/api/chemical/ChemicalBuilder", "dirty",
                "()Lmekanism/api/chemical/ChemicalBuilder;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 0;
        n.methods.add(m);
        Mc1201Migration.apply(n, new Mc1201Hierarchy());
        MethodInsnNode call = (MethodInsnNode) m.instructions.get(0);
        assertEquals("dirtySlurry", call.name);
        assertEquals("mekanism/api/chemical/ChemicalBuilder", call.owner);
    }

    @Test
    void fallbackMekanismJarKeepsItsOwnApi() {
        try {
            // the package roots a translated 1.20.1 Mekanism jar yields (first three segments of its classes)
            Mc1201Tables.setFallbackRoots(Set.of("mekanism/api/chemical/", "mekanism/api/recipes/", "mekanism/common/registries/"));
            Mc1201Tables off = Mc1201Tables.load();
            assertNull(off.classes.get("mekanism/api/chemical/slurry/Slurry"), "the jar keeps its own class names");
            assertNull(off.calls.get("mekanism/api/chemical/ChemicalBuilder.dirty()Lmekanism/api/chemical/ChemicalBuilder;"));
            // the registry-name rows stay on by design: the helper answers the old field itself on the 1.20.1 build
            assertNotNull(off.fields.get("mekanism/api/MekanismAPI.SLURRY_REGISTRY_NAME:Lnet/minecraft/resources/ResourceKey;"));
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
    }

    @Test
    void legacyMekanismJarIsSkippedOnlyWhenTheNativeBuildIsInstalled() {
        LegacyJar jar = new LegacyJar(Path.of("Mekanism-1.20.1-10.4.16.80.jar"));
        jar.version = LegacyVersion.V1_20_1;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "mekanism";
        jar.mods.add(mod);
        assertNull(NativeLibraries1201.replacing(jar, Set.of()));
        assertEquals("mekanism", NativeLibraries1201.replacing(jar, Set.of("mekanism")).modernModId());
    }

    private static final String STACK = "mekanism/api/chemical/ChemicalStack";
    private static final String CHEMICAL = "mekanism/api/chemical/Chemical";
    private static final String HANDLER = "mekanism/api/chemical/IChemicalHandler";
    private static final String LAYER = "org/kylebeep/legacyconnector/compat/mekanism/";

    private static ClassNode modClass(String name, String... interfaces) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        n.interfaces.addAll(java.util.List.of(interfaces));
        return n;
    }

    private static MethodNode body(ClassNode n, String desc, org.objectweb.asm.tree.AbstractInsnNode... code) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", desc, null, null);
        for (var in : code) m.instructions.add(in);
        m.maxStack = 6;
        m.maxLocals = 6;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        return m;
    }

    private static java.util.List<String> calls(MethodNode m) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (var in : m.instructions) if (in instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc);
        return out;
    }

    /** The four stacks and handlers: the stacks are the merged one, a handler of one kind stays a type of its own. */
    @Test
    void stacksAndHandlersOfTheFourKindsHaveTheirClasses() {
        Mc1201Tables t = Mc1201Tables.load();
        for (String[] k : new String[][] {{"gas/GasStack", "gas/IGasHandler"}, {"infuse/InfusionStack", "infuse/IInfusionHandler"},
                {"pigment/PigmentStack", "pigment/IPigmentHandler"}, {"slurry/SlurryStack", "slurry/ISlurryHandler"}}) {
            assertEquals(STACK, t.classes.get("mekanism/api/chemical/" + k[0]));
            assertEquals(LAYER + k[1].substring(k[1].indexOf('/') + 1), t.classes.get("mekanism/api/chemical/" + k[1]));
        }
    }

    @Test
    void theStacksOldMembersAreTheMergedOnes() {
        String s = "L" + STACK + ";", c = "L" + CHEMICAL + ";";
        assertEquals(java.util.List.of("ChemicalStack.getChemical()" + c), calls(body(modClass("mod/A"), "()V", new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKEVIRTUAL, STACK, "getType", "()" + c, false), new InsnNode(POP), new InsnNode(RETURN))));
        assertEquals(java.util.List.of("ChemicalCompat.chemical(Lmekanism/api/providers/IChemicalProvider;)" + c, "ChemicalStack.<init>(" + c + "J)V"),
                calls(body(modClass("mod/B"), "()V", new org.objectweb.asm.tree.TypeInsnNode(NEW, STACK), new InsnNode(DUP), new InsnNode(ACONST_NULL), new InsnNode(LCONST_1),
                        new MethodInsnNode(INVOKESPECIAL, STACK, "<init>", "(Lmekanism/api/providers/IChemicalProvider;J)V", false), new InsnNode(POP), new InsnNode(RETURN))));
        assertEquals(java.util.List.of("ChemicalCompat.readFromNBT(Lnet/minecraft/nbt/CompoundTag;)" + s, "ChemicalCompat.isTypeEqual(" + s + c + ")Z"),
                calls(body(modClass("mod/C"), "()V", new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKESTATIC, STACK, "readFromNBT", "(Lnet/minecraft/nbt/CompoundTag;)" + s, false),
                        new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKEVIRTUAL, STACK, "isTypeEqual", "(" + c + ")Z", false), new InsnNode(POP), new InsnNode(RETURN))));
        assertEquals(java.util.List.of("IChemicalHandler.getChemicalTanks()I", "MekanismCompat.gasRegistry()Llegacyconnector/v1_20_1/net/minecraftforge/registries/IForgeRegistry;"),
                calls(body(modClass("mod/D"), "()V", new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKEINTERFACE, HANDLER, "getTanks", "()I", true), new InsnNode(POP),
                        new MethodInsnNode(INVOKESTATIC, "mekanism/api/MekanismAPI", "gasRegistry", "()Llegacyconnector/v1_20_1/net/minecraftforge/registries/IForgeRegistry;", false),
                        new InsnNode(POP), new InsnNode(RETURN))));
    }

    /** A mod's slurry pair: its register extends the dropped wrapper, and the pair is made of the two registered objects. */
    @Test
    void aModsSlurryPairIsMadeOfTheNativeHolders() {
        assertEquals(LAYER + "WrappedDeferredRegister", Mc1201Tables.load().classes.get("mekanism/common/registration/WrappedDeferredRegister"));
        String pair = "mekanism/common/registration/impl/SlurryRegistryObject", h = "Lnet/neoforged/neoforge/registries/DeferredHolder;",
                d = "Lmekanism/common/registration/impl/DeferredChemical;";
        assertEquals(java.util.List.of("ChemicalCompat.deferred(" + h + ")" + d, "ChemicalCompat.deferred(" + h + ")" + d, "SlurryRegistryObject.<init>(" + d + d + ")V"),
                calls(body(modClass("mod/P"), "()V", new org.objectweb.asm.tree.TypeInsnNode(NEW, pair), new InsnNode(DUP), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                        new MethodInsnNode(INVOKESPECIAL, pair, "<init>", "(" + h + h + ")V", false), new InsnNode(POP), new InsnNode(RETURN))));
    }

    @Test
    void theCapabilityFieldsAreTheLayers() {
        String cap = "Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;";
        for (String[] k : new String[][] {{"GAS", "gas"}, {"INFUSION", "infusion"}, {"PIGMENT", "pigment"}, {"SLURRY", "slurry"}}) {
            assertEquals(java.util.List.of("ChemicalCapabilities." + k[1] + "()" + cap), calls(body(modClass("mod/E"), "()V",
                    new FieldInsnNode(GETSTATIC, "mekanism/common/capabilities/Capabilities", k[0] + "_HANDLER", cap), new InsnNode(POP), new InsnNode(RETURN))));
        }
    }

    /** A mod's base class of its four handlers implements the plain one: the native build calls it by the new names. */
    @Test
    void aModsPlainHandlerAnswersTheNewNames() {
        ClassNode n = modClass("mod/Base", HANDLER);
        MethodNode tanks = new MethodNode(ACC_PUBLIC, "getTanks", "()I", null, null);
        tanks.instructions.add(new InsnNode(ICONST_2));
        tanks.instructions.add(new InsnNode(IRETURN));
        n.methods.add(tanks);
        MethodNode capacity = new MethodNode(ACC_PUBLIC, "getTankCapacity", "(I)J", null, null);
        capacity.instructions.add(new InsnNode(LCONST_1));
        capacity.instructions.add(new InsnNode(LRETURN));
        n.methods.add(capacity);
        body(n, "()V", new InsnNode(RETURN));
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (MethodNode m : n.methods) names.add(m.name + m.desc);
        assertTrue(names.containsAll(java.util.List.of("getTanks()I", "getChemicalTanks()I", "getTankCapacity(I)J", "getChemicalTankCapacity(I)J")), names.toString());
    }

    /** {@code x instanceof GasStack} asks for the kind; with the 1.20.1 build in the pack it stays what it is. */
    @Test
    void aTypeTestOfOneKindAsksForTheKind() {
        assertEquals("isSlurryStack", testOf("mekanism/api/chemical/slurry/SlurryStack"));
        assertEquals("isGas", testOf("mekanism/api/chemical/gas/Gas"));
        assertNull(testOf(STACK));
        try {
            Mc1201Tables.setFallbackRoots(Set.of("mekanism/api/chemical/"));
            assertNull(testOf("mekanism/api/chemical/slurry/SlurryStack"));
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
    }

    /** The name of the test the pass wrote for {@code o instanceof type}, null when the instruction stayed. */
    private static String testOf(String type) {
        ClassNode in = modClass("mod/T");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "go", "(Ljava/lang/Object;)Z", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(INSTANCEOF, type));
        m.instructions.add(new InsnNode(IRETURN));
        in.methods.add(m);
        ClassNode out = new ClassNode();
        in.accept(new CollapsedTypeTests1201(out, new java.util.concurrent.atomic.AtomicInteger()));
        for (var i : out.methods.get(0).instructions) if (i instanceof MethodInsnNode c) return c.name;
        return null;
    }

    private static final String NUMBER = "L" + LAYER + "FloatingLong;";
    private static final String VALUE = "L" + LAYER + "CachedFloatingLongValue;";

    @Test
    void theEnergyNumberAndItsConfigValueAreTheLayers() {
        Mc1201Tables t = Mc1201Tables.load();
        assertEquals(LAYER + "FloatingLong", t.classes.get("mekanism/api/math/FloatingLong"));
        assertEquals(LAYER + "FloatingLongSupplier", t.classes.get("mekanism/api/math/FloatingLongSupplier"));
        assertEquals(LAYER + "CachedFloatingLongValue", t.classes.get("mekanism/common/config/value/CachedFloatingLongValue"));
        assertEquals(LAYER + "EnergyDisplay", t.classes.get("mekanism/common/util/text/EnergyDisplay"));
    }

    /** The calls as mods make them: on the handler, on a multiblock's own class, on the unit enum, on a module. */
    @Test
    void energyCallsGoThroughTheNumber() {
        String handler = "mekanism/api/energy/IStrictEnergyHandler", action = "Lmekanism/api/Action;";
        assertEquals(java.util.List.of("EnergyCompat.insertEnergy(L" + handler + ";" + NUMBER + action + ")" + NUMBER, "EnergyCompat.getEnergy(L" + handler + ";I)" + NUMBER),
                calls(body(modClass("mod/F"), "()V", new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                        new MethodInsnNode(INVOKEINTERFACE, handler, "insertEnergy", "(" + NUMBER + action + ")" + NUMBER, true), new InsnNode(POP),
                        new InsnNode(ACONST_NULL), new InsnNode(ICONST_0), new MethodInsnNode(INVOKEINTERFACE, handler, "getEnergy", "(I)" + NUMBER, true), new InsnNode(POP),
                        new InsnNode(RETURN))));
        String matrix = "mekanism/common/content/matrix/MatrixMultiblockData", side = "Lnet/minecraft/core/Direction;";
        assertEquals(java.util.List.of("EnergyCompat.extractEnergy(Lmekanism/api/energy/ISidedStrictEnergyHandler;" + NUMBER + side + action + ")" + NUMBER,
                "EnergyCompat.matrixEnergy(L" + matrix + ";)" + NUMBER),
                calls(body(modClass("mod/G"), "()V", new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                        new MethodInsnNode(INVOKEVIRTUAL, matrix, "extractEnergy", "(" + NUMBER + side + action + ")" + NUMBER, false), new InsnNode(POP),
                        new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKEVIRTUAL, matrix, "getEnergy", "()" + NUMBER, false), new InsnNode(POP), new InsnNode(RETURN))));
        String unit = "mekanism/common/util/UnitDisplayUtils$EnergyUnit", module = "mekanism/api/gear/IModule", living = "Lnet/minecraft/world/entity/LivingEntity;";
        assertEquals(java.util.List.of("EnergyCompat.convertInPlaceFrom(Lmekanism/api/energy/IEnergyConversion;" + NUMBER + ")" + NUMBER,
                "EnergyCompat.canUseEnergy(L" + module + ";" + living + NUMBER + ")Z"),
                calls(body(modClass("mod/H"), "()V", new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                        new MethodInsnNode(INVOKEVIRTUAL, unit, "convertInPlaceFrom", "(" + NUMBER + ")" + NUMBER, false), new InsnNode(POP),
                        new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                        new MethodInsnNode(INVOKEINTERFACE, module, "canUseEnergy", "(" + living + NUMBER + ")Z", true), new InsnNode(POP), new InsnNode(RETURN))));
    }

    /** Any config class of the library or an add-on of it, but not a mod's own field of that type. */
    @Test
    void aConfigFieldIsReadByItsName() {
        MethodNode m = body(modClass("mod/I"), "()V", new InsnNode(ACONST_NULL),
                new FieldInsnNode(GETFIELD, "mekanism/generators/common/config/GeneratorsConfig", "energyPerFusionFuel", VALUE), new InsnNode(POP), new InsnNode(RETURN));
        assertEquals(java.util.List.of("EnergyCompat.config(Ljava/lang/Object;Ljava/lang/String;)" + VALUE), calls(m));
        assertEquals("energyPerFusionFuel", ((LdcInsnNode) m.instructions.get(1)).cst);
        ClassNode own = modClass("mod/J");
        own.fields.add(new org.objectweb.asm.tree.FieldNode(ACC_PUBLIC, "mine", VALUE, null, null));
        assertEquals(java.util.List.of(), calls(body(own, "()V", new InsnNode(ACONST_NULL), new FieldInsnNode(GETFIELD, "mod/J", "mine", VALUE), new InsnNode(POP), new InsnNode(RETURN))));
    }

    @Test
    void insertingIntoTanksGoesToTheHelper() {
        String stack = "Lmekanism/api/chemical/ChemicalStack;", helper = "org/kylebeep/legacyconnector/compat/mekanism/InsertChemical";
        assertEquals(helper, Mc1201Tables.load().classes.get("mekanism/api/chemical/ChemicalUtils$InsertChemical"));
        String desc = "(" + stack + "Lmekanism/api/Action;" + stack + "Ljava/util/function/IntSupplier;Lit/unimi/dsi/fastutil/ints/Int2ObjectFunction;L" + helper + ";)" + stack;
        assertEquals(java.util.List.of("ChemicalCompat.insert" + desc), calls(body(modClass("mod/L"), "()V", new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKESTATIC, "mekanism/api/chemical/ChemicalUtils", "insert", desc, false), new InsnNode(POP), new InsnNode(RETURN))));
    }

    /** Every public method of 10.4's ChemicalUtils has its row. */
    @Test
    void theOtherMethodsOfChemicalUtilsGoToTheHelper() {
        String stack = "Lmekanism/api/chemical/ChemicalStack;", helper = "org/kylebeep/legacyconnector/compat/mekanism/ExtractChemical";
        String buffer = "Lnet/minecraft/network/FriendlyByteBuf;", chemical = "Lmekanism/api/chemical/Chemical;", utils = "mekanism/api/chemical/ChemicalUtils";
        assertEquals(helper, Mc1201Tables.load().classes.get("mekanism/api/chemical/ChemicalUtils$ExtractChemical"));
        String rest = "Lmekanism/api/Action;" + stack + "Ljava/util/function/IntSupplier;Lit/unimi/dsi/fastutil/ints/Int2ObjectFunction;L" + helper + ";)" + stack;
        assertEquals(java.util.List.of("ChemicalCompat.extract(J" + rest, "ChemicalCompat.extract(" + stack + rest), calls(body(modClass("mod/M"), "()V",
                new InsnNode(org.objectweb.asm.Opcodes.LCONST_1), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKESTATIC, utils, "extract", "(J" + rest, false), new InsnNode(POP),
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKESTATIC, utils, "extract", "(" + stack + rest, false), new InsnNode(POP), new InsnNode(RETURN))));
        for (String kind : java.util.List.of("Gas", "Infusion", "Pigment", "Slurry")) {
            assertEquals(java.util.List.of("ChemicalCompat.readChemicalStack(" + buffer + ")" + stack), calls(body(modClass("mod/N"), "()V", new InsnNode(ACONST_NULL),
                    new MethodInsnNode(INVOKESTATIC, utils, "read" + kind + "Stack", "(" + buffer + ")" + stack, false), new InsnNode(POP), new InsnNode(RETURN))));
        }
        String nbt = "(Lnet/minecraft/nbt/CompoundTag;" + chemical + "Ljava/lang/String;Ljava/util/function/Function;)" + chemical;
        String registry = "(Lnet/minecraft/resources/ResourceLocation;" + chemical + "Llegacyconnector/v1_20_1/net/minecraftforge/registries/IForgeRegistry;)" + chemical;
        assertEquals(java.util.List.of("ChemicalCompat.writeChemicalStack(" + buffer + stack + ")V", "ChemicalCompat.readChemicalFromNBT" + nbt,
                "ChemicalCompat.readChemicalFromRegistry" + registry), calls(body(modClass("mod/O"), "()V",
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKESTATIC, utils, "writeChemicalStack", "(" + buffer + stack + ")V", false),
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKESTATIC, utils, "readChemicalFromNBT", nbt, false), new InsnNode(POP),
                new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL), new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKESTATIC, utils, "readChemicalFromRegistry", registry, false), new InsnNode(POP), new InsnNode(RETURN))));
    }

    @Test
    void theStrictEnergyCapabilityAndTheRenamedTurbineFieldsAreFound() {
        String cap = "Llegacyconnector/v1_20_1/net/minecraftforge/common/capabilities/Capability;";
        assertEquals(java.util.List.of("EnergyCapability.strictEnergy()" + cap), calls(body(modClass("mod/K"), "()V",
                new FieldInsnNode(GETSTATIC, "mekanism/common/capabilities/Capabilities", "STRICT_ENERGY", cap), new InsnNode(POP), new InsnNode(RETURN))));
        Mc1201Tables t = Mc1201Tables.load();
        assertEquals("turbineVentChemicalFlow", t.renamedMember("mekanism/generators/common/config/GeneratorsConfig", "turbineVentGasFlow",
                ":Lmekanism/common/config/value/CachedDoubleValue;"));
        try {
            Mc1201Tables.setFallbackRoots(Set.of("mekanism/api/math/", "mekanism/common/config/", "mekanism/generators/common/"));
            Mc1201Tables off = Mc1201Tables.load();
            assertNull(off.classes.get("mekanism/api/math/FloatingLong"), "the 1.20.1 build in the pack keeps its own number");
            assertEquals("turbineVentGasFlow", off.renamedMember("mekanism/generators/common/config/GeneratorsConfig", "turbineVentGasFlow", ":*"));
        } finally {
            Mc1201Tables.setFallbackRoots(Set.of());
        }
    }
}
