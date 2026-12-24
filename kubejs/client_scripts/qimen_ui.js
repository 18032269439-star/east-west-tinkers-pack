// 放置路径: kubejs/client_scripts/qimen_ui.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.6.5)
// 说明: 定盘 Tooltip（平时简洁、Shift 展开参数与获取途径）+ JEI 说明页。
// 奇门粒子画在半径 6.5 格外环、避开脚底约 1.4 格的法阵渲染，可与
// Iron's Spell : Magic Circle 等脚底法阵 mod 共存；若觉光污染，把
// server_scripts/qimen_logic.js 顶部的 QIMEN_PARTICLE_MODE 改为 'light'。

ItemEvents.tooltip(event => {
  event.addAdvanced('kubejs:qimen_compass', (item, advanced, text) => {
    text.add(Text.of('§6「拨转四盘 · 我即方位」'))
    text.add(Text.of('§7右键消耗此盘，永久解锁 §6风后奇门'))
    text.add(Text.of('§7解锁后按住技能轮盘键，选取释放'))
    if (Client.isShiftDown()) {
      text.add(Text.of('§7持续 §f60 秒§7，冷却 §f25 秒§7（收起后计算）'))
      text.add(Text.of('§b定中宫§7：阵内暂时解除命石异系减伤惩罚'))
      text.add(Text.of('§b乱金柝§7：半径 7 格内敌对生物缓慢 II + 虚弱 I'))
      text.add(Text.of('§8获取：Boss 低概率掉落 / 终局合成 /'))
      text.add(Text.of('§8首次定命史诗或极致时 0~5% 随机判定（只一次机会）'))
    } else {
      text.add(Text.of('§8按住 Shift 查看参数与获取途径'))
    }
  })
})

JEIEvents.information(event => {
  event.addItem('kubejs:qimen_compass', [
    Text.of('§6【风后奇门·定盘】§f右键消耗定盘，永久解锁「风后奇门」能力；解锁后按住技能轮盘键选取释放，阵法跟随玩家。'),
    Text.of('§f持续 60 秒，冷却 25 秒（阵法结束或提前收起后开始计算）。'),
    Text.of('§f定中宫：阵内暂时解除命石的异系减伤惩罚（本系增伤照常保留）。乱金柝：半径 7 格内敌对生物缓慢 II + 虚弱 I，玩家与宠物豁免。'),
    Text.of('§f获取途径：①Boss 低概率掉落（灾变五 Boss 3%~8%、太阳酋长 2.5%、霜巨人 1.5%、南瓜领主 2%）；②终局合成；③首次定命抽到史诗或极致时，在 0~5% 之间随机抽取概率判定，机会只消耗一次。'),
    Text.of('§7也可用指令 /qimen toggle 展开/收起，/qimen status 查看状态。')
  ])
})
