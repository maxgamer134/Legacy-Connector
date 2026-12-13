package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: MineChem (Minechem 5, 1.7.10). */
final class MinechemFixes {
    private static final String P = "minechem/";
    private static final String HOOKS = "MinechemHooks";

    private MinechemFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "tileentity/synthesis/SynthesisRecipe", "Synthesis recipes without ingredients are not registered (book, bookshelf and map were made from energy alone)", (c, a) -> {
                    MethodNode m = a.method("add");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETSTATIC, "recipes"), op(Opcodes.ALOAD), op(Opcodes.ALOAD), call("put"), op(Opcodes.POP));
                    if (r == null || !a.hasField("shapedRecipe") || !a.hasField("unshapedRecipe")) return false;
                    replace(m, r[3], hook(HOOKS, "putSynthesis", "(Ljava/util/Map;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
                    return true;
                }),
                PortFix.of(P + "tileentity/multiblock/ghostblock/GhostBlock", "Projector ghost blocks drop nothing when mined (they dropped a junk item that deletes itself when placed)", (c, a) -> {
                    if (a.method("quantityDropped", "(Ljava/util/Random;)I") != null) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "quantityDropped", "(Ljava/util/Random;)I", null, null);
                    m.instructions.add(insn(Opcodes.ICONST_0));
                    m.instructions.add(insn(Opcodes.IRETURN));
                    m.maxStack = 1;
                    m.maxLocals = 2;
                    c.methods.add(m);
                    return true;
                }),
                PortFix.of(P + "tileentity/multiblock/fusion/FusionTileEntity", "Each fusion chamber keeps its own state (it was in static fields shared by every reactor)", (c, a) -> {
                    String[] names = {"canProcess", "fusedResult"};
                    for (String n : names) {
                        FieldNode f = c.fields.stream().filter(x -> x.name.equals(n)).findFirst().orElse(null);
                        if (f == null || (f.access & Opcodes.ACC_STATIC) == 0) return false;
                    }
                    MethodNode clinit = a.method("<clinit>");
                    // every use must be in an instance method (a static one has no reactor to read)
                    for (MethodNode m : c.methods) {
                        if (m == clinit || (m.access & Opcodes.ACC_STATIC) == 0) continue;
                        for (AbstractInsnNode i : code(m)) if (i instanceof FieldInsnNode f && f.owner.equals(c.name) && isOneOf(f.name, names)) return false;
                    }
                    if (clinit != null) {
                        for (String n : names) {
                            // the static initialiser only writes the default value (0 / false), which an instance field has anyway
                            AbstractInsnNode[] r = one(clinit, op(Opcodes.ICONST_0), field(Opcodes.PUTSTATIC, n));
                            if (r == null) return false;
                            remove(clinit, r);
                        }
                    }
                    for (FieldNode f : c.fields) if (isOneOf(f.name, names)) f.access &= ~Opcodes.ACC_STATIC;
                    for (MethodNode m : c.methods) {
                        if (m == clinit) continue;
                        int n = 0;
                        for (AbstractInsnNode i : code(m)) {
                            if (!(i instanceof FieldInsnNode f) || !f.owner.equals(c.name) || !isOneOf(f.name, names)) continue;
                            if (f.getOpcode() == Opcodes.GETSTATIC) {
                                replace(m, f, aload(0), new FieldInsnNode(Opcodes.GETFIELD, f.owner, f.name, f.desc));
                                n++;
                            } else if (f.getOpcode() == Opcodes.PUTSTATIC) {
                                replace(m, f, aload(0), insn(Opcodes.SWAP), new FieldInsnNode(Opcodes.PUTFIELD, f.owner, f.name, f.desc));
                                n++;
                            }
                        }
                        if (n > 0) grow(m, 1, 0);
                    }
                    return true;
                }),
                PortFix.of(P + "tileentity/multiblock/fusion/FusionTileEntity", "A fusion chamber runs when its energy cost is exactly what it stores (power off: needs 0, has 0)", (c, a) -> {
                    MethodNode m = a.method("updateEntity", "()V");
                    AbstractInsnNode[] r = one(m, call("getEnergyNeeded"), op(Opcodes.ALOAD), call("getEnergyStored"), op(Opcodes.IF_ICMPGE));
                    if (r == null) return false;
                    replace(m, r[3], new JumpInsnNode(Opcodes.IF_ICMPGT, ((JumpInsnNode) r[3]).label));
                    return true;
                }),
                PortFix.of(P + "tileentity/multiblock/fission/FissionTileEntity", "A fission chamber's output stops at 62 (a stack of 63 took two more: 65)", (c, a) -> {
                    AbstractInsnNode[] hit = null;
                    MethodNode in = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, field(Opcodes.GETFIELD, "stackSize"), intConst(64), op(Opcodes.IF_ICMPGE))) {
                            if (hit != null) return false;
                            hit = r;
                            in = m;
                        }
                    }
                    if (hit == null) return false;
                    replace(in, hit[1], new IntInsnNode(Opcodes.BIPUSH, 63));
                    return true;
                }),
                PortFix.of(P + "tileentity/prefab/TileEntityProxy", "Fusion and fission proxies find their reactor after a reload (the absolute position was saved and read back as an offset)", (c, a) -> {
                    MethodNode m = a.method("readFromNBT");
                    String te = a.mc("net/minecraft/tileentity/TileEntity");
                    String[][] axes = {{"managerXOffset", "xCoord"}, {"managerYOffset", "yCoord"}, {"managerZOffset", "zCoord"}};
                    AbstractInsnNode[][] hits = new AbstractInsnNode[3][];
                    for (int k = 0; k < 3; k++) {
                        hits[k] = one(m, ldc(axes[k][0]), call("getInteger"), field(Opcodes.PUTFIELD, axes[k][0]));
                        if (hits[k] == null) return false;
                    }
                    MethodNode write = a.method("writeToNBT");
                    if (one(write, field(Opcodes.GETFIELD, "manager"), field(Opcodes.GETFIELD, "xCoord")) == null) return false; // writes the absolute position
                    for (int k = 0; k < 3; k++) {
                        after(m, hits[k][1], aload(0), new FieldInsnNode(Opcodes.GETFIELD, te, axes[k][1], "I"), insn(Opcodes.ISUB));
                    }
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "tileentity/synthesis/SynthesisTileEntityRenderer", "The synthesis arm moves while the machine can afford its recipe (the check was inverted)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, call("canAffordRecipe"), op(Opcodes.IFNE));
                        if (r == null) continue;
                        replace(m, r[1], new JumpInsnNode(Opcodes.IFEQ, ((JumpInsnNode) r[1]).label));
                        return true;
                    }
                    return false;
                }),
                PortFix.of(P + "item/polytool/PolytoolContainer", "The polytool's infusion slot gives its item back when the screen closes (it was deleted)", (c, a) -> {
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    if (a.method("onContainerClosed") != null || !c.superName.endsWith("/inventory/Container")) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "onContainerClosed", "(" + player + ")V", null, null);
                    m.instructions.add(aload(0));
                    m.instructions.add(aload(1));
                    m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.superName, "onContainerClosed", "(" + player + ")V", false));
                    m.instructions.add(aload(0));
                    m.instructions.add(aload(1));
                    m.instructions.add(hook(HOOKS, "polytoolClosed", "(Ljava/lang/Object;" + player + ")V"));
                    m.instructions.add(insn(Opcodes.RETURN));
                    m.maxStack = 2;
                    m.maxLocals = 2;
                    c.methods.add(m);
                    return true;
                }),
                PortFix.of(P + "tileentity/decomposer/DecomposerBlock", "A broken decomposer drops its output buffer too (it was lost)", (c, a) -> {
                    MethodNode m = a.method("addStacksDroppedOnBlockBreak");
                    if (m == null || !m.desc.endsWith("Ljava/util/ArrayList;)V")) return false;
                    head(m, aload(1), aload(2), hook(HOOKS, "decomposerBuffer", "(Ljava/lang/Object;Ljava/util/ArrayList;)V"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "MinechemItemsRegistration", "Dungeon chests hold one blueprint at a time (a stack of 10 to 80)", (c, a) -> {
                    int n = 0;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, intConst(10), intConst(80), op(Opcodes.ICONST_1), i -> i instanceof MethodInsnNode mi
                                && mi.name.equals("<init>") && mi.owner.endsWith("/WeightedRandomChestContent"))) {
                            replace(m, r[0], insn(Opcodes.ICONST_1));
                            replace(m, r[1], insn(Opcodes.ICONST_1));
                            n++;
                        }
                    }
                    return n > 0;
                }),
                PortFix.of(P + "item/chemistjournal/ChemistJournalGui", "The journal search ignores case (typed capitals never matched)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, call("getText"), call("contains"));
                        if (r == null) continue;
                        after(m, r[0], new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "toLowerCase", "()Ljava/lang/String;", false));
                        return true;
                    }
                    return false;
                }),
                PortFix.of(P + "container/ContainerWithFakeSlots", "A synthesis ghost cell holding a different item is replaced by the clicked item (the count was added to whatever it held)", (c, a) -> {
                    String desc = "(" + a.mcDesc(STACK) + a.mcDesc("net/minecraft/inventory/Slot") + "I)V";
                    MethodNode m = a.method("addStackToSlot", desc);
                    if (m == null || (m.access & Opcodes.ACC_STATIC) != 0 || one(m, call("getStackInSlot")) == null || one(m, call("getInventoryStackLimit")) == null) return false;
                    delegate(m, HOOKS, "ghostAdd", "(Ljava/lang/Object;" + a.mcDesc(STACK) + a.mcDesc("net/minecraft/inventory/Slot") + "I)V");
                    return true;
                }),
                PortFix.of(P + "tileentity/synthesis/SynthesisContainer", "Shift-clicking the synthesis output crafts as many as fit in the inventory (it stopped at about half and lost what did not fit)", (c, a) -> {
                    MethodNode m = a.method("craftMaxmimum", "()V");
                    if (m == null || !a.hasField("synthesis") || one(m, call("getOutput", "(I)Ljava/util/List;")) == null || one(m, call("mergeItemStack")) == null) return false;
                    delegate(m, HOOKS, "synthesisCraftMax", "(Ljava/lang/Object;)V");
                    return true;
                }),
                PortFix.of(P + "tileentity/decomposer/DecomposerModel", "The decomposer windmill turns per tick at the 60 fps speed, interpolated between ticks (its speed followed the frame rate)", (c, a) ->
                        tickStep(a.method("updateWindillRotation"), "windmillAngle", 0.2F, 0.6F)),
                PortFix.of(P + "tileentity/synthesis/SynthesisModel", "The synthesis arm moves per tick at the 60 fps speed, interpolated between ticks (its speed followed the frame rate)", (c, a) ->
                        tickStep(a.method("updateArm", "()V"), "animationTimer", 0.5F, 1.5F)),
                PortFix.of(P + "gui/GuiTab", "GUI tabs slide 8 px per sixtieth of a second (8 px a frame before, so their speed followed the frame rate)", (c, a) -> {
                    MethodNode m = a.method("update", "()V");
                    List<AbstractInsnNode[]> steps = find(m, i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD
                            && (f.name.equals("currentWidth") || f.name.equals("currentHeight")), intConst(8), i -> i.getOpcode() == Opcodes.IADD || i.getOpcode() == Opcodes.ISUB);
                    if (steps.size() != 4 || find(m, intConst(8)).size() != 4) return false;
                    for (AbstractInsnNode[] r : steps) replace(m, r[1], aload(0), hook(HOOKS, "tabStep", "(Ljava/lang/Object;)I"));
                    head(m, aload(0), hook(HOOKS, "tabBegin", "(Ljava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "item/element/ElementGuiHelper", "The polytool screen's elements orbit at 0.6 rad a second (0.01 rad a frame before)", (c, a) -> {
                    MethodNode m = a.method("draw");
                    AbstractInsnNode[] r = one(m, op(Opcodes.DUP), field(Opcodes.GETFIELD, "radians"), ldc(0.01), op(Opcodes.DADD), field(Opcodes.PUTFIELD, "radians"));
                    if (r == null) return false;
                    replace(m, r[2], aload(0), cst(0.6), hook(HOOKS, "secondStep", "(Ljava/lang/Object;D)D"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "tileentity/microscope/MicroscopeGui", "The microscope's recipe slideshow turns a page every 160/60 s (every 160 frames before)", (c, a) -> {
                    MethodNode m = a.method("drawDecomposerRecipeSelectMatrix");
                    AbstractInsnNode[] wrap = one(m, field(Opcodes.GETFIELD, "slideShowTimer"), intConst(160), op(Opcodes.IF_ICMPNE));
                    if (wrap == null || !slideStep(m)) return false;
                    replace(m, wrap[2], new JumpInsnNode(Opcodes.IF_ICMPLT, ((JumpInsnNode) wrap[2]).label));
                    return true;
                }),
                PortFix.of(P + "item/chemistjournal/ChemistJournalGui", "The journal's recipe slideshow turns a page every 160/60 s (every 160 frames before)", (c, a) -> {
                    MethodNode m = a.method("showDecomposerRecipeSelect");
                    if (one(m, field(Opcodes.GETFIELD, "slideShowTimer"), intConst(160), op(Opcodes.IF_ICMPLT)) == null) return false;
                    return slideStep(m);
                }),
                PortFix.of(P + "gui/GuiFluidTank", "The decomposer tank shows the fluid in its colour (every fluid was drawn untinted)", (c, a) -> {
                    MethodNode m = a.method("draw");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), call("getFluid"), call("getStillIcon"), op(Opcodes.ASTORE));
                    List<AbstractInsnNode[]> tank = find(m, field(Opcodes.GETSTATIC, "TANK"));
                    if (r == null || tank.size() != 3 || m.desc.indexOf(a.mcDesc("net/minecraftforge/fluids/FluidStack")) < 0) return false;
                    after(m, r[3], aload(((org.objectweb.asm.tree.VarInsnNode) r[0]).var), hook(HOOKS, "fluidTint", "(" + a.mcDesc("net/minecraftforge/fluids/FluidStack") + ")V"));
                    for (AbstractInsnNode[] t : tank) before(m, t[0], hook(HOOKS, "whiteTint", "()V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "tileentity/decomposer/DecomposerTileEntity", "The decomposer reports Active, not No Recipe, while decomposing a portion of its tank", (c, a) -> {
                    MethodNode m = a.method("getStateString", "()Ljava/lang/String;");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "activeStack"), i -> i.getOpcode() == Opcodes.INVOKESTATIC
                            && ((MethodInsnNode) i).name.equals("get") && ((MethodInsnNode) i).owner.endsWith("/DecomposerRecipe"), op(Opcodes.IFNONNULL));
                    if (r == null || !a.hasField("cheatTankStack")) return false;
                    FieldInsnNode active = (FieldInsnNode) r[1];
                    after(m, r[2], aload(0), aload(0), new FieldInsnNode(Opcodes.GETFIELD, active.owner, active.name, active.desc),
                            hook(HOOKS, "stateRecipe", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "network/message/DecomposerDumpFluidMessage", "The decomposer's dump button empties the tank on the server in every dimension and resyncs it (the overworld was searched, so elsewhere only the client's copy emptied)", (c, a) -> {
                    MethodNode m = null;
                    for (MethodNode x : c.methods) if (x.name.equals("onMessage") && x.desc.startsWith("(L" + c.name + ";")) m = x;
                    if (m == null || one(m, call("dumpFluid")) == null || one(m, call("getMinecraftServerInstance")) == null) return false;
                    delegate(m, HOOKS, "decomposerDump", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
                    return true;
                }),
                PortFix.of(P + "utils/MinechemFuelHandler", "Chemical buckets burn as long as their 8 tubes (the bucket was never found among the tube fuels)", (c, a) -> {
                    MethodNode m = a.method("getBurnTime");
                    AbstractInsnNode[] r = one(m, type(Opcodes.NEW, "/MapKey"), op(Opcodes.DUP), load(Opcodes.ALOAD, 1), i -> i instanceof MethodInsnNode mi
                            && mi.name.equals("<init>") && mi.desc.equals("(" + a.mcDesc(STACK) + ")V"));
                    if (r == null || a.method("isBucket") == null) return false;
                    after(m, r[2], hook(HOOKS, "fuelStack", "(" + a.mcDesc(STACK) + ")" + a.mcDesc(STACK)));
                    return true;
                }),
                PortFix.of(P + "proxy/ClientProxy", "The Delirium overlay handler is registered on the Forge bus, where RenderGameOverlayEvent fires (only on the FML bus before, so it never drew)", (c, a) -> {
                    MethodNode m = a.method("registerTickHandlers", "()V");
                    MethodNode hooks = a.method("registerHooks", "()V");
                    List<AbstractInsnNode> body = code(m);
                    List<AbstractInsnNode[]> bus = find(hooks, i -> i.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) i).name.equals("EVENT_BUS")
                            && ((FieldInsnNode) i).owner.endsWith("/net/minecraftforge/common/MinecraftForge"));
                    List<AbstractInsnNode[]> register = find(hooks, i -> i.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) i).name.equals("register")
                            && ((MethodInsnNode) i).desc.equals("(Ljava/lang/Object;)V"));
                    if (m == null || body.size() != 3 || body.get(1).getOpcode() != Opcodes.INVOKESPECIAL || body.get(2).getOpcode() != Opcodes.RETURN
                            || bus.isEmpty() || register.isEmpty()) return false;
                    FieldInsnNode b = (FieldInsnNode) bus.get(0)[0];
                    MethodInsnNode reg = (MethodInsnNode) register.get(0)[0];
                    before(m, body.get(2), new FieldInsnNode(Opcodes.GETSTATIC, b.owner, b.name, b.desc), new FieldInsnNode(Opcodes.GETSTATIC, "minechem/Minechem", "INSTANCE", "Lminechem/Minechem;"),
                            new MethodInsnNode(Opcodes.INVOKEVIRTUAL, reg.owner, reg.name, reg.desc, false));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "Minechem", "The Delirium overlay is drawn once per frame under the HUD (the handler ran for every HUD element)", (c, a) -> {
                    MethodNode m = a.method("onPreRender");
                    List<AbstractInsnNode> body = code(m);
                    if (m == null || body.size() != 2 || !(body.get(0) instanceof MethodInsnNode call) || !call.name.equals("renderEffects")
                            || !call.owner.equals("minechem/render/EffectsRenderer") || !a.hasField("INSTANCE")) return false;
                    replace(m, call, aload(0), aload(1), hook(HOOKS, "deliriumOverlay", "(Ljava/lang/Object;Ljava/lang/Object;)V"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "utils/Recipe", "The recipe depth search remembers its answers while one pass runs (it walked every recipe tree anew and held the loading screen for minutes in big packs; same numbers)", (c, a) -> {
                    MethodNode original = null;
                    for (MethodNode m : c.methods) {
                        if (m.name.equals("getSize") && m.desc.endsWith("ILjava/util/Map;)I") && m.desc.startsWith("(L") && (m.access & Opcodes.ACC_STATIC) != 0) original = m;
                        if (m.name.equals(UNCACHED)) return false;
                    }
                    if (original == null || find(original, intConst(20)).isEmpty()) return false;
                    String desc = original.desc;
                    original.name = UNCACHED;
                    original.access = (original.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC;
                    original.signature = null;
                    // a stand-in of the same name and descriptor (the original's own recursion and cullRecipes call it), straight-line code
                    MethodNode stand = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "getSize", desc, null, null);
                    stand.instructions.add(new LdcInsnNode(Type.getObjectType(c.name)));
                    stand.instructions.add(aload(0));
                    stand.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
                    stand.instructions.add(aload(2));
                    stand.instructions.add(hook(HOOKS, "recipeSize", "(Ljava/lang/Class;Ljava/lang/Object;ILjava/util/Map;)I"));
                    stand.instructions.add(insn(Opcodes.IRETURN));
                    stand.maxStack = 4;
                    stand.maxLocals = 3;
                    c.methods.add(stand);
                    return true;
                }),
                PortFix.of(P + "render/EffectsRenderer", "The Delirium overlay's alpha is clamped to 220 (220 * m - 150 wrapped in the top byte: nearly transparent)", (c, a) -> {
                    MethodNode m = a.method("RenderDelirium");
                    AbstractInsnNode[] r = one(m, ldc(150.0F), op(Opcodes.FSUB), op(Opcodes.F2I), intConst(24), op(Opcodes.ISHL));
                    if (r == null) return false;
                    after(m, r[2], hook(HOOKS, "deliriumAlpha", "(I)I"));
                    return true;
                }));
    }

    private static final String STACK = "net/minecraft/item/ItemStack";
    /** The name Recipe.getSize gets; MinechemHooks.recipeSize calls it (keep in step). */
    static final String UNCACHED = "mcc$getSizeUncached";

    /** {@code this.<field> += perFrame} -> {@code this.<field> += MinechemHooks.tickStep(this, perTick)}. */
    private static boolean tickStep(MethodNode m, String field, float perFrame, float perTick) {
        AbstractInsnNode[] r = one(m, op(Opcodes.DUP), field(Opcodes.GETFIELD, field), ldc(perFrame), op(Opcodes.FADD), field(Opcodes.PUTFIELD, field));
        if (r == null) return false;
        replace(m, r[2], aload(0), cst(perTick), hook(HOOKS, "tickStep", "(Ljava/lang/Object;F)F"));
        grow(m, 1, 0);
        return true;
    }

    /** {@code this.slideShowTimer++} -> {@code this.slideShowTimer += MinechemHooks.slideStep(this)}. */
    private static boolean slideStep(MethodNode m) {
        AbstractInsnNode[] r = one(m, op(Opcodes.DUP), field(Opcodes.GETFIELD, "slideShowTimer"), op(Opcodes.ICONST_1), op(Opcodes.IADD), field(Opcodes.PUTFIELD, "slideShowTimer"));
        if (r == null) return false;
        replace(m, r[2], aload(0), hook(HOOKS, "slideStep", "(Ljava/lang/Object;)I"));
        grow(m, 1, 0);
        return true;
    }

    private static boolean isOneOf(String s, String... names) {
        for (String n : names) if (n.equals(s)) return true;
        return false;
    }
}
