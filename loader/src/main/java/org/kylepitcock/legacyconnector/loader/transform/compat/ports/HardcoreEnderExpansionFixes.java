package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: Hardcore Ender Expansion 1.8.6 (1.7.10). */
final class HardcoreEnderExpansionFixes {
    private static final String P = "chylex/hee/";
    private static final String HOOKS = "HardcoreEnderExpansionHooks";
    private static final String POS = P + "system/util/BlockPosM";

    private HardcoreEnderExpansionFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "block/BlockDeathFlower", "The death flower rolls its enderman limit once per step and counts the endermen it spawns (1.7.10 re-rolled the limit at every attempt and never counted, so a step spawned up to 30)", (c, a) -> {
                    MethodNode m = a.method("updateFlowerLogic");
                    if (m == null) return false;
                    AbstractInsnNode[] roll = one(m, op(Opcodes.ALOAD), op(Opcodes.ILOAD), op(Opcodes.ICONST_2), op(Opcodes.IDIV), callOn("java/util/Random", "nextInt"), op(Opcodes.IADD));
                    // the enderman spawn of the loop: the first spawn after the roll (the method spawns more later)
                    AbstractInsnNode[] spawn = null;
                    if (roll != null) {
                        List<AbstractInsnNode> order = code(m);
                        int from = order.indexOf(roll[4]);
                        for (AbstractInsnNode[] s : find(m, call("spawnEntityInWorld"), op(Opcodes.POP))) {
                            if (order.indexOf(s[0]) > from) {
                                spawn = s;
                                break;
                            }
                        }
                    }
                    AbstractInsnNode[] loop = one(m, op(Opcodes.ICONST_0), op(Opcodes.ISTORE), op(Opcodes.ICONST_0), op(Opcodes.ISTORE), op(Opcodes.ILOAD), intConst(30));
                    if (roll == null || spawn == null || loop == null) return false;
                    int attempt = ((VarInsnNode) loop[1]).var, spawned = ((VarInsnNode) loop[3]).var;
                    replace(m, roll[4], iload(attempt), hook(HOOKS, "deathFlowerRoll", "(Ljava/util/Random;II)I"));
                    after(m, spawn[1], new IincInsnNode(spawned, 1));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "world/structure/island/biome/feature/island/StructureShadowOrchid", "Enchanted Island shadow orchids grow on the free spots they were rolled for (1.7.10 wrote them all onto the first orchid)", (c, a) -> {
                    MethodNode m = a.method("generate");
                    if (m == null) return false;
                    List<AbstractInsnNode[]> sets = find(m, op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), field(Opcodes.GETSTATIC, "crossed_decoration"), any(), call("setBlock"));
                    List<AbstractInsnNode[]> airs = find(m, op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD), call("isAir"));
                    // the first isAir has an iinc among its arguments, so only the extra orchids' check matches
                    if (sets.size() != 2 || airs.size() != 1) return false;
                    for (int k = 0; k < 3; k++) ((VarInsnNode) sets.get(1)[k]).var = ((VarInsnNode) airs.get(0)[k]).var;
                    return true;
                }),
                PortFix.of(P + "world/structure/island/biome/decorator/BiomeDecoratorEnchantedIsland", "Enchanted Island violet moss patches move 8-18 blocks in the rolled direction (1.7.10 cast the cosine and sine to int, so they stayed put)", (c, a) -> {
                    MethodNode found = null;
                    List<AbstractInsnNode[]> casts = null;
                    for (MethodNode m : c.methods) {
                        List<AbstractInsnNode[]> r = new java.util.ArrayList<>(find(m, callOn("MathHelper", "cos"), op(Opcodes.F2I), op(Opcodes.I2F)));
                        r.addAll(find(m, callOn("MathHelper", "sin"), op(Opcodes.F2I), op(Opcodes.I2F)));
                        if (r.isEmpty()) continue;
                        if (found != null) return false;
                        found = m;
                        casts = r;
                    }
                    if (found == null || casts.size() != 2) return false;
                    for (AbstractInsnNode[] r : casts) remove(found, r[1], r[2]);
                    return true;
                }),
                PortFix.of(P + "world/structure/island/biome/feature/island/StructureGooLake", "Enchanted Island goo lake discs get 1-2 passes (Math.min gave 0-1, so a third placed nothing)", (c, a) -> {
                    MethodNode m = a.method("generate");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ICONST_1), op(Opcodes.ALOAD), op(Opcodes.ICONST_3), callOn("java/util/Random", "nextInt"), call("min", "(II)I"));
                    if (r == null) return false;
                    ((MethodInsnNode) r[4]).name = "max";
                    return true;
                }),
                PortFix.of(P + "world/feature/WorldGenBlob", "The common blob pattern's end powder ore cluster tries 8-15 spots (it set no attempts and placed no ore)", (c, a) -> {
                    MethodNode m = a.method("<clinit>");
                    if (m == null) return false;
                    String cluster = P + "world/feature/blobs/populators/BlobPopulatorOreCluster";
                    List<AbstractInsnNode[]> it = find(m, i -> i instanceof MethodInsnNode n && n.owner.equals(cluster) && n.name.equals("iterationAmount"));
                    if (it.size() != 1) return false;
                    AbstractInsnNode next = next(it.get(0)[0]);
                    if (next instanceof MethodInsnNode n && n.name.equals("attempts")) return false;
                    after(m, it.get(0)[0], new IntInsnNode(Opcodes.BIPUSH, 8), new IntInsnNode(Opcodes.BIPUSH, 15),
                            new MethodInsnNode(Opcodes.INVOKEVIRTUAL, cluster, "attempts", "(II)L" + cluster + ";", false));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "world/structure/island/biome/feature/island/laboratory/LaboratoryPlan", "The laboratory's first room is drawn over the whole island (1.7.10 drew -104..103 as island coordinates: always one quarter)", (c, a) -> {
                    MethodNode m = a.method("generate");
                    if (m == null) return false;
                    List<AbstractInsnNode[]> r = find(m, intConst(208), callOn("java/util/Random", "nextInt"), intConst(104), op(Opcodes.ISUB));
                    if (r.size() != 2) return false;
                    for (AbstractInsnNode[] x : r) remove(m, x[2], x[3]);
                    return true;
                }),
                PortFix.of(P + "world/structure/island/biome/feature/island/laboratory/LaboratoryPlan", "Laboratory halls step at most one block from the previous hall (1.7.10 never updated the previous height)", (c, a) -> {
                    MethodNode m = a.method("generate");
                    if (m == null) return false;
                    // the hall loop: abs(hall.y - prevY) > 1 || abs(hall.y - startY) > 3 || !hasSpaceFor(hall, room) -> break; else next step
                    AbstractInsnNode[] prev = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "y"), op(Opcodes.ILOAD), op(Opcodes.ISUB), call("abs"), op(Opcodes.ICONST_1), op(Opcodes.IF_ICMPGT));
                    if (prev == null) return false;
                    int hall = ((VarInsnNode) prev[0]).var, prevY = ((VarInsnNode) prev[2]).var;
                    AbstractInsnNode[] space = null;
                    for (AbstractInsnNode[] s : find(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), op(Opcodes.ALOAD), call("hasSpaceFor"), op(Opcodes.IFNE), op(Opcodes.GOTO), op(Opcodes.GOTO))) {
                        if (((VarInsnNode) s[1]).var == hall) {
                            if (space != null) return false;
                            space = s;
                        }
                    }
                    if (space == null) return false;
                    FieldInsnNode y = (FieldInsnNode) prev[1];
                    before(m, space[6], aload(hall), new FieldInsnNode(Opcodes.GETFIELD, y.owner, y.name, y.desc), new VarInsnNode(Opcodes.ISTORE, prevY));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "mechanics/charms/handler/CharmEvents", "Charm of Agility gives the summed (spd - 1) as speed (1.15 is +15%; 1.7.10 gave 0.15 x the summed spd)", (c, a) -> {
                    MethodNode m = a.method("onPlayerTick");
                    if (m == null) return false;
                    AbstractInsnNode[] sum = one(m, ldc("spd"), call("getPropSummed"));
                    AbstractInsnNode[] amount = one(m, field(Opcodes.GETFIELD, "attrSpeed"), call("getAmount"), op(Opcodes.FLOAD), op(Opcodes.F2D), op(Opcodes.DMUL));
                    if (sum == null || amount == null) return false;
                    MethodInsnNode s = (MethodInsnNode) sum[1];
                    replace(m, s, new MethodInsnNode(Opcodes.INVOKESTATIC, s.owner, "getProp", s.desc.replace(")F", ")[F"), false), hook(HOOKS, "charmSpeedBonus", "([F)F"));
                    replace(m, amount[1], insn(Opcodes.POP), insn(Opcodes.DCONST_1));
                    return true;
                }),
                PortFix.of(P + "mechanics/charms/handler/CharmEvents", "Charm of Digestive Recover heals value x hunger bars (1.7.10 healed (value - 1) x nutrition: nothing at 0.5 and 1.0)", (c, a) -> {
                    MethodNode m = a.method("onPlayerFinishUsingItem");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, ldc("healthperhunger"), op(Opcodes.ILOAD), op(Opcodes.I2F), call("getPropPercentIncrease"));
                    if (r == null || a.method("lc$digestive") != null) return false;
                    MethodInsnNode inc = (MethodInsnNode) r[3];
                    MethodNode helper = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "lc$digestive", inc.desc, null, null);
                    helper.instructions.add(aload(0));
                    helper.instructions.add(aload(1));
                    helper.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, inc.owner, "getProp", inc.desc.replace("F)F", ")[F"), false));
                    helper.instructions.add(new VarInsnNode(Opcodes.FLOAD, 2));
                    helper.instructions.add(hook(HOOKS, "charmDigestive", "([FF)F"));
                    helper.instructions.add(insn(Opcodes.FRETURN));
                    helper.maxStack = 2;
                    helper.maxLocals = 3;
                    c.methods.add(helper);
                    replace(m, inc, new MethodInsnNode(Opcodes.INVOKESTATIC, c.name, "lc$digestive", inc.desc, false));
                    return true;
                }),
                PortFix.of(P + "mechanics/charms/handler/CharmEvents", "Charm of Life Steal heals once per threshold and carries the rest over (1.7.10 took only the last hit off the total, then healed on every hit)", (c, a) -> {
                    MethodNode m = a.method("onLivingHurt");
                    if (m == null) return false;
                    AbstractInsnNode[] threshold = one(m, op(Opcodes.ALOAD), op(Opcodes.ILOAD), op(Opcodes.FALOAD), op(Opcodes.FCMPL), op(Opcodes.IFLT));
                    AbstractInsnNode[] take = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "ammount"), op(Opcodes.FNEG), call("adjustValue"));
                    if (threshold == null || take == null) return false;
                    replace(m, take[0], aload(((VarInsnNode) threshold[0]).var));
                    replace(m, take[1], iload(((VarInsnNode) threshold[1]).var), insn(Opcodes.FALOAD));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "mechanics/charms/handler/CharmEvents", "Charm of Damage Redirection takes the redirected share off the hit (1.7.10 subtracted the fraction itself, e.g. 0.15 damage)", (c, a) -> {
                    MethodNode m = a.method("onLivingHurt");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.DUP), field(Opcodes.GETFIELD, "ammount"), op(Opcodes.ALOAD), op(Opcodes.ILOAD), op(Opcodes.FALOAD), op(Opcodes.FSUB),
                            field(Opcodes.PUTFIELD, "ammount"));
                    if (r == null) return false;
                    FieldInsnNode f = (FieldInsnNode) r[2];
                    after(m, r[5], aload(((VarInsnNode) r[0]).var), new FieldInsnNode(Opcodes.GETFIELD, f.owner, f.name, f.desc), insn(Opcodes.FMUL));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(P + "entity/boss/EntityMiniBossEnderEye", "The Ender Eye saves its sleep state (Asleep; it only lived in the data watcher, so an awake eye fell asleep after a reload)", (c, a) -> {
                    String tag = a.mcDesc("net/minecraft/nbt/NBTTagCompound");
                    String write = "(" + tag + ")V";
                    if (a.method("writeEntityToNBT", write) != null || a.method("readEntityFromNBT", write) != null
                            || a.method("isAsleep", "()Z") == null || a.method("setIsAsleep", "(Z)V") == null) return false;
                    MethodNode w = new MethodNode(Opcodes.ACC_PUBLIC, "writeEntityToNBT", write, null, null);
                    w.instructions.add(aload(0));
                    w.instructions.add(aload(1));
                    w.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.superName, "writeEntityToNBT", write, false));
                    w.instructions.add(aload(1));
                    w.instructions.add(cst("Asleep"));
                    w.instructions.add(aload(0));
                    w.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "isAsleep", "()Z", false));
                    w.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, a.mc("net/minecraft/nbt/NBTTagCompound"), "setBoolean", "(Ljava/lang/String;Z)V", false));
                    w.instructions.add(insn(Opcodes.RETURN));
                    w.maxStack = 3;
                    w.maxLocals = 2;
                    MethodNode r = new MethodNode(Opcodes.ACC_PUBLIC, "readEntityFromNBT", write, null, null);
                    r.instructions.add(aload(0));
                    r.instructions.add(aload(1));
                    r.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, c.superName, "readEntityFromNBT", write, false));
                    r.instructions.add(aload(0));
                    r.instructions.add(aload(1));
                    r.instructions.add(hook(HOOKS, "eyeAsleep", write.replace(")V", ")Z")));
                    r.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "setIsAsleep", "(Z)V", false));
                    r.instructions.add(insn(Opcodes.RETURN));
                    r.maxStack = 2;
                    r.maxLocals = 2;
                    c.methods.add(w);
                    c.methods.add(r);
                    return true;
                }),
                PortFix.of(P + "entity/boss/EntityBossEnderDemon", "The Ender Demon's death counter runs on the client too, so the corpse flips while it explodes (1.7.10 counted on the server only)", (c, a) -> {
                    MethodNode m = a.method("onDeathUpdate", "()V");
                    if (m == null || find(m, field("deathTime")).isEmpty()) return false;
                    head(m, aload(0), hook(HOOKS, "demonClientDeathTick", "(Ljava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "block/BlockDragonEggCustom", "The dragon egg never teleports above or below the world or past its border (placing failed there and the egg was deleted)", (c, a) -> {
                    MethodNode m = a.method("teleportNearby");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, i -> i instanceof MethodInsnNode n && n.owner.equals(POS) && n.name.equals("getMaterial"));
                    if (r == null) return false;
                    MethodInsnNode n = (MethodInsnNode) r[0];
                    replace(m, n, hook(HOOKS, "eggSpotMaterial", "(Ljava/lang/Object;" + n.desc.substring(1)));
                    return true;
                }),
                PortFix.of(P + "mechanics/energy/EnergyChunkData", "Corrupted energy is released in its own chunk, only into air (1.7.10 used the chunk x/z as block x/z: near the world origin)", (c, a) -> {
                    MethodNode m = a.method("onUpdate");
                    if (m == null) return false;
                    AbstractInsnNode[] x = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "x"), op(Opcodes.ALOAD), intConst(16), callOn("java/util/Random", "nextInt"), op(Opcodes.IADD));
                    AbstractInsnNode[] z = one(m, op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "z"), op(Opcodes.ALOAD), intConst(16), callOn("java/util/Random", "nextInt"), op(Opcodes.IADD));
                    AbstractInsnNode[] set = one(m, i -> i instanceof MethodInsnNode n && n.owner.equals(POS) && n.name.equals("setBlock"));
                    if (x == null || z == null || set == null) return false;
                    if (!(((FieldInsnNode) x[1]).owner.equals(c.name)) || !(((FieldInsnNode) z[1]).owner.equals(c.name))) return false;
                    MethodInsnNode s = (MethodInsnNode) set[0];
                    if (!s.desc.endsWith("I)Z") || org.objectweb.asm.Type.getArgumentTypes(s.desc).length != 3) return false;
                    after(m, x[1], new IntInsnNode(Opcodes.BIPUSH, 16), insn(Opcodes.IMUL));
                    after(m, z[1], new IntInsnNode(Opcodes.BIPUSH, 16), insn(Opcodes.IMUL));
                    replace(m, s, hook(HOOKS, "energyRelease", "(Ljava/lang/Object;" + s.desc.substring(1)));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "gui/ContainerExtractionTable", "Shift-clicking out of the extraction table merges into the whole player inventory (it started at slot 11, skipping 8 slots)", (c, a) -> {
                    MethodNode m = a.method("transferStackInSlot");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), intConst(11), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "inventorySlots"));
                    if (r == null) return false;
                    replace(m, r[2], insn(Opcodes.ICONST_3));
                    return true;
                }),
                PortFix.of(P + "item/ItemSpatialDashGem", "The Spatial Dash gem works while its charge lasts with the Capacity enhancement (it checked the base 300)", (c, a) -> {
                    MethodNode m = a.method("onItemRightClick");
                    String stack = a.mcDesc("net/minecraft/item/ItemStack");
                    if (m == null || a.method("getMaxDamage", "(" + stack + ")I") == null) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), call("getMaxDamage", "()I"));
                    if (r == null || ((VarInsnNode) r[0]).var != 0) return false;
                    MethodInsnNode n = (MethodInsnNode) r[1];
                    replace(m, n, aload(1), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, c.name, "getMaxDamage", "(" + stack + ")I", false));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "item/ItemCurse", "Cursing a mob uses up one curse, as placing or throwing one does (one curse cursed any number of mobs)", (c, a) -> {
                    MethodNode m = a.method("itemInteractionForEntity");
                    if (m == null) return false;
                    AbstractInsnNode[] r = one(m, call("spawnEntityInWorld"), op(Opcodes.POP));
                    if (r == null) return false;
                    String stack = a.mc("net/minecraft/item/ItemStack");
                    after(m, r[1], aload(1), insn(Opcodes.DUP), new FieldInsnNode(Opcodes.GETFIELD, stack, "stackSize", "I"), insn(Opcodes.ICONST_1), insn(Opcodes.ISUB),
                            new FieldInsnNode(Opcodes.PUTFIELD, stack, "stackSize", "I"));
                    grow(m, 3, 0);
                    return true;
                }),
                PortFix.of(P + "item/ItemScorchingPickaxe", "The Scorching Pickaxe harvests every block a pickaxe mines and mines ravaged smooth and glowing bricks at 16x (stone bricks, end stone, quartz ... dropped nothing)", (c, a) -> {
                    String block = a.mcDesc("net/minecraft/block/Block");
                    MethodNode harvest = a.method("canHarvestBlock", "(" + block + a.mcDesc("net/minecraft/item/ItemStack") + ")Z");
                    MethodNode speed = a.method("getDigSpeed");
                    if (harvest == null || speed == null || !speed.desc.equals("(" + a.mcDesc("net/minecraft/item/ItemStack") + block + "I)F")) return false;
                    String blocks = P + "init/BlockList";
                    if (one(speed, i -> i instanceof FieldInsnNode f && f.owner.equals(blocks) && f.name.equals("ravaged_brick")) == null) return false;
                    beforeReturns(harvest, () -> new AbstractInsnNode[] {aload(1), hook(HOOKS, "scorchingHarvest", "(Z" + block + ")Z")});
                    beforeReturns(speed, () -> new AbstractInsnNode[] {aload(2), new FieldInsnNode(Opcodes.GETSTATIC, blocks, "ravaged_brick_smooth", block),
                            new FieldInsnNode(Opcodes.GETSTATIC, blocks, "ravaged_brick_glow", block), hook(HOOKS, "scorchingSpeed", "(F" + block + block + block + ")F")});
                    grow(harvest, 1, 0);
                    grow(speed, 3, 0);
                    return true;
                }),
                PortFix.of(P + "tileentity/TileEntityEnhancedBrewingStand", "Taking part of a stack from the enhanced brewing stand leaves the rest, and the powder slot takes only end powder from hoppers too (1.7.10 took the whole stack)", (c, a) -> {
                    String stack = a.mcDesc("net/minecraft/item/ItemStack");
                    MethodNode decr = a.method("decrStackSize", "(II)" + stack);
                    MethodNode valid = a.method("isItemValidForSlot", "(I" + stack + ")Z");
                    if (decr == null || valid == null || find(decr, call("getStackInSlotOnClosing")).size() != 1) return false;
                    AbstractInsnNode[] powder = one(valid, field(Opcodes.GETSTATIC, "end_powder"));
                    if (powder == null) return false;
                    FieldInsnNode p = (FieldInsnNode) powder[0];
                    delegate(decr, HOOKS, "brewingDecr", "(Ljava/lang/Object;II)" + stack);
                    beforeReturns(valid, () -> new AbstractInsnNode[] {iload(1), aload(2), new FieldInsnNode(Opcodes.GETSTATIC, p.owner, p.name, p.desc),
                            hook(HOOKS, "brewingSlotValid", "(ZI" + stack + p.desc + ")Z")});
                    grow(valid, 3, 0);
                    return true;
                }),
                PortFix.of(P + "entity/block/EntityBlockFallingDragonEgg", "A falling dragon egg that lands in a torch, slab or other solid-placed block pops that block as an item before taking its place (it was overwritten without a drop)", (c, a) -> {
                    MethodNode m = a.method("onUpdate", "()V");
                    String world = a.mcDesc("net/minecraft/world/World");
                    String block = a.mcDesc("net/minecraft/block/Block");
                    // this.worldObj: still a field read here (the virtual-field pass turns it into mcc$get$worldObj later, the copy too)
                    java.util.function.Predicate<AbstractInsnNode> getWorld = i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD
                            && f.name.equals("worldObj") && f.desc.equals(world) || i instanceof MethodInsnNode mi && mi.name.equals("mcc$get$worldObj") && mi.desc.endsWith(")" + world);
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), load(Opcodes.ALOAD, 0), getWorld, load(Opcodes.ALOAD, 0), call("getBlock", "()" + block),
                            i -> i instanceof MethodInsnNode mi && mi.owner.equals(POS) && mi.name.equals("setBlock") && mi.desc.equals("(" + world + block + ")Z"));
                    if (r == null) return false;
                    before(m, r[0], aload(((VarInsnNode) r[0]).var), aload(0), r[2].clone(java.util.Map.of()),
                            hook(HOOKS, "eggLanding", "(Ljava/lang/Object;" + world + ")V"));
                    grow(m, 2, 0);
                    return true;
                }));
    }
}
