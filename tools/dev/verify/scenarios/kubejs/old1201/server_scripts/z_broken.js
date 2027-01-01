ServerEvents.recipes(event => { event.shapeless('minecraft:flint', ['minecraft:gravel']).id('kubejs:lc/before_error') })
ServerEvents.recipes(event => { event.noSuchCall('x'); let o = undefined; o.boom() })
