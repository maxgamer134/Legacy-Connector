// The name of a rat as the game shows it over its head (named-rat1122.txt). The one with the scene's tag: others live in the world's villages. Only what release 0.6.3 has too is used.
R12 = (function () {
    var o = {}, TXT = Java.type('net.minecraft.network.chat.Component');
    function rat(f) {
        var r = 'none';
        server.executeBlocking(function () {
            try {
                var i = server.overworld().getAllEntities().iterator();
                while (i.hasNext()) { var e = i.next(); if (('' + e.getType()).indexOf('rats') >= 0 && e.getTags().contains('mine')) { r = '' + f(e); break; } }
            } catch (x) { r = 'error ' + x; }
        });
        log.info('R12 ' + r);
        return r;
    }
    o.name = function () {
        return rat(function (e) {
            var n = e.getCustomName();
            return n === null ? 'NO NAME' : 'NAME ' + n.getString() + ' colour ' + (n.getStyle().getColor() === null ? 'none' : n.getStyle().getColor());
        });
    };
    o.rename = function (text) { return rat(function (e) { e.setCustomName(TXT.literal(text)); return 'RENAMED'; }); };
    return o;
})();
