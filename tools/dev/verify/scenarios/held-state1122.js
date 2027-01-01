// The gun of scenario held-state1122: a 1.12.2 item that keeps "drawn" and its cooldown in a capability nobody saves, as TF2 Stuff's weapons do (#184).
var GUN = (function () {
    var Item = R.type("legacyconnector.v1_12_2.net.minecraft.item.Item"), Provider = R.type("legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider");
    var Ints = Java.type("int[]"), S = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
    var RL = Java.type("net.minecraft.resources.ResourceLocation"), BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var ACTIVE = 0, COOL = 1;
    var client = { drawn: 0, shots: 0, swaps: 0 }, serverSide = { drawn: 0, shots: 0, swaps: 0 };
    var self = { fire: false, errors: [] };
    function data(stack) { return stack.getCapability(null, null); }
    var modern = BIR.ITEM.get(RL.parse("spartanweaponry:dagger_iron"));
    var original = modern.legacy();
    var Gun = Java.extend(Item, {
        // both names of the key: Nashorn's adapter overrides every method, and the shim asks whichever of the two a mod overrode
        getTranslationKey: function (stack) { return "item.lc_gun"; },
        getUnlocalizedName: function (stack) { return "item.lc_gun"; },
        initCapabilities: function (stack, nbt) {
            var state = new Ints(2);
            return new (Java.extend(Provider, { hasCapability: function (c, f) { return c == null; }, getCapability: function (c, f) { return c == null ? state : null; } }))();
        },
        shouldCauseReequipAnimation: function (old, now, slotChanged) {
            try {
                if (slotChanged) return true;
                var a = data(old), b = data(now);
                if (a !== b) { client.swaps++; b[ACTIVE] = a[ACTIVE]; b[COOL] = a[COOL]; }
            } catch (e) { self.errors.push("hook " + e); }
            return false;
        },
        onUpdate: function (stack, world, entity, slot, selected) {
            try {
                var side = world.isRemote ? client : serverSide, d = data(stack), t = stack.getTagCompound();
                d[COOL] = Math.max(0, d[COOL] - 50);
                if (!selected) { d[ACTIVE] = 0; return; }
                if (d[ACTIVE] == 0) { d[ACTIVE] = 1; d[COOL] = 750; side.drawn++; }
                if (d[ACTIVE] == 1 && d[COOL] <= 0) d[ACTIVE] = 2;
                if (self.fire && d[ACTIVE] == 2 && d[COOL] <= 0) { d[COOL] += 100; side.shots++; t.setInteger("Clip", t.getInteger("Clip") - 1); }
            } catch (e) { if (self.errors.length < 5) self.errors.push("tick " + e); }
        }
    });
    function err() { return self.errors.length ? " ERRORS " + self.errors.slice(0, 5).join("; ") : ""; }
    self.client = client; self.server = serverSide;
    self.install = function () {
        var gun = new Gun();
        gun.setRegistryName(original.getRegistryName());
        modern.mcc$rebind(gun);
        var F = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122").class.getDeclaredField("VARIANTS");
        F.setAccessible(true);
        F.get(null).put(gun, F.get(null).get(original));
        return "GUN " + R.id(mc.player.getMainHandItem()) + " " + modern.legacyconnector$ownReequipHook() + err();
    };
    self.state = function () { return "GUN held " + (mc.player.getMainHandItem().getItem() == modern) + " drawn client " + client.drawn + " server " + serverSide.drawn + " shots " + client.shots + " " + serverSide.shots + err(); };
    /** Whether both sides fired at least that often and the client got new stacks meanwhile; what is wrong is said behind it. */
    self.going = function (c, s) {
        var ok = client.shots >= c && serverSide.shots >= s && client.swaps >= 20;
        return "GUN going " + ok + " drawn client " + client.drawn + " server " + serverSide.drawn + (ok ? "" : " shots " + client.shots + " " + serverSide.shots + " swaps " + client.swaps) + err();
    };
    self.clip = function () {
        function clip(st) { return st.get(Java.type("net.minecraft.core.component.DataComponents").CUSTOM_DATA).copyTag().getInt("Clip"); }
        var a = clip(mc.player.getMainHandItem()), b = R.onServer(function (p) { return clip(p.getMainHandItem()); });
        return "GUN same clip " + (Math.abs(a - b) <= 2) + (Math.abs(a - b) <= 2 ? "" : " " + a + " " + b);
    };
    return self;
})();
