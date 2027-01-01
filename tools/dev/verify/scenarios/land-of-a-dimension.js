// A piece of land in a mod's dimension and a chest on it: written down once, compared after other starts.
DS = (function () {
    var F = Java.type('java.nio.file.Files'), B = Java.type('net.minecraft.core.BlockPos'), R = Java.type('net.minecraft.core.registries.BuiltInRegistries'), G = Java.type('net.minecraft.core.registries.Registries'),
        K = Java.type('net.minecraft.resources.ResourceKey'), L = Java.type('net.minecraft.resources.ResourceLocation'), S = Java.type('java.util.function.Supplier'), C = new B(645, 200, 645);
    function on(f) { return server.submit(new S(f)).get(); }
    function file() { return mc.gameDirectory.toPath().resolve('land-of-a-dimension.txt'); }
    function level(n) { return server.getLevel(K.create(G.DIMENSION, L.parse(n))); }
    function land(l) {
        var out = [];
        l.getChunk(40, 40);
        for (var y = Math.max(0, l.getMinBuildHeight()); y < 128; y++) for (var x = 640; x < 656; x++) for (var z = 640; z < 656; z++) out.push('' + R.BLOCK.getKey(l.getBlockState(new B(x, y, z)).getBlock()));
        return out;
    }
    function chest(l) {
        var e = l.getBlockEntity(C);
        return R.BLOCK.getKey(l.getBlockState(C).getBlock()) + ' ' + (e == null || !e.getItem ? 'empty' : '' + e.getItem(3));
    }
    return {
        there: function () { return on(function () { return 'THERE ' + ['abyssal_wasteland', 'dreadlands', 'omothol', 'dark_realm'].map(function (n) { return level('abyssalcraft:' + n) != null; }).join(' '); }); },
        make: function () {
            return on(function () {
                var l = level('abyssalcraft:abyssal_wasteland'), a = land(l);
                l.setBlock(C, Java.type('net.minecraft.world.level.block.Blocks').CHEST.defaultBlockState(), 3);
                l.getBlockEntity(C).setItem(3, new (Java.type('net.minecraft.world.item.ItemStack'))(Java.type('net.minecraft.world.item.Items').DIAMOND, 7));
                F.writeString(file(), a.join('\n'));
                return 'MADE of the mod ' + a.filter(function (n) { return n.indexOf('abyssalcraft:') === 0; }).length + ' of ' + a.length;
            });
        },
        look: function () {
            return on(function () {
                var l = level('abyssalcraft:abyssal_wasteland'), a = land(l), b = ('' + F.readString(file())).split('\n'), d = {}, n = 0;
                for (var i = 0; i < b.length; i++) if (a[i] !== b[i]) { n++; var k = b[i] + ' > ' + a[i]; d[k] = (d[k] || 0) + 1; }
                return 'CHEST ' + chest(l) + ' LAND changed ' + n + ' of ' + b.length + ' ' + JSON.stringify(d).substring(0, 600);
            });
        }
    };
})();
