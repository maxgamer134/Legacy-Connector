// Ice and Fire: what the three dragons and the stone statues are, on the server and on the client (`load` from a scenario). DG.state() only reads.
var DG = (function () {
    var T = Java.type, BR = T("net.minecraft.core.registries.BuiltInRegistries"), SUP = T("java.util.function.Supplier");
    var KINDS = ["fire_dragon", "ice_dragon", "lightning_dragon"];
    function on(side, f) { return side.submit(new SUP({get: function () { try { return f(); } catch (e) { return "ERR " + e; } }})).get(); }
    function level() { return server.getPlayerList().getPlayers().get(0).serverLevel(); }
    /** The mod's entities of a kind, in the order of their x. */
    function all(kind) {
        var o = [], it = level().getAllEntities().iterator();
        while (it.hasNext()) { var e = it.next(); if (String(BR.ENTITY_TYPE.getKey(e.getType())) === "iceandfire:" + kind) o.push(e); }
        o.sort(function (a, b) { return a.getX() - b.getX(); });
        return o;
    }
    function f3(v) { return Number(v).toFixed(3); }
    function size(e) {
        if (e === null) return "none";
        var b = e.getBoundingBox(), s = f3(e.getBbWidth()) + "x" + f3(e.getBbHeight()), box = f3(b.getXsize()) + "x" + f3(b.getYsize());
        return s === box ? s : s + " BUT BOX " + box;
    }
    function both(e) { var id = e.getId(), c = on(mc, function () { return size(mc.level.getEntity(id)); }); return "server " + size(e) + " client " + c; }
    /** One kind of dragon: age in days, stage, looks, hit box on both sides. */
    function dragon(kind) {
        var l = on(server, function () { return all(kind); });
        if (typeof l === "string" || l.length !== 1) return kind + " " + (typeof l === "string" ? l : l.length + " of them");
        var e = l[0];
        return kind + " age " + e.getAgeInDays() + " stage " + e.getDragonStage() + " variant " + e.getVariant() + (e.isMale() ? " male " : " female ") + both(e);
    }
    function statues() {
        var l = on(server, function () { return all("stone_statue"); });
        if (typeof l === "string") return l;
        return "statues " + l.length + " " + l.map(function (e) { return e.getTrappedEntityTypeString() + " " + both(e); }).join(" ; ");
    }
    function grow(days) {
        return on(server, function () { var n = 0; KINDS.forEach(function (k) { all(k).forEach(function (e) { e.growDragon(days); n++; }); }); return "grown " + n; });
    }
    /** What the gorgon's look does: the mod makes the statue of an entity. */
    function petrify(kind, x, y, z) {
        return on(server, function () {
            var l = level(), from = kind === "cow" ? T("net.minecraft.world.entity.EntityType").COW.create(l) : all(kind)[0];
            var s = T("com.github.alexthe666.iceandfire.entity.EntityStoneStatue").buildStatueEntity(from);
            s.moveTo(x, y, z, 180, 0); s.yBodyRot = 180;
            return "statue " + l.addFreshEntity(s);
        });
    }
    function boxes() { return on(mc, function () { mc.getEntityRenderDispatcher().setRenderHitBoxes(true); return "hit boxes drawn"; }); }
    return {dragon: dragon, statues: statues, grow: grow, petrify: petrify, boxes: boxes};
})();
