events.listen('server.datapack.tags.items', function (event) { event.get('forge:gems/check').add('kubejs:lc_gear') })
events.listen('player.logged_in', function (event) { event.player.addTag('lc_logged_in') })
