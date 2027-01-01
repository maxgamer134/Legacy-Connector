// World creation with a 1.12.2 mod that listens for InitGuiEvent (#816): CW.aside()/back() the worlds, CW.list() the world list, CW.click(key), CW.state()
var CW = (function () {
    var J = function (n) { return Java.type(n); }, Added = J("org.kylebeep.legacyconnector.client.LegacyWidgets$Added"), Files = J("java.nio.file.Files");
    var AbstractWidget = J("net.minecraft.client.gui.components.AbstractWidget"), Hooks = J("net.neoforged.neoforge.client.ClientHooks");
    function key(text) {
        var c = text.getContents();
        if (!J("net.minecraft.network.chat.contents.TranslatableContents").class.isInstance(c)) return "";
        if (c.getKey() == "options.generic_value") return key(c.getArgs()[0]);
        return String(c.getKey());
    }
    function move(from, to) {
        Files.createDirectories(to);
        var s = Files.list(from), all = Java.from(s.toArray()), n = 0;
        s.close();
        all.forEach(function (p) { if (Files.isDirectory(p)) { Files.move(p, to.resolve(p.getFileName().toString())); n++; } });
        return n;
    }
    function saves() { return mc.getLevelSource().getBaseDir(); }
    function away() { return saves().resolveSibling("saves-aside"); }
    function widgets() {
        var out = [], add = function (list) { Java.from(list).forEach(function (c) { out.push(c); if (!AbstractWidget.class.isInstance(c) && c.children) add(c.children()); }); };
        add(mc.screen.children());
        return out;
    }
    function click(k) {
        var hit = widgets().filter(function (w) { return AbstractWidget.class.isInstance(w) && !Added.class.isInstance(w) && w.visible && key(w.getMessage()) == k; });
        if (hit.length != 1) return "FOUND " + hit.length + " " + k;
        var s = mc.screen, x = hit[0].getX() + 5, y = hit[0].getY() + 5;
        if (!Hooks.onScreenMouseClickedPre(s, x, y, 0)) Hooks.onScreenMouseClickedPost(s, x, y, 0, s.mouseClicked(x, y, 0));
        s.mouseReleased(x, y, 0);
        return "CLICKED " + k;
    }
    function state() {
        var s = mc.screen, n = Java.from(s.children()).filter(function (c) { return Added.class.isInstance(c); }).length;
        return s.getClass().getSimpleName() + " renderables " + s.renderables.size() + " added " + n + (s.getUiState ? " mode " + s.getUiState().getGameMode() : "");
    }
    function view() { return mc.screen.legacyconnector$view(); }
    /** What a mod does that fills the list from a tick handler. */
    function modAdds() { view().mcc$buttons().add(new (J("legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton"))(7777, 4, 60, 60, 20, "Mod")); return "ADDED"; }
    function modRemoves() { view().mcc$buttons().removeIf(function (b) { return b.id == 7777; }); return "REMOVED"; }
    return {
        aside: function () { return "ASIDE " + move(saves(), away()); },
        back: function () { return "BACK " + move(away(), saves()); },
        list: function () { mc.setScreen(new (J("net.minecraft.client.gui.screens.worldselection.SelectWorldScreen"))(new (J("net.minecraft.client.gui.screens.TitleScreen"))())); return "LIST"; },
        click: click, state: state, modAdds: modAdds, modRemoves: modRemoves
    };
})();
