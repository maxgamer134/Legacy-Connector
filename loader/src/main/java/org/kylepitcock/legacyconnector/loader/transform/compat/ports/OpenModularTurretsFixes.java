package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** MOD-SPECIFIC FIXES: OpenModularTurrets 2.2.x (1.7.10). */
final class OpenModularTurretsFixes {
    private static final String P = "openmodularturrets/";
    private static final String HOOKS = "OpenModularTurretsHooks";
    private static final String STACK = "net/minecraft/item/ItemStack";

    private OpenModularTurretsFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "tileentity/turrets/TurretHead", "Concealed turret heads lose their own box only (concealment shrank the shared block bounds of every head of that kind)", (c, a) -> {
                    MethodNode m = a.method("concealmentChecks", "()V");
                    List<AbstractInsnNode[]> calls = find(m, call("setBlockBounds", "(FFFFFF)V"));
                    if (calls.size() != 3) return false;
                    for (AbstractInsnNode[] r : calls) replace(m, r[0], hook(HOOKS, "dropSharedBounds", "(Ljava/lang/Object;FFFFFF)V"));
                    return true;
                }),
                PortFix.of(P + "blocks/turretheads/BlockAbstractTurretHead", "Each turret head takes its box from its own concealment state", (c, a) -> {
                    String access = a.mcDesc("net/minecraft/world/IBlockAccess");
                    String desc = "(" + access + "III)V";
                    if (a.method("setBlockBoundsBasedOnState", desc) != null) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "setBlockBoundsBasedOnState", desc, null, null);
                    c.methods.add(m);
                    delegate(m, HOOKS, "headBounds", "(Ljava/lang/Object;" + access + "III)V");
                    return true;
                }),
                PortFix.of(P + "client/render/renderers/blockitem/GrenadeLauncherTurretRenderer", "The concealer hides the grenade launcher too (its renderer never checked)", (c, a) -> {
                    String te = a.mcDesc("net/minecraft/tileentity/TileEntity");
                    String desc = "(" + te + "DDDF)V";
                    MethodNode m = a.method("renderTileEntityAt", desc);
                    if (m == null || one(m, field("shouldConceal")) != null || a.method("omt$renderTileEntityAt", desc) != null) return false;
                    m.name = "omt$renderTileEntityAt";
                    MethodNode guard = new MethodNode(Opcodes.ACC_PUBLIC, "renderTileEntityAt", desc, null, null);
                    c.methods.add(guard);
                    delegate(guard, HOOKS, "renderUnlessConcealed", "(Ljava/lang/Object;" + te + "DDDF)V");
                    return true;
                }),
                PortFix.of(P + "entity/projectiles/GrenadeProjectile", "Damage-amp addons boost grenades (the grenade read its own never-set copy of the amp flag)", (c, a) -> {
                    MethodNode m = a.method("onEntityUpdate", "()V");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "isAmped"));
                    if (r == null || !((FieldInsnNode) r[0]).owner.equals(c.name) || !c.superName.equals(P + "entity/projectiles/TurretProjectile")) return false;
                    ((FieldInsnNode) r[0]).owner = c.superName;
                    return true;
                }),
                PortFix.of(P + "tileentity/turrets/TurretHead", "Scattershot fires every ammo item it draws (it fired only the last draw, and spent the earlier ones when the last ran dry)", (c, a) -> {
                    MethodNode m = a.method("updateEntity", "()V");
                    String s = a.mcDesc(STACK);
                    AbstractInsnNode[] needs = one(m, call("requiresAmmo", "()Z"));
                    List<AbstractInsnNode[]> bounds = find(m, call("getScattershotUpgrades"), op(Opcodes.IF_ICMPGT));
                    AbstractInsnNode[] check = one(m, load(Opcodes.ALOAD, 7), op(Opcodes.IFNONNULL), op(Opcodes.RETURN));
                    AbstractInsnNode[] fire = one(m, load(Opcodes.ALOAD, 7), call("createProjectile"));
                    String[] draws = {"useSpecificItemStackItemFromBase", "getSpecificItemFromInvExpanders", "useAnyItemStackFromBase", "getAnyItemFromInvExpanders"};
                    AbstractInsnNode[][] drawCalls = new AbstractInsnNode[draws.length][];
                    for (int i = 0; i < draws.length; i++) {
                        drawCalls[i] = one(m, call(draws[i]), op(Opcodes.ASTORE));
                        if (drawCalls[i] == null || ((VarInsnNode) drawCalls[i][1]).var != 7) return false;
                    }
                    if (needs == null || bounds.size() != 3 || check == null || fire == null) return false;
                    after(m, needs[0], aload(0), hook(HOOKS, "beginVolley", "(ZLjava/lang/Object;)Z"));
                    for (AbstractInsnNode[] d : drawCalls) after(m, d[0], aload(0), hook(HOOKS, "drawn", "(" + s + "Ljava/lang/Object;)" + s));
                    after(m, check[0], aload(0), hook(HOOKS, "anyDrawn", "(" + s + "Ljava/lang/Object;)" + s));
                    after(m, bounds.get(2)[0], aload(0), hook(HOOKS, "volleyBound", "(ILjava/lang/Object;)I"));
                    after(m, fire[0], aload(0), hook(HOOKS, "nextAmmo", "(" + s + "Ljava/lang/Object;)" + s));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "entity/projectiles/RocketProjectile", "A rocket hits a player once, and spares trusted players and the owner (its general branch hit every player again)", (c, a) -> {
                    MethodNode m = a.method("onImpact");
                    List<AbstractInsnNode[]> hits = find(m, ldc("rocket"), any(), op(Opcodes.ILOAD), op(Opcodes.I2F), call("attackEntityFrom"));
                    if (hits.size() != 2) return false;
                    replace(m, hits.get(1)[4], hook(HOOKS, "rocketHit", "(" + a.mcDesc("net/minecraft/entity/Entity") + a.mcDesc("net/minecraft/util/DamageSource") + "F)Z"));
                    return true;
                }),
                PortFix.of(P + "tileentity/turretbase/TurretBase", "The redstone reactor takes a redstone block only when its 9x power fits (it ate the block for nothing when nearly full)", (c, a) -> {
                    MethodNode m = a.method("updateRedstoneReactor");
                    AbstractInsnNode[] base = one(m, field(Opcodes.GETSTATIC, "redstone_block"), any(), call("useSpecificItemStackBlockFromBase"));
                    AbstractInsnNode[] exp = one(m, field(Opcodes.GETSTATIC, "redstone_block"), any(), op(Opcodes.ALOAD), call("getSpecificItemFromInvExpanders"));
                    if (base == null || exp == null) return false;
                    String s = a.mcDesc(STACK);
                    replace(m, base[2], hook(HOOKS, "reactorFromBase", "(Ljava/lang/Object;" + s + ")" + s));
                    replace(m, exp[3], hook(HOOKS, "reactorFromExpanders", "(" + a.mcDesc("net/minecraft/world/World") + s + "Ljava/lang/Object;)" + s));
                    return true;
                }),
                PortFix.of(P + "client/render/renderers/projectiles/LaserRenderer", "Laser dust sits on the bolt (it was spawned at camera-relative coordinates)", (c, a) -> {
                    MethodNode m = a.method("renderLaser");
                    AbstractInsnNode[] r = one(m, ldc("reddust"), any(), any(), any(), any(), any(), any(), call("spawnParticle"));
                    if (r == null) return false;
                    String world = a.mcDesc("net/minecraft/world/World");
                    before(m, r[7], aload(1));
                    replace(m, r[7], hook(HOOKS, "laserDust", "(" + world + "Ljava/lang/String;DDDDDDLjava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "client/render/renderers/projectiles/ProjectileRenderers", "Ferro slugs draw as their ammo item (they had no renderer: a white box)", (c, a) -> {
                    MethodNode m = a.method("init", "()V");
                    AbstractInsnNode[] laser = one(m, any(), any(), any(), any(), call("registerEntityRenderingHandler"), op(Opcodes.RETURN));
                    if (laser == null || one(m, ldc(Type.getObjectType(P + "entity/projectiles/FerroSlugProjectile"))) != null) return false;
                    MethodInsnNode reg = (MethodInsnNode) laser[4];
                    String snowball = a.mc("net/minecraft/client/renderer/entity/RenderSnowball");
                    before(m, laser[5], new LdcInsnNode(Type.getObjectType(P + "entity/projectiles/FerroSlugProjectile")),
                            new TypeInsnNode(Opcodes.NEW, snowball), insn(Opcodes.DUP),
                            new FieldInsnNode(Opcodes.GETSTATIC, P + "items/Items", "ferroSlug", a.mcDesc("net/minecraft/item/Item")),
                            new MethodInsnNode(Opcodes.INVOKESPECIAL, snowball, "<init>", "(" + a.mcDesc("net/minecraft/item/Item") + ")V", false),
                            new MethodInsnNode(Opcodes.INVOKESTATIC, reg.owner, reg.name, reg.desc, false));
                    m.maxStack = Math.max(m.maxStack, 4);
                    return true;
                }),
                PortFix.of(P + "tileentity/turrets/TeleporterTurretTileEntity", "The teleporter's portal burst is sent from the server (it flagged the shared block, which only a single-player client saw)", (c, a) -> {
                    MethodNode m = a.method("updateEntity", "()V");
                    AbstractInsnNode[] r = one(m, op(Opcodes.ICONST_1), field(Opcodes.PUTFIELD, "shouldAnimate"));
                    if (r == null) return false;
                    before(m, r[1], aload(0));
                    replace(m, r[1], hook(HOOKS, "teleportBurst", "(Ljava/lang/Object;ILjava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "util/CommandChangeOwner", "/omtchangeowner stores the new owner's UUID and name (it stored the name as the UUID)", (c, a) -> {
                    MethodNode m = a.method("processCommand");
                    AbstractInsnNode[] r = one(m, call("setOwner", "(Ljava/lang/String;)V"));
                    if (r == null) return false;
                    replace(m, r[0], hook(HOOKS, "changeOwner", "(Ljava/lang/Object;Ljava/lang/String;)V"));
                    return true;
                }),
                PortFix.of(P + "blocks/turretbases/BlockAbstractTurretBase", "Camouflaged turret bases take the camouflage block's tint (grass and leaves stayed grey)", (c, a) -> {
                    String access = a.mcDesc("net/minecraft/world/IBlockAccess");
                    String desc = "(" + access + "III)I";
                    if (a.method("colorMultiplier", desc) != null || find(a.method("getIcon", "(" + access + "IIII)" + a.mcDesc("net/minecraft/util/IIcon")), field("camoStack")).isEmpty()) return false;
                    MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "colorMultiplier", desc, null, null);
                    c.methods.add(m);
                    delegate(m, HOOKS, "camoTint", "(Ljava/lang/Object;" + access + "III)I");
                    return true;
                }),
                PortFix.of(P + "handler/recipes/RecipeHandler", "The serial port recipe follows the computer-integration option (it read the Thaumcraft one)", (c, a) -> {
                    MethodNode in = null;
                    AbstractInsnNode gate = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, field(Opcodes.GETSTATIC, "shouldDoThaumcraftIntegration"), op(Opcodes.IFEQ), call("init"))) {
                            if (!((MethodInsnNode) r[2]).owner.endsWith("ComputerRecipeHandler")) continue;
                            if (gate != null) return false;
                            gate = r[0];
                            in = m;
                        }
                    }
                    if (gate == null) return false;
                    replace(in, gate, new LdcInsnNode(Type.getObjectType(P + "handler/ConfigHandler")), hook(HOOKS, "computerIntegration", "(Ljava/lang/Class;)Z"));
                    grow(in, 1, 0);
                    return true;
                }),
                PortFix.of(P + "items/blocks/ItemBlockTurretBaseTierTwo", "Tier 2 turret bases show their own flavour line (they showed tier 3's)", (c, a) -> {
                    LdcInsnNode found = null;
                    for (MethodNode m : c.methods) {
                        for (AbstractInsnNode[] r : find(m, ldc("flavour.base.2"))) {
                            if (found != null) return false;
                            found = (LdcInsnNode) r[0];
                        }
                    }
                    if (found == null) return false;
                    found.cst = "flavour.base.1";
                    return true;
                }),
                PortFix.of(P + "client/gui/ConfigureGui", "Escape closes the turret configuration screen while its name field has focus", (c, a) -> {
                    MethodNode m = a.method("keyTyped", "(CI)V");
                    AbstractInsnNode[] r = one(m, field(Opcodes.GETFIELD, "textFieldAddTrustedPlayer"), call("isFocused", "()Z"), op(Opcodes.IFNE));
                    if (r == null) return false;
                    before(m, r[1], iload(2));
                    replace(m, r[1], hook(HOOKS, "typingInto", "(" + a.mcDesc("net/minecraft/client/gui/GuiTextField") + "I)Z"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "tileentity/turrets/PotatoCannonTurretTileEntity", "Potato cannon shots use the potato cannon's damage setting (they used the disposable turret's)", (c, a) -> {
                    MethodNode m = a.method("createProjectile");
                    AbstractInsnNode[] r = one(m, call("<init>"), op(Opcodes.ARETURN));
                    if (r == null || !((MethodInsnNode) r[0]).owner.endsWith("DisposableTurretProjectile")) return false;
                    before(m, r[1], insn(Opcodes.DUP), hook(HOOKS, "markPotato", "(Ljava/lang/Object;)V"));
                    grow(m, 1, 0);
                    return true;
                }),
                PortFix.of(P + "entity/projectiles/DisposableTurretProjectile", "Potato cannon shots use the potato cannon's damage setting (they used the disposable turret's)", (c, a) -> {
                    MethodNode m = a.method("onImpact");
                    AbstractInsnNode[] r = one(m, call("getDisposableTurretSettings"), call("getDamage", "()I"));
                    if (r == null) return false;
                    after(m, r[1], aload(0), hook(HOOKS, "shotDamage", "(ILjava/lang/Object;)I"));
                    grow(m, 1, 0);
                    return true;
                }));
    }
}
