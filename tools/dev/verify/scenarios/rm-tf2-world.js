// TF2 Stuff's mobs, blocks, screens, teams and food (scenario rm-tf2-world). Lines: TFM ...
var TFM = (function () {
    var BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), RL = Java.type("net.minecraft.resources.ResourceLocation");
    var AABB = Java.type("net.minecraft.world.phys.AABB"), Living = Java.type("net.minecraft.world.entity.LivingEntity");
    var self = {};
    function say(s) { log.info("TFM " + s); return "TFM " + s; }
    self.say = say;
    function run(c) { server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c); }
    self.run = run;
    function ns(reg) { var it = reg.keySet().iterator(), a = []; while (it.hasNext()) { var k = String(it.next()); if (k.indexOf("rafradek") == 0) a.push(k); } return a.sort(); }
    self.ids = function () {
        say("ENTITIES " + ns(BIR.ENTITY_TYPE).join(" ").replace(/rafradek_tf2_weapons:/g, ""));
        say("BLOCKS " + ns(BIR.BLOCK).join(" ").replace(/rafradek_tf2_weapons:/g, ""));
        var it = ns(BIR.ITEM).map(function (k) { return k.split(":")[1] + "=" + new (Java.type("net.minecraft.world.item.ItemStack"))(BIR.ITEM.get(RL.parse(k))).getHoverName().getString(); });
        for (var i = 0; i < it.length; i += 6) say("ITEMS " + it.slice(i, i + 6).join("; "));
        return "ids";
    };
    self.clear = function () { run("kill @e[type=!minecraft:player]"); run("kill @e[type=minecraft:item]"); return "cleared"; };
    self.list = function () { return server.overworld().getEntitiesOfClass(Living.class, new AABB(-40, 140, -40, 40, 170, 60)); };
    self.describe = function (label) {
        var l = self.list(), n = 0;
        for (var i = 0; i < l.size(); i++) {
            var e = l.get(i); if (String(e.getType().getDescriptionId()).indexOf("player") >= 0) continue;
            var t = e.getTeam();
            say(label + " " + String(e.getType().getDescriptionId()).replace("entity.rafradek_tf2_weapons.", "") + " name=" + e.getName().getString() + " hp=" + Math.round(e.getHealth()) + "/" + Math.round(e.getMaxHealth())
                + " team=" + (t == null ? "-" : t.getName()) + " pos=" + e.getBlockX() + "," + e.getBlockY() + "," + e.getBlockZ() + " hand=" + e.getMainHandItem().getHoverName().getString()); n++;
        }
        return say(label + " count " + n);
    };
    self.spawns = function () {
        var pos = new (Java.type("net.minecraft.core.BlockPos"))(0, 70, 0), b = server.overworld().getBiome(pos);
        var cats = Java.type("net.minecraft.world.entity.MobCategory").values(), out = [];
        var reg = server.registryAccess().registryOrThrow(Java.type("net.minecraft.core.registries.Registries").BIOME);
        var pl = reg.get(RL.parse("minecraft:plains"));
        for (var i = 0; i < cats.length; i++) {
            var w = pl.getMobSettings().getMobs(cats[i]).unwrap();
            for (var j = 0; j < w.size(); j++) { var s = w.get(j), id = String(BIR.ENTITY_TYPE.getKey(s.type)); if (id.indexOf("rafradek") == 0) out.push(cats[i] + ":" + id.split(":")[1] + " w" + s.getWeight().asInt() + " " + s.minCount + "-" + s.maxCount); }
        }
        return say("SPAWNS plains " + out.join("; "));
    };
    /** Right click on a block or the nearest mob of a type, as the player does; answers the screen's menu. */
    self.useBlock = function (x, y, z) {
        var r = null;
        server.executeBlocking(function () {
            var p = server.getPlayerList().getPlayers().get(0), pos = new (Java.type("net.minecraft.core.BlockPos"))(x, y, z), V = Java.type("net.minecraft.world.phys.Vec3");
            p.closeContainer();
            var hit = new (Java.type("net.minecraft.world.phys.BlockHitResult"))(V.atCenterOf(pos).add(0, 0, -0.5), Java.type("net.minecraft.core.Direction").NORTH, pos, false);
            r = String(p.gameMode.useItemOn(p, server.overworld(), p.getMainHandItem(), Java.type("net.minecraft.world.InteractionHand").MAIN_HAND, hit)) + " menu=" + p.containerMenu.getClass().getSimpleName();
        });
        return r;
    };
    self.useMob = function () {
        var r = "no mob";
        server.executeBlocking(function () {
            var p = server.getPlayerList().getPlayers().get(0), l = self.list();
            p.closeContainer();
            for (var i = 0; i < l.size(); i++) if (!(l.get(i) === p)) { r = String(p.interactOn(l.get(i), Java.type("net.minecraft.world.InteractionHand").MAIN_HAND)) + " menu=" + p.containerMenu.getClass().getSimpleName(); break; }
        });
        return r;
    };
    self.screen = function () { return say("SCREEN " + (mc.screen == null ? "none" : (mc.screen.legacy ? mc.screen.legacy().getClass().getName() : mc.screen.getClass().getName()))); };
    self.me = function (label) {
        var r = null;
        server.executeBlocking(function () { var p = server.getPlayerList().getPlayers().get(0); r = say(label + " hp=" + p.getHealth() + " food=" + p.getFoodData().getFoodLevel() + " hand=" + p.getMainHandItem().getCount() + "x" + p.getMainHandItem().getHoverName().getString() + " team=" + (p.getTeam() == null ? "-" : p.getTeam().getName())); });
        return r;
    };
    return self;
})();
