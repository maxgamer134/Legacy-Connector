// Stacks of more than 99 in a 1.12.2 game with StackUp and a CraftTweaker script (original-big-stacks1122.txt): every function answers what is there, or does one thing
var BS = (function () {
    var J = function (n) { return Java.type(n); }, R = J("net.minecraft.core.registries.BuiltInRegistries"), RL = J("net.minecraft.resources.ResourceLocation");
    var Stack = J("net.minecraft.world.item.ItemStack"), Pos = J("net.minecraft.core.BlockPos"), Click = J("net.minecraft.world.inventory.ClickType");
    var ItemEntity = J("net.minecraft.world.entity.item.ItemEntity"), Box = J("net.minecraft.world.phys.AABB"), Files = J("java.nio.file.Files");
    function on(f) {
        var out = "none";
        server.executeBlocking(function () { try { out = f(server.getPlayerList().getPlayers().get(0), server.overworld()); } catch (e) { out = "err " + e; } });
        return out;
    }
    function stack(name, n) { return new Stack(R.ITEM.get(RL.parse(name)), n); }
    function name(s) { return String(R.ITEM.getKey(s.getItem()).getPath()); }
    function list(c) { var out = []; for (var i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) out.push(name(c.getItem(i)) + " " + c.getItem(i).getCount()); return out.join(", "); }
    function lying(l, x, y, z, far) { return Java.from(l.getEntitiesOfClass(ItemEntity.class, new Box(x - far, y - far, z - far, x + far, y + far, z + far)).toArray()); }
    function sum(all) { return all.reduce(function (n, e) { return n + e.getItem().getCount(); }, 0); }
    function saved(l, x, y, z) {
        var text = String(l.getBlockEntity(new Pos(x, y, z)).saveWithFullMetadata(l.registryAccess())), out = [], m, find = /[Cc]ount: ?(-?\d+)/g;
        while ((m = find.exec(text)) != null) out.push(m[1]);
        return out.join(" ");
    }
    function counts(tag) {  // of expected.json
        var out = [];
        (function walk(t) { if (t == null || typeof t != "object") return; for (var k in t) { if (k == "Count") out.push(String(t[k])); else walk(t[k]); } })(tag);
        return out.join(" ");
    }
    return {
        sizes: function () {
            return on(function () {
                return ["cobblestone", "oak_planks", "birch_planks", "oak_log", "ender_pearl", "gravel", "diamond_sword"].map(function (n) {
                    return n + " " + stack("minecraft:" + n, 1).getMaxStackSize();
                }).join(", ") + " stackup " + J("net.neoforged.fml.ModList").get().isLoaded("stackup");
            });
        },
        limits: function (x, y, z) {
            return on(function (p, l) { return "chest " + l.getBlockEntity(new Pos(x, y, z)).getMaxStackSize() + " player " + p.getInventory().getMaxStackSize(); });
        },
        give: function (n, count, slot) { return on(function (p) { p.getInventory().setItem(slot, stack(n, count)); return "given"; }); },
        inv: function () { return on(function (p) { return list(p.getInventory()); }); },
        ender: function () { return on(function (p) { return list(p.getEnderChestInventory()); }); },
        craft: function () {
            return on(function (p) {
                var m = p.inventoryMenu;
                m.getSlot(1).set(stack("minecraft:oak_log", 300));
                m.clicked(0, 0, Click.QUICK_MOVE, p);
                return "crafted";
            });
        },
        shift: function (x, y, z, n) {
            return on(function (p, l) {
                var pos = new Pos(x, y, z), moved = 0;
                p.openMenu(l.getBlockState(pos).getMenuProvider(l, pos));
                var m = p.containerMenu;
                for (var i = 0; i < m.slots.size(); i++) {
                    var s = m.getSlot(i);
                    if (s.container === p.getInventory() && s.hasItem() && name(s.getItem()) == n) { m.clicked(i, 0, Click.QUICK_MOVE, p); moved++; }
                }
                p.closeContainer();
                return "moved " + moved;
            });
        },
        box: function (x, y, z) { return on(function (p, l) { return list(l.getBlockEntity(new Pos(x, y, z))); }); },
        saved: function (x, y, z) { return on(function (p, l) { return saved(l, x, y, z); }); },
        lay: function (x, y, z, n, count) {
            return on(function (p, l) { var e = new ItemEntity(l, x, y, z, stack(n, count), 0, 0, 0); e.setPickUpDelay(0); l.addFreshEntity(e); return "laid"; });
        },
        throwAll: function () { return on(function (p) { p.getInventory().dropAll(); return "thrown"; }); },
        lying: function (x, y, z, far) { return on(function (p, l) { return "items " + sum(lying(l, x, y, z, far)); }); },
        pieces: function (x, y, z, far) {
            return on(function (p, l) {
                var all = lying(l, x, y, z, far), totals = {};
                all.forEach(function (e) {
                    var s = e.getItem(), id = String(R.ITEM.getKey(s.getItem()));
                    totals[id] = (totals[id] || 0) + s.getCount();
                });
                return Object.keys(totals).sort().map(function (id) { return id + " " + totals[id]; }).join(", ") + " in " + all.length;
            });
        },
        toItems: function (x, y, z, far) {
            return on(function (p, l) { var all = lying(l, x, y, z, far); all.forEach(function (e) { e.setPickUpDelay(0); e.setPos(p.getX(), p.getY(), p.getZ()); }); return "brought " + all.length; });
        },
        smash: function (x, y, z) { return on(function (p, l) { return "broken " + l.destroyBlock(new Pos(x, y, z), true); }); },
        original: function (at) {
            var f = JSON.parse(String(Files.readString(mc.gameDirectory.toPath().resolve("saves/original-forge1122stacks/expected.json"))));
            var tiles = f.tiles || f;
            return counts(tiles[at]);
        },
        alone: function () {
            var NBT = J("net.minecraft.nbt.NbtIo"), Acc = J("net.minecraft.nbt.NbtAccounter"), dir = mc.gameDirectory.toPath().resolve("saves/original-forge1122stacks");
            var level = NBT.readCompressed(dir.resolve("level.dat"), Acc.unlimitedHeap()), p = NBT.readCompressed(dir.resolve("original-player.dat"), Acc.unlimitedHeap());
            level.getCompound("Data").put("Player", p);
            NBT.writeCompressed(level, dir.resolve("level.dat"));
            var files = dir.resolve("playerdata").toFile().listFiles();
            for (var i = 0; i < files.length; i++) if (String(files[i].getName()).endsWith(".dat")) files[i]["delete"]();
            var text = String(p.getList("Inventory", 10)) + String(p.getList("EnderItems", 10)), out = [], m, find = /Count:(\d+)/g;
            while ((m = find.exec(text)) != null) out.push(m[1]);
            return "ORIGINAL PLAYER " + out.join(" ");
        }
    };
})();
