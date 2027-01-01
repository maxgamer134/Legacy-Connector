// Helpers of the rm-thermal1122-* scenes: place, open, feed, power and read the 1.12.2 Thermal blocks as a player's game does. Every line goes to the log as "RMT ...".
var BP = Java.type("net.minecraft.core.BlockPos");
var Dir = Java.type("net.minecraft.core.Direction");
var Vec3 = Java.type("net.minecraft.world.phys.Vec3");
var Hit = Java.type("net.minecraft.world.phys.BlockHitResult");
var Hand = Java.type("net.minecraft.world.InteractionHand");
var Stack = Java.type("net.minecraft.world.item.ItemStack");
var Reg = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var RL = Java.type("net.minecraft.resources.ResourceLocation");
var Caps = Java.type("net.neoforged.neoforge.capabilities.Capabilities");
var FS = Java.type("net.neoforged.neoforge.fluids.FluidStack");
var FH = Java.type("net.neoforged.neoforge.fluids.capability.IFluidHandler$FluidAction");
var names = null;

function say(s) { log.info("RMT " + s); return "RMT " + s; }
function sp() { return server.getPlayerList().getPlayers().get(0); }
function lv() { return server.overworld(); }
function onServer(f) { var out = [null, null]; server.executeBlocking(function () { try { out[0] = f(); } catch (e) { out[1] = "" + e; } }); if (out[1] !== null) { say("ERR " + out[1]); return "ERR " + out[1]; } return out[0]; }
function idOf(stack) { return "" + Reg.ITEM.getKey(stack.getItem()); }
function blockId(p) { return "" + Reg.BLOCK.getKey(lv().getBlockState(p).getBlock()); }

// items are found by the name the player reads
function buildNames() {
    names = {};
    var it = Reg.ITEM.iterator();
    while (it.hasNext()) {
        var item = it.next();
        var id = "" + Reg.ITEM.getKey(item);
        if (id.indexOf("thermal") < 0 && id.indexOf("cofh") < 0 && id.indexOf("redstoneflux") < 0) continue;
        var n = "" + new Stack(item).getHoverName().getString();
        if (names[n] === undefined) names[n] = [];
        names[n].push(id);
    }
}
function dumpNames() {
    buildNames();
    var k = Object.keys(names).sort(), line = "", n = 0;
    k.forEach(function (x) { line += x + "=" + names[x].join(",") + "; "; if (line.length > 150) { say("ID " + line); line = ""; } n += names[x].length; });
    if (line) say("ID " + line);
    return say("IDS " + n);
}
function stack(what, count) {
    var s;
    if (what.indexOf(":") >= 0) s = new Stack(Reg.ITEM.get(RL.parse(what)));
    else {
        if (names === null) buildNames();
        if (names[what] === undefined && names[what + " (Basic)"] !== undefined) what += " (Basic)";
        if (names[what] === undefined) throw "no item named " + what;
        s = new Stack(Reg.ITEM.get(RL.parse(names[what][0])));
    }
    if (s.isEmpty()) throw "no item " + what;
    s.setCount(count === undefined ? 1 : count);
    return s;
}
function fluid(id, mb) { var f = Reg.FLUID.get(RL.parse(id)); var s = new FS(f, mb); if (s.isEmpty()) throw "no fluid " + id; return s; }
function fluidIds() { var it = Reg.FLUID.iterator(), a = []; while (it.hasNext()) { var id = "" + Reg.FLUID.getKey(it.next()); if (id.indexOf("thermal") >= 0 || id.indexOf("cofh") >= 0) a.push(id); } return say("FLUIDS " + a.join(" ")); }

function near(x, y, z) { sp().teleportTo(lv(), x + 0.5, y, z - 2.2, 0, 30); }
function hitOn(p, face) { return new Hit(Vec3.atCenterOf(p).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5), face, p, false); }
// place the item as a player does: on the top of the floor block below (x,y,z)
function put(x, y, z, what) {
    return onServer(function () {
        near(x, y, z);
        var p = sp(), pos = new BP(x, y, z);
        p.getInventory().selected = 0;
        p.setItemInHand(Hand.MAIN_HAND, stack(what, 1));
        var r = p.gameMode.useItemOn(p, lv(), p.getMainHandItem(), Hand.MAIN_HAND, hitOn(pos.below(), Dir.UP));
        var st = "" + lv().getBlockState(pos);
        p.setItemInHand(Hand.MAIN_HAND, Stack.EMPTY);
        return say("PUT " + what + " @" + x + "," + y + "," + z + " " + r + " -> " + st + " be=" + (lv().getBlockEntity(pos) !== null));
    });
}
function open(x, y, z) {
    return onServer(function () {
        near(x, y, z);
        var p = sp();
        p.closeContainer();
        p.getInventory().selected = 0;
        p.setItemInHand(Hand.MAIN_HAND, Stack.EMPTY);
        var r = p.gameMode.useItemOn(p, lv(), Stack.EMPTY, Hand.MAIN_HAND, hitOn(new BP(x, y, z), Dir.NORTH));
        return "" + r + " menu=" + p.containerMenu.getClass().getSimpleName() + " slots=" + p.containerMenu.slots.size();
    });
}
function ownSlots() {
    var p = sp(), m = p.containerMenu, a = [];
    for (var i = 0; i < m.slots.size(); i++) { var s = m.slots.get(i); if (!(s.container === p.getInventory())) a.push(i); }
    return a;
}
function slotsText() {
    var m = sp().containerMenu, a = [];
    ownSlots().forEach(function (i) { var s = m.slots.get(i).getItem(); if (!s.isEmpty()) a.push(i + ":" + s.getCount() + "x" + idOf(s)); });
    return "[" + a.join(" ") + "]";
}
// put a stack into the first empty slot of the open window that accepts it
function feed(what, count) {
    return onServer(function () {
        var m = sp().containerMenu;
        if (m === sp().inventoryMenu) return say("FEED " + what + " NO WINDOW");
        var s = stack(what, count), own = ownSlots();
        for (var j = 0; j < own.length; j++) {
            var slot = m.slots.get(own[j]);
            if (!slot.hasItem() && slot.mayPlace(s)) { slot.set(s); slot.setChanged(); return say("FEED " + count + "x " + what + " slot " + own[j] + " of " + own.length); }
        }
        return say("FEED " + what + " REFUSED by all " + own.length + " slots " + slotsText());
    });
}
function cap(kind, p) {
    var c = lv().getCapability(kind, p, null);
    if (c !== null) return c;
    var d = Dir.values();
    for (var i = 0; i < d.length; i++) { c = lv().getCapability(kind, p, d[i]); if (c !== null) return c; }
    return null;
}
function caps(kind, p) { var a = [], d = Dir.values(); for (var i = 0; i < d.length; i++) { var c = lv().getCapability(kind, p, d[i]); if (c !== null) a.push([d[i], c]); } return a; }
function charge(x, y, z) {
    return onServer(function () {
        var p = new BP(x, y, z), all = caps(Caps.EnergyStorage.BLOCK, p), got = 0;
        for (var i = 0; i < all.length; i++) {
            var e = all[i][1];
            for (var n = 0; n < 4000; n++) { var r = e.receiveEnergy(2147483647, false); if (r <= 0) break; got += r; }
        }
        var c = cap(Caps.EnergyStorage.BLOCK, p);
        return say("CHARGE @" + x + "," + y + "," + z + " took " + got + " now " + (c === null ? "no energy capability" : c.getEnergyStored() + "/" + c.getMaxEnergyStored()));
    });
}
function fillFluid(x, y, z, id, mb) {
    return onServer(function () {
        var all = caps(Caps.FluidHandler.BLOCK, new BP(x, y, z));
        for (var i = 0; i < all.length; i++) { var n = all[i][1].fill(fluid(id, mb), FH.EXECUTE); if (n > 0) return say("FLUID " + id + " filled " + n + " via " + all[i][0]); }
        return say("FLUID " + id + " REFUSED on " + all.length + " sides @" + x + "," + y + "," + z);
    });
}
function fluidsText(p) {
    var c = cap(Caps.FluidHandler.BLOCK, p);
    if (c === null) return "-";
    var a = [];
    for (var i = 0; i < c.getTanks(); i++) { var f = c.getFluidInTank(i); a.push(f.isEmpty() ? "empty/" + c.getTankCapacity(i) : Reg.FLUID.getKey(f.getFluid()) + " " + f.getAmount() + "/" + c.getTankCapacity(i)); }
    return a.join(" | ");
}
function read(label, x, y, z) {
    return onServer(function () {
        var p = new BP(x, y, z), e = cap(Caps.EnergyStorage.BLOCK, p);
        var en = e === null ? "-" : e.getEnergyStored() + "/" + e.getMaxEnergyStored();
        var w = open(x, y, z);
        var s = slotsText();
        return say("READ " + label + " block=" + blockId(p) + " E=" + en + " fluid=" + fluidsText(p) + " slots=" + s + " " + w);
    });
}
function shut() { onServer(function () { sp().closeContainer(); return 1; }); return "closed"; }
