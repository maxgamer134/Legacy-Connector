package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: Mariculture Deluxe 1.3.0 (1.7.10). */
final class MaricultureFixes {
    private static final String P = "mariculture/";
    private static final String HOOKS = "MaricultureHooks";
    private static final String STACK = "net/minecraft/item/ItemStack";
    private static final String WORLD = "net/minecraft/world/World";

    private MaricultureFixes() {}

    static List<PortFix> all() {
        List<PortFix> all = new ArrayList<>();
        all.addAll(items());
        all.addAll(fish());
        all.addAll(machines());
        all.addAll(world());
        return all;
    }

    private static List<PortFix> items() {
        return List.of(
                PortFix.of(P + "plugins/bloodmagic/ItemBoundRod", "The bound fishing rod's right-hand bait slot wraps from slot 8 to 0 (slot 7 looked at slot 0, slot 8 at the inventory)", (c, a) -> {
                    AbstractInsnNode[] hit = null;
                    MethodNode in = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, op(Opcodes.ILOAD), intConst(8), op(Opcodes.IF_ICMPNE), op(Opcodes.ICONST_0), op(Opcodes.ISTORE))) {
                            if (hit != null) return false;
                            hit = r;
                            in = m;
                        }
                    }
                    if (hit == null) return false;
                    replace(in, hit[1], new IntInsnNode(Opcodes.BIPUSH, 9));
                    return true;
                }),
                PortFix.of(P + "plugins/PluginAquaculture", "The Forestry aquatic backpack takes every Aquaculture fish (only the first fish's damage value matched)", (c, a) -> {
                    MethodNode m = a.method("postInit", "()V");
                    AbstractInsnNode[] r = one(m, i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && f.name.equals("fish")
                            && f.owner.endsWith("AquacultureItems"), call("<init>"));
                    if (r == null) return false;
                    MethodInsnNode init = (MethodInsnNode) r[1];
                    if (!init.desc.startsWith("(L") || !init.desc.endsWith("/net/minecraft/item/Item;)V") && !init.desc.equals("(Lnet/minecraft/item/Item;)V")) return false;
                    replace(m, init, insn(Opcodes.ICONST_1), new IntInsnNode(Opcodes.SIPUSH, 32767),
                            new MethodInsnNode(Opcodes.INVOKESPECIAL, init.owner, "<init>", init.desc.replace(";)V", ";II)V"), false));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "core/blocks/BlockWater", "An oyster takes one sand from the held stack (it stored the whole stack while the player lost one: a dupe)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, call("getCurrentEquippedItem"), call("copy"), call("setInventorySlotContents"));
                        if (r == null) continue;
                        replace(m, r[1], hook(HOOKS, "copyOne", "(" + a.mcDesc(STACK) + ")" + a.mcDesc(STACK)));
                        return true;
                    }
                    return false;
                }),
                PortFix.of(P + "core/items/ItemBottle", "Drinking from a heat-resistant bottle gives the heat-resistant bottle back (it gave a glass bottle)", (c, a) -> {
                    MethodNode m = a.method("onEaten");
                    AbstractInsnNode[] r = one(m, type(Opcodes.NEW, "/item/ItemStack"), op(Opcodes.DUP), field(Opcodes.GETSTATIC, "glass_bottle"), call("<init>"));
                    if (r == null) return false;
                    before(m, r[0], aload(0), aload(1), hook(HOOKS, "emptyBottle", "(Ljava/lang/Object;" + a.mcDesc(STACK) + ")" + a.mcDesc(STACK)));
                    remove(m, r);
                    return true;
                }),
                PortFix.of(P + "core/items/ItemCrafting", "A rockhopper egg is used up when it hatches (it never was: an endless spawner)", (c, a) -> {
                    MethodNode m = a.method("onItemUse");
                    AbstractInsnNode[] r = one(m, i -> i instanceof MethodInsnNode c2 && c2.name.equals("setPosition") && c2.owner.endsWith("EntityRockhopper"),
                            load(Opcodes.ALOAD, 3), op(Opcodes.ALOAD), call("spawnEntityInWorld"), op(Opcodes.POP));
                    if (r == null) return false;
                    after(m, r[4], aload(2), aload(1), hook(HOOKS, "useOne", "(" + a.mcDesc("net/minecraft/entity/player/EntityPlayer") + a.mcDesc(STACK) + ")V"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "api/fishery/fish/FishSpecies", "Walleye, pike and stickleback use the cod's icon (the jar has none for them)", (c, a) -> icons(a.method("registerIcon"))),
                PortFix.of(P + "core/items/ItemUpgrade", "The aquascum upgrade uses the filter upgrade's icon (the jar has none for it)", (c, a) -> icons(a.method("registerIcons"))));
    }

    private static List<PortFix> fish() {
        return List.of(
                PortFix.of(P + "fishery/fish/FishClown", "A clownfish feeder spawns the cow, sheep or pig it picked (only horses and chickens came out) and does nothing without water blocks (it threw)", (c, a) -> {
                    MethodNode m = a.method("affectWorld");
                    if (m == null || one(m, type(Opcodes.NEW, "/passive/EntityCow")) == null || one(m, type(Opcodes.NEW, "/passive/EntityHorse")) == null) return false;
                    delegate(m, HOOKS, "clownAffect", "(Ljava/lang/Object;" + a.mcDesc(WORLD) + "IIILjava/util/ArrayList;)V");
                    return true;
                }),
                PortFix.of(P + "fishery/fish/FishElectricRay", "An electric ray in a feeder skips sides with no RF receiver (it threw on the empty side)", (c, a) -> {
                    MethodNode m = a.method("affectWorld");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.GETSTATIC), call("canConnectEnergy"));
                    if (r == null) return false;
                    replace(m, r[2], hook(HOOKS, "canConnect", "(Ljava/lang/Object;Ljava/lang/Object;)Z"));
                    return true;
                }),
                PortFix.of(P + "fishery/fish/FishJelly", "Jellyfish poison lasts 10 seconds at level I (duration and level were swapped: 1 tick at level 201)", (c, a) -> swapEffects(c, 200)),
                PortFix.of(P + "fishery/fish/FishLungfish", "Lungfish water breathing lasts 25/100 seconds at level I (duration and level were swapped: 1 tick at level 501/2001)", (c, a) -> swapEffects(c, 500, 2000)),
                PortFix.of(P + "fishery/EntityHook", "A strong lure with good bait catches at once (the bite wait went negative and was rerolled every tick: the rod never caught anything)", (c, a) -> {
                    MethodNode m = a.method("onUpdate", "()V");
                    AbstractInsnNode[] r = one(m, op(Opcodes.DMUL), op(Opcodes.DSUB), op(Opcodes.D2I), field(Opcodes.PUTFIELD, "ticksCaughtDelay"));
                    if (r == null) return false;
                    after(m, r[2], insn(Opcodes.ICONST_1), new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "max", "(II)I", false));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "fishery/EntityHook", "The fishing hook does not burn in lava (it showed flames while fishing there)", (c, a) -> {
                    List<MethodNode> inits = new ArrayList<>();
                    for (MethodNode m : c.methods) if (m.name.equals("<init>")) inits.add(m);
                    if (inits.isEmpty()) return false;
                    for (MethodNode m : inits) {
                        beforeReturns(m, () -> new AbstractInsnNode[] {aload(0), insn(Opcodes.ICONST_1),
                                new FieldInsnNode(Opcodes.PUTFIELD, a.mc("net/minecraft/entity/Entity"), "isImmuneToFire", "Z")});
                        grow(m, 2, 0);
                    }
                    return true;
                }));
    }

    private static List<PortFix> machines() {
        return List.of(
                PortFix.of(P + "plugins/PluginForestry", "The Forestry squeezer makes the fish's real oil volume (the cast before the multiply gave most fish 0 mB)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, call("getFishOilVolume"), op(Opcodes.D2I), intConst(1000), op(Opcodes.IMUL));
                        if (r == null) continue;
                        before(m, r[1], new LdcInsnNode(1000.0), insn(Opcodes.DMUL));
                        remove(m, r[2], r[3]);
                        grow(m, 2, 0);
                        return true;
                    }
                    return false;
                }),
                PortFix.of(P + "plugins/PluginTConstruct", "Tinkers' cast-less basin recipes (metal blocks) become block casting recipes (only basin recipes with a cast were imported)", (c, a) -> {
                    for (MethodNode m : c.methods) {
                        AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "cast"), op(Opcodes.IFNULL), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "castingMetal"),
                                op(Opcodes.ASTORE), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "output"), op(Opcodes.ASTORE), op(Opcodes.ALOAD), op(Opcodes.ALOAD),
                                call("addBlockCasting"));
                        if (r == null) continue;
                        replace(m, r[1], new JumpInsnNode(Opcodes.IFNONNULL, ((JumpInsnNode) r[1]).label));
                        return true;
                    }
                    return false;
                }),
                PortFix.of(P + "core/blocks/BlockMetal", "Aluminium blocks join into columns by their own metadata (the check read x and y swapped)", (c, a) -> {
                    MethodNode m = a.method("isSameBlock");
                    List<AbstractInsnNode[]> reads = find(m, op(Opcodes.ALOAD), op(Opcodes.ICONST_1), op(Opcodes.IALOAD), op(Opcodes.ALOAD), op(Opcodes.ICONST_0),
                            op(Opcodes.IALOAD), op(Opcodes.ALOAD), op(Opcodes.ICONST_2), op(Opcodes.IALOAD), call("getBlockMetadata"));
                    if (reads.size() != 2) return false;
                    for (AbstractInsnNode[] r : reads) {
                        replace(m, r[1], insn(Opcodes.ICONST_0));
                        replace(m, r[4], insn(Opcodes.ICONST_1));
                    }
                    return true;
                }),
                PortFix.of(P + "core/blocks/BlockPressurisedWater", "The xp fluid's still and flowing textures are each in their place (they were swapped)", (c, a) -> {
                    LdcInsnNode flow = null, still = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, ldc("mariculture:liquids/xp_flow"))) flow = (LdcInsnNode) r[0];
                        for (AbstractInsnNode[] r : find(m, ldc("mariculture:liquids/xp_still"))) still = (LdcInsnNode) r[0];
                    }
                    if (flow == null || still == null || !storesTo(flow, "xp_still") || !storesTo(still, "xp_flow")) return false;
                    flow.cst = "mariculture:liquids/xp_still";
                    still.cst = "mariculture:liquids/xp_flow";
                    return true;
                }),
                PortFix.of(P + "core/blocks/BlockPressurisedWater", "Pressurised water acts at a 1 in 15 chance per update (one 'every 15th update' counter was shared by every block)", (c, a) -> {
                    MethodNode m = a.method("updateTick");
                    if (m == null || !m.desc.endsWith("Ljava/util/Random;)V")) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "tick"), intConst(15), op(Opcodes.IREM));
                    if (r == null || ((VarInsnNode) r[0]).var != 0) return false;
                    before(m, r[0], aload(5), new IntInsnNode(Opcodes.BIPUSH, 15), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/util/Random", "nextInt", "(I)I", false));
                    remove(m, r[0], r[1]);
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "core/blocks/BlockRenderedMachine", "Machines collide with the shape of the block itself (the collision box used the bounds left by the last block drawn)", (c, a) -> {
                    MethodNode m = a.method("getCollisionBoundingBoxFromPool");
                    String access = a.mcDesc("net/minecraft/world/IBlockAccess");
                    if (m == null || a.method("setBlockBoundsBasedOnState", "(" + access + "III)V") == null) return false;
                    head(m, aload(0), aload(1), iload(2), iload(3), iload(4),
                            new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "setBlockBoundsBasedOnState", "(" + access + "III)V", false));
                    grow(m, 5, 0);
                    return true;
                }),
                PortFix.of(P + "fishery/tile/TileFishTank", "Automation reaches every fish tank slot (slot 3 was missing from its slot list)", (c, a) -> {
                    MethodNode m = a.method("getAccessibleSlotsFromSide", "(I)[I");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETSTATIC, "all_slots"), op(Opcodes.ARETURN));
                    if (r == null || a.method("getSizeInventory", "()I") == null) return false;
                    replace(m, r[0], aload(0), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "getSizeInventory", "()I", false),
                            hook(HOOKS, "allSlots", "(I)[I"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "fishery/tile/TileFeeder", "'Fix broken fish' adds the missing salinity gene (it wrote the salinity tolerance into the temperature gene)", (c, a) -> {
                    MethodNode m = a.method("fixFish", "(I)V");
                    List<AbstractInsnNode[]> temps = find(m, field(Opcodes.GETSTATIC, "temperature"));
                    if (temps.size() != 6) return false;
                    FieldInsnNode t = (FieldInsnNode) temps.get(0)[0];
                    if (!t.owner.endsWith("/Fish") || !temps.stream().allMatch(r -> ((FieldInsnNode) r[0]).owner.equals(t.owner))) return false;
                    // the second block: hasKey(temperature) -> addDNA(salinity of species) -> addDNA(salinity of the secondary)
                    MethodInsnNode last = null;
                    for (AbstractInsnNode i = temps.get(5)[0]; i != null; i = i.getNext()) {
                        if (i instanceof MethodInsnNode mi && mi.name.equals("addDNA")) {
                            last = mi;
                            break;
                        }
                    }
                    if (last == null) return false;
                    for (int k = 3; k < 6; k++) ((FieldInsnNode) temps.get(k)[0]).name = "salinity";
                    last.name = "addLowerDNA";
                    return true;
                }),
                PortFix.of(P + "fishery/tile/TileFeeder", "The fish feeder screen shows the scanned water block (the sync read the field id as the block id)", (c, a) -> {
                    MethodNode m = a.method("setGUIData", "(II)V");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ILOAD, 1), call("getBlockById"));
                    if (r == null) return false;
                    replace(m, r[0], iload(2));
                    return true;
                }),
                PortFix.of(P + "fishery/tile/TileSifter", "A sifter with the storage upgrade drops the bait that does not fit above it (it was voided)", (c, a) -> {
                    MethodNode m = a.method("process");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "inventory"), op(Opcodes.ALOAD), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "slots"),
                            call("addItemStackToInventory"), op(Opcodes.POP));
                    if (r == null) return false;
                    before(m, r[5], aload(0), aload(((VarInsnNode) r[1]).var),
                            hook(HOOKS, "sifterOverflow", "(ZLjava/lang/Object;" + a.mcDesc(STACK) + ")Z"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "fishery/tile/TileSifter", "Automation takes bait out of either half of a sifter (the second half read its own, never set, storage flag)", (c, a) -> {
                    MethodNode m = a.method("canExtractItem");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "hasInventory"), op(Opcodes.IRETURN));
                    if (r == null || c.methods.stream().noneMatch(x -> x.name.equals("getMaster"))) return false;
                    replace(m, r[1], hook(HOOKS, "sifterHasInventory", "(Ljava/lang/Object;)Z"));
                    return true;
                }));
    }

    private static List<PortFix> world() {
        return List.of(
                PortFix.of("maritech/plugins/RitualOfTheBloodRiver$MasterStoneModifier", "The Ritual of the Blood River's incubator bonus ends when the ritual stops (it stayed forever)", (c, a) -> {
                    MethodNode value = a.method("getValue", "()D");
                    MethodNode update = a.method("update");
                    AbstractInsnNode[] r = one(value, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "isActive"));
                    if (r == null || update == null || !update.desc.startsWith("(Ljava/lang/String;" + a.mcDesc(WORLD))) return false;
                    replace(value, r[1], hook(HOOKS, "bloodRiverActive", "(Ljava/lang/Object;)Z"));
                    head(update, aload(0), aload(2), hook(HOOKS, "bloodRiverTouch", "(Ljava/lang/Object;" + a.mcDesc(WORLD) + ")V"));
                    grow(update, 2, 0);
                    return true;
                }),
                PortFix.of("maritech/world/WorldGenGas", "A natural gas pocket that replaced nothing puts no gas-sand marker at x 0, z 0", (c, a) -> {
                    MethodNode m = a.method("generate");
                    AbstractInsnNode[] r = one(m, call("getTopSolidOrLiquidBlock"), op(Opcodes.ICONST_1), op(Opcodes.ISUB), op(Opcodes.ILOAD), field(Opcodes.GETSTATIC, "sands"),
                            op(Opcodes.ICONST_0), op(Opcodes.ICONST_2), call("setBlock"));
                    if (r == null) return false;
                    String w = a.mcDesc(WORLD);
                    replace(m, r[0], hook(HOOKS, "gasTop", "(" + w + "II)I"));
                    replace(m, r[7], hook(HOOKS, "gasMarker", "(" + w + "III" + a.mcDesc("net/minecraft/block/Block") + "II)Z"));
                    return true;
                }),
                PortFix.of(P + "world/BlockCoral", "Kelp grows with its top on top and only into water (a middle piece went above the old top, and could replace any block)", (c, a) -> {
                    MethodNode m = a.method("updateKelp");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETSTATIC, "KELP_GROWTH_CHANCE"), call("nextInt"));
                    if (r == null || !m.desc.endsWith("Ljava/util/Random;)V")) return false;
                    FieldInsnNode chance = (FieldInsnNode) r[1];
                    body(m, 7, aload(5), new FieldInsnNode(Opcodes.GETSTATIC, chance.owner, chance.name, chance.desc), aload(0), aload(1), iload(2), iload(3), iload(4),
                            hook(HOOKS, "kelpGrow", "(Ljava/util/Random;ILjava/lang/Object;" + a.mcDesc(WORLD) + "III)V"), insn(Opcodes.RETURN));
                    return true;
                }),
                PortFix.of(P + "world/BlockCoral", "Breaking a kelp top leaves a top below it (only a broken middle did)", (c, a) -> {
                    MethodNode m = a.method("breakBlock");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ILOAD, 6), op(Opcodes.IFGT));
                    if (r == null || code(m).get(0) != r[0]) return false;
                    before(m, r[1], insn(Opcodes.ICONST_1));
                    replace(m, r[1], new JumpInsnNode(Opcodes.IF_ICMPGT, ((JumpInsnNode) r[1]).label));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "world/BlockCoral", "Kelp on mossy cobblestone or stone bricks spreads the moss to nearby blocks (it read blocks around the world origin and never spread)", (c, a) -> {
                    MethodNode m = a.method("updateMoss");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), field(Opcodes.GETSTATIC, "KELP_SPREAD_CHANCE"), call("nextInt"));
                    if (r == null || !m.desc.endsWith("Ljava/util/Random;)V")) return false;
                    FieldInsnNode chance = (FieldInsnNode) r[1];
                    body(m, 6, aload(5), new FieldInsnNode(Opcodes.GETSTATIC, chance.owner, chance.name, chance.desc), aload(1), iload(2), iload(3), iload(4),
                            hook(HOOKS, "kelpMoss", "(Ljava/util/Random;I" + a.mcDesc(WORLD) + "III)V"), insn(Opcodes.RETURN));
                    return true;
                }),
                PortFix.of(P + "world/BlockCoral", "Each coral plant keeps to its own support rules: kelp to the kelp rules, coral to the coral rules (the rule was picked by the meta of the block below, so coral on gravel or a kelp stalk was held by the kelp rules)", (c, a) -> {
                    MethodNode m = a.method("onNeighborBlockChange");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.ILOAD), i -> i.getOpcode() == Opcodes.INVOKESTATIC && i instanceof MethodInsnNode mi
                            && mi.owner.equals(c.name) && mi.name.equals("canSustainPlant"), op(Opcodes.IFNE));
                    MethodInsnNode plant = r == null ? null : (MethodInsnNode) r[2];
                    String below = plant == null ? null : plant.desc.substring(0, plant.desc.indexOf(')') + 1);
                    if (plant == null || !m.desc.startsWith("(" + a.mcDesc(WORLD) + "III") || !below.equals("(" + a.mcDesc("net/minecraft/block/Block") + "I)")
                            || a.method("canSustainKelp", below + "Z") == null || a.method("canSustainCoral", below + "Z") == null) return false;
                    int block = ((VarInsnNode) r[0]).var;
                    int meta = ((VarInsnNode) r[1]).var;
                    replace(m, plant, new MethodInsnNode(Opcodes.INVOKESTATIC, c.name, "canSustainKelp", below + "Z", false),
                            aload(block), iload(meta), new MethodInsnNode(Opcodes.INVOKESTATIC, c.name, "canSustainCoral", below + "Z", false),
                            aload(1), iload(2), iload(3), iload(4), hook(HOOKS, "coralSupport", "(ZZ" + a.mcDesc(WORLD) + "III)Z"));
                    m.maxStack = Math.max(m.maxStack, 6);
                    return true;
                }),
                PortFix.of(P + "world/decorate/WorldGenReef", "Reef coral is placed only where coral can stand (some went on gravel or dirt and popped off on the next update)", (c, a) -> {
                    MethodNode m = a.method("generate");
                    String set = "(III" + a.mcDesc("net/minecraft/block/Block") + "II)Z";
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETSTATIC, "plantStatic"), op(Opcodes.ALOAD), intConst(8), call("nextInt"), op(Opcodes.ICONST_2),
                            op(Opcodes.IADD), op(Opcodes.ICONST_2), i -> i instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKEVIRTUAL
                                    && mi.name.equals("setBlock") && mi.desc.equals(set) && mi.owner.endsWith("/" + WORLD));
                    if (r == null) return false;
                    replace(m, r[7], hook(HOOKS, "reefCoral", "(" + a.mcDesc(WORLD) + "III" + a.mcDesc("net/minecraft/block/Block") + "II)Z"));
                    return true;
                }),
                PortFix.of(P + "world/EntityRockhopper", "Healing a tamed rockhopper with fish food uses one fish (it used none)", (c, a) -> {
                    MethodNode m = a.method("interact");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), ldc(5.0F), call("heal"));
                    if (r == null) return false;
                    before(m, r[0], aload(1), aload(2), hook(HOOKS, "useOne", "(" + a.mcDesc("net/minecraft/entity/player/EntityPlayer") + a.mcDesc(STACK) + ")V"));
                    grow(m, 2, 0);
                    return true;
                }));
    }

    /** Runs every icon name of {@code m} through {@code MaricultureHooks.icon} (missing art mapped to a sibling's). */
    private static boolean icons(MethodNode m) {
        List<AbstractInsnNode[]> calls = find(m, call("registerIcon"));
        if (calls.isEmpty()) return false;
        for (AbstractInsnNode[] r : calls) before(m, r[0], hook(HOOKS, "icon", "(Ljava/lang/String;)Ljava/lang/String;"));
        return true;
    }

    /** {@code new PotionEffect(id, 1, duration)} -> {@code new PotionEffect(id, duration, 0)} for each listed duration. */
    private static boolean swapEffects(org.objectweb.asm.tree.ClassNode c, int... durations) {
        List<Object[]> hits = new ArrayList<>();
        for (MethodNode m : c.methods) {
            for (AbstractInsnNode[] r : find(m, field(Opcodes.GETFIELD, "id"), op(Opcodes.ICONST_1), any(), i -> i instanceof MethodInsnNode mi && mi.name.equals("<init>")
                    && mi.desc.equals("(III)V") && mi.owner.endsWith("/PotionEffect"))) {
                Integer n = intValue(r[2]);
                if (n == null) continue;
                for (int d : durations) if (d == n) hits.add(new Object[] {m, r});
            }
        }
        if (hits.size() != durations.length) return false;
        for (Object[] h : hits) {
            MethodNode m = (MethodNode) h[0];
            AbstractInsnNode[] r = (AbstractInsnNode[]) h[1];
            int n = intValue(r[2]);
            replace(m, r[1], n <= Short.MAX_VALUE ? new IntInsnNode(Opcodes.SIPUSH, n) : new LdcInsnNode(n));
            replace(m, r[2], insn(Opcodes.ICONST_0));
        }
        return true;
    }

    /** Replaces the whole method body (no branches) and sets its maximum stack depth. */
    private static void body(MethodNode m, int maxStack, AbstractInsnNode... insns) {
        InsnList list = new InsnList();
        for (AbstractInsnNode i : insns) list.add(i);
        m.instructions.clear();
        m.instructions.add(list);
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) m.localVariables.clear();
        m.maxStack = Math.max(m.maxStack, maxStack);
    }

    /** Whether the value of {@code label}'s instruction is stored next into static field {@code name}. */
    private static boolean storesTo(AbstractInsnNode label, String name) {
        for (AbstractInsnNode i = label.getNext(); i != null; i = i.getNext()) {
            if (i instanceof LdcInsnNode) return false;
            if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTSTATIC) return f.name.equals(name);
        }
        return false;
    }
}
