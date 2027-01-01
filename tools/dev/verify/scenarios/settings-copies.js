// Settings of a mod's builds for several Minecraft versions in one game folder (settings-copies-*): every start notes what the files hold, and the next
// one, with another version's builds, asks whether .legacyconnector/config-before/<version>/ has exactly that.
(function () {
    var J = Java.type, F = J('java.nio.file.Files'), S = J('java.lang.String'), L1 = J('java.nio.charset.StandardCharsets').ISO_8859_1;
    var game = J('net.neoforged.fml.loading.FMLPaths').GAMEDIR.get(), layer = game.resolve('.legacyconnector'), before = layer.resolve('config-before');
    function files(root, skip) {
        var out = {};
        if (!F.isDirectory(root)) return out;
        F.walk(root).forEach(function (p) {
            var n = String(root.relativize(p)).replace(/\\/g, '/');
            if (F.isRegularFile(p) && !(skip && /^legacyconnector(\/|\.properties)/.test(n))) out[n] = String(new S(F.readAllBytes(p), L1));
        });
        return out;
    }
    function note(name) { return game.resolve('settings-' + name + '.json'); }
    return {
        // writes a text into the config folder, as a player with an editor
        write: function (name, text) { var p = game.resolve('config').resolve(name); F.createDirectories(p.getParent()); F.write(p, new S(text).getBytes(L1)); return 'written ' + name; },
        // turns the first <count> true/false settings of a Forge settings file over
        turn: function (name, count) {
            var p = game.resolve('config').resolve(name), n = 0;
            if (!F.isRegularFile(p)) return 'no ' + name;
            F.write(p, new S(String(new S(F.readAllBytes(p), L1)).replace(/^(\s*B:.*=)(true|false)(\s*)$/gm, function (a, k, v, e) { return n++ < count ? k + (v == 'true' ? 'false' : 'true') + e : a; })).getBytes(L1));
            return 'turned ' + Math.min(n, count) + ' in ' + name;
        },
        remember: function (name) { var all = files(game.resolve('config'), true); F.write(note(name), new S(JSON.stringify(all)).getBytes(L1)); return 'remembered ' + Object.keys(all).length + ' files'; },
        // what the copy of a version has of the remembered files, and what the running builds have made of the files themselves
        copy: function (name, version) {
            var was = JSON.parse(String(new S(F.readAllBytes(note(name)), L1))), now = files(game.resolve('config'), true), has = files(before.resolve(version).resolve('config')), missing = [], other = [], changed = [];
            Object.keys(was).forEach(function (f) { if (!(f in has)) missing.push(f); else if (has[f] != was[f]) other.push(f); if (now[f] !== was[f]) changed.push(f); });
            return 'copy of ' + version + ' missing ' + missing.length + ' other ' + other.length + ' of ' + Object.keys(was).length + (missing.length + other.length ? ' ' + missing.concat(other).slice(0, 8).join(' ') : '')
                    + ', changed by this start: ' + changed.sort().join(' ');
        },
        versions: function () { var l = []; if (F.isDirectory(before)) F.list(before).forEach(function (p) { l.push(String(p.getFileName())); }); return 'copies ' + (l.sort().join(' ') || 'none'); },
        keys: function (version) { return 'keys ' + F.isRegularFile(before.resolve(version).resolve('options.txt')); },
        log: function (re) { var l = []; F.lines(game.resolve('logs').resolve('latest.log'), L1).forEach(function (x) { if (l.length < 4 && re.test(String(x))) l.push(String(x).substring(0, 900)); }); return l.length + ' lines ' + l.join(' | '); },
        // the player puts a copied file back
        back: function (version, name) { F.copy(before.resolve(version).resolve('config').resolve(name), game.resolve('config').resolve(name), J('java.nio.file.StandardCopyOption').REPLACE_EXISTING); return 'put back ' + name; },
        away: function (name) { F.move(game.resolve('config').resolve(name), game.resolve('moved-away.json'), J('java.nio.file.StandardCopyOption').REPLACE_EXISTING); return 'moved away ' + name; },
        same: function (name, file) { var was = JSON.parse(String(new S(F.readAllBytes(note(name)), L1)))[file], now = files(game.resolve('config'), true)[file];
            function plain(t) { return t == null ? null : t.split(/\r?\n/).filter(function (l) { return !/^\s*#/.test(l); }).join('\n'); } // a mod may reword its comments
            return file + ' as remembered: ' + (plain(was) === plain(now)); },
        failed: function () { return 'failed ' + String(J('org.kylebeep.legacyconnector.core.LegacyLifecycle').failures()).replace(/\s+/g, ' ').substring(0, 1500); }
    };
})()
