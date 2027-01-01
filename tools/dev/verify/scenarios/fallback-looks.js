// Helper of the scene fallback1122-looks: load(<this file>).
(function () {
    var Blocks = Java.type('net.minecraft.core.registries.BuiltInRegistries').BLOCK, Id = Java.type('net.minecraft.resources.ResourceLocation');
    var System = Java.type('java.lang.System'), Pos = Java.type('net.minecraft.core.BlockPos'), Data = Java.type('net.neoforged.neoforge.client.model.data.ModelData');
    var log = Java.type('org.slf4j.LoggerFactory').getLogger('LegacyConnector/Looks'), Sides = Java.type('net.minecraft.core.Direction').values();
    function text(mc, id) {
        var found = mc.getResourceManager().getResource(Id.fromNamespaceAndPath(id.getNamespace(), 'blockstates/' + id.getPath() + '.json'));
        if (!found.isPresent()) return '';
        var in_ = found.get().open();
        try { return String(new java.lang.String(in_.readAllBytes(), 'UTF-8')); } finally { in_.close(); }
    }
    function sprites(mc, state) {
        var model = mc.getBlockRenderer().getBlockModel(state), random = Java.type('net.minecraft.util.RandomSource').create(42), out = {}, n = 0;
        [null].concat(Java.from(Sides)).forEach(function (side) {
            model.getQuads(state, side, random, Data.EMPTY, null).forEach(function (quad) { n++; out[String(quad.getSprite().contents().name())] = 1; });
        });
        return n + ' faces of ' + Object.keys(out).slice(0, 4).join(',') + ' by ' + model.getClass().getSimpleName();
    }
    return {
        // every block a part of whose states got the plain cube, with what it draws; those that show as that cube are kept for the pictures
        list: function (mc) {
            var shown = [], all = 0;
            Blocks.keySet().stream().sorted().forEach(function (id) {
                var block = Blocks.get(id);
                if (!/Legacy1122/.test(String(block.getClass().getName())) && !/Legacy1122/.test(String(block.getClass().getSuperclass().getName()))) return;
                var json = text(mc, id);
                if (json.indexOf('_fallback_') < 0) return;
                all++;
                var states = block.getStateDefinition().getPossibleStates(), line = null, state = null;
                for (var i = 0; i < states.size() && line == null; i++) {
                    var s = states.get(i);
                    if (!s.getFluidState().isEmpty() || String(s.getRenderShape()) != 'MODEL') continue;
                    try { var what = sprites(mc, s); } catch (e) { what = 'error ' + e; }
                    var name = s.hasProperty ? String(s) : '';
                    // only the states whose own variant is the cube
                    var meta = /meta=(\d+)/.exec(name), variant = meta == null ? null : JSON.parse(json).variants && JSON.parse(json).variants['meta=' + meta[1]];
                    if (variant && JSON.stringify(variant).indexOf('_fallback_') < 0) continue;
                    line = name + ' ' + what; state = i;
                }
                if (line == null) { log.info('LOOK not a model: {}', id); return; }
                var entity = false;
                try { entity = states.get(state).hasBlockEntity() && mc.getBlockEntityDispatcher().getRenderer(block.newBlockEntity(new Pos(0, 0, 0), states.get(state))) != null; } catch (e) { entity = 'unknown'; }
                shown.push(id + '#' + state);
                log.info('LOOK {} {} drawer of its own {}', shown.length - 1, line, entity);
            });
            System.setProperty('lc.looks', shown.join(' '));
            return 'looked at ' + all + ', as a model ' + shown.length;
        },
        place: function (server) {
            var out = ['no answer'];
            server.executeBlocking(function () {
                var level = server.overworld(), n = 0, names = String(System.getProperty('lc.looks')).split(' ');
                names.forEach(function (name, i) {
                    if (i >= 210 || name == '') return;
                    try {
                        var block = Blocks.get(Id.parse(name.split('#')[0]));
                        level.setBlock(new Pos(2 * (i % 6), -59, 8 * Math.floor(i / 6)), block.getStateDefinition().getPossibleStates().get(Number(name.split('#')[1])), 2);
                        n++;
                    } catch (e) { log.info('LOOK {} not placed: {}', i, String(e)); }
                });
                out[0] = 'placed ' + n;
            });
            return out[0];
        }
    };
})()
