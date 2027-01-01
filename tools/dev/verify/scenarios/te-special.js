// What a census of looks cannot see: presents on crafting, date-bound bee mutations, date questions with an argument. The mods' own code does everything.
var SP = (function () {
    var last = "", BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries"), F = Java.type("java.lang.reflect.Modifier");
    function id(reg, x) { return String(reg.getKey(x)); }
    function items(rx) { var a = []; BIR.ITEM.forEach(function (i) { if (rx.test(id(BIR.ITEM, i))) a.push(i); }); return a; }
    /** n crafting events of one item for the player, as the crafting table sends them; then what lies around and in the pockets that matches. */
    function craft(what, gift, n) {
        return R.onServer(function () {
            var p = server.getPlayerList().getPlayers().get(0), S = Java.type("net.minecraft.world.item.ItemStack"), it = items(what)[0];
            if (!it) return "CRAFT no item";
            function is(st) { return gift.test(id(BIR.ITEM, st.getItem()) + " " + st.getHoverName().getString()); }
            var box = new (Java.type("net.minecraft.world.inventory.TransientCraftingContainer"))(p.inventoryMenu, 2, 2), got = 0;
            for (var i = 0; i < n; i++) Java.type("net.neoforged.neoforge.event.EventHooks").firePlayerCraftingEvent(p, new S(it), box);
            var inv = p.getInventory();
            for (i = 0; i < inv.getContainerSize(); i++) if (is(inv.getItem(i))) got += inv.getItem(i).getCount();
            p.serverLevel().getEntitiesOfClass(Java.type("net.minecraft.world.entity.item.ItemEntity").class, p.getBoundingBox().inflate(16)).forEach(function (e) { if (is(e.getItem())) got += e.getItem().getCount(); });
            return last = "CRAFT " + id(BIR.ITEM, it) + " x" + n + " gifts " + got;
        });
    }
    /** Every mutation with a date: its days and the chance its own condition answers now (1 inside, 0 outside). */
    function mutations(manager, condition) {
        return R.onServer(function () {
            var C = R.type(condition).class, out = [], f = null, M = R.type(manager).class.getMethods(), reg = R.type(manager).alleleRegistry, roots = reg.getSpeciesRoot().values();
            var get = null, ms = C.getDeclaredMethods();
            for (var i = 0; i < ms.length; i++) if (String(ms[i].getName()) === "getChance" && !F.isVolatile(ms[i].getModifiers())) get = ms[i];
            get.setAccessible(true);
            var Arr = Java.type("java.lang.Object[]");
            roots.forEach(function (root) {
                root.getMutations(false).forEach(function (m) {
                    for (var c = m.getClass(); c !== null; c = c.getSuperclass()) {
                        var fs = c.getDeclaredFields();
                        for (var i = 0; i < fs.length; i++) if (/onditions/.test(String(fs[i].getName()))) {
                            fs[i].setAccessible(true);
                            fs[i].get(m).forEach(function (k) {
                                if (k.getClass() !== C) return;
                                var P = get.getParameterTypes(), a = new Arr(P.length);
                                for (var j = 0; j < P.length; j++) if (P[j].isPrimitive()) a[j] = Java.type("java.lang.Integer").valueOf(0);
                                out.push(m.getTemplate()[0].getUID() + " [" + k.getDescription() + "] = " + get.invoke(k, a));
                            });
                        }
                    }
                });
            });
            return "MUTATIONS " + out.length + " " + out.sort().join(" ; ");
        });
    }
    /** The static yes/no questions of a class, those that want a Calendar given today's. */
    function ask(cls) {
        var ms = R.type(cls).class.getDeclaredMethods(), a = [], Cal = Java.type("java.util.Calendar"), Arr = Java.type("java.lang.Object[]");
        for (var i = 0; i < ms.length; i++) {
            var m = ms[i], P = m.getParameterTypes();
            if (!F.isStatic(m.getModifiers()) || String(m.getReturnType()) !== "boolean" || P.length > 1 || P.length === 1 && P[0] !== Cal.class) continue;
            m.setAccessible(true); var x = new Arr(P.length); if (P.length) x[0] = Cal.getInstance();
            try { a.push(m.getName() + "=" + m.invoke(null, x)); } catch (e) { a.push(m.getName() + "=" + e); }
        }
        return "ASK " + a.sort().join(" ");
    }
    /** One static field. */
    function field(cls, name) { var f = R.type(cls).class.getDeclaredField(name); f.setAccessible(true); return name + "=" + f.get(null); }
    return { craft: craft, crafted: function () { return last; }, mutations: mutations, ask: ask, field: field };
})();
