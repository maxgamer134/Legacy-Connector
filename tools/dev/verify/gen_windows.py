#!/usr/bin/env python3
"""Writes the scenarios that look at the game's own windows from a mod's side: `python tools/dev/verify/gen_windows.py`.

windows1710, windows1122        chest, double chest, furnace, crafting table, trader and a mod's own window (Tinkers' crafting station)
tabs1710, tabs1122-galacticraft an inventory-tab mod: from its window straight to the inventory, and clicks there
carry1710-mekanism              a block carried with its contents (Mekanism's cardboard box): chest and furnace

STATE is what a mod reads on both sides: the class of player.openContainer, its slots / the modern menu's, whether the window id and every slot agree with
the modern menu, what lies in the slots that are not the player's, the cursor, the player's items, and the items lying in the world. "same" = client and
server answer alike, so an item lost or doubled on one side shows.
"""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "scenarios")
B = "org.kylebeep.legacyconnector."

LANES = {
    "1710": ("var W=J('%sv1_7_10.bridge.EntityBridge'),EP=J('legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer'),"
             "V='v1_7_10',LS=J('legacyconnector.v1_7_10.net.minecraft.item.ItemStack');function mod(k){return LS.mcc$toModern(k);}function mode(n){return n;}") % B,
    "1122": ("var W=J('%sv1_12_2.bridge.EntityBridge1122'),EP=J('legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer'),"
             "V='v1_12_2',LS=J('%sv1_12_2.bridge.Stacks1122');function mod(k){return LS.toModern(k);}"
             "function mode(n){return J('legacyconnector.v1_12_2.net.minecraft.inventory.ClickType').values()[n];}") % (B, B),
}
# fl: a public field by the class that declares it; the script engine shows no field of an object whose own class is not public (the layer's views)
COMMON = (
    "function fl(o,t,n){return J('legacyconnector.'+V+'.net.minecraft.inventory.'+t).class.getField(n).get(o);}"
    "function sl(c){return fl(c,'Container','inventorySlots');}"
    "function id(s){return s.isEmpty()?'-':String(R.getKey(s.getItem()).getPath())+'*'+s.getCount();}"
    "function oc(p){return EP.mcc$get$openContainer(W.wrap(p));}"
    "function it(s){var k=s.getStack();return k==null?'-':id(mod(k));}"
    "function mine(s){var v=fl(s,'Slot','inventory');return v!=null&&String(v.getClass().getName()).indexOf('InventoryPlayer')>=0;}")
SIDE = (
    "function side(p){var c=oc(p),m=p.containerMenu,k=c.getClass(),own=[],bad=0,inv={},l=p.getInventory(),i;"
    "while(String(k.getName()).indexOf('org.kylebeep.')==0)k=k.getSuperclass();"
    "for(i=0;i<sl(c).size();i++){var s=sl(c).get(i),a=it(s);if(a!=id(m.getSlot(i).getItem()))bad++;if(!mine(s)&&a!='-')own.push(i+':'+a);}"
    "for(i=0;i<l.getContainerSize();i++){var t=l.getItem(i);if(!t.isEmpty()){var n=String(R.getKey(t.getItem()).getPath());inv[n]=(inv[n]||0)+t.getCount();}}"
    "return k.getSimpleName()+' '+sl(c).size()+'/'+m.slots.size()+' window='+(fl(c,'Container','windowId')==m.containerId)+' wrong='+bad+' ['+own.join(',')+'] cursor='"
    "+id(m.getCarried())+' has '+Object.keys(inv).sort().map(function(n){return n+'*'+inv[n];}).join(',')+';';}")
HEAD = "var J=Java.type,R=J('net.minecraft.core.registries.BuiltInRegistries').ITEM,P=function(){return server.getPlayerList().getPlayers().get(0);};"


def on_server(body):
    return "server.submit(new (Java.type('java.util.function.Supplier'))({get:function(){try{%s}catch(e){return 'error: '+e;}}})).get()" % body


def state(lane):
    items = ("var n=0,q=P().serverLevel().getAllEntities().iterator();while(q.hasNext()){var e=q.next();"
             "if(String(e.getClass().getSimpleName())=='ItemEntity'&&e.distanceTo(P())<16)n++;}return side(P())+' lying='+n;")
    return ("(function(){%s%s%s%svar a=side(mc.player),b=String(%s);return b.indexOf(a+' ')==0?'STATE same '+b:'STATE client '+a+' server '+b;})()"
            % (HEAD, LANES[lane], COMMON, SIDE, on_server(items)))


def clicks(lane, specs, server_side=False, hosted=False):
    """specs: (slot, button, mode); slot a number, 'mine:<item>' the player's slot with it, 'free' an empty one of the player's."""
    player = "P()" if server_side else "mc.player"
    js = ("var p=%s,c=oc(p);function f(w){var i,s;for(i=0;i<sl(c).size();i++){s=sl(c).get(i);"
          "if(mine(s)&&(w==''?it(s)=='-':it(s).indexOf(w+'*')==0))return i;}throw 'no slot with '+w;}" % player)
    for slot, button, mode in specs:
        where = slot if isinstance(slot, int) else "f('%s')" % ("" if slot == "free" else slot.split(":")[1])
        if hosted:
            js += ("mc.gameMode.handleInventoryMouseClick(p.containerMenu.containerId,%s,%d,J('net.minecraft.world.inventory.ClickType').values()[%d],p);"
                   % (where, button, mode))
        else:
            js += "c.slotClick(%s,%d,mode(%d),W.wrap(p));" % (where, button, mode)
    if server_side:
        js += "p.containerMenu.broadcastChanges();"
    js += "return 'CLICKED %d';" % len(specs)
    body = on_server(js) if server_side else "(function(){%s})()" % js
    return "expect ^CLICKED %d$ :: (function(){%s%s%sreturn %s;})()" % (len(specs), HEAD, LANES[lane], COMMON, body)


def sees(lane, kind, slots, own, cursor, has, lying=0):
    esc = lambda t: t.replace("*", r"\*")
    return "expect within 10 ^STATE same %s %s window=true wrong=0 \\[%s\\] cursor=%s has %s; lying=%d$ :: %s" % (
        kind, slots, esc(own), esc(cursor), esc(has), lying, state(lane))


def inventory(lane, has, lying=0):
    return sees(lane, "ContainerPlayer", r"46/46", "", "-", has, lying)


def block(own, x=0, z=2):
    js = ("var J=Java.type,R=J('net.minecraft.core.registries.BuiltInRegistries').ITEM;var b=server.overworld().getBlockEntity(new (J('net.minecraft.core.BlockPos'))"
          "(%d,149,%d));if(b==null)return 'BLOCK none';var o=[];for(var i=0;i<b.getContainerSize();i++){var s=b.getItem(i);"
          "if(!s.isEmpty())o.push(i+':'+R.getKey(s.getItem()).getPath()+'*'+s.getCount());}return 'BLOCK ['+o.join(',')+']'+(b.getCustomName()==null?'':' '+b.getCustomName().getString());" % (x, z))
    return "expect within 10 ^BLOCK %s$ :: %s" % (own.replace("*", r"\*").replace("[", r"\[").replace("]", r"\]"), on_server(js))


FLOOR = """cmd /difficulty peaceful
cmd /fill -4 148 -3 4 148 6 minecraft:stone
cmd /fill -4 149 -3 4 152 6 minecraft:air
cmd /tp @s 0.5 149 0.5 0 30
cmd /gamemode survival @s
cmd /clear @s
slot 8""".split("\n")
ITEMS = '{Items:[{Slot:0b,id:"minecraft:diamond",count:5},{Slot:1b,id:"minecraft:stick",count:7}]}'


def container(lane, kind, slots, place, shift):
    """Open, pick up, put back, shift-click there and back, half a stack taken by the server's side, close."""
    s = lambda own, cursor="-", has="": sees(lane, kind, slots, own, cursor, has)
    out = place + ["wait 5", "use", s("0:diamond*5,1:stick*7"),
                   clicks(lane, [(0, 0, 0)]), s("1:stick*7", "diamond*5"),
                   clicks(lane, [(2, 0, 0)] if shift else [(0, 0, 0)]), s("1:stick*7,2:diamond*5" if shift else "0:diamond*5,1:stick*7")]
    if shift:
        out += [clicks(lane, [(2, 0, 1)]), s("1:stick*7", "-", "diamond*5"),
                clicks(lane, [("mine:diamond", 0, 1)]), s("0:diamond*5,1:stick*7")]
    out += [clicks(lane, [(1, 1, 0)], True), s("0:diamond*5,1:stick*3", "stick*4"),
            clicks(lane, [(1, 0, 0)], True), s("0:diamond*5,1:stick*7")]
    return out


def crafting(lane, kind, slots, hosted):
    """Two planks by single right-clicks, the result by a shift-click, the rest of the planks back."""
    c = lambda specs: clicks(lane, specs, hosted=hosted)
    s = lambda own, cursor, has: sees(lane, kind, slots, own, cursor, has)
    return ["use", s("", "-", "oak_planks*4"),
            c([("mine:oak_planks", 0, 0)]), c([(1, 1, 0)]), c([(4, 1, 0)]),
            s("0:stick*4,1:oak_planks*1,4:oak_planks*1", "oak_planks*2", ""),
            c([("free", 0, 0)]), c([(0, 0, 1)]), s("", "-", "oak_planks*2,stick*4")]


def windows(lane, mods, station, station_kind):
    out = FLOOR + ["# a chest"]
    out += container(lane, "ContainerChest", "63/63", ["cmd /setblock 0 149 2 minecraft:chest[facing=north]" + ITEMS], True)
    out += ["shot %s-chest" % ("windows" + lane), "close", inventory(lane, ""), block("[0:diamond*5,1:stick*7]")]
    out += ["# a double chest: the half at x=1 holds the first 27 slots"]
    out += container(lane, "ContainerChest", "90/90", [
        "cmd /setblock 0 149 2 minecraft:air",
        'cmd /setblock 0 149 2 minecraft:chest[facing=north,type=left]',
        "cmd /setblock 1 149 2 minecraft:chest[facing=north,type=right]" + ITEMS], True)
    out += [clicks(lane, [(0, 0, 0), (53, 0, 0)]), sees(lane, "ContainerChest", "90/90", "1:stick*7,53:diamond*5", "-", ""),
            "close", inventory(lane, ""), block("[26:diamond*5]"), block("[1:stick*7]", 1)]
    out += ["# a furnace (nothing in it burns or smelts)", "cmd /setblock 1 149 2 minecraft:air"]
    out += furnace(lane)
    out += ["close", inventory(lane, ""), block("[0:diamond*5,2:stick*7]")]
    out += ["# the crafting table, and planks left in it when it closes", "cmd /setblock 0 149 2 minecraft:air", "cmd /setblock 0 149 2 minecraft:crafting_table",
            "cmd /give @s minecraft:oak_planks 4"]
    out += crafting(lane, "ContainerWorkbench", "46/46", False)
    out += [clicks(lane, [("mine:oak_planks", 0, 0), (5, 0, 0)]), sees(lane, "ContainerWorkbench", "46/46", r"0:\w+*\d+,5:oak_planks*2", "-", "stick*4"),
            "shot windows%s-crafting" % lane, "close", inventory(lane, "oak_planks*2,stick*4"), "cmd /clear @s"]
    out += ["# a trader: an emerald for two apples (the one summoned here; a flat world has villages with their own)", "cmd /setblock 0 149 2 minecraft:air",
            'cmd /summon minecraft:villager 0.5 149 2.5 {NoAI:1b,Silent:1b,VillagerData:{profession:"minecraft:farmer",level:1,type:"minecraft:plains"},'
            'Offers:{Recipes:[{buy:{id:"minecraft:emerald",count:1},sell:{id:"minecraft:apple",count:2},maxUses:99}]}}',
            "cmd /give @s minecraft:emerald 3",
            "expect ^TRADER open$ :: " + on_server(
                "var p=server.getPlayerList().getPlayers().get(0),l=p.serverLevel(),q=l.getAllEntities().iterator();while(q.hasNext()){var v=q.next();"
                "if(String(v.getClass().getSimpleName())=='Villager'&&v.distanceTo(p)<4){v.setTradingPlayer(p);v.openTradingScreen(p,v.getDisplayName(),1);return 'TRADER open';}}return 'no villager';"),
            sees(lane, "ContainerMerchant", "39/39", "", "-", "emerald*3"),
            clicks(lane, [("mine:emerald", 0, 0)]), clicks(lane, [(0, 0, 0)]),
            sees(lane, "ContainerMerchant", "39/39", "0:emerald*3,2:apple*2", "-", ""),
            clicks(lane, [(2, 0, 0)]), sees(lane, "ContainerMerchant", "39/39", "0:emerald*2,2:apple*2", "apple*2", ""),
            clicks(lane, [("free", 0, 0)]), "shot windows%s-trader" % lane, "close",
            inventory(lane, "apple*2,emerald*2"), "cmd /clear @s", "cmd /kill @e[type=minecraft:villager]"]
    out += ["# the mod's own window: Tinkers' crafting station", "cmd /setblock 0 149 2 " + station, "cmd /give @s minecraft:oak_planks 4", "wait 10"]
    out += crafting(lane, station_kind, r"\d+/\d+", True)
    out += ["shot windows%s-station" % lane, "close", inventory(lane, "oak_planks*2,stick*4")]
    return mods, out


def furnace(lane):
    k = lambda own, cursor="-", has="": sees(lane, "ContainerFurnace", "39/39", own, cursor, has)
    return ["cmd /setblock 0 149 2 minecraft:air",
            'cmd /setblock 0 149 2 minecraft:furnace[facing=north]{Items:[{Slot:0b,id:"minecraft:diamond",count:5},{Slot:2b,id:"minecraft:stick",count:7}]}',
            "wait 5", "use", k("0:diamond*5,2:stick*7"), clicks(lane, [(0, 0, 0)]), k("2:stick*7", "diamond*5"),
            clicks(lane, [(0, 0, 0)]), k("0:diamond*5,2:stick*7"), clicks(lane, [(0, 0, 1)]), k("2:stick*7", "-", "diamond*5"),
            clicks(lane, [("mine:diamond", 0, 0)], True), k("2:stick*7", "diamond*5"), clicks(lane, [(0, 0, 0)], True), k("0:diamond*5,2:stick*7")]


def tabs(lane, mods, open_js, kind, back):
    """The mod's window, then its tab back to the inventory: the inventory is the open window on both sides and takes real mouse clicks."""
    mouse = ("(function(){var s=mc.screen;if(String(s.getClass().getSimpleName())!='InventoryScreen')return 'screen '+s;var a=s.getMenu().getSlot(%d);"
             "var x=s.getGuiLeft()+a.x+8,y=s.getGuiTop()+a.y+8;s.mouseClicked(x,y,0);s.mouseReleased(x,y,0);return 'MOUSE '+s.getMenu().getSlot(%d).getItem().isEmpty();})()")
    out = FLOOR + ["cmd /give @s minecraft:diamond 5", "inv", "wait 10", "shot %s-inventory" % kind.lower(), inventory(lane, "diamond*5"),
                   "expect ^OPEN$ :: (function(){%sreturn 'OPEN';})()" % open_js,
                   sees(lane, kind, r"\d+/\d+", "", "-", "diamond*5"), "wait 10", "shot %s-window" % kind.lower(),
                   "expect ^BACK$ :: (function(){%sreturn 'BACK';})()" % back,
                   inventory(lane, "diamond*5"), "wait 5",
                   "expect ^MOUSE true$ :: " + mouse % (36, 36), sees(lane, "ContainerPlayer", "46/46", "", "diamond*5", ""),
                   "expect ^MOUSE false$ :: " + mouse % (10, 10), inventory(lane, "diamond*5"), "close", inventory(lane, "diamond*5")]
    return mods, out


def carry():
    """Mekanism's cardboard box over a named chest and a burning furnace: nothing drops, and block, contents, name and times are back when it is opened."""
    box = ("var J=Java.type,R=J('net.minecraft.core.registries.BuiltInRegistries').ITEM,p=server.getPlayerList().getPlayers().get(0),k=R.keySet().iterator();"
           "while(k.hasNext()){var n=k.next();if(String(n).indexOf('mekanism:cardboardbox')==0){p.getInventory().setItem(8,new (J('net.minecraft.world.item.ItemStack'))(R.get(n)));"
           "return 'BOX '+n;}}return 'no box';")
    at = ("return 'AT '+server.overworld().getBlockState(new (Java.type('net.minecraft.core.BlockPos'))(0,149,%d)).getBlock().getDescriptionId()+' lying='+"
          "(function(){var n=0,q=server.overworld().getAllEntities().iterator();while(q.hasNext())if(String(q.next().getClass().getSimpleName())=='ItemEntity')n++;return n;})();")
    dig = ("var J=Java.type,p=server.getPlayerList().getPlayers().get(0),l=p.serverLevel();p.gameMode.destroyBlock(new (J('net.minecraft.core.BlockPos'))(0,149,2));"
           "var q=l.getAllEntities().iterator(),n=0,h=null;while(q.hasNext()){var e=q.next();if(String(e.getClass().getSimpleName())=='ItemEntity'){n++;h=e;}}"
           "if(h==null)return 'no item';p.getInventory().setItem(8,h.getItem().copy());h.discard();return 'DUG '+n;")
    # one item lies there once the box is opened: the empty box
    out = list(FLOOR)
    for what, setblock, own in (
            ("chest", 'minecraft:chest[facing=north]{CustomName:\'"Ores"\',Items:[{Slot:0b,id:"minecraft:diamond",count:5},{Slot:26b,id:"minecraft:stick",count:7}]}',
             "[0:diamond*5,26:stick*7] Ores"),
            ("furnace", 'minecraft:furnace[facing=north,lit=true]{BurnTime:9000s,CookTime:0s,CookTimeTotal:200s,Items:[{Slot:0b,id:"minecraft:diamond",count:5},'
             '{Slot:2b,id:"minecraft:stick",count:7}]}', "[0:diamond*5,2:stick*7]")):
        out += ["# a %s: into the box" % what, "cmd /setblock 0 149 2 " + setblock, "expect ^BOX :: " + on_server(box), "wait 5", block(own), "use",
                "expect within 10 ^AT \\S*(?i:cardboard)\\S* lying=0$ :: " + on_server(at % 2),
                "# the box broken, taken along and set down again",
                "expect ^DUG 1$ :: " + on_server(dig), "wait 10", "look 0 40", "wait 2",
                "expect within 10 ^AT block.minecraft.air lying=0$ :: " + on_server(at % 2), "use",
                "expect within 10 ^PLACED 2$ :: " + on_server(where()), "# an ordinary click with an empty hand leaves the box shut, a sneaking one opens it", "slot 0", "wait 5",
                "useat 0 149 2", "wait 10", "expect ^AT \\S*(?i:cardboard)\\S* lying=0$ :: " + on_server(at % 2),
                # the verb "sneak" lets go of the key before the next step
                "js mc.options.keyShift.setDown(true); 'sneaks'", "wait 5",
                "expect within 10 ^sneaks true$ :: " + on_server("return 'sneaks '+server.getPlayerList().getPlayers().get(0).isShiftKeyDown();"),
                "useat 0 149 2", "wait 5", "js mc.options.keyShift.setDown(false); 'up'", "wait 55",
                "expect within 10 ^UNPACKED block.minecraft.%s %s burning=%s lying=[01] empty box=true$ :: %s" % (
                    what, own.replace("*", r"\*").replace("[", r"\[").replace("]", r"\]"), "true" if what == "furnace" else "false", on_server(unpacked())),
                "shot carry1710-" + what, "cmd /kill @e[type=minecraft:item]", "cmd /fill -4 149 1 4 151 6 minecraft:air", "cmd /kill @e[type=minecraft:item]",
                "cmd /clear @s", "slot 8", "look 0 30", "wait 5"]
    return [("1.7.10", "Mekanism-1.7.10-9.1.1.1031.jar"), ("1.7.10", "ForgeMultipart-1.7.10-1.2.0.345-universal.jar")], out  # required: MekanismItems makes one of its items


FIND = ("var J=Java.type,BP=J('net.minecraft.core.BlockPos'),l=server.overworld(),b=null,z;for(z=1;z<=6;z++){var s=l.getBlockState(new BP(0,149,z));"
        "if(!s.isAir()){b=new BP(0,149,z);break;}}if(b==null)return 'nothing stands';")


def where():
    return FIND + "return 'PLACED '+b.getZ();"


def unpacked():
    return FIND + ("var R=J('net.minecraft.core.registries.BuiltInRegistries').ITEM,t=l.getBlockEntity(b),o=[];if(t==null||!(t instanceof J('net.minecraft.world.Container')))"
                   "return 'still '+l.getBlockState(b);for(var i=0;i<t.getContainerSize();i++){var s=t.getItem(i);if(!s.isEmpty())o.push(i+':'+R.getKey(s.getItem()).getPath()+'*'+s.getCount());}"
                   "var burn=t.saveWithoutMetadata(l.registryAccess()).getShort('BurnTime')>0;var q=l.getAllEntities().iterator(),n=0,box=false,inv=server.getPlayerList().getPlayers().get(0).getInventory();"
                   "while(q.hasNext()){var e=q.next();if(String(e.getClass().getSimpleName())=='ItemEntity'){n++;box=box||String(R.getKey(e.getItem().getItem())).indexOf('cardboard')>=0;}}"
                   "for(i=0;i<inv.getContainerSize();i++)box=box||String(R.getKey(inv.getItem(i).getItem())).indexOf('cardboard')>=0;"
                   "return 'UNPACKED '+l.getBlockState(b).getBlock().getDescriptionId()+' ['+o.join(',')+']'+(t.getCustomName()==null?'':' '+t.getCustomName().getString())+' burning='+burn+' lying='+n+' empty box='+box;")


TINKERS_1710 = [("1.7.10", "TConstruct-1.7.10-1.8.8.jar"), ("1.7.10", "Mantle-1.7.10-0.3.2b.jar")]
TINKERS_1122 = [("1.12.2", "Mantle-1.12"), ("1.12.2", "TConstruct-1.12.2")]
WINDOWS = """The game's own windows as a %s mod sees them (player.openContainer: class, window id, slots, contents), clicked through that container on the client
# and on the server; a crafting recipe, a trade, and the mod's own window. After every step client and server agree and no item is lost or doubled.
# judge: chest, crafting table, trader and crafting station draw their slots and items once, nothing overlaps."""
TABS = """Inventory tabs of a %s mod: its window from the inventory, and its first tab back to the inventory, which is the open window again and takes clicks.
# judge: the tabs sit above the inventory; the mod's window draws its slots and the player."""
SCENARIOS = {
    "windows1710": (WINDOWS % "1.7.10", windows("1710", TINKERS_1710, "tconstruct:craftingstation", "CraftingStationContainer")),
    "windows1122": (WINDOWS % "1.12.2", windows("1122", TINKERS_1122, "tconstruct:tooltables", "ContainerCraftingStation")),
    "tabs1710": (TABS % "1.7.10", tabs("1710", TINKERS_1710, "Java.type('tconstruct.client.ArmorControls').openArmorGui();", "ArmorExtendedContainer",
                                      "Java.type('tconstruct.client.tabs.TabRegistry').openInventoryGui();")),
    "tabs1122-galacticraft": (TABS % "1.12.2", tabs("1122", [("1.12.2", "Galacticraft-1.12.2-4.0")],
                                                   "new (Java.type('micdoodle8.mods.galacticraft.core.client.gui.screen.InventoryTabGalacticraft'))().onTabClicked();",
                                                   "ContainerExtendedInventory", "Java.type('micdoodle8.mods.galacticraft.api.client.tabs.TabRegistry').openInventoryGui();")),
    "carry1710-mekanism": ("""A 1.7.10 mod that carries a block with its contents through writeToNBT and readFromNBT: Mekanism's cardboard box over the game's chest and furnace.
# judge: the chest and the burning furnace stand where the box was set down.""", carry()),
}


def text(name):
    note, (mods, steps) = SCENARIOS[name]
    head = ["# " + note, "# generated by tools/dev/verify/gen_windows.py"] + ["mods: %s %s" % m for m in mods] + ["world: minecraft:flat"]
    return "\n".join(head + steps + ["logabsent MixinApplyError", "logabsent mismatching container", ""])


def main():
    for name in SCENARIOS:
        with open(os.path.join(OUT, name + ".txt"), "w", encoding="utf-8", newline="\n") as f:
            f.write(text(name))


if __name__ == "__main__":
    main()
