package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: GeoChests 1.2.x (1.7.10). */
final class GeoChestsFixes {
    private static final String TILE = "mod/geochests/GeoChestTileEntity";
    private static final String HOOKS = "GeoChestsHooks";

    private GeoChestsFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(TILE, "A geochest's stored entities match their types after every swap (the type list was never cleared, so entities came out as the wrong kind or again)", (c, a) -> {
                    MethodNode m = a.method("swapEntitiesOut", "()V");
                    AbstractInsnNode[] r = one(m, call("setEntitiesNBT"), op(Opcodes.ALOAD), field(Opcodes.GETFIELD, "m_entityNBTTemp"), call("clear"));
                    if (r == null || !a.hasField("m_entityClassTemp")) return false;
                    FieldInsnNode nbt = (FieldInsnNode) r[2];
                    after(m, r[3], aload(0), new FieldInsnNode(Opcodes.GETFIELD, nbt.owner, "m_entityClassTemp", nbt.desc),
                            new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/util/ArrayList", "clear", "()V", false));
                    return true;
                }),
                PortFix.of(TILE, "With Swap Down, a geochest's exclude ranges are shifted down with its cube (a nested chest's cube could be swapped twice)", (c, a) -> {
                    List<Object[]> hits = new ArrayList<>();
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, i -> i instanceof MethodInsnNode mi && mi.name.equals("<init>") && mi.owner.endsWith("$Range3D"))) {
                            for (AbstractInsnNode i = r[0].getPrevious(); i != null; i = i.getPrevious()) {
                                if (i instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) {
                                    if (!t.desc.endsWith("$Range3D")) return false;
                                    break;
                                }
                                if (i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && f.name.equals("m_kMin") && f.owner.equals(c.name)
                                        && prev(i) instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == 0) {
                                    hits.add(new Object[] {m, f});
                                }
                            }
                        }
                    }
                    if (hits.isEmpty() || !a.hasField("m_digDown") || !a.hasField("m_size")) return false;
                    for (Object[] h : hits) replace((MethodNode) h[0], (AbstractInsnNode) h[1], hook(HOOKS, "cubeKMin", "(Ljava/lang/Object;)I"));
                    return true;
                }),
                PortFix.of(TILE, "An entity coming out of a geochest next to its live copy gets a fresh UUID (the world refused the duplicate and it was lost)", (c, a) -> {
                    MethodNode m = a.method("swapEntitiesOut", "()V");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), i -> i instanceof MethodInsnNode mi && mi.name.equals("readFromNBT")
                            && mi.owner.endsWith("/entity/Entity"));
                    if (r == null) return false;
                    String world = a.mcDesc("net/minecraft/world/World");
                    after(m, r[2], aload(0), new FieldInsnNode(Opcodes.GETFIELD, a.mc("net/minecraft/tileentity/TileEntity"), "worldObj", world),
                            aload(((VarInsnNode) r[0]).var), hook(HOOKS, "freshUuid", "(" + world + a.mcDesc("net/minecraft/entity/Entity") + ")V"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(TILE, "A door, tall plant or bed cut by a geochest's cube edge is not carried: the half inside is taken as air and the half outside pops off (1.7.10 stored the inner half, so the block came back doubled)", (c, a) -> {
                    MethodNode m = a.method("calculateBlocksToSwap", "(ILjava/util/ArrayList;Z)V");
                    AbstractInsnNode[] get = one(m, field(Opcodes.GETFIELD, "worldObj"), op(Opcodes.ILOAD), op(Opcodes.ILOAD), op(Opcodes.ILOAD),
                            callOn("/world/World", "getBlock"), op(Opcodes.ASTORE), op(Opcodes.ALOAD), call("getIdFromBlock"), op(Opcodes.ISTORE));
                    AbstractInsnNode[] plant = one(m, op(Opcodes.ILOAD), field(Opcodes.GETSTATIC, "double_plant"), call("getIdFromBlock"), op(Opcodes.IF_ICMPNE),
                            op(Opcodes.ILOAD), intConst(8), op(Opcodes.IAND));
                    if (get == null || plant == null) return false;
                    int id = ((VarInsnNode) get[8]).var;
                    if (((VarInsnNode) get[5]).var != ((VarInsnNode) get[6]).var || ((VarInsnNode) plant[0]).var != id) return false;
                    int meta = ((VarInsnNode) plant[4]).var;
                    before(m, plant[0], aload(0), iload(id), iload(((VarInsnNode) get[1]).var), iload(((VarInsnNode) get[2]).var), iload(((VarInsnNode) get[3]).var),
                            aload(2), hook(HOOKS, "twoBlockId", "(Ljava/lang/Object;IIIILjava/util/ArrayList;)I"), new VarInsnNode(Opcodes.ISTORE, id),
                            iload(meta), iload(id), hook(HOOKS, "twoBlockMeta", "(II)I"), new VarInsnNode(Opcodes.ISTORE, meta));
                    grow(m, 7, 0);
                    return true;
                }),
                PortFix.of(TILE, "A geochest carried inside another one is stored facing the way it came back (its previous direction was set only after the outer chest had stored it, so it came out turned)", (c, a) -> {
                    MethodNode m = a.method("swapChainIn", "()V");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), call("populateInventory", "()V"));
                    if (r == null || !a.hasField("m_swapDir") || !a.hasField("m_prevSwapDir")) return false;
                    before(m, r[0], aload(0), aload(0), new FieldInsnNode(Opcodes.GETFIELD, c.name, "m_swapDir", "I"),
                            new FieldInsnNode(Opcodes.PUTFIELD, c.name, "m_prevSwapDir", "I"));
                    grow(m, 2, 0);
                    return true;
                }),
                PortFix.of(TILE, "A painting or item frame that cannot hang where a geochest puts it drops as an item instead of floating", (c, a) -> {
                    MethodNode m = a.method("swapEntitiesOut", "()V");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), op(Opcodes.ALOAD), i -> i.getOpcode() == Opcodes.INVOKEINTERFACE && i instanceof MethodInsnNode mi
                            && mi.owner.equals("java/util/List") && mi.name.equals("add") && mi.desc.equals("(Ljava/lang/Object;)Z"), op(Opcodes.POP));
                    if (r == null || find(m, call("addLoadedEntities")).size() != 1) return false;
                    replace(m, r[2], hook(HOOKS, "addOrDropHanging", "(Ljava/util/List;Ljava/lang/Object;)Z"));
                    return true;
                }),
                PortFix.of(TILE, "Clients are sent a geochest's stored blocks and options only, not the stored block entities and mobs (1.7.10 sent the whole store to every client)", (c, a) -> {
                    MethodNode m = a.method("getDescriptionPacket");
                    String tag = a.mcDesc("net/minecraft/nbt/NBTTagCompound");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), op(Opcodes.ALOAD), call("writeToNBT", "(" + tag + ")V"));
                    if (r == null) return false;
                    after(m, r[2], aload(((VarInsnNode) r[1]).var), hook(HOOKS, "clientTag", "(" + tag + ")V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("mod/geochests/GeoChest", "Breaking an empty geochest in creative drops nothing (1.7.10 dropped every geochest broken in creative)", (c, a) -> {
                    String world = a.mcDesc("net/minecraft/world/World");
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    MethodNode m = a.method("removedByPlayer", "(" + world + player + "III)Z");
                    AbstractInsnNode[] r = one(m, load(Opcodes.ALOAD, 0), load(Opcodes.ALOAD, 1), load(Opcodes.ILOAD, 3), load(Opcodes.ILOAD, 4), load(Opcodes.ILOAD, 5),
                            call("dropChestAsItemWithNBT", "(" + world + "III)V"));
                    if (r == null) return false;
                    before(m, r[5], aload(2));
                    replace(m, r[5], hook(HOOKS, "dropChest", "(Ljava/lang/Object;" + world + "III" + player + ")V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("mod/geochests/GeobedBlock", "Sleeping in a geobed sets the player's forced respawn point beside it, so a later normal bed takes over (1.7.10 teleported to the last geobed on every respawn)", (c, a) -> {
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    MethodNode m = a.method("onSuccessfulSleep", "(" + player + "III)V");
                    AbstractInsnNode[] r = one(m, call("sleepInBed"));
                    if (r == null) return false;
                    after(m, r[0], aload(1), iload(2), iload(3), iload(4), hook(HOOKS, "geobedSpawn", "(" + player + "III)V"));
                    grow(m, 4, 0);
                    return true;
                }),
                PortFix.of("mod/geochests/RespawnEventListener", "The geobed respawn teleport runs only for players without a respawn point (saves from before the forced geobed point)", (c, a) -> {
                    MethodNode m = a.method("onEvent");
                    AbstractInsnNode[] who = one(m, load(Opcodes.ALOAD, 1), field(Opcodes.GETFIELD, "player"), op(Opcodes.ASTORE));
                    AbstractInsnNode[] r = one(m, op(Opcodes.ALOAD), call("wasLastBedGeo", "()Z"), op(Opcodes.IFEQ));
                    if (who == null || r == null) return false;
                    String player = a.mcDesc("net/minecraft/entity/player/EntityPlayer");
                    if (!((FieldInsnNode) who[1]).desc.equals(player)) return false;
                    after(m, r[1], aload(((VarInsnNode) who[2]).var), hook(HOOKS, "geobedTeleport", "(Z" + player + ")Z"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of("mod/geochests/GeoChestItemRenderer", "Geochest items are drawn centred in the inventory and on the ground (the chest model was drawn from the item's origin, off centre)", (c, a) -> {
                    MethodNode m = a.method("renderItem");
                    if (m == null || !m.desc.startsWith("(" + a.mcDesc("net/minecraftforge/client/IItemRenderer$ItemRenderType"))) return false;
                    AbstractInsnNode[] r = one(m, op(Opcodes.DCONST_0), op(Opcodes.DCONST_0), op(Opcodes.DCONST_0), op(Opcodes.FCONST_0), call("renderTileEntityAt"));
                    if (r == null) return false;
                    for (int k = 0; k < 3; k++) replace(m, r[k], aload(1), hook(HOOKS, "itemOffset", "(Ljava/lang/Object;)D"));
                    grow(m, 1, 0);
                    return true;
                }));
    }
}
