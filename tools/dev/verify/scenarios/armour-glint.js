// Worn legacy armour without and with an enchantment, beside the game's own: GLINT.dress(namespace), GLINT.enchant(), GLINT.wear(set)
var GLINT = (function () {
    var J = function (n) { return Java.type(n); }, BIR = J("net.minecraft.core.registries.BuiltInRegistries"), IS = J("net.minecraft.world.item.ItemStack");
    var ES = J("net.minecraft.world.entity.EquipmentSlot"), SLOTS = [ES.HEAD, ES.CHEST, ES.LEGS, ES.FEET], sets = [], stands = [];
    var PART = /(helmet|helm|head|hood|cap|chestplate|chest|plate|body|leggings|legs|leg|boots|boot|feet)/i;
    function onServer(f) { return server.submit(new (J("java.util.function.Supplier"))({ get: function () { try { return f(server.getPlayerList().getPlayers().get(0)); } catch (e) { return "error " + e; } } })).get(); }
    function stand(p, x, items) {
        var a = new (J("net.minecraft.world.entity.decoration.ArmorStand"))(p.serverLevel(), x, 149, 0.5);
        a.setYRot(180); a.yBodyRot = 180; a.yHeadRot = 180; a.setNoGravity(true); a.setInvulnerable(true);
        for (var i = 0; i < 4; i++) a.setItemSlot(SLOTS[i], new IS(items[i]));
        p.serverLevel().addFreshEntity(a); stands.push(a);
    }
    /** The first three complete sets of the namespace, the game's diamond last. */
    function dress(ns) {
        if (stands.length) return "DRESSED " + stands.length; // the runner may ask twice
        return onServer(function (p) {
            var by = {}, order = [], it = BIR.ITEM.iterator();
            while (it.hasNext()) {
                var item = it.next(), k = String(BIR.ITEM.getKey(item));
                if (k.indexOf(ns + ":") !== 0) continue;
                var slot = SLOTS.indexOf(p.getEquipmentSlotForItem(new IS(item)));
                if (slot < 0 || !PART.test(k.substring(ns.length + 1))) continue;
                var g = k.substring(ns.length + 1).replace(PART, "*");
                if (!by[g]) { by[g] = []; order.push(g); }
                by[g][slot] = item;
            }
            log.info("GLINT parts of " + ns + ": " + order);
            order = order.filter(function (g) { return by[g][0] && by[g][1] && by[g][2] && by[g][3]; });
            log.info("GLINT sets of " + ns + ": " + order);
            order.slice(0, 3).forEach(function (g, i) { sets.push(by[g]); stand(p, 3 - i * 1.6, by[g]); });
            var I = J("net.minecraft.world.item.Items"), d = [I.DIAMOND_HELMET, I.DIAMOND_CHESTPLATE, I.DIAMOND_LEGGINGS, I.DIAMOND_BOOTS];
            stand(p, 3 - sets.length * 1.6, d);
            return "DRESSED " + stands.length + " " + order.slice(0, 3);
        });
    }
    function protect(p, st) { st.enchant(p.serverLevel().registryAccess().lookupOrThrow(J("net.minecraft.core.registries.Registries").ENCHANTMENT).getOrThrow(J("net.minecraft.world.item.enchantment.Enchantments").PROTECTION), 4); return st; }
    function enchant() { return onServer(function (p) { var n = 0; stands.forEach(function (a) { SLOTS.forEach(function (s) { a.setItemSlot(s, protect(p, a.getItemBySlot(s).copy())); n++; }); }); return "ENCHANTED " + n; }); }
    function wear(i) { return onServer(function (p) { SLOTS.forEach(function (s, k) { p.setItemSlot(s, protect(p, new IS(sets[i][k]))); }); return "WORN"; }); }
    /** What the client got, so a missing glint is not a missing enchantment. */
    function seen() { var n = 0, all = 0; stands.forEach(function (a) { var c = mc.level.getEntity(a.getId()); SLOTS.forEach(function (s) { all++; if (c.getItemBySlot(s).hasFoil()) n++; }); }); return "FOIL " + n + " of " + all; }
    return { dress: dress, enchant: enchant, wear: wear, seen: seen };
})();
