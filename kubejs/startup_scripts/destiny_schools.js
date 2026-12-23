// 放置路径: kubejs/startup_scripts/destiny_schools.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS + KubeJS Iron's Spells)
// 说明:
// 1. 注册 6 大深度学派: 金(metal)、木(wood)、水(water)、火(fire)、土(earth)、混沌(chaos)
// 2. 注册 3 个核心道具: 命石、洗髓丹、太初至宝
// 注意: 1.20.1 中注册学派需同步准备对应的 damage_type 数据包 JSON:
//       kubejs/data/kubejs/damage_type/<school>_magic.json

const SCHOOLS = [
  { id: 'metal', name: '§f金行', focusTag: 'kubejs:focus_metal', damageType: 'kubejs:metal_magic' },
  { id: 'wood',  name: '§a木行', focusTag: 'kubejs:focus_wood',  damageType: 'kubejs:wood_magic'  },
  { id: 'water', name: '§b水行', focusTag: 'kubejs:focus_water', damageType: 'kubejs:water_magic' },
  { id: 'fire',  name: '§c火行', focusTag: 'kubejs:focus_fire',  damageType: 'kubejs:fire_magic'  },
  { id: 'earth', name: '§6土行', focusTag: 'kubejs:focus_earth', damageType: 'kubejs:earth_magic' },
  { id: 'chaos', name: '§5混沌', focusTag: 'kubejs:focus_chaos', damageType: 'kubejs:chaos_magic' }
]

// 1. 注册各学派的法术强度 / 抗性属性
StartupEvents.registry('attribute', event => {
  SCHOOLS.forEach(s => {
    event.create(`${s.id}_spell_power`, 'irons_spells_js:spell')
      .setDefaultValue(1.0)
      .setMinimumValue(0.0)
      .setMaximumValue(10.0)

    event.create(`${s.id}_spell_resistance`, 'irons_spells_js:spell')
      .setDefaultValue(1.0)
      .setMinimumValue(0.0)
      .setMaximumValue(10.0)
  })
})

// 2. 为实体挂载新属性
ForgeModEvents.onEvent('net.minecraftforge.event.entity.EntityAttributeModificationEvent', event => {
  event.types.forEach(type => {
    SCHOOLS.forEach(s => {
      event.add(type, `kubejs:${s.id}_spell_power`)
      event.add(type, `kubejs:${s.id}_spell_resistance`)
    })
  })
})

// 3. 注册 6 大新学派
StartupEvents.registry('irons_spellbooks:schools', event => {
  SCHOOLS.forEach(s => {
    event.create(s.id)
      .setName(Component.of(s.name))
      .setFocus(s.focusTag)
      .setPowerAttribute(`kubejs:${s.id}_spell_power`)
      .setResistanceAttribute(`kubejs:${s.id}_spell_resistance`)
      .setDefaultCastSound('irons_spellbooks:cast.generic.evocation') // 修正: cast.generic.magic 在铁魔法 3.16.4 不存在
      .setDamageType(s.damageType)
  })
})

// 4. 注册核心道具: 命石 / 洗髓丹 / 太初至宝
StartupEvents.registry('item', event => {
  event.create('destiny_stone')
    .displayName('§e§l命石')
    .texture('kubejs:item/destiny_stone') // 自定义贴图 kubejs/assets/kubejs/textures/item/destiny_stone.png
    .maxStackSize(1)
    .glow(true)

  event.create('marrow_wash_pill')
    .displayName('§b洗髓丹')
    .texture('kubejs:item/marrow_wash_pill')
    .maxStackSize(16)

  event.create('supreme_treasure')
    .displayName('§d§l太初至宝')
    .texture('kubejs:item/supreme_treasure')
    .maxStackSize(1)
    .glow(true)
})