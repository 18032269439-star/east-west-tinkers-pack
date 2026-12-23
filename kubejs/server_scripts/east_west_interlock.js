// 放置路径: kubejs/server_scripts/east_west_interlock.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.x)
// 说明: 集中管理东西方材料与匠魂的互锁配方。
// ID 已于 2026-12-18 对照各 mod jar 逐一核实（东方秘术的精炼玉实际 ID 是
// iss_magicfromtheeast:refined_jade_ingot，不是草稿里的 refined_jade，已修正）。

const IDS = {
  // === 西方魔法: Iron's Spells 'n Spellbooks ===
  arcaneEssence: 'irons_spellbooks:arcane_essence',
  arcaneIngot: 'irons_spellbooks:arcane_ingot',
  mithrilIngot: 'irons_spellbooks:mithril_ingot',
  pyriumIngot: 'irons_spellbooks:pyrium_ingot',
  epicInk: 'irons_spellbooks:epic_ink',
  legendaryInk: 'irons_spellbooks:legendary_ink',
  blankRune: 'irons_spellbooks:blank_rune',

  // === 东方道术: Magic From The East ===
  refinedJade: 'iss_magicfromtheeast:refined_jade_ingot',
  crystallizedSoul: 'iss_magicfromtheeast:crystallized_soul',

  // === 匠魂魔导书与法杖: Tinkers' Spellbooks ===
  arcaneStaff: 'tinkers_spellbooks:arcane_staff',
  modularSpellbook: 'tinkers_spellbooks:modular_spellbook',

  // === 灾变 Boss 战利品: L_Ender's Cataclysm ===
  ignitiumIngot: 'cataclysm:ignitium_ingot',
  witheriteIngot: 'cataclysm:witherite_ingot',
  cursiumIngot: 'cataclysm:cursium_ingot',

  // === 原版/通用 ===
  goldIngot: 'minecraft:gold_ingot',
  netheriteIngot: 'minecraft:netherite_ingot',
  netherStar: 'minecraft:nether_star'
}

// 辅助函数: 仅在物品ID真实存在时才注册配方，避免单个ID变动导致整个脚本报错
function allExist(ids) {
  return ids.every(id => Item.exists(id))
}

ServerEvents.recipes(event => {
  // ---------------------------------------------------------------------------
  // 1. 中期互锁: 奥术锭 (arcane_ingot) 需要西方奥术精华 + 东方精炼玉锭
  // ---------------------------------------------------------------------------
  if (allExist([IDS.arcaneIngot, IDS.arcaneEssence, IDS.refinedJade, IDS.goldIngot])) {
    event.remove({ output: IDS.arcaneIngot })
    event.shaped(IDS.arcaneIngot, [
      ' E ',
      'EJE',
      ' G '
    ], {
      E: IDS.arcaneEssence,
      J: IDS.refinedJade,
      G: IDS.goldIngot
    }).id('modpack:interlock/arcane_ingot')
  }

  // ---------------------------------------------------------------------------
  // 2. 进阶互锁: 秘银锭需要灵魂结晶（注意：秘银矿石熔炼出锭的原版途径未移除，
  //    玩家仍可挖矿烧锭绕过互锁，是否封死待整合包作者拍板）
  // ---------------------------------------------------------------------------
  if (allExist([IDS.mithrilIngot, IDS.arcaneIngot, IDS.crystallizedSoul, IDS.netheriteIngot])) {
    event.remove({ output: IDS.mithrilIngot, type: 'minecraft:crafting_shaped' })
    event.remove({ output: IDS.mithrilIngot, type: 'minecraft:crafting_shapeless' })
    event.shaped(IDS.mithrilIngot, [
      'ASA',
      'SNS',
      'ASA'
    ], {
      A: IDS.arcaneIngot,
      S: IDS.crystallizedSoul,
      N: IDS.netheriteIngot
    }).id('modpack:interlock/mithril_ingot')
  }

  // ---------------------------------------------------------------------------
  // 3. 墨水阶梯锁死: 传奇墨水绑定灾变 Boss 掉落物，逼玩家打 Boss 才能升满阶法术
  //    （原版炼金坩埚酿造传奇墨水的配方一并移除）
  // ---------------------------------------------------------------------------
  if (allExist([IDS.legendaryInk, IDS.epicInk, IDS.crystallizedSoul, IDS.ignitiumIngot])) {
    event.remove({ output: IDS.legendaryInk })
    event.shaped(IDS.legendaryInk, [
      ' C ',
      'EIE',
      ' C '
    ], {
      C: IDS.crystallizedSoul,
      E: IDS.epicInk,
      I: IDS.ignitiumIngot
    }).id('modpack:interlock/legendary_ink')
  }

  // ---------------------------------------------------------------------------
  // 4. 匠魂冶炼炉合金模板 (默认注释，使用 `/kubejs dump_registry fluid` 查好流体ID后启用)
  // ---------------------------------------------------------------------------
  /*
  event.custom({
    type: 'tconstruct:alloy',
    inputs: [
      { tag: 'forge:molten_gold', amount: 90 },
      { name: 'irons_spellbooks:molten_arcane', amount: 90 },
      { name: 'kubejs:molten_jade', amount: 90 }
    ],
    result: {
      fluid: 'tconstruct:molten_mithril',
      amount: 90
    },
    temperature: 1000
  }).id('modpack:smeltery/alloy_mithril')
  */

  console.info('[EastWest-Tinkers] east_west_interlock.js 加载完成')
})
