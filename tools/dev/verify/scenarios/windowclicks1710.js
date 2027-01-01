// Clicks in an open window of a 1.7.10 mod, with the books kept: after every click all items in the window, the bag, on the cursor and on the ground are
// counted on the server, and the client has to show the same in every slot. Loaded by the windowclicks1710-* scenarios; wcStart(...) runs the cases from the
// client tick, wcReport() tells how far they are and what was wrong.
var wcT = Java.type;
var wcMc = wcT('net.minecraft.client.Minecraft').getInstance();
var wcIS = wcT('net.minecraft.world.item.ItemStack'), wcR = wcT('net.minecraft.core.registries.BuiltInRegistries').ITEM;
var wcRL = wcT('net.minecraft.resources.ResourceLocation'), wcDC = wcT('net.minecraft.core.component.DataComponents');
var wcCT = wcT('net.minecraft.world.inventory.ClickType'), wcItemEntity = wcT('net.minecraft.world.entity.item.ItemEntity');
var wcAlias = {}, wcQueue = [], wcFaults = [], wcSteps = 0, wcCases = 0, wcNow = null, wcAsked = 0, wcBase = null, wcPhase = 'idle', wcWait = 0, wcTries = 0, wcLast = 0, wcEach = null, wcWorked = false;

function wcServer(f) {
    var out = 'not run', s = wcMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = f(s.getPlayerList().getPlayers().get(0)); } catch (e) { out = 'error ' + e; } });
    return out;
}
function wcStack(t) { // 'coal*10', 'coal*80^99' (a stack size of its own)
    if (!t) return wcIS.EMPTY;
    var m = /^([a-z_0-9:]+)\*(\d+)(?:\^(\d+))?$/.exec(t), i = wcR.get(wcRL.parse(m[1]));
    var s = new wcIS(i, parseInt(m[2]));
    if (m[3]) s.set(wcDC.MAX_STACK_SIZE, wcT('java.lang.Integer').valueOf(parseInt(m[3])));
    return s;
}
function wcName(s) { return String(wcR.getKey(s.getItem())).replace('minecraft:', ''); }
function wcText(s) { return s.isEmpty() ? '' : wcName(s) + '*' + s.getCount(); }
// a mod's slot class may be private: read the members where the slot of 1.7.10 has them
var wcSlotType = wcT('legacyconnector.v1_7_10.net.minecraft.inventory.Slot').class, wcInvField = wcSlotType.getField('inventory'), wcIndexOf = wcSlotType.getMethod('getSlotIndex');
function wcOld(slot) { return slot.legacy ? slot.legacy() : null; }
function wcIsBag(slot) { var l = wcOld(slot); return l != null && String(wcInvField.get(l).getClass().getSimpleName()).indexOf('InventoryPlayer') === 0; }
function wcIsResult(slot) { var l = wcOld(slot); return l != null && /Craft/.test(String(l.getClass().getSimpleName())); }
function wcPlaces(menu) { // the window's own slots in order, the bag's by the number the inventory gives them, the result slot
    var p = {own: [], bag: {}, result: -1};
    for (var i = 0; i < menu.slots.size(); i++) {
        var s = menu.slots.get(i);
        if (wcIsResult(s)) p.result = i;
        else if (wcIsBag(s)) p.bag[wcIndexOf.invoke(wcOld(s))] = i;
        else p.own.push(i);
    }
    return p;
}
function wcAdd(o, s, times) {
    if (s.isEmpty()) return;
    var n = wcName(s); n = wcAlias[n] || n;
    o[n] = (o[n] || 0) + s.getCount() * times;
    var b = s.get(wcDC.BUNDLE_CONTENTS);
    if (b != null) b.items().forEach(function(i) { wcAdd(o, i, times); });
}
function wcCount(player, entities) {
    var o = {}, menu = player.containerMenu, inv = player.getInventory();
    for (var i = 0; i < inv.getContainerSize(); i++) wcAdd(o, inv.getItem(i), 1);
    if (menu !== player.inventoryMenu) for (var j = 0; j < menu.slots.size(); j++) { var s = menu.slots.get(j); if (!wcIsBag(s) && !wcIsResult(s)) wcAdd(o, s.getItem(), 1); }
    wcAdd(o, menu.getCarried(), 1);
    var it = entities.iterator();
    while (it.hasNext()) { var e = it.next(); if (e instanceof wcItemEntity && e.isAlive()) wcAdd(o, e.getItem(), 1); }
    return wcShow(o);
}
function wcShow(o) { return Object.keys(o).filter(function(k) { return o[k] !== 0; }).sort().map(function(k) { return k + '=' + o[k]; }).join(' '); }
function wcRead(t) { var o = {}; String(t).split(' ').forEach(function(x) { var i = x.indexOf('='); if (i > 0) o[x.substring(0, i)] = parseInt(x.substring(i + 1)); }); return o; }
function wcPlus(t, d) { var o = wcRead(t); for (var k in (d || {})) { var n = wcAlias[k] || k; o[n] = (o[n] || 0) + d[k]; } return wcShow(o); }
function wcHave() { return wcServer(function(p) { return wcCount(p, p.serverLevel().getAllEntities()); }); }
function wcHaveClient() { return wcCount(wcMc.player, wcMc.level.entitiesForRendering()); }
function wcSlots(player) {
    var m = player.containerMenu, o = [];
    for (var i = 0; i < m.slots.size(); i++) { var t = wcText(m.slots.get(i).getItem()); if (t) o.push(i + ':' + t); }
    return m.getClass().getSimpleName() + ' ' + m.containerId + ' [' + o.join(',') + '] cursor ' + wcText(m.getCarried());
}
function wcAt(ref) { // a, b, c, d: the window's first slots; p, q: two of the bag; h: the fourth of the hotbar; k: the ninth; r: the result; a number: that slot of the window
    var w = wcPlaces(wcMc.player.containerMenu);
    if (ref === 'r') return w.result;
    if (ref === 'p') return w.bag[9];
    if (ref === 'q') return w.bag[20];
    if (ref === 'h') return w.bag[3];
    if (ref === 'k') return w.bag[8];
    return w.own['abcd'.indexOf(ref)];
}

// ---- what a hand does, all of it through the open screen
function wcXY(ref) {
    var s = wcMc.screen;
    if (ref === 'out') return [s.getGuiLeft() - 25, s.getGuiTop() + 60];
    var slot = wcMc.player.containerMenu.slots.get(wcAt(ref));
    return [s.getGuiLeft() + slot.x + 8, s.getGuiTop() + slot.y + 8];
}
function wcPress(ref, b) { var p = wcXY(ref); wcMc.screen.mouseClicked(p[0], p[1], b); }
function wcRelease(ref, b) { var p = wcXY(ref); wcMc.screen.mouseReleased(p[0], p[1], b); }
function wcClick(b) { return function(ref) { return {hover: ref, name: ['left ', 'right ', 'middle '][b] + ref, run: function() { wcPress(ref, b); wcRelease(ref, b); }}; }; }
var wcL = wcClick(0), wcRi = wcClick(1), wcM = wcClick(2);
function wcTwice(ref) { return {hover: ref, name: 'double click ' + ref, run: function() { wcPress(ref, 0); wcRelease(ref, 0); wcPress(ref, 0); wcRelease(ref, 0); }}; }
function wcSame(refs) { return {hover: refs[0], name: 'left ' + refs.join(' and ') + ' in one tick', run: function() { refs.forEach(function(r) { wcPress(r, 0); wcRelease(r, 0); }); }}; }
function wcDrag(b, refs) {
    return {hover: refs[0], name: 'drag ' + b + ' over ' + refs.join(' '), run: function() {
        wcPress(refs[0], b);
        refs.forEach(function(r) { var p = wcXY(r); wcMc.screen.mouseDragged(p[0], p[1], b, 1, 1); });
        wcRelease(refs[refs.length - 1], b);
    }};
}
function wcKey(code, ref) { return {hover: ref, name: 'key ' + code + ' over ' + ref, run: function() { wcMc.screen.keyPressed(code, 0, 0); if (wcMc.screen != null) wcMc.screen.keyReleased(code, 0, 0); }}; }
// the real Shift and Ctrl cannot be held in a test, so these three go to the same call the screen makes
function wcPlain(ref, button, type) { wcMc.gameMode.handleInventoryMouseClick(wcMc.player.containerMenu.containerId, wcAt(ref), button, type, wcMc.player); }
function wcShift(ref) { return {name: 'shift-click ' + ref, run: function() { wcPlain(ref, 0, wcCT.QUICK_MOVE); }}; }
function wcShiftTwice(r1, r2) { return {name: 'shift-click ' + r1 + ' and ' + r2 + ' in one tick', run: function() { wcPlain(r1, 0, wcCT.QUICK_MOVE); wcPlain(r2, 0, wcCT.QUICK_MOVE); }}; }
function wcDropAll(ref) { return {name: 'Ctrl+Q over ' + ref, run: function() { wcPlain(ref, 1, wcCT.THROW); }}; }
// the server changes a slot in the tick in which the client clicks with the old picture
function wcBehind(ref, now, act) {
    return {hover: act.hover, name: 'the server sets ' + ref + ' to ' + (now || 'nothing') + ', then ' + act.name, run: function() {
        var i = wcAt(ref), e = wcServer(function(p) { p.containerMenu.slots.get(i).set(wcStack(now)); return 'ok'; });
        if (e !== 'ok') wcFaults.push('server change: ' + e);
        act.run();
    }};
}
function wcOn(act, delta, want) { var o = {}; for (var k in act) o[k] = act[k]; o.delta = delta; o.want = want; return o; }

// ---- the cases
function wcCase(name, put, acts, mode) { return {name: name, put: put, acts: acts, creative: mode === 'creative', free: mode === 'free'}; }
function wcGeneral() {
    var o = wcOn, n = null;
    return [
        wcCase('left click takes and puts all', {a: 'coal*10'}, [o(wcL('a'), n, {cur: 'coal*10', a: ''}), o(wcL('b'), n, {cur: '', b: 'coal*10'}), o(wcL('b'), n, {cur: 'coal*10'}), o(wcL('p'), n, {cur: '', p: 'coal*10'})]),
        wcCase('right click halves and puts one', {a: 'coal*9'}, [o(wcRi('a'), n, {cur: 'coal*5', a: 'coal*4'}), o(wcRi('b'), n, {cur: 'coal*4', b: 'coal*1'}), o(wcRi('b'), n, {cur: 'coal*3', b: 'coal*2'}), o(wcL('b'), n, {cur: '', b: 'coal*5'})]),
        wcCase('two kinds change places', {a: 'coal*10', b: 'iron_ingot*7'}, [o(wcL('a'), n, {cur: 'coal*10'}), o(wcL('b'), n, {cur: 'iron_ingot*7', b: 'coal*10'}), o(wcL('a'), n, {cur: '', a: 'iron_ingot*7'})]),
        wcCase('a full slot takes what fits', {a: 'coal*60', cur: 'coal*10'}, [o(wcL('a'), n, {cur: 'coal*6', a: 'coal*64'}), o(wcRi('a'), n, {cur: 'coal*6', a: 'coal*64'})]),
        wcCase('double click collects', {a: 'coal*10', b: 'coal*20', p: 'coal*30', q: 'iron_ingot*3'}, [o(wcTwice('a'), n, {cur: 'coal*60', a: '', b: '', p: '', q: 'iron_ingot*3'}), o(wcL('c'), n, {cur: '', c: 'coal*60'})]),
        wcCase('double click stops at a full stack', {a: 'coal*30', b: 'coal*30', c: 'coal*30'}, [o(wcTwice('a'), n, {cur: 'coal*64'}), o(wcL('out'), n, {cur: ''})]),
        wcCase('left drag shares out', {cur: 'coal*10'}, [o(wcDrag(0, ['a', 'b', 'c']), n, {cur: 'coal*1', a: 'coal*3', b: 'coal*3', c: 'coal*3'}), o(wcDrag(0, ['a', 'b']), n, {cur: '', a: 'coal*4'})]),
        wcCase('right drag puts one each', {cur: 'coal*10'}, [o(wcDrag(1, ['a', 'b', 'c', 'p']), n, {cur: 'coal*6', a: 'coal*1', b: 'coal*1', c: 'coal*1', p: 'coal*1'})]),
        wcCase('a drag over a nearly full slot', {a: 'coal*62', cur: 'coal*10'}, [o(wcDrag(0, ['a', 'b']), n, {cur: 'coal*3', a: 'coal*64', b: 'coal*5'})]),
        wcCase('a hotbar key takes and gives back', {a: 'coal*10'}, [o(wcKey(52, 'a'), n, {a: '', h: 'coal*10', cur: ''}), o(wcKey(52, 'a'), n, {a: 'coal*10', h: ''})]),
        wcCase('a hotbar key over a full place: the old item goes to a free one', {a: 'coal*10', h: 'iron_ingot*7'}, [o(wcKey(52, 'a'), n, {a: '', h: 'coal*10', cur: ''})]),
        wcCase('the off-hand key does nothing', {a: 'coal*10'}, [o(wcKey(70, 'a'), n, {a: 'coal*10', cur: ''})]),
        wcCase('Q drops one, Ctrl+Q the rest', {a: 'coal*10'}, [o(wcKey(81, 'a'), n, {a: 'coal*9', cur: ''}), o(wcDropAll('a'), n, {a: '', cur: ''})]),
        wcCase('thrown out of the window', {cur: 'coal*10'}, [o(wcRi('out'), n, {cur: 'coal*9'}), o(wcL('out'), n, {cur: ''})]),
        wcCase('middle click in survival', {a: 'coal*10'}, [o(wcM('a'), n, {a: 'coal*10', cur: ''})]),
        wcCase('middle click in creative makes a stack', {a: 'coal*10'}, [o(wcM('a'), {coal: 64}, {a: 'coal*10', cur: 'coal*64'}), o(wcL('b'), n, {cur: '', b: 'coal*64'})], 'creative'),
        wcCase('a bundle', {a: 'bundle*1', cur: 'coal*10'}, [o(wcRi('a')), o(wcRi('b')), o(wcL('a')), o(wcL('c'))]),
        wcCase('a stack of 80', {cur: 'coal*80^99'}, [o(wcL('a'), n, {cur: 'coal*16', a: 'coal*64'}), o(wcL('b'), n, {cur: '', b: 'coal*16'})]),
        wcCase('a stack of 80 dragged, halved, moved', {cur: 'coal*80^99', p: 'coal*80^99'}, [o(wcDrag(0, ['a', 'b', 'c'])), o(wcL('q')), o(wcRi('p')), o(wcL('d')), o(wcShift('p')), o(wcShift('a')), o(wcTwice('b')), o(wcL('out'))]),
        wcCase('two clicks in one tick', {a: 'coal*10', b: 'iron_ingot*7'}, [o(wcSame(['a', 'c']), n, {cur: '', a: '', c: 'coal*10'}), o(wcSame(['c', 'b']), n, {cur: 'iron_ingot*7', b: 'coal*10', c: ''}), o(wcSame(['a', 'b', 'a']), n, {cur: 'iron_ingot*7'})]),
        wcCase('the server adds while the client takes', {a: 'coal*10'}, [o(wcBehind('a', 'coal*15', wcL('a')), {coal: 5}, {cur: 'coal*15', a: ''}), o(wcL('b'), n, {cur: '', b: 'coal*15'})]),
        wcCase('the server empties while the client takes', {a: 'coal*10'}, [o(wcBehind('a', '', wcL('a')), {coal: -10}, {cur: '', a: ''}), o(wcL('b'), n, {cur: '', b: ''})]),
        wcCase('the server fills while the client puts', {cur: 'coal*10'}, [o(wcBehind('a', 'iron_ingot*7', wcL('a')), {iron_ingot: 7}, {cur: 'iron_ingot*7', a: 'coal*10'})]),
        wcCase('the server changes while the client shift-clicks', {p: 'coal*10'}, [o(wcBehind('p', 'coal*25', wcShift('p')), {coal: 15}), o(wcShift('a'))])
    ];
}
function wcChest() { // shift-clicks of a window that keeps things
    var o = wcOn, n = null;
    return [
        wcCase('shift-click both ways', {p: 'coal*10'}, [o(wcShift('p'), n, {p: '', a: 'coal*10', cur: ''}), o(wcShift('a'), n, {a: '', cur: ''})]),
        wcCase('shift-click joins stacks', {a: 'coal*60', p: 'coal*10'}, [o(wcShift('p'), n, {p: '', a: 'coal*64', b: 'coal*6'})]),
        wcCase('two shift-clicks in one tick', {a: 'coal*10', p: 'iron_ingot*7'}, [o(wcShiftTwice('a', 'p'), n, {cur: '', p: ''})])
    ];
}
function wcCrafting() {
    var o = wcOn, n = null, one = {oak_log: -1, oak_planks: 4};
    return [
        wcCase('a crafting result taken by hand', {a: 'oak_log*3'}, [o(wcL('r'), one, {cur: 'oak_planks*4', a: 'oak_log*2'}), o(wcL('r'), one, {cur: 'oak_planks*8', a: 'oak_log*1'}), o(wcL('b'), n, {cur: '', b: 'oak_planks*8'})]),
        wcCase('a crafting result by right click', {a: 'oak_log*2'}, [o(wcRi('r'), one, {cur: 'oak_planks*4', a: 'oak_log*1'}), o(wcL('out'), n, {cur: ''})]),
        wcCase('a crafting result by shift-click', {a: 'oak_log*5'}, [o(wcShift('r'), {oak_log: -5, oak_planks: 20}, {a: '', cur: ''})]),
        wcCase('a crafting result by hotbar key', {a: 'oak_log*2'}, [o(wcKey(52, 'r'), one, {h: 'oak_planks*4', a: 'oak_log*1', cur: ''})]),
        wcCase('a crafting result thrown with Q', {a: 'oak_log*2'}, [o(wcKey(81, 'r'), one, {a: 'oak_log*1', cur: ''})]),
        wcCase('a crafting result taken twice in one tick', {a: 'oak_log*3', q: 'iron_ingot*2'}, [o(wcSame(['r', 'q']), one, {cur: 'iron_ingot*2', q: 'oak_planks*4'})]),
        wcCase('a full cursor takes no result', {a: 'oak_log*2', cur: 'iron_ingot*2'}, [o(wcL('r'), n, {cur: 'iron_ingot*2', a: 'oak_log*2'})]),
        wcCase('shift-click from the bag', {p: 'coal*10'}, [o(wcShift('p')), o(wcShift('h'))])
    ];
}
// a machine at work turns cobblestone into stone, counted as one thing; the last click finds it empty or not, as it likes
function wcMachine() {
    var o = wcOn, acts = [o(wcShift('p')), {name: 'work', run: function() {}, pause: 60, same: true}], i;
    for (i = 0; i < 6; i++) acts.push(o(wcL('c')), o(wcL('q')), o(wcShift('c')), o(wcRi('c')), o(wcL('q')), o(wcSame(['c', 'q'])), o(wcRi('a')), o(wcL('a')), o(wcKey(52, 'c')), o(wcKey(81, 'c')));
    acts.push({name: 'work', run: function() {}, pause: 60}, o(wcTwice('c')), o(wcL('out')));
    return [wcCase('a machine at work', {p: 'cobblestone*64'}, acts)];
}

// ---- the run
var wcBag = true;
function wcReset(c) {
    return wcServer(function(p) {
        var m = p.containerMenu, inv = p.getInventory(), i, w = wcPlaces(m);
        var G = wcT('net.minecraft.world.level.GameType');
        p.setGameMode(c.creative ? G.CREATIVE : G.SURVIVAL);
        m.setCarried(wcIS.EMPTY);
        w.own.forEach(function(x) { m.slots.get(x).set(wcIS.EMPTY); });
        for (i = 0; i < inv.getContainerSize(); i++) if (i !== 8 || !wcBag) inv.setItem(i, wcIS.EMPTY);
        var it = p.serverLevel().getAllEntities().iterator(), gone = [];
        while (it.hasNext()) { var e = it.next(); if (e instanceof wcItemEntity) gone.push(e); }
        gone.forEach(function(e) { e.discard(); });
        for (var k in c.put) if (k === 'cur') m.setCarried(wcStack(c.put[k])); else m.slots.get(wcAt(k)).set(wcStack(c.put[k]));
        m.sendAllDataToRemote();
        return 'ok';
    });
}
function wcWrong(act, what) { if (wcFaults.length < 60) wcFaults.push('{' + wcNow.name + ' / ' + act.name + ': ' + what + '}'); }
function wcHover(act) {
    if (!act.hover || act.hover === 'out') return true;
    var p = wcXY(act.hover), f = wcT('net.minecraft.client.gui.screens.inventory.AbstractContainerScreen').class.getDeclaredField('hoveredSlot');
    f.setAccessible(true);
    var on = f.get(wcMc.screen);
    if (on != null && on.index === wcAt(act.hover)) return true;
    var scale = wcMc.getWindow().getGuiScale(), m = wcT('net.minecraft.client.MouseHandler').class.getDeclaredMethod('onMove', wcT('java.lang.Long').TYPE, wcT('java.lang.Double').TYPE, wcT('java.lang.Double').TYPE);
    m.setAccessible(true);
    m.invoke(wcMc.mouseHandler, wcMc.getWindow().getWindow(), wcT('java.lang.Double').valueOf(p[0] * scale), wcT('java.lang.Double').valueOf(p[1] * scale));
    return false;
}
function wcTick() {
    if (wcPhase === 'idle' || wcPhase === 'done') return;
    try {
        if (wcEach != null) wcEach();
        if (wcWait > 0) { wcWait--; return; }
        if (wcMc.screen == null || wcMc.player.containerMenu === wcMc.player.inventoryMenu) { wcFaults.push('{the window closed in ' + (wcNow ? wcNow.name : 'the beginning') + '}'); wcPhase = 'done'; return; }
        if (wcPhase === 'next') {
            if (!wcQueue.length) { wcPhase = 'done'; return; }
            wcNow = wcQueue.shift(); wcCases++; wcAsked = 0; wcTries = 0;
            var r = wcReset(wcNow);
            if (r !== 'ok') wcFaults.push('{' + wcNow.name + ' not set up: ' + r + '}');
            wcWait = 8; wcPhase = 'base';
        } else if (wcPhase === 'base') {
            wcBase = wcHave(); wcPhase = 'act'; wcTries = 0;
        } else if (wcPhase === 'act') {
            if (wcAsked >= wcNow.acts.length) { wcPhase = 'next'; return; }
            var act = wcNow.acts[wcAsked];
            if (!wcHover(act) && wcTries++ < 60) return;
            if (wcTries >= 60) wcWrong(act, 'the pointer never reached the slot');
            if (wcT('net.minecraft.Util').getMillis() - wcLast < 320) return; // or it would be a double click
            wcLast = wcT('net.minecraft.Util').getMillis();
            act.run();
            wcSteps++; wcWait = act.pause || 5; wcTries = 0; wcPhase = 'look';
        } else if (wcPhase === 'look') {
            var did = wcNow.acts[wcAsked], should = wcPlus(wcBase, did.delta);
            var got = wcHave(), client = wcHaveClient(), ss = wcServer(function(p) { return wcSlots(p); }), cs = wcSlots(wcMc.player), want = [];
            for (var k in (did.want || {})) {
                var has = wcServer(function(p) { return wcText(k === 'cur' ? p.containerMenu.getCarried() : p.containerMenu.slots.get(wcAt(k)).getItem()); });
                if (has !== did.want[k]) want.push(k + ' is ' + (has || 'empty') + ' not ' + (did.want[k] || 'empty'));
            }
            // packets and entities need a moment, more of it on a slow computer
            if ((got !== should || client !== got || cs !== ss || want.length) && wcTries++ < 30) return;
            if (got !== should) wcWrong(did, 'ITEMS ' + should + ' became ' + got);
            if (client !== got) wcWrong(did, 'client counts ' + client + ', server ' + got);
            if (cs !== ss) wcWrong(did, 'client shows ' + cs + ', server ' + ss);
            if (want.length) wcWrong(did, want.join(', '));
            if (ss.indexOf('stone*') >= 0 && /[:,\[ ]stone\*/.test(ss)) wcWorked = true;
            wcBase = got; wcAsked++; wcTries = 0; wcPhase = 'act';
        }
    } catch (e) {
        wcFaults.push('{' + (wcNow ? wcNow.name : '') + ' ' + wcPhase + ' threw ' + e + '}');
        wcPhase = 'done';
    }
}
function wcStart(cases) {
    if (typeof wcListening === 'undefined') {
        wcListening = true;
        wcT('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(wcT('net.neoforged.neoforge.client.event.ClientTickEvent$Post').class, function(e) { wcTick(); });
    }
    wcBag = wcServer(function(p) { return p.getInventory().getItem(8).isEmpty() ? 'no' : 'yes'; }) === 'yes'; // what opened the window lies there and stays
    wcQueue = cases; wcFaults = []; wcSteps = 0; wcCases = 0; wcPhase = 'next'; wcWait = 5;
    return 'STARTED ' + cases.length + ' ' + wcMc.player.containerMenu.legacy().getClass().getSimpleName() + ' own ' + wcPlaces(wcMc.player.containerMenu).own.length;
}
function wcReport() { return (wcPhase === 'done' ? 'DONE' : 'RUNNING') + ' cases ' + wcCases + ' clicks ' + wcSteps + ' wrong ' + wcFaults.length + ' ' + wcFaults.join(' ').substring(0, 6000); }

// ---- closing, leaving, coming back
function wcFill(put) { return wcReset({put: put}) + ' ' + wcHave(); }
function wcClose() { wcMc.screen.onClose(); return 'closed'; }
// what the player and the ground hold, without the window; the window's share is the rest
function wcOutside() { return wcServer(function(p) { return p.containerMenu === p.inventoryMenu ? 'SHUT ' + wcCount(p, p.serverLevel().getAllEntities()) : 'OPEN'; }); }
function wcTotal() { return wcServer(function(p) { return p.containerMenu === p.inventoryMenu ? 'SHUT' : 'TOTAL ' + wcCount(p, p.serverLevel().getAllEntities()); }) + ' client ' + (wcMc.player.containerMenu === wcMc.player.inventoryMenu ? 'SHUT' : wcHaveClient()); }
function wcGive(re) { return wcServer(function(p) { var f = null; wcR.keySet().forEach(function(k) { if (f == null && re.test(String(k).replace(/_/g, ''))) f = k; }); if (f == null) return 'no item'; p.getInventory().setItem(8, new wcIS(wcR.get(f))); return 'HAND ' + f; }); }
function wcPlace(block, meta, then) {
    return wcServer(function(p) {
        var w = wcT('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(p.serverLevel());
        w.setBlock(0, 149, 2, block, meta, 3);
        var t = wcT('org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge').viewOf(p.serverLevel().getBlockEntity(new (wcT('net.minecraft.core.BlockPos'))(0, 149, 2)));
        return 'PLACED ' + (t == null ? 'none' : t.getClass().getSimpleName() + (then ? ' ' + then(t) : ''));
    });
}
'loaded'
