#!/usr/bin/env python3
"""Writes tools/dev/verify/scenarios/b173-small-mods.txt: Beta 1.7.3 small-mod sweep checks in a hidden client.

The mods construct or extend Beta vanilla classes the shim used to synthesize (SaplingBlock, DoorItem, MushroomStewItem, StoneBlock,
GlowstoneClusterFeature) or override the entity save envelope (write/read). Each step runs the original mod code on the server thread:
- HOE: IndustrialCraft 1.00's ItemIC2Hoe (a Beta ItemHoe subclass) tills grass through its modern item and wears one point in survival;
- CLAY: a Clay Soldier is hosted and keeps the team its write/read envelope override saves (the team picks its texture);
- GLOW: a Glowstone Seeds seed at full growth under netherrack turns into a glowstone cluster (Beta WorldGenLightStone1);
- STEW: the Potatoes mod's soup (a Beta ItemSoup) leaves an empty bowl;
- LIGHT: IC2's luminator path, World.queueLightUpdate, runs without a stub;
- DOOR: IC2's reinforced door item (a Beta ItemDoor subclass with its own useOnBlock) places both halves and uses up one door in survival;
- SAPLING: IC2's rubber sapling (a Beta BlockSapling subclass) grows its tree through its own growth method;
- FIGHT: two Clay Soldiers of different teams in a closed pen fight (one is hurt or dead after a while);
client mods (Beta client-only mods must work in a client, not only load on a server):
- REI: Rei's Minimap draws its map on the HUD (captured frame commands, its own map texture as a raw-texture snapshot);
- TMI: with the inventory open, TooManyItems' ModLoader hook runs and stays registered, and its item panel is up: the panel came from its copy
  of Beta's GuiContainer (a dropped base class edit), so compat/b173/TooManyItemsPanelB173 makes that copy's calls into TMI's own controller;
- INVT: Inventory Tweaks' sort key (R, its ModLoader key) merges the scattered cobblestone stacks of the survival inventory, and so does its
  middle click with the inventory open (the harness holds mouse button 2: "forcebutton 2 on").
Jar fragments resolve through SEARCH_EXTRA (the Beta test jars are user-supplied and never committed).
"""
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "scenarios", "b173-small-mods.txt")

def step(tag, pattern, body):
    return ("expect ^%s :: (function(){var r='%s none';server.executeBlocking(function(){try{" % (pattern, tag)
            + body + "}catch(x){r='%s err '+x;}});log.info(r);return r;})()" % tag)

PRELUDE = ("var p=server.getPlayerList().getPlayers().get(0);var L=p.level();var BP=Java.type('net.minecraft.core.BlockPos');"
           "var B=Java.type('net.minecraft.world.level.block.Blocks');var px=Math.floor(p.getX()),py=Math.floor(p.getY()),pz=Math.floor(p.getZ());")

HOE = step("HOE", "HOE \\S+ farmland=true damage=1", PRELUDE +
           "var Item=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.Item');var Hoe=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.HoeItem');"
           "var hoe=null;for(var i=0;i<Item.ITEMS.length&&hoe==null;i++){var it=Item.ITEMS[i];if(it!=null&&Hoe.class.isInstance(it)&&it.getClass()!=Hoe.class&&String(it.getClass().getName()).indexOf('legacyconnector.vb1_7_3.')!=0)hoe=it;}"
           "if(hoe==null)return;var pos=new BP(px+2,py+3,pz+2);L.setBlock(pos,B.GRASS_BLOCK.defaultBlockState(),3);L.setBlock(pos.above(),B.AIR.defaultBlockState(),3);"
           "var modern=Java.type('org.kylebeep.legacyconnector.vb1_7_3.StacksB173').modernItem(hoe.id,0);var H=Java.type('net.minecraft.world.InteractionHand');"
           "p.setItemInHand(H.MAIN_HAND,new (Java.type('net.minecraft.world.item.ItemStack'))(modern));"
           "var hit=new (Java.type('net.minecraft.world.phys.BlockHitResult'))(Java.type('net.minecraft.world.phys.Vec3').atCenterOf(pos).add(0,0.5,0),Java.type('net.minecraft.core.Direction').UP,pos,false);"
           "var GT=Java.type('net.minecraft.world.level.GameType');var mode=p.gameMode.getGameModeForPlayer();p.setGameMode(GT.SURVIVAL);"
           "var res=p.getItemInHand(H.MAIN_HAND).useOn(new (Java.type('net.minecraft.world.item.context.UseOnContext'))(p,H.MAIN_HAND,hit));p.setGameMode(mode);"
           "r='HOE '+hoe.getClass().getSimpleName()+' farmland='+(L.getBlockState(pos).getBlock()==B.FARMLAND)+' damage='+p.getItemInHand(H.MAIN_HAND).getDamageValue()+' result='+res;")

# The soldier class is found by its registered path (fixtures may name mods); its team field is set and read by reflection.
CLAY = step("CLAY", "CLAY hosted=true team=3 loaded=3", PRELUDE +
            "var R=Java.type('net.minecraft.core.registries.BuiltInRegistries').ENTITY_TYPE;var type=null;var it=R.keySet().iterator();"
            "while(it.hasNext()){var k=it.next();var s=String(k.getPath());if(s.indexOf('clay')>=0&&s.indexOf('horse')<0&&type==null)type=R.get(k);}"
            "if(type==null){r='CLAY hosted=false';return;}var e=type.create(L);e.moveTo(px+3,py+1,pz+3,0,0);L.addFreshEntity(e);"
            "var leg=e.legacy();var f=null;var c=leg.getClass();while(c!=null&&f==null){try{f=c.getDeclaredField('clayTeam');}catch(x){c=c.getSuperclass();}}f.setAccessible(true);f.setInt(leg,3);"
            "var tag=new (Java.type('net.minecraft.nbt.CompoundTag'))();e.saveWithoutId(tag);var copy=type.create(L);copy.load(tag);"
            "r='CLAY hosted=true team='+f.getInt(leg)+' loaded='+f.getInt(copy.legacy());e.discard();")

GLOW = step("GLOW", "GLOW \\S+ cluster=(?:[2-9]|\\d\\d+)", PRELUDE +
            "var Block=Java.type('legacyconnector.vb1_7_3.net.minecraft.block.Block');var seed=null;"
            "for(var i=0;i<Block.BLOCKS.length&&seed==null;i++){var b=Block.BLOCKS[i];if(b!=null&&String(b.getClass().getName()).indexOf('GlowstoneSeed')>=0)seed=b;}"
            "if(seed==null)return;var W=Java.type('legacyconnector.vb1_7_3.net.minecraft.world.World').mcc$wrap(L);var x=px+6,y=py+24,z=pz+6;"
            "W.setBlock(x,y+1,z,87);W.setBlock(x,y,z,seed.id,15);seed.onTick(W,x,y,z,new (Java.type('java.util.Random'))(7));"
            "var n=0;for(var dx=-8;dx<=8;dx++)for(var dy=-12;dy<=0;dy++)for(var dz=-8;dz<=8;dz++)if(L.getBlockState(new BP(x+dx,y+dy,z+dz)).getBlock()==B.GLOWSTONE)n++;"
            "r='GLOW '+seed.getClass().getSimpleName()+' cluster='+n;")

STEW = step("STEW", "STEW \\S+ bowl=281", PRELUDE +
            "var Item=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.Item');var Stew=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.MushroomStewItem');"
            "var stew=null;for(var i=0;i<Item.ITEMS.length&&stew==null;i++){var it=Item.ITEMS[i];if(it!=null&&it.id!=282&&Stew.class.isInstance(it))stew=it;}"
            "if(stew==null)return;var view=Java.type('org.kylebeep.legacyconnector.vb1_7_3.PlayerViewB173').of(p);"
            "var S=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.ItemStack');var left=stew.use(new S(stew,1),Java.type('legacyconnector.vb1_7_3.net.minecraft.world.World').mcc$wrap(L),view);"
            "r='STEW '+stew.id+' bowl='+left.itemId;")

LIGHT = step("LIGHT", "LIGHT ok", PRELUDE +
             "var W=Java.type('legacyconnector.vb1_7_3.net.minecraft.world.World').mcc$wrap(L);var LT=Java.type('legacyconnector.vb1_7_3.net.minecraft.world.LightType');"
             "W.queueLightUpdate(LT.BLOCK,px,py,pz,px,py,pz);W.queueLightUpdate(LT.SKY,px,py,pz,px,py,pz);r='LIGHT ok';")

DOOR = step("DOOR", "DOOR \\S+ both=true used=1", PRELUDE +
            "var Item=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.Item');var Door=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.DoorItem');"
            "var door=null;for(var i=0;i<Item.ITEMS.length&&door==null;i++){var it=Item.ITEMS[i];if(it!=null&&Door.class.isInstance(it)&&String(it.getClass().getName()).indexOf('legacyconnector.vb1_7_3.')!=0)door=it;}"
            "if(door==null)return;var pos=new BP(px-3,py+2,pz+2);L.setBlock(pos,B.STONE.defaultBlockState(),3);L.setBlock(pos.above(),B.AIR.defaultBlockState(),3);L.setBlock(pos.above(2),B.AIR.defaultBlockState(),3);"
            "var modern=Java.type('org.kylebeep.legacyconnector.vb1_7_3.StacksB173').modernItem(door.id,0);var H=Java.type('net.minecraft.world.InteractionHand');"
            "p.setItemInHand(H.MAIN_HAND,new (Java.type('net.minecraft.world.item.ItemStack'))(modern,2));"
            "var hit=new (Java.type('net.minecraft.world.phys.BlockHitResult'))(Java.type('net.minecraft.world.phys.Vec3').atCenterOf(pos).add(0,0.5,0),Java.type('net.minecraft.core.Direction').UP,pos,false);"
            "var GT=Java.type('net.minecraft.world.level.GameType');var mode=p.gameMode.getGameModeForPlayer();p.setGameMode(GT.SURVIVAL);"
            "p.getItemInHand(H.MAIN_HAND).useOn(new (Java.type('net.minecraft.world.item.context.UseOnContext'))(p,H.MAIN_HAND,hit));p.setGameMode(mode);"
            "var lo=L.getBlockState(pos.above()),hi=L.getBlockState(pos.above(2));"
            "r='DOOR '+door.getClass().getSimpleName()+' both='+(!lo.isAir()&&lo.getBlock()==hi.getBlock())+' used='+(2-p.getItemInHand(H.MAIN_HAND).getCount())+' block='+lo.getBlock();")

SAPLING = step("SAPLING", "SAPLING \\S+ trunk=(?:[3-9]|\\d\\d+)", PRELUDE +
               "var Block=Java.type('legacyconnector.vb1_7_3.net.minecraft.block.Block');var Sap=Java.type('legacyconnector.vb1_7_3.net.minecraft.block.SaplingBlock');"
               "var sap=null;for(var i=0;i<Block.BLOCKS.length&&sap==null;i++){var b=Block.BLOCKS[i];if(b!=null&&Sap.class.isInstance(b)&&String(b.getClass().getName()).indexOf('legacyconnector.vb1_7_3.')!=0)sap=b;}"
               "if(sap==null)return;var W=Java.type('legacyconnector.vb1_7_3.net.minecraft.world.World').mcc$wrap(L);var x=px-8,y=py+1,z=pz-8;"
               "for(var dx=-3;dx<=3;dx++)for(var dz=-3;dz<=3;dz++){L.setBlock(new BP(x+dx,y-1,z+dz),B.GRASS_BLOCK.defaultBlockState(),3);for(var dy=0;dy<12;dy++)L.setBlock(new BP(x+dx,y+dy,z+dz),B.AIR.defaultBlockState(),3);}"
               "W.setBlock(x,y,z,sap.id,0);sap.generate(W,x,y,z,new (Java.type('java.util.Random'))(3));"
               "var base=L.getBlockState(new BP(x,y,z)).getBlock();var n=0;while(n<12&&L.getBlockState(new BP(x,y+n,z)).getBlock()==base&&!L.getBlockState(new BP(x,y+n,z)).isAir())n++;"
               "r='SAPLING '+sap.getClass().getSimpleName()+' trunk='+(W.getBlockId(x,y,z)==sap.id?0:n)+' block='+base;")

# Two soldiers of different teams in a glass pen; FIGHT_CHECK runs after the scenario waited.
SOLDIERS = ("var R=Java.type('net.minecraft.core.registries.BuiltInRegistries').ENTITY_TYPE;var type=null;var it=R.keySet().iterator();"
            "while(it.hasNext()){var k=it.next();var s=String(k.getPath());if(s.indexOf('clay')>=0&&s.indexOf('horse')<0&&type==null)type=R.get(k);}"
            "function team(e){var leg=e.legacy();var c=leg.getClass();while(c!=null){try{var f=c.getDeclaredField('clayTeam');f.setAccessible(true);return f;}catch(x){c=c.getSuperclass();}}return null;}"
            "function hp(e){var leg=e.legacy();var c=leg.getClass();while(c!=null){try{var f=c.getDeclaredField('health');f.setAccessible(true);return f.getInt(leg);}catch(x){c=c.getSuperclass();}}return -1;}")
FIGHT_SPAWN = step("FIGHT", "FIGHT spawned=2", PRELUDE + SOLDIERS +
                   "if(type==null)return;var x0=px+8,z0=pz-4,y0=py+30;"
                   "for(var dx=0;dx<=6;dx++)for(var dz=0;dz<=6;dz++){L.setBlock(new BP(x0+dx,y0-1,z0+dz),B.STONE.defaultBlockState(),3);"
                   "for(var dy=0;dy<3;dy++)L.setBlock(new BP(x0+dx,y0+dy,z0+dz),(dx==0||dz==0||dx==6||dz==6)?B.GLASS.defaultBlockState():B.AIR.defaultBlockState(),3);}"
                   "var n=0;for(var t=1;t<=2;t++){var e=type.create(L);e.moveTo(x0+1.5+(t-1)*3,y0,z0+3.5,0,0);L.addFreshEntity(e);team(e).setInt(e.legacy(),t);"
                   "e.addTag('lc_fight');e.getPersistentData().putInt('lc_hp0',hp(e));n++;}r='FIGHT spawned='+n;")
FIGHT_CHECK = step("FIGHT", "FIGHT alive=\\d hurt=true", PRELUDE + SOLDIERS +
                   "var alive=0,hurt=false,info='';var all=L.getAllEntities().iterator();"
                   "while(all.hasNext()){var e=all.next();if(!e.getTags().contains('lc_fight'))continue;if(e.isAlive()){alive++;var h=hp(e);info+=' '+h+'/'+e.getPersistentData().getInt('lc_hp0');if(h<e.getPersistentData().getInt('lc_hp0'))hurt=true;}}"
                   "if(alive<2)hurt=true;r='FIGHT alive='+alive+' hurt='+hurt+info;")

# Client mods: frame commands the Beta hooks drew (ModTicksClientB173.display), raw textures the capture snapshotted (RawGlB173).
def client_probe(tag, pattern, body):
    return ("expect ^%s :: (function(){var r='%s none';try{var Cl=Java.type('java.lang.Class');var L0=Java.type('org.kylebeep.legacyconnector.vb1_7_3.ContentB173').class.getClassLoader();"
            "var M=Cl.forName('org.kylebeep.legacyconnector.vb1_7_3.client.ModTicksClientB173',false,L0);var d=M.getDeclaredField('display');d.setAccessible(true);var drawn=d.get(null).size();"
            "var G=Cl.forName('org.kylebeep.legacyconnector.vb1_7_3.RawGlB173',false,L0);var sn=G.getDeclaredField('SNAPSHOTS');sn.setAccessible(true);var raw=sn.get(null).size();"
            "var screen=mc.screen==null?'none':mc.screen.getClass().getSimpleName();" % (pattern, tag)
            + body + "}catch(x){r='%s err '+x;}log.info(r);return r;})()" % tag)

REI = client_probe("REI", "REI drawn=[1-9]\\d* raw=[1-9]", "r='REI drawn='+drawn+' raw='+raw+' screen='+screen;")
# TooManyItems' ModLoader hook must run with the inventory open and stay registered (it used to fail on Minecraft.class's field "a"); its
# item panel is TMI's own controller, called by compat/b173/TooManyItemsPanelB173 (its GuiContainer copy is a dropped base class edit).
TMI = client_probe("TMI", "TMI panel=true hook=true screen=InventoryScreen",
                   "var P=Cl.forName('org.kylebeep.legacyconnector.compat.b173.TooManyItemsPanelB173',false,L0);var panel=P.getMethod('active').invoke(null);"
                   "var T=Java.type('org.kylebeep.legacyconnector.vb1_7_3.ContentB173').class.getDeclaredField('TICK_HOOKS');T.setAccessible(true);var hooks=T.get(null);var on=null;"
                   "var it=hooks.entrySet().iterator();while(it.hasNext()){var e=it.next();if(e.getKey().getClass().getSimpleName()=='mod_TooManyItems')on=e.getValue()[0];}"
                   "r='TMI panel='+panel+' hook='+on+' screen='+screen+' drawn='+drawn;")

# The pointer rests on the panel's first item (424,44 at the client's 640x360, GUI scale 1), so TMI's panel marks it hovered while it draws,
# then a click goes through TMI's own onClick, which gives the item in single player (TMIUtils.giveStack into the legacy inventory, written
# back to the native player).
TMI_CLICK = ["mouse 424 44", "wait 10", "click 424 44"]
TMI_GIVEN = step("TMI", "TMI given=[1-9]", PRELUDE +
                 "var inv=p.getInventory();var I=Java.type('net.minecraft.world.item.Items');var n=0,sig='';"
                 "for(var i=0;i<36;i++){var s=inv.getItem(i);if(s.isEmpty()||s.getItem()==I.COBBLESTONE||s.getItem()==I.DIRT)continue;n++;sig+=' '+i+':'+s.getItem()+'x'+s.getCount();}"
                 "var v=Java.type('org.kylebeep.legacyconnector.vb1_7_3.PlayerViewB173').existing(p);var leg='';if(v!=null){var li=v.inventory;for(var j=0;j<li.main.length;j++){var q=li.main[j];if(q!=null)leg+=' '+j+':'+q.itemId+'x'+q.count;}leg+=' cursor='+(li.getCursorStack()==null?'-':li.getCursorStack().itemId);}"
                 "r='TMI given='+n+' |'+sig+' | legacy'+leg+' carried='+p.containerMenu.getCarried();")

INVT_SETUP = step("INVT", "INVT ready", PRELUDE +
                  "var GT=Java.type('net.minecraft.world.level.GameType');var HM=Java.type('net.minecraft.world.level.levelgen.Heightmap$Types');"
                  "p.teleportTo(px+0.5,L.getHeight(HM.MOTION_BLOCKING,px,pz),pz+0.5);p.resetFallDistance();p.setGameMode(GT.SURVIVAL);"
                  "p.getAbilities().invulnerable=true;p.onUpdateAbilities();var inv=p.getInventory();inv.clearContent();"
                  "var S=Java.type('net.minecraft.world.item.ItemStack');var I=Java.type('net.minecraft.world.item.Items');"
                  "inv.setItem(20,new S(I.COBBLESTONE,10));inv.setItem(9,new S(I.DIRT,5));inv.setItem(31,new S(I.COBBLESTONE,10));inv.setItem(14,new S(I.COBBLESTONE,7));"
                  "r='INVT ready';")
INVT_CHECK = step("INVT", "INVT stacks=1 cobble=27", PRELUDE +
                  "var inv=p.getInventory();var I=Java.type('net.minecraft.world.item.Items');var st=0,n=0,sig='';"
                  "for(var i=0;i<36;i++){var s=inv.getItem(i);if(s.isEmpty())continue;sig+=' '+i+':'+s.getItem()+'x'+s.getCount();if(s.getItem()==I.COBBLESTONE){st++;n+=s.getCount();}}"
                  "r='INVT stacks='+st+' cobble='+n+' |'+sig;")

HEADER = """# Beta 1.7.3 small-mod sweep: IC2 1.00's hoe tills, door places, rubber sapling grows; Clay Soldiers keep their team through their
# save-envelope override and fight; a Glowstone Seeds seed grows a cluster; the Potatoes soup leaves a bowl; World.queueLightUpdate runs;
# the client mods Rei's Minimap (HUD map), TooManyItems (inventory panel) and Inventory Tweaks (sort key, middle click) work. Original mod code throughout.
# Generated by tools/dev/verify/gen_b173_small_mods.py (edit it there). Jars through SEARCH_EXTRA (user-supplied Beta test jars).
mods: b1.7.3 IndustrialCraft__v1.00
mods: b1.7.3 ClaySoldierModV1
mods: b1.7.3 glowstone_seeds
mods: b1.7.3 potatoes_1-0
mods: b1.7.3 ReiMinimap_v1.8
mods: b1.7.3 TooManyItems2011_07_01
mods: b1.7.3 InvTweaks-1.31
world: minecraft:normal
wait 100
"""

lines = [HOE, CLAY, GLOW, STEW, LIGHT, DOOR, SAPLING, FIGHT_SPAWN, "wait 20", "shot small-mods",
         INVT_SETUP, "wait 200", REI, "shot hud-minimap", FIGHT_CHECK,
         "forcekey 19 on", "wait 10", "forcekey 19 off", "wait 20", INVT_CHECK,
         "inv", "wait 40", TMI, "shot inventory-sorted", *TMI_CLICK, "wait 20", "shot tmi-click", TMI_GIVEN, "close", "wait 10",
         # Inventory Tweaks sorts on a middle click in an open container screen (its GUI hook polls Mouse.isButtonDown(2))
         INVT_SETUP, "wait 20", "inv", "wait 40", "forcebutton 2 on", "wait 10", "forcebutton 2 off", "wait 20", INVT_CHECK, "close",
         "logabsent TooManyItems panel:"]
if __name__ == "__main__":
    with open(OUT, "w", encoding="utf-8", newline="\n") as out:
        out.write(HEADER + "\n".join(lines) + "\n")
    print(OUT)
