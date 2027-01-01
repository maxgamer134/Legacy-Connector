// JourneyMap's fullscreen map with old mods that listen for the init event of screens (#817): BM.open(), BM.state(), BM.zoom(), BM.pressMod(), BM.rebuild()
var BM = (function () {
    var J = function (n) { return Java.type(n); }, Added = J("org.kylebeep.legacyconnector.client.LegacyWidgets$Added"), Hooks = J("net.neoforged.neoforge.client.ClientHooks");
    var Button = J("net.minecraft.client.gui.components.Button"), UI = J("journeymap.client.ui.UIManager");
    function all(list) { return Java.from(list); }
    function click(w) {
        var s = mc.screen, x = w.getX() + w.getWidth() / 2, y = w.getY() + w.getHeight() / 2;
        if (!Hooks.onScreenMouseClickedPre(s, x, y, 0)) Hooks.onScreenMouseClickedPost(s, x, y, 0, s.mouseClicked(x, y, 0));
        if (mc.screen == s) s.mouseReleased(x, y, 0);
    }
    /** Each of the map's buttons once: it puts them into its list twice itself. */
    function own() {
        return all(mc.screen.renderables).filter(function (w, i, list) { return Button.class.isInstance(w) && !Added.class.isInstance(w) && list.indexOf(w) == i; });
    }
    function added(list) { return all(list).filter(function (w) { return Added.class.isInstance(w); }); }
    return {
        /** The greeting JourneyMap shows once in front of its map. */
        greeted: function () {
            J("journeymap.client.JourneymapClient").getInstance().getCoreProperties().splashViewed.set(J("journeymap.common.Journeymap").JM_VERSION.toString());
            return "GREETED";
        },
        open: function () { UI.INSTANCE.getOrOpenFullscreenMap(); return "OPEN"; },
        close: function () { UI.INSTANCE.closeAll(); return "CLOSED " + (mc.screen == null); },
        state: function () {
            if (mc.screen == null) return "SCREEN none";
            return "SCREEN " + mc.screen.getClass().getSimpleName() + " own " + (own().length > 10) + " added " + added(mc.screen.renderables).length + " " + added(mc.screen.children()).length;
        },
        /** Presses one of the map's own buttons. */
        zoom: function () {
            var hit = own().filter(function (w) { return w.visible && String(w.getMessage().getString()) == "Zoom In"; });
            if (hit.length != 1) return "FOUND " + hit.length + " " + hit.map(function (w) { return w.getClass().getSimpleName() + "@" + w.getX() + "," + w.getY(); });
            var before = mc.screen.getZoom();
            click(hit[0]);
            return "ZOOMED " + (mc.screen.getZoom() > before);
        },
        pressMod: function () {
            var hit = added(mc.screen.renderables);
            if (hit.length != 1) return "FOUND " + hit.length;
            click(hit[0]);
            return "PRESSED";
        },
        /** What the map does after some of its buttons: it empties its lists, and makes its buttons anew when it is drawn and finds none. */
        rebuild: function () { var s = mc.screen; s.renderables.clear(); s.children().clear(); s.narratables.clear(); return "EMPTIED"; }
    };
})();
