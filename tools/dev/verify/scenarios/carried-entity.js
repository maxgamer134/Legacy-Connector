// An old mod's mob that its mod sends into another world by transferEntityToWorld (Aether: what is ridden below the land falls into the overworld), and the
// first animals of new chunks. Loaded by the aether*-carried scenarios after each start.
var ceT = Java.type, ceMc = ceT('net.minecraft.client.Minecraft').getInstance(), ceReg = ceT('net.minecraft.core.registries.BuiltInRegistries').ENTITY_TYPE;
function ceOn(f) {
    var out = 'not run', s = ceMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s, s.getPlayerList().getPlayers().get(0))); } catch (e) { out = 'error ' + e; } });
    return out;
}
function ceAether(s) { var it = s.getAllLevels().iterator(), l; while (it.hasNext()) { l = it.next(); if (String(l.dimension().location()).indexOf('aether') >= 0) return l; } throw 'no Aether'; }
function ceMake(l, tag, x, y, z) {
    var it = ceReg.keySet().iterator(), k, id = null;
    while (it.hasNext()) { k = it.next(); if (String(k).indexOf('aether') >= 0 && String(k.getPath()).indexOf('sheepuff') >= 0) id = k; }
    if (id == null) throw 'no sheepuff';
    var e = ceReg.get(id).create(l);
    e.setNoAi(true); e.setPersistenceRequired(); e.setInvulnerable(true); e.addTag(tag);
    e.setCustomName(ceT('net.minecraft.network.chat.Component').literal(tag)); e.setHealth(3.0);
    e.moveTo(x, y, z, 0.0, 0.0);
    if (!l.addFreshEntity(e)) throw 'not added';
    return e;
}
function ceForced() { return ceOn(function(s) { var a = ceAether(s); a.setChunkForced(0, 0, true); s.overworld().setChunkForced(0, 0, true); return 'forced'; }); }
function ceIn() { return ceOn(function(s, p) { p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(ceAether(s), 4.5, 250.0, 4.5, 0.0, 30.0); return 'in ' + (p.serverLevel() == ceAether(s)); }); }
// one that another mob rides, one that the player rides
function ceRideMob() {
    return ceOn(function(s) {
        var a = ceAether(s), e = ceMake(a, 'lcalone', 8.5, -1.0, 8.5), r = ceT('net.minecraft.world.entity.EntityType').CHICKEN.create(a);
        r.moveTo(8.5, -1.0, 8.5, 0.0, 0.0); a.addFreshEntity(r);
        return 'ridden ' + r.startRiding(e, true);
    });
}
function ceRideSelf() {
    return ceOn(function(s, p) {
        var a = ceAether(s);
        p.teleportTo(a, 4.5, -1.0, 4.5, 0.0, 0.0);
        return 'ridden ' + p.startRiding(ceMake(a, 'lcmount', 4.5, -1.0, 4.5), true);
    });
}
// how many there are of it in every world, with what is to stay
function ceCount(tag) {
    return ceOn(function(s) {
        var out = [], it = s.getAllLevels().iterator();
        while (it.hasNext()) {
            var l = it.next(), n = 0, what = '';
            l.getAllEntities().forEach(function(e) { if (e.getTags().contains(tag)) { n++; what += ' ' + e.getCustomName().getString() + ' health=' + e.getHealth() + ' alive=' + e.isAlive(); } });
            if (n > 0) out.push((l == ceAether(s) ? 'aether' : l.dimension().location().getPath()) + '=' + n + what);
        }
        return tag + ' ' + (out.length ? out.join(', ') : 'nowhere');
    });
}
function ceRider() { return ceOn(function(s, p) { var v = p.getVehicle(); return 'player in ' + p.serverLevel().dimension().location().getPath() + ' rides ' + (v == null ? 'nothing' : v.getTags().contains('lcmount')); }); }
// who stands in chunks that were made just now, by kind; and how many of them in a block
function ceNewChunks(cx, cz, n) {
    return ceOn(function(s) {
        var a = ceAether(s), by = {}, all = 0, stuck = 0, x, z;
        for (x = 0; x < n; x++) for (z = 0; z < n; z++) a.getChunk(cx + x, cz + z);
        a.getEntities().getAll().forEach(function(e) {
            var c = e.chunkPosition();
            if (!(e instanceof ceT('net.minecraft.world.entity.Mob')) || c.x < cx || c.x >= cx + n || c.z < cz || c.z >= cz + n) return;
            var k = String(ceReg.getKey(e.getType())); by[k] = (by[k] || 0) + 1; all++; if (e.isInWall()) stuck++;
        });
        return 'animals ' + all + ' stuck ' + stuck + ' ' + JSON.stringify(by);
    });
}
// The same over several areas, beside the land that was made there: a group is tried in every tenth chunk again and again (0.1 / 0.9 a chunk) at one of the
// 16 x 16 columns from +8 on, and stands only on land. 'animals' is what came, 'about' what that chance and that land give, at three to a group.
var ceSums = {areas: 0, animals: 0, land: 0, by: {}};
function ceLand(cx, cz, n) {
    var said = ceNewChunks(cx, cz, n), m = /^animals (\d+) stuck \d+ (.*)$/.exec(said);
    if (!m) return said;
    return ceOn(function(s) {
        var a = ceAether(s), type = ceT('net.minecraft.world.level.levelgen.Heightmap$Types').MOTION_BLOCKING_NO_LEAVES, land = 0, by = JSON.parse(m[2]), x, z, k;
        for (x = 0; x < n * 16; x += 2) for (z = 0; z < n * 16; z += 2) if (a.getHeight(type, cx * 16 + x, cz * 16 + z) > a.getMinBuildHeight()) land++;
        ceSums.areas++; ceSums.animals += Number(m[1]); ceSums.land += land / 64;
        for (k in by) ceSums.by[k] = (ceSums.by[k] || 0) + by[k];
        return said + ' land ' + (land / 64).toFixed(1) + ' of ' + n * n + ' chunks';
    });
}
function ceLandSum() {
    return 'areas ' + ceSums.areas + ' animals ' + ceSums.animals + ' about ' + (ceSums.land / 9 * 3).toFixed(1) + ' land ' + ceSums.land.toFixed(1) + ' ' + JSON.stringify(ceSums.by);
}
// the rider of 1.7.10 stays behind when the mount goes (at 0) and follows when he has fallen below -12, as the mod's player does it
function ceFall() { return ceOn(function(s, p) { p.getAbilities().flying = false; p.onUpdateAbilities(); return 'falls from ' + Math.round(p.getY()) + ' in ' + p.serverLevel().dimension().location().getPath(); }); }
// what both sides think of the player who is to fall
function ceWhere() {
    function side(p) {
        var v = p.getVehicle(), m = p.getDeltaMovement(), b = p.getAbilities();
        return p.level().dimension().location().getPath() + ' y ' + p.getY().toFixed(2) + ' moves ' + m.y.toFixed(3) + ' flying ' + b.flying + ' mayfly ' + b.mayfly + ' ground ' + p.onGround() + ' gravity ' + !p.isNoGravity() + ' noPhysics ' + p.noPhysics
            + ' rides ' + (v == null ? 'nothing' : ceReg.getKey(v.getType()) + (v.isRemoved() ? ' (removed)' : ''));
    }
    return 'client ' + side(ceMc.player) + ' | server ' + ceOn(function(s, p) { return side(p); });
}
// the same fall without a mount, in survival if told
function ceDrop(survival) {
    return ceOn(function(s, p) {
        p.stopRiding();
        p.setGameMode(ceT('net.minecraft.world.level.GameType')[survival ? 'SURVIVAL' : 'CREATIVE']);
        p.teleportTo(ceAether(s), 4.5, -1.0, 4.5, 0.0, 0.0);
        p.getAbilities().flying = false; p.onUpdateAbilities();
        return 'dropped';
    });
}
function ceSave() { return ceOn(function(s) { s.saveEverything(false, true, false); return 'saved'; }); }
'carried entity helpers'
