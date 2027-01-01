// Helpers of the scenes baubles1710-slots-and-login, baubles1710-saved-before and baubles1122-login: load(<this file>).
(function () {
    var Curios = Java.type('top.theillusivec4.curios.api.CuriosApi'), Items = Java.type('net.minecraft.core.registries.BuiltInRegistries').ITEM;
    var Stack = Java.type('net.minecraft.world.item.ItemStack'), System = Java.type('java.lang.System'), Id = Java.type('net.minecraft.resources.ResourceLocation');
    function first(server) { return server.getPlayerList().getPlayers().get(0); }
    function stacks(player, slot) {
        var handler = Curios.getCuriosInventory(player).get().getStacksHandler(slot);
        return handler.isPresent() ? handler.get().getStacks() : null;
    }
    function onServer(server, run) {
        var out = ['no answer'];
        server.executeBlocking(function () { try { out[0] = run(first(server)); } catch (e) { out[0] = 'error ' + e; } });
        return out[0];
    }
    return {
        // counts the sound a bauble makes when it is put on, over worlds
        listen: function (sound) {
            System.setProperty('lc.worn', '0');
            var Consumer = Java.type('java.util.function.Consumer'), Priority = Java.type('net.neoforged.bus.api.EventPriority');
            var heard = new Consumer(function (e) {
                if (e.getLevel().isClientSide() || e.getSound() == null) return;
                if (String(e.getSound().value().getLocation()).toLowerCase() == sound) System.setProperty('lc.worn', String(java.lang.Integer.parseInt(System.getProperty('lc.worn')) + 1));
            });
            var bus = Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS;
            bus.addListener(Priority.LOWEST, true, Java.type('net.neoforged.neoforge.event.PlayLevelSoundEvent$AtEntity').class, heard);
            bus.addListener(Priority.LOWEST, true, Java.type('net.neoforged.neoforge.event.PlayLevelSoundEvent$AtPosition').class, heard);
            return 'listening';
        },
        // as the window does it: the slot is written, Curios finds the bauble in its next tick
        put: function (server, slot, index, id) {
            return onServer(server, function (player) {
                var item = Items.get(Id.parse(id));
                if (String(Items.getKey(item)) != id) return 'no item ' + id;
                stacks(player, slot).setStackInSlot(index, new Stack(item));
                return 'put ' + id;
            });
        },
        putStack: function (server, slot, stack) {
            return onServer(server, function (player) { stacks(player, slot).setStackInSlot(0, stack); return 'put ' + stack.getCount() + ' ' + (stack.isEmpty() ? 'nothing' : 'of it'); });
        },
        maxHealth: function (server) { return onServer(server, function (player) { return 'max health ' + Math.round(player.getMaxHealth()); }); },
        calls: function () { return 'put on ' + System.getProperty('lc.worn') + ' times'; },
        worn: function (server, slot, index) {
            return onServer(server, function (player) { return 'worn ' + Items.getKey(stacks(player, slot).getStackInSlot(index).getItem()); });
        },
        // what the baubles of the client's own player were told is in the slot
        clientTold: function (mc, key) {
            var field = Java.type('org.kylebeep.legacyconnector.compat.curios.CuriosBaubles').class.getDeclaredField('TOLD');
            field.setAccessible(true);
            var told = field.get(null), wearers = told.getClass().getDeclaredField('wearers');
            wearers.setAccessible(true);
            var slots = wearers.get(told).get(mc.player), stack = slots == null ? null : slots.get(key);
            return 'client told ' + (stack == null ? 'nothing' : String(Items.getKey(stack.getItem())));
        },
        slots: function () {
            return 'slots ' + Java.from(Java.type('legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots').getCurrentSlotAssignments()).join(' ');
        },
        // the player's slots as a build saved them that gave everybody a head, body, charm and trinket slot, here with a third ring as well: read by
        // Curios as at login
        savedBefore: function (server) {
            return onServer(server, function (player) {
                var Parser = Java.type('net.minecraft.nbt.TagParser');
                function kind(id, items) {
                    return '{Identifier:"' + id + '",StacksHandler:{SavedBaseSize:' + items.length + ',Stacks:{Size:' + items.length + ',Items:['
                        + items.map(function (item, i) { return '{Slot:' + i + ',id:"' + item + '",count:1}'; }).join(',') + ']},Cosmetics:{Size:' + items.length + ',Items:[]}}}';
                }
                var tag = Parser.parseTag('{Curios:[' + [kind('ring', ['botania:magnetring', 'botania:reachring', 'botania:swapring']), kind('head', ['minecraft:emerald']),
                    kind('body', ['minecraft:gold_ingot']), kind('charm', ['minecraft:iron_ingot']), kind('curio', ['minecraft:diamond'])].join(',') + ']}');
                Curios.getCuriosInventory(player).get().readTag(tag);
                return 'saved before';
            });
        },
        // what the player's file holds of Curios, in pieces of 400 characters
        savedNow: function (server, piece) {
            return onServer(server, function (player) {
                var all = player.saveWithoutId(new (Java.type('net.minecraft.nbt.CompoundTag'))());
                var text = String(all.getCompound('neoforge:attachments').get('curios:inventory'));
                return 'SAVED ' + piece + ' of ' + text.length + ' [' + text.substring(piece * 400, piece * 400 + 400) + ']';
            });
        },
        // the player is loaded from a file in which Curios' part is this text, as an older build wrote it
        loadSaved: function (server, text) {
            return onServer(server, function (player) {
                var all = player.saveWithoutId(new (Java.type('net.minecraft.nbt.CompoundTag'))());
                if (!all.contains('neoforge:attachments')) all.put('neoforge:attachments', new (Java.type('net.minecraft.nbt.CompoundTag'))());
                all.getCompound('neoforge:attachments').put('curios:inventory', Java.type('net.minecraft.nbt.TagParser').parseTag(text));
                player.load(all);
                return 'loaded';
            });
        },
        // the enchantment that keeps things at death, by the mod's own class; its number is what a pack writes into Baubles' own config
        soulBoundId: function (name) {
            var all = Java.type('legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment').enchantmentsList;
            for (var i = 0; i < all.length; i++) if (all[i] != null && String(all[i].getClass().getName()) == name) return 'number ' + i;
            return 'none';
        },
        // which enchantments keep a bauble in its slot, as the pack's config/Baubles.cfg says
        keepWorn: function (ids) {
            Java.type('legacyconnector.v1_7_10.baubles.common.BaublesConfig').soulBoundEnchantments = Java.to(ids, 'int[]');
            return 'kept ' + ids.join(' ');
        },
        // like put, with the mark of a mod that keeps the thing at death: Botania's resolute ivy, or an enchantment by its 1.7.10 number
        putMarked: function (server, slot, index, id, mark) {
            return onServer(server, function (player) {
                var item = Items.get(Id.parse(id)), stack = new Stack(item);
                if (String(Items.getKey(item)) != id) return 'no item ' + id;
                if (mark == 'ivy') stack.set(Java.type('net.minecraft.core.component.DataComponents').CUSTOM_DATA,
                    Java.type('net.minecraft.world.item.component.CustomData').of(Java.type('net.minecraft.nbt.TagParser').parseTag('{Botania_keepIvy:1b}')));
                else Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(stack)
                    .addEnchantment(Java.type('legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment').enchantmentsList[mark], 1);
                stacks(player, slot).setStackInSlot(index, stack);
                return 'marked ' + id + ' ' + (mark == 'ivy' ? 'ivy' : stack.getEnchantments().size());
            });
        },
        // what the game says about a worn bauble at a death
        boundness: function (server, slot, index) {
            return onServer(server, function (player) {
                var stack = stacks(player, slot).getStackInSlot(index), old = Java.type('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$wrap(stack);
                var Context = Java.type('top.theillusivec4.curios.api.SlotContext'), curio = Curios.getCurio(stack);
                return 'bound ' + Java.type('legacyconnector.v1_7_10.baubles.common.lib.ItemStackHelper').isSoulBound(old)
                    + ' kept ' + Java.from(Java.type('legacyconnector.v1_7_10.baubles.common.BaublesConfig').soulBoundEnchantments).join(' ')
                    + ' tag ' + old.getEnchantmentTagList() + ' rule ' + (curio.isPresent() ? curio.get().getDropRule(new Context(slot, player, index, false, true),
                        player.damageSources().genericKill(), false) : 'no curio') + ' alive ' + player.isAlive();
            });
        },
        // notes each of these items at the next death, worn/among the drops: after Curios and before any old mod is asked, and when all were asked
        watchDeath: function (ids) {
            System.setProperty('lc.death.first', 'nobody died'); System.setProperty('lc.death.last', 'nobody died');
            var Consumer = Java.type('java.util.function.Consumer'), Priority = Java.type('net.neoforged.bus.api.EventPriority');
            var bus = Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS, Player = Java.type('net.minecraft.server.level.ServerPlayer');
            function note(key) {
                return new Consumer(function (e) {
                    if (!(e.getEntity() instanceof Player)) return;
                    try {
                        System.setProperty(key, ids.map(function (id) {
                            var item = Items.get(Id.parse(id)), worn = 0, dropped = 0;
                            Curios.getCuriosInventory(e.getEntity()).get().getCurios().forEach(function (slot, handler) {
                                for (var i = 0; i < handler.getStacks().getSlots(); i++) if (handler.getStacks().getStackInSlot(i).is(item)) worn++;
                            });
                            e.getDrops().forEach(function (drop) { if (drop.getItem().is(item)) dropped++; });
                            return id.split(':')[1] + ' ' + worn + '/' + dropped;
                        }).join(' '));
                    } catch (x) { System.setProperty(key, 'error ' + x); }
                });
            }
            var Drops = Java.type('net.neoforged.neoforge.event.entity.living.LivingDropsEvent').class;
            bus.addListener(Priority.HIGH, true, Drops, note('lc.death.first'));
            bus.addListener(Priority.LOWEST, true, Drops, note('lc.death.last'));
            return 'watching';
        },
        // a mod of today cancels the player's next drops, after Curios and before the old mods
        cancelNextDrops: function () {
            System.setProperty('lc.death.cancelled', 'no');
            var Consumer = Java.type('java.util.function.Consumer'), Player = Java.type('net.minecraft.server.level.ServerPlayer');
            Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.bus.api.EventPriority').HIGH, false,
                Java.type('net.neoforged.neoforge.event.entity.living.LivingDropsEvent').class, new Consumer(function (e) {
                    if (!(e.getEntity() instanceof Player) || System.getProperty('lc.death.cancelled') != 'no') return;
                    System.setProperty('lc.death.cancelled', 'yes');
                    e.setCanceled(true);
                }));
            return 'cancels';
        },
        // somebody saves the player from the next death
        cancelNextDeath: function () {
            System.setProperty('lc.death.saved', 'no');
            var Consumer = Java.type('java.util.function.Consumer'), Player = Java.type('net.minecraft.server.level.ServerPlayer');
            Java.type('net.neoforged.neoforge.common.NeoForge').EVENT_BUS.addListener(Java.type('net.neoforged.bus.api.EventPriority').HIGH, false,
                Java.type('net.neoforged.neoforge.event.entity.living.LivingDeathEvent').class, new Consumer(function (e) {
                    if (!(e.getEntity() instanceof Player) || System.getProperty('lc.death.saved') != 'no') return;
                    System.setProperty('lc.death.saved', 'yes');
                    e.setCanceled(true);
                    e.getEntity().setHealth(20);
                }));
            return 'saves';
        },
        // an old mod's grave within six blocks: where it is, and how many of each of these items it holds
        grave: function (server, x, y, z, type, ids) {
            return onServer(server, function (player) {
                var level = player.serverLevel(), Pos = Java.type('net.minecraft.core.BlockPos'), out = [];
                for (var i = -6; i <= 6; i++) for (var j = -6; j <= 6; j++) for (var k = -6; k <= 6; k++) {
                    var host = level.getBlockEntity(new Pos(x + i, y + j, z + k)), old = host == null || !host.legacy ? null : host.legacy();
                    if (old == null || String(old.getClass().getSimpleName()) != type) continue;
                    var inside = old.getInventory(), count = {}, slots = inside.getSlots ? inside.getSlots() : inside.getSizeInventory();
                    for (var n = 0; n < slots; n++) {
                        var stack = inside.getStackInSlot(n);
                        if (stack == null) continue;
                        var modern = stack.mcc$modern ? stack.mcc$modern() : Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').toModern(stack), id = String(Items.getKey(modern.getItem()));
                        if (!modern.isEmpty()) count[id] = (count[id] || 0) + modern.getCount();
                    }
                    out.push('grave ' + i + ' ' + j + ' ' + k + ' ' + ids.map(function (id) { return id.split(':')[1] + ' ' + (count[id] || 0); }).join(' '));
                }
                return out.length == 0 ? 'no grave' : out.join('; ');
            });
        },
        death: function (when) { return when + ' ' + System.getProperty('lc.death.' + when); },
        // each of these items: how many are in slots, in the bag and on the ground
        whereAll: function (server, ids) {
            return onServer(server, function (player) {
                return ids.map(function (id) {
                    var item = Items.get(Id.parse(id)), worn = 0, ground = 0;
                    if (String(Items.getKey(item)) != id) return 'no item ' + id;
                    Curios.getCuriosInventory(player).get().getCurios().forEach(function (slot, handler) {
                        for (var i = 0; i < handler.getStacks().getSlots(); i++) if (handler.getStacks().getStackInSlot(i).is(item)) worn += handler.getStacks().getStackInSlot(i).getCount();
                    });
                    player.serverLevel().getAllEntities().forEach(function (e) { if (e instanceof Java.type('net.minecraft.world.entity.item.ItemEntity') && e.getItem().is(item)) ground += e.getItem().getCount(); });
                    return id.split(':')[1] + ' ' + worn + '/' + player.getInventory().countItem(item) + '/' + ground;
                }).join(' ');
            });
        },
        fill: function (server) {
            return onServer(server, function (player) {
                var items = player.getInventory().items;
                for (var i = 0; i < items.size(); i++) items.set(i, new Stack(Items.get(Id.parse('minecraft:stone')), 64));
                return 'free slot ' + player.getInventory().getFreeSlot();
            });
        },
        // where the diamonds are: in the bag, on the ground, in the slot
        diamonds: function (server, slot) {
            return onServer(server, function (player) {
                var diamond = Items.get(Id.parse('minecraft:diamond')), bag = player.getInventory().countItem(diamond), ground = 0, there = stacks(player, slot);
                player.serverLevel().getAllEntities().forEach(function (e) { if (e instanceof Java.type('net.minecraft.world.entity.item.ItemEntity') && e.getItem().is(diamond)) ground += e.getItem().getCount(); });
                return 'bag ' + bag + ' ground ' + ground + ' slot ' + (there == null ? 'gone' : there.getStackInSlot(0).is(diamond) ? 'holds it' : 'empty');
            });
        }
    };
})()
