// What lies in a world is written down once and looked for again by every later build that opens it (counts*-fresh*.txt). Only what release 0.6.3 has is used.
// A thing counts as kept when all that was written down of it is there and the same; what a build adds to it is none of this.
K63 = (function () {
    var o = {mod: 'twilightforest'}, IO = Java.type('net.minecraft.nbt.NbtIo'), ACC = Java.type('net.minecraft.nbt.NbtAccounter'),
        CT = Java.type('net.minecraft.nbt.CompoundTag'), LT = Java.type('net.minecraft.nbt.ListTag'), BP = Java.type('net.minecraft.core.BlockPos'), R = Java.type('net.minecraft.core.registries.BuiltInRegistries'),
        MIS = Java.type('net.minecraft.world.item.ItemStack'), DC = Java.type('net.minecraft.core.component.DataComponents'), TXT = Java.type('net.minecraft.network.chat.Component'),
        B = Java.type('net.minecraft.world.level.block.Blocks'), NU = Java.type('net.minecraft.nbt.NbtUtils');
    function file(name) { return server.getWorldPath(Java.type('net.minecraft.world.level.storage.LevelResource').ROOT).resolve('kept-' + name + '.nbt'); }
    function call(f) {
        var r = 'none';
        server.executeBlocking(function () { try { r = '' + f(server.getPlayerList().getPlayers().get(0), server.overworld()); } catch (e) { r = 'error ' + e; } });
        log.info('K63 ' + r);
        return r;
    }
    function own(registry) {
        var out = [], i = registry.iterator();
        while (i.hasNext()) { var v = i.next(); if ('' + registry.getKey(v).getNamespace() === o.mod) out.push(v); }
        return out.sort(function (a, b) { a = '' + registry.getKey(a); b = '' + registry.getKey(b); return a < b ? -1 : a > b ? 1 : 0; });
    }
    function place(level, at, state) { try { level.setBlock(at, state, 50); return true; } catch (e) { log.info('K63 not placed ' + state + ': ' + e); return false; } }
    function block(level, at) {
        var c = new CT(), t = level.getBlockEntity(at);
        c.put('state', NU.writeBlockState(level.getBlockState(at)));
        if (t !== null) c.put('tile', t.saveWithFullMetadata(server.registryAccess()));
        return c;
    }
    function forest() {
        var i = server.levelKeys().iterator();
        while (i.hasNext()) { var k = i.next(); if (('' + k.location()).indexOf(o.mod) >= 0) return server.getLevel(k); }
        return null;
    }
    function mob(e) {
        var c = new CT();
        c.putString('id', '' + R.ENTITY_TYPE.getKey(e.getType()));
        c.putString('name', e.hasCustomName() ? '' + e.getCustomName().getString() : '');
        c.put('data', e.getPersistentData().copy());
        if (e.getHealth) c.putFloat('health', e.getHealth());
        return c;
    }
    function land(level) {
        var c = new CT(), chunk = level.getChunk(0, 0), s = '';
        for (var i = 0; i < 16; i++) {
            var y = -1;
            for (var h = 240; h > level.getMinBuildHeight() && y < 0; h--) if (!chunk.getBlockState(new BP(i, h, i)).isAir()) y = h; // below what is placed
            s += y + ' ' + level.getBiome(new BP(i, Math.max(y, 0), i)).unwrapKey().map(function (k) { return '' + k.location(); }).orElse('none') + ';';
        }
        c.putString('columns', s);
        return c;
    }
    /** All that is there now at the places {@code before} names. */
    function seen(level, before) {
        var out = new CT(), i = before.getAllKeys().iterator();
        while (i.hasNext()) {
            var key = '' + i.next(), p = key.split(' '), there = null;
            if (p[0] === 'block') there = block(level, new BP(p[1] | 0, p[2] | 0, p[3] | 0));
            else if (p[0] === 'mob') { var e = level.getEntity(Java.type('java.util.UUID').fromString(p[1])); if (e !== null) there = mob(e); }
            else if (p[0] === 'forest') { var f = forest(); if (f !== null) there = p[1] === 'land' ? land(f) : block(f, new BP(p[1] | 0, p[2] | 0, p[3] | 0)); }
            if (there !== null) out.put(key, there);
        }
        return out;
    }
    /** What of {@code a} is not in {@code b}. */
    function lacks(a, b, at, out) {
        if (b === null || a.getId() !== b.getId()) { out.push(at + ': ' + a + ' -> ' + b); return; }
        if (a instanceof CT) { var i = a.getAllKeys().iterator(); while (i.hasNext()) { var k = '' + i.next(); lacks(a.get(k), b.get(k), at + '/' + k, out); } return; }
        if (a instanceof LT) {
            if (a.size() !== b.size()) { out.push(at + ': ' + a.size() + ' -> ' + b.size() + ' entries'); return; }
            for (var n = 0; n < a.size(); n++) lacks(a.get(n), b.get(n), at + '[' + n + ']', out);
            return;
        }
        if (!a.equals(b)) out.push(at + ': ' + a + ' -> ' + b);
    }
    function compare(what, before, now) {
        var all = 0, gone = 0, i = before.getAllKeys().iterator();
        while (i.hasNext()) {
            var k = '' + i.next(), out = [];
            all++;
            lacks(before.get(k), now.get(k), k, out);
            if (out.length) { gone++; if (gone < 60) log.info('K63 CHANGED ' + what + ' ' + ('' + out.join(' | ')).substring(0, 700)); }
        }
        return 'STILL ' + what + ' ' + (all - gone) + ' of ' + all + (gone ? ' CHANGED' : ' all');
    }
    /** Every block of the mod in up to five states, every item in chests, out of the reach of ticks; a few animals by the player; blocks in the mod's dimension. */
    o.fill = function (name, x) {
        return call(function (p, level) {
            var at = new CT(), none = new CT(), n = 0, blocks = own(R.BLOCK), items = own(R.ITEM), chests = 0, mobs = 0, chest = null;
            function put(l, kind, pos, state) { if (place(l, pos, state)) at.put(kind + ' ' + pos.getX() + ' ' + pos.getY() + ' ' + pos.getZ(), none); }
            blocks.forEach(function (b) {
                var all = b.getStateDefinition().getPossibleStates(), count = Math.min(all.size(), 5);
                for (var i = 0; i < count; i++, n++) put(level, 'block', new BP(x + n % 24 * 2, 100, Math.floor(n / 24) * 2), all.get(i === 4 ? all.size() - 1 : i));
            });
            items.forEach(function (it, i) {
                if (i % 27 === 0) {
                    var pos = new BP(x + chests % 24 * 2, 110, Math.floor(chests / 24) * 2);
                    put(level, 'block', pos, B.CHEST.defaultBlockState());
                    chest = level.getBlockEntity(pos);
                    chests++;
                }
                var s = new MIS(it, i % 3 === 0 ? 1 : Math.min(3, it.getDefaultMaxStackSize()));
                if (s.isDamageableItem()) s.setDamageValue(5);
                if (i % 5 === 0) s.set(DC.CUSTOM_NAME, TXT.literal('kept ' + i));
                chest.setItem(i % 27, s);
            });
            own(R.ENTITY_TYPE).forEach(function (t) {
                if (!/deer|boar|bighorn|squirrel|bunny|raven|tinybird|tiny_bird|penguin/.test('' + R.ENTITY_TYPE.getKey(t))) return;
                try {
                    var e = t.create(level);
                    var ground = new BP(p.getBlockX() + 4, name === 'first' ? 120 : 125, p.getBlockZ() + mobs);
                    level.setBlock(ground, B.STONE.defaultBlockState(), 2);
                    e.setPos(ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5);
                    if (e.setNoAi) e.setNoAi(true);
                    e.setInvulnerable(true);
                    e.setCustomName(TXT.literal('kept ' + mobs));
                    if (e.setPersistenceRequired) e.setPersistenceRequired();
                    e.getPersistentData().putInt('kept', 7);
                    if (level.addFreshEntity(e)) { at.put('mob ' + e.getUUID(), none); mobs++; }
                } catch (ex) { log.info('K63 no mob ' + t + ': ' + ex); }
            });
            var f = forest(), far = 0;
            if (f !== null) {
                if (name === 'first') at.put('forest land', none);
                for (; far < 16 && far < blocks.length; far++) put(f, 'forest', new BP(far, name === 'first' ? 250 : 252, 0), blocks[far].defaultBlockState());
            }
            IO.writeCompressed(at, file(name));
            return 'FILLED blocks ' + n + ' items ' + items.length + ' mobs ' + mobs + ' dimension ' + far;
        });
    };
    /** Writes down what came of it, some ticks later. */
    o.note = function (name) {
        return call(function (p, level) {
            var at = seen(level, IO.readCompressed(file(name), ACC.unlimitedHeap()));
            IO.writeCompressed(at, file(name));
            return 'NOTED ' + at.getAllKeys().size();
        });
    };
    o.check = function (name) {
        return call(function (p, level) {
            var before = IO.readCompressed(file(name), ACC.unlimitedHeap());
            return compare(name, before, seen(level, before));
        });
    };
    function worn(p) {
        var c = new CT(), inv = p.getInventory();
        for (var i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty()) c.put('slot ' + i, inv.getItem(i).save(server.registryAccess()));
        return c;
    }
    /** What the player has when the world is closed. */
    o.dress = function () {
        return call(function (p) {
            p.getInventory().clearContent();
            own(R.ITEM).slice(0, 30).forEach(function (it, i) { p.getInventory().setItem(i, new MIS(it)); });
            p.inventoryMenu.broadcastChanges();
            return 'DRESSED';
        });
    };
    o.noteDress = function () { return call(function (p) { var c = worn(p); IO.writeCompressed(c, file('player')); return 'NOTED ' + c.getAllKeys().size(); }); };
    o.dressed = function () { return call(function (p) { return compare('player', IO.readCompressed(file('player'), ACC.unlimitedHeap()), worn(p)); }); };
    return o;
})();
