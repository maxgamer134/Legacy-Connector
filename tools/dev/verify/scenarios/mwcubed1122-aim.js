// Steps of the scenario mwcubed1122-aim: what the mod says of its aiming, and where the dark gun stands on the picture before a white wall.
var AIM = (function () {
    var J = Java.type, L = J("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").class.getClassLoader(), SHOT = J("net.minecraft.client.Screenshot"), kept = {};
    function C(n) { return J("java.lang.Class").forName(n, true, L); }
    function held() { var f = C("com.paneedah.mwc.MWC").getField("modContext"), c = f.get(null); return c.getClass().getMethod("getMainHeldWeapon").invoke(c); }
    function look() {
        var im = SHOT.takeScreenshot(mc.getMainRenderTarget()), w = im.getWidth(), h = im.getHeight(), top = -1, at = 0, n = 0, left = 0, right = 0, mid = 0;
        // the hotbar and the mod's own numbers lie below and at the right edge
        for (var y = Math.floor(h * 0.05); y < h * 0.85; y++) {
            var c = 0, sum = 0;
            for (var x = 0; x < w * 0.88; x++) { var p = im.getPixelRGBA(x, y); if ((p & 255) < 90 && (p >> 8 & 255) < 90 && (p >> 16 & 255) < 90) { c++; sum += x; n++; if (x < w / 2) left++; else right++; } }
            if (top < 0 && c > 3) { top = y; at = sum / c; }
        }
        im.close();
        return { top: 100 * top / h, at: 100 * at / w, n: n, left: 100 * left / Math.max(1, n) };
    }
    function say(p) { return "highest " + p.at.toFixed(1) + "," + p.top.toFixed(1) + " % dark " + p.n + " left of the middle " + p.left.toFixed(0) + " %"; }
    return {
        state: function () { var w = held(), m = w.getClass().getDeclaredMethod("getAimChangeProgress"); m.setAccessible(true); return "AIM aimed=" + w.isAimed() + " progress=" + Number(m.invoke(w)).toFixed(2) + " state=" + w.getState() + " hold=" + C("com.paneedah.weaponlib.config.ModernConfigManager").getField("holdToAim").get(null); },
        place: function (name) { kept[name] = look(); return name + " " + say(kept[name]); },
        moved: function (a, b) { var p = kept[a], q = kept[b], d = Math.abs(p.at - q.at) + Math.abs(p.top - q.top) + Math.abs(p.left - q.left); return (d > 6 ? "MOVED " : "SAME PLACE ") + d.toFixed(1); },
        middle: function (a) { return (Math.abs(kept[a].at - 50) < 3 ? "MIDDLE " : "BESIDE THE MIDDLE ") + kept[a].at.toFixed(1); }
    };
})();
