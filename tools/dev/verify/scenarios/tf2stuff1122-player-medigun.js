// Helpers of the scenario tf2stuff1122-player-medigun (TF2 Stuff Reloaded 1.12.2, #178). Needs real1122.js.
var TFM = (function () {
    var E = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122"), S = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
    var TF2 = R.type("rafradek.TF2weapons.TF2weapons"), Item = R.type("rafradek.TF2weapons.item.ItemFromData"), Util = R.type("rafradek.TF2weapons.util.TF2Util");
    var heard = new (Java.type("java.util.concurrent.CopyOnWriteArrayList"))(), played = null;
    var self = {};
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.bus.api.EventPriority").LOWEST, false,
        Java.type("net.neoforged.neoforge.client.event.sound.PlaySoundEvent").class, new (Java.extend(Java.type("java.util.function.Consumer"), {
            accept: function (e) {
                var s = e.getSound();
                if (s == null || String(s.getLocation()).indexOf("medigun") < 0) return;
                heard.add(String(s.getLocation()));
                if (String(s.getLocation()).indexOf("weapon.heal.medigun") >= 0) played = s;
            }
        }))());
    self.give = function (name) {
        return R.onServer(function (p) { p.getInventory().setItem(0, S.toModern(Item.getNewStack(name))); return "gave " + name; });
    };
    /** The colour the mod asks for its particles and beams of the player: 0xRRGGBB of the player's team, asked on the client. */
    self.colour = function () { return R.client(function () { return "TEAMCOLOUR " + Util.getTeamColor(E.wrap(mc.player)); }); };
    /** Pixels of the middle of the picture within 8 of a colour. */
    self.pixels = function (r, g, b) {
        return R.client(function () {
            var im = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget()), n = 0;
            for (var j = Math.floor(im.getHeight() * 0.2); j < im.getHeight() * 0.8; j++) for (var i = Math.floor(im.getWidth() * 0.2); i < im.getWidth() * 0.8; i++) {
                var c = im.getPixelRGBA(i, j);
                if (Math.abs((c & 255) - r) <= 8 && Math.abs(((c >> 8) & 255) - g) <= 8 && Math.abs(((c >> 16) & 255) - b) <= 8) n++;
            }
            im.close();
            return n;
        });
    };
    function target(player) { return player == null ? -9 : E.wrap(player).getCapability(TF2.WEAPONS_CAP, null).getHealTarget(); }
    self.targets = function () {
        var c = R.client(function () { return target(mc.player); }), s = R.onServer(function (p) { return target(p); });
        return "TARGETS server " + (s > 0) + " client " + (c > 0) + " same " + (s == c) + " (" + s + "/" + c + ")";
    };
    self.sounds = function () {
        return "SOUNDS heal " + (played != null) + " active " + (played != null && mc.getSoundManager().isActive(played))
            + " all " + Java.type("java.lang.String").join(" ", heard);
    };
    self.forget = function () { heard.clear(); played = null; return "forgot"; };
    return self;
})();
