// Shared steps of the scenarios real1122-*: a mod's screen as the player uses it (slots, buttons, points), and what client and server hold afterwards.
// Loaded with: js load(String(mc.gameDirectory.toPath().resolve("../../tools/dev/verify/scenarios/real1122.js")...
var R = (function () {
    var BP = Java.type("net.minecraft.core.BlockPos"), BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var Sup = Java.type("java.util.function.Supplier"), Platform = Java.type("org.kylebeep.legacyconnector.v1_12_2.Platform1122");

    function client(f) {
        var r = "not run";
        mc.executeBlocking(function () { try { r = f(); } catch (e) { r = "error " + e; } });
        return r;
    }
    function onServer(f) {
        return server.submit(new Sup({ get: function () { try { return f(server.getPlayerList().getPlayers().get(0)); } catch (e) { return "error " + e; } } })).get();
    }
    function field(o, name) {
        for (var c = o.getClass(); c != null; c = c.getSuperclass()) {
            try { var f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (e) { /* the superclass has it */ }
        }
        throw "no field " + name + " in " + o.getClass().getName();
    }
    /** A class of a mod or of the 1.12.2 shim, by its name in the running game. */
    function type(name) { return Java.type("java.lang.Class").forName(name, true, Platform.class.getClassLoader()).static; }
    function gui() { return mc.screen && mc.screen.legacy ? mc.screen.legacy() : null; }
    function open() { var g = gui(); return "OPEN " + (g ? g.getClass().getName() : mc.screen ? mc.screen.getClass().getName() : "none") + (mc.screen ? " " + mc.screen.width + "x" + mc.screen.height : ""); }
    function press(x, y, button) {
        var s = mc.screen;
        s.mouseMoved(x, y);
        s.mouseClicked(x, y, button || 0);
        if (mc.screen === s) s.mouseReleased(x, y, button || 0);
        return "pressed " + x + " " + y;
    }
    /** Presses (true) or lets go (false) the key of a binding found by part of its name; unlike the verbs sneak, holdkey and button it stays down over the next steps. */
    function hold(name, down) {
        return client(function () {
            var Keys = Java.type("net.minecraft.client.KeyMapping"), all = mc.options.keyMappings;
            for (var i = 0; i < all.length; i++) {
                var k = all[i], key = k.getKey();
                if (String(k.getName()).indexOf(name) < 0) continue;
                if (String(key.getType()) === "KEYSYM") mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key.getValue(), 0, down ? 1 : 0, 0);
                else { if (down) Keys.click(key); k.setDown(down); }
                return "held " + k.getName() + " " + down;
            }
            return "no key " + name;
        });
    }
    function id(st) { return String(BIR.ITEM.getKey(st.getItem())); }
    function slots() { return mc.player.containerMenu.slots; }
    /** The number of the first slot the test holds for (slot, index), or -1. */
    function slot(test) { for (var i = 0; i < slots().size(); i++) if (test(slots().get(i), i)) return i; return -1; }
    /** Clicks slot n of the open container through the screen, as the mouse does. */
    function pressSlot(n, button) {
        var s = mc.screen, at = slots().get(n);
        return press(s.getGuiLeft() + at.x + 8, s.getGuiTop() + at.y + 8, button);
    }
    /** What a block of the server is, with the class of its legacy block entity. */
    function block(x, y, z) {
        return onServer(function (p) {
            var l = p.serverLevel(), b = new BP(x | 0, y | 0, z | 0), be = l.getBlockEntity(b);
            return String(l.getBlockState(b)) + " " + (be && be.legacy ? be.legacy().getClass().getSimpleName() : be ? "own" : "none");
        });
    }
    function tile(level, x, y, z) { return level.getBlockEntity(new BP(x | 0, y | 0, z | 0)).legacy(); }
    /** Colours of a rectangle of the window given in screen units: how many different ones, the share of dark pixels and the commonest. */
    function colours(x, y, w, h) {
        return client(function () {
            var im = Java.type("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget()), s = mc.getWindow().getGuiScale(), all = {}, n = 0, dark = 0;
            for (var j = Math.floor(y * s); j < (y + h) * s && j < im.getHeight(); j++) for (var i = Math.floor(x * s); i < (x + w) * s && i < im.getWidth(); i++) {
                var c = im.getPixelRGBA(i, j), k = (c & 255) + "," + ((c >> 8) & 255) + "," + ((c >> 16) & 255);
                all[k] = (all[k] || 0) + 1; n++;
                if ((c & 255) + ((c >> 8) & 255) + ((c >> 16) & 255) < 60) dark++;
            }
            im.close();
            var keys = Object.keys(all).sort(function (a, b) { return all[b] - all[a]; });
            return "COLOURS " + keys.length + " dark " + (dark / n).toFixed(2) + " most " + keys[0];
        });
    }
    function camera(name) { mc.options.setCameraType(Java.type("net.minecraft.client.CameraType")[name]); return name; }
    return { hold: hold, client: client, onServer: onServer, field: field, type: type, gui: gui, open: open, press: press, id: id, slots: slots, slot: slot, pressSlot: pressSlot, block: block, tile: tile, colours: colours, camera: camera, BP: BP };
})();
