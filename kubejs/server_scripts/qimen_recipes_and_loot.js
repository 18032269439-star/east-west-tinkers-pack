// 放置路径: kubejs/server_scripts/qimen_recipes_and_loot.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.6.5 + LootJS 2.13.1)
// 说明: 定盘终局合成配方 + Boss 低概率掉落（Gemini 生成，我方整合）。
// ID 核实（2026-12-20 对照各 mod jar 的 lang/战利品表）：
// - 配方材料 refined_jade_ingot / legendary_ink / arcane_ingot /
//   mithril_ingot / ignitium_ingot 全部存在。
// - Boss 实体 cataclysm 五个、mowziesmobs:umvuthi/frostmaw、
//   born_in_chaos_v1:lord_pumpkinhead 全部存在（南瓜领主的战利品表
//   只有 lord_pumpkinhead_head 变体，实体本体 ID 无误，
//   addEntityLootModifier 按实体类型挂载）。
// LootJS 写法与 loot_balance.js 已验证 API 一致：
// addEntityLootModifier(实体ID).addLoot(LootEntry.of(物品).when(c => c.randomChance(p)))

ServerEvents.recipes(event => {
  const materials = [
    'kubejs:qimen_compass',
    'iss_magicfromtheeast:refined_jade_ingot',
    'irons_spellbooks:legendary_ink',
    'irons_spellbooks:arcane_ingot',
    'irons_spellbooks:mithril_ingot',
    'minecraft:compass',
    'cataclysm:ignitium_ingot',
    'minecraft:nether_star'
  ]
  if (materials.every(id => Item.exists(id))) {
    event.shaped('kubejs:qimen_compass', [
      'JLA',
      'MCM',
      'INI'
    ], {
      J: 'iss_magicfromtheeast:refined_jade_ingot',
      L: 'irons_spellbooks:legendary_ink',
      A: 'irons_spellbooks:arcane_ingot',
      M: 'irons_spellbooks:mithril_ingot',
      C: 'minecraft:compass',
      I: 'cataclysm:ignitium_ingot',
      N: 'minecraft:nether_star'
    }).id('modpack:qimen/qimen_compass')
  } else {
    console.warn('[EastWest-Tinkers] 定盘配方材料缺失，已跳过注册')
  }
})

if (typeof LootJS !== 'undefined') {
  LootJS.modifiers(event => {
    const bossDrops = [
      ['cataclysm:ignis', 0.08],
      ['cataclysm:the_leviathan', 0.06],
      ['cataclysm:the_harbinger', 0.05],
      ['cataclysm:ender_guardian', 0.04],
      ['cataclysm:netherite_monstrosity', 0.03],
      ['mowziesmobs:umvuthi', 0.025],
      ['mowziesmobs:frostmaw', 0.015],
      ['born_in_chaos_v1:lord_pumpkinhead', 0.02]
    ]
    bossDrops.forEach(([entity, chance]) => {
      event
        .addEntityLootModifier(entity)
        .addLoot(
          LootEntry.of('kubejs:qimen_compass').when(c => c.randomChance(chance))
        )
    })
  })

  console.info('[EastWest-Tinkers] qimen_recipes_and_loot.js (LootJS) 加载完成')
} else {
  console.warn('[EastWest-Tinkers] 未检测到 LootJS，定盘 Boss 掉落线未生效')
}
