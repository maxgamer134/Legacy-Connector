// RedLogic's wires set down in two ways: by a player's click with their item, and by setBlock without a kind. Each block with its place and kind, before and after reopening.
var W = {};
W.BP = Java.type("net.minecraft.core.BlockPos");
W.BR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
W.LS = Java.type("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
W.LW = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World");
W.Files = Java.type("java.nio.file.Files");
W.file = mc.gameDirectory.toPath().resolve("redlogic-wires-before.json");
W.on = function (f) {
    var o = "not run";
    server.executeBlocking(function () { try { o = String(f(server.getPlayerList().getPlayers().get(0), server.overworld())); } catch (e) { o = "failed " + e; } });
    return o;
};
W.field = function (o, name) {
    for (var c = o.getClass(); c != null; c = c.getSuperclass()) {
        try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (e) { /* the superclass has it */ }
    }
    return "no " + name;
};
W.list = function () {
    var o = [];
    W.BR.BLOCK.forEach(function (b) { var n = String(W.BR.BLOCK.getKey(b)); if (!/^(minecraft|neoforge|legacyconnector|c):/.test(n)) o.push([n, b]); });
    o.sort(function (a, b) { return a[0] < b[0] ? -1 : 1; });
    return o;
};
W.at = function (i, z) { return new W.BP((i % 20) * 2, 150, z + Math.floor(i / 20) * 2); };
W.kinds = function () {
    var v = Java.type("mods.immibis.redlogic.wires.EnumWireType").VALUES, o = [];
    for (var i = 0; i < v.length; i++) o.push([String(v[i].name()), v[i].ordinal()]);
    for (i = 0; i < v.length; i++) if (v[i].hasJacketedForm()) o.push([v[i].name() + " jacketed", v[i].ordinal() | 16384]);
    return o;
};
W.one = function (l, at) {
    var name = String(W.BR.BLOCK.getKey(l.getBlockState(at).getBlock()));
    if (l.getBlockState(at).isAir()) return "air";
    if (l.getBlockEntity(at) == null) return name + " without data";
    var w = W.LW.mcc$wrap(l), te = w.getTileEntity(at.getX(), at.getY(), at.getZ());
    var s = name + " meta " + w.getBlockMetadata(at.getX(), at.getY(), at.getZ()) + " " + (te == null ? "no tile" : te.getClass().getName());
    if (te != null && /redlogic\.wires\./.test(te.getClass().getName())) s += " kind " + te.getType() + " sides " + W.field(te, "wireMask") + " jacketed " + W.field(te, "haveJacketed");
    return s;
};
W.saved = function (l, at) { var be = l.getBlockEntity(at); return be == null ? "nothing" : String(be.saveWithFullMetadata(l.registryAccess())).substring(0, 400); };
W.without = function () { return W.on(function (p, l) { var a = W.list(); for (var i = 0; i < a.length; i++) l.setBlock(W.at(i, 0), a[i][1].defaultBlockState(), 2); return "without " + a.length; }); };
W.clicked = function () {
    return W.on(function (p, l) {
        var k = W.kinds(), item = Java.type("mods.immibis.redlogic.RedLogicMod").wire, hand = Java.type("net.minecraft.world.InteractionHand").MAIN_HAND, n = 0;
        for (var i = 0; i < k.length; i++) {
            var at = W.at(i, 20), stack = W.LS.mcc$toModern(new W.LS(item, 1, k[i][1]));
            p.setItemInHand(hand, stack);
            var hit = new (Java.type("net.minecraft.world.phys.BlockHitResult"))(Java.type("net.minecraft.world.phys.Vec3").atCenterOf(at.below()).add(0, 0.5, 0), Java.type("net.minecraft.core.Direction").UP, at.below(), false);
            var r = p.gameMode.useItemOn(p, l, stack, hand, hit);
            log.info("WIRES clicked " + k[i][0] + " " + k[i][1] + " at " + at.toShortString() + ": " + r);
            if (!l.getBlockState(at).isAir()) n++;
        }
        p.setItemInHand(hand, Java.type("net.minecraft.world.item.ItemStack").EMPTY);
        return "clicked " + n + " of " + k.length;
    });
};
W.read = function (l) {
    var o = { item: [], none: [] }, a = W.list(), k = W.kinds();
    for (var i = 0; i < k.length; i++) o.item.push([k[i][0], W.at(i, 20).toShortString(), W.one(l, W.at(i, 20))]);
    for (i = 0; i < a.length; i++) o.none.push([a[i][0], W.at(i, 0).toShortString(), W.one(l, W.at(i, 0))]);
    return o;
};
W.count = function (row) { var n = 0; for (var i = 0; i < row.length; i++) if (row[i][2] != "air") n++; return n + " of " + row.length; };
W.before = function () {
    return W.on(function (p, l) {
        var o = W.read(l), a = W.list(), k = W.kinds();
        ["item", "none"].forEach(function (r) { o[r].forEach(function (x) { log.info("WIRES before " + r + " " + x.join(" | ")); }); });
        for (var i = 0; i < a.length; i++) if (/redlogic\.wires\./.test(o.none[i][2])) log.info("WIRES saved none " + o.none[i][1] + " " + W.saved(l, W.at(i, 0)));
        for (i = 0; i < k.length; i++) log.info("WIRES saved item " + o.item[i][1] + " " + W.saved(l, W.at(i, 20)));
        W.Files.writeString(W.file, JSON.stringify(o));
        return "before: with item " + W.count(o.item) + ", without " + W.count(o.none);
    });
};
W.after = function () {
    return W.on(function (p, l) {
        var was = JSON.parse(String(W.Files.readString(W.file))), now = W.read(l), say = [];
        ["item", "none"].forEach(function (r) {
            var gone = [], other = [];
            for (var i = 0; i < was[r].length; i++) {
                log.info("WIRES after " + r + " " + now[r][i].join(" | "));
                if (was[r][i][2] == now[r][i][2]) continue;
                (now[r][i][2] == "air" ? gone : other).push(was[r][i][1] + " was " + was[r][i][2] + " is " + now[r][i][2]);
            }
            gone.concat(other).forEach(function (x) { log.info("WIRES differs " + r + " " + x); });
            say.push((r == "item" ? "with item" : "without") + " " + W.count(now[r]) + " gone " + gone.length + " other " + other.length);
        });
        return "after: " + say.join(", ");
    });
};
// the pictures of every wire kind in the block atlas: the mod cuts most of them out of one sheet
W.sprites = function () {
    var o = "not run";
    mc.executeBlocking(function () {
        try {
            var v = Java.type("mods.immibis.redlogic.wires.EnumWireType").VALUES, f = v[0].getClass().getFields(), all = 0, missing = [];
            var atlas = mc.getModelManager().getAtlas(Java.type("net.minecraft.client.renderer.texture.TextureAtlas").LOCATION_BLOCKS);
            for (var i = 0; i < v.length; i++) for (var j = 0; j < f.length; j++) {
                if (!/^texture_/.test(f[j].getName())) continue;
                var icon = f[j].get(v[i]);
                if (icon == null) continue;
                all++;
                if (/missingno/.test(String(atlas.getSprite(Java.type("net.minecraft.resources.ResourceLocation").parse(icon.mcc$modernName())).contents().name()))) missing.push(v[i].name() + " " + f[j].getName() + " " + icon.mcc$modernName());
            }
            log.info("WIRES missing pictures " + missing.slice(0, 12).join(", "));
            o = "sprites " + all + " missing " + missing.length;
        } catch (e) { o = "failed " + e; }
    });
    return o;
};
W.ready = "ready";
