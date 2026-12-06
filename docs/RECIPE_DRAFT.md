# 饰品进化配方草案

> 材料 = 上一阶饰品，已经确定，不需要填。
> 额外素材 = 每一阶统一追加的硬通货，T1 六钻石、T2 六个下界合金锭、T3 六个下界合金块。
> 「条件」= 新配方要求玩家佩戴的计数饰品 + 需要达到的条件，由旧达成数据翻译而来。
> 「旧原文描述」来自被废弃的成就定义，仅供找叙事依据时参考。
> 原版统计（`stat` / `extraStats`）新系统不再读取，能在 19 个事件变体里找到对应的一律换掉。

## 总览

| 项目 | 数量 |
|---|---|
| 3rd 系列 | 12 |
| tdk 系列 | 12 |
| T1→T2 配方 | 24 |
| T2→T3 配方 | 24 |
| T1 根节点 | 24 |

---

## 3rd 系列

### aponia_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | aponia_to_shenzui_zhijian | `aponia` | `shenzui_zhijian` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:wither`） | 装备往世的苦囚，击杀凋灵 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | shenzui_zhijian_to_jielv | `shenzui_zhijian` | `jielv` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = shotgun（用霰弹枪）） | 装备往世的苦囚·命之契，使用霰弹枪击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### eden_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | eden_to_cuiyao_zhi_ge | `eden` | `cuiyao_zhi_ge` | `event_raid` ×5（击退袭击） | 装备伊甸之星，袭击胜利5次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | cuiyao_zhi_ge_to_huangjin | `cuiyao_zhi_ge` | `huangjin` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = pistol（用手枪）） | 装备吞噬之键，使用手枪击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### griseo_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | griseo_to_huishi_zhijuan | `griseo` | `huishi_zhijuan` | `event_fishing` ×200（钓上鱼） | 佩戴千界一乘，钓鱼达到200条 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | huishi_to_fanxing | `huishi_zhijuan` | `fanxing` | `event_survival_time` ×10800（连续存活 3 小时） | 鞘翅滑行距离达到25.565公里 | 6 × `minecraft:netherite_block`（下界合金块） |

### heaven_fire_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | summer_to_brahma | `summer_beach` | `brahma_beasts` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = pistol（用手枪）） | 佩戴凯文和天火劫灭，使用手枪击杀末影龙 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | brahma_to_salvation | `brahma_beasts` | `salvation` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = pistol（用手枪）） + 高度 `height.min` ≥200.0 | 佩戴无烬之剑和天火劫灭，使用手枪在Y>=200的高度击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### hua_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | hua_to_duchen_zhi_yu | `hua` | `duchen_zhi_yu` | `event_kill_wither` ×1（击杀凋零） | 装备羽渡尘，击杀凋灵 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | duchen_zhi_yu_to_fusheng | `duchen_zhi_yu` | `fusheng` | `event_kill_ender_dragon` ×1（击杀末影龙） | 装备凡尘难渡，击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### kalpas_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | kalpas_to_huajie_zhiyan | `kalpas` | `huajie_zhiyan` | `event_kill_wither` ×2（击杀凋灵） | 佩戴伊默尔，造成伤害达到50000并击杀凋灵 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | huajie_to_aomie | `huajie_zhiyan` | `aomie` | `event_kill_ender_dragon` ×1（击杀末影龙） + `event_kill` ×5000（击杀任意生物） | 佩戴支配之键，击杀怪物达到5000、承受伤害达到50000并击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### kosma_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | kosma_to_liming_zhi_shao | `kosma` | `liming_zhi_shao` | `event_kill` ×100（击杀任意生物） + 维度 `minecraft:the_end` | 装备地藏御魂，在末地击杀任意实体100次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | liming_zhi_shao_to_xuguang | `liming_zhi_shao` | `xuguang` | `event_kill_ender_dragon` ×1（击杀末影龙） | 装备侵蚀之键，击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### mebius_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | mebius_to_shijie_zhi_she | `mebius` | `shijie_zhi_she` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:wither`） | 装备往世的蛇影，击杀凋灵 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | shijie_zhi_she_to_wuxian | `shijie_zhi_she` | `wuxian` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = sniper（用狙击枪）） | 装备往世的蛇影·死之衣，使用狙击枪击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### pado_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | pado_philipis_to_lueji_zhi_shou | `pado_philipis` | `lueji_zhi_shou` | `event_kill` ×100（击杀任意生物） + 维度 `minecraft:the_end` | 装备往世的幻梦，在末地击杀任意实体100次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | lueji_zhi_shou_to_kongmeng | `lueji_zhi_shou` | `kongmeng` | `event_kill_ender_dragon` ×1（击杀末影龙） | 装备往世的幻梦·夜之瞳，击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### raven_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | xiora_to_raven | `xiora` | `raven` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = sniper（用狙击枪）） + 自身 `attacker.effects` = qi_xi_zhe_bi 或 invisibility（任一即可） | 佩戴希奥拉，隐身后使用狙击枪击杀末影龙 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | raven_to_island | `raven` | `island_boom_raven` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = sniper（用狙击枪）） + 距离 `distance.min` ≥100.0m | 佩戴渡鸦和涤罪七雷·雷鸣见，100米外使用狙击枪击杀末影龙 | 6 × `minecraft:netherite_block`（下界合金块） |

### su_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | su_to_juezhe | `su` | `juezhe` | `event_raid` ×10（击退袭击） | 佩戴万物休眠，赢得袭击达到10次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | juezhe_to_tianhui | `juezhe` | `tianhui` | `event_kill_ender_dragon` ×1（击杀末影龙） + 目标 `victim.healthMax` ≤8.0 | 佩戴停滞之键，击杀末影龙，血量低于4心 | 6 × `minecraft:netherite_block`（下界合金块） |

### vill_v_3rd

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | yuxi_zhixia_grant | `vill_v` | `yuxi_zhixia` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:wither`，`gunTypes` = rpg 或 mg（用火箭筒 / 机枪）） | 佩戴虚空万藏，使用重型武器击杀凋灵 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | luoxuan_grant | `yuxi_zhixia` | `luoxuan` | `event_survival_time` ×21600（连续存活 6 小时） | 佩戴启示之键存活6小时（死亡重置计数） | 6 × `minecraft:netherite_block`（下界合金块） |

---

## tdk 系列

### dizang_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | dizang_yuhun_to_qinshi_zhijian | `dizang_yuhun` | `qinshi_zhijian` | `event_kill` ×500（击杀任意生物） + 维度 `minecraft:the_nether` | 装备黎明之哨，在下界击杀任意实体500次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | yuhun_shixian_grant | `qinshi_zhijian` | `yuhun_shixian` | `event_kill_ender_dragon` ×1（击杀末影龙） | 获得御魂示现 | 6 × `minecraft:netherite_block`（下界合金块） |

### eden_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | eden_star_to_tuntian_zhijian | `eden_star` | `tuntian_zhijian` | `event_gunkill` ×100（枪械击杀，维度 `dimension` = minecraft:the_nether，`gunTypes` = pistol（用手枪）） | 装备璀耀之歌，使用手枪击杀下界生物100次（僵尸猪灵/凋灵骷髅/恶魂/烈焰人/岩浆怪） | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | qidian_chonggou_grant | `tuntian_zhijian` | `qidian_chonggou` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = pistol（用手枪）） | 获得第三额定功率·奇点重构 | 6 × `minecraft:netherite_block`（下界合金块） |

### heaven_fire_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | judgment_to_apocalypse | `heaven_fire_judgment` | `heaven_fire_apocalypse` | `event_kill` ×100（击杀任意生物） | 佩戴天火圣裁，流血结算未死亡 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | heaven_fire_apocalypse_endless | `heaven_fire_apocalypse` | `heaven_fire_apocalypse_endless` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = pistol（用手枪）） + 高度 `height.min` ≥200.0 | 获得天火劫灭·无烬终焉 | 6 × `minecraft:netherite_block`（下界合金块） |

### huanmeng_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | wangshi_de_huanmeng_to_ye_zhi_tong | `wangshi_de_huanmeng` | `ye_zhi_tong` | `event_kill` ×300（击杀任意生物） + 维度 `minecraft:the_nether` | 装备掠集之兽，在下界击杀任意实体300次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | la_zhi_yan_grant | `ye_zhi_tong` | `la_zhi_yan` | `event_kill_ender_dragon` ×1（击杀末影龙） | 获得拉之眼 | 6 × `minecraft:netherite_block`（下界合金块） |

### imer_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | imer_to_dominance_key | `imer` | `dominance_key` | `event_kill` ×1000（击杀任意生物） | 佩戴坏劫之焱，击杀生物达到1000 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | meta_morph_grant | `dominance_key` | `meta_morph` | `event_kill_ender_dragon` ×1（击杀末影龙） + `event_kill` ×5000（击杀任意生物） | 获得Meta-Morph | 6 × `minecraft:netherite_block`（下界合金块） |

### kuqiu_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | wangshi_de_kuqiu_to_wangshi_de_kuqiu_mingzhiqi | `wangshi_de_kuqiu` | `wangshi_de_kuqiu_mingzhiqi` | `event_raid` ×5（击退袭击） | 装备深罪之槛，袭击胜利5次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | shenen_jiejie_grant | `wangshi_de_kuqiu_mingzhiqi` | `shenen_jiejie` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = shotgun（用霰弹枪）） | 获得第零额定功率·神恩结界 | 6 × `minecraft:netherite_block`（下界合金块） |

### qianjie_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | qianjie_to_yongjie_zhijian | `qianjie_yicheng` | `yongjie_zhijian` | `event_dimension_visit` + NBT `{"dimension": "minecraft:the_end"}`（在 `minecraft:the_end` 佩戴过） | 佩戴绘世之卷，访问末地 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | shijie_fanyan_grant | `yongjie_zhijian` | `shijie_fanyan` | `event_survival_time` ×10800（连续存活 3 小时） | 获得千界一乘·视界反演 | 6 × `minecraft:netherite_block`（下界合金块） |

### seven_thunders_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | thunder_seen | `seven_thunders` | `seven_thunders_thunder_seen` | `event_headshot` ×10（爆头击杀，`gunTypes` = sniper（用狙击枪）） | 佩戴涤罪七雷，使用狙击枪爆头击杀任意实体10次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | judgement_key | `seven_thunders_thunder_seen` | `judgement_key` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = sniper（用狙击枪）） + 距离 `distance.min` ≥100.0m | 获得裁决之键 | 6 × `minecraft:netherite_block`（下界合金块） |

### sheying_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | wangshi_de_sheying_to_si_zhi_yi | `wangshi_de_sheying` | `si_zhi_yi` | `event_gunkill` ×125（枪械击杀，维度 `dimension` = minecraft:the_nether，`gunTypes` = sniper（用狙击枪）） | 装备噬界之蛇，使用狙击枪击杀下界生物125次（僵尸猪灵/凋灵骷髅/恶魂/烈焰人/岩浆怪） | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | shesha_grant | `si_zhi_yi` | `shesha` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = sniper（用狙击枪）） | 获得舍沙 | 6 × `minecraft:netherite_block`（下界合金块） |

### wanwu_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | wanwu_xiumian_to_tingzhi_zhijian | `wanwu_xiumian` | `tingzhi_zhijian` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:wither`，`gunTypes` = rifle（用步枪）） | 佩戴觉者，使用步枪击杀凋灵 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | tingzhi_zhijian_to_yinguo_zhuanlun | `tingzhi_zhijian` | `yinguo_zhuanlun` | `event_kill_ender_dragon` ×1（击杀末影龙） + 目标 `victim.healthMax` ≤8.0 | 获得因果转轮 | 6 × `minecraft:netherite_block`（下界合金块） |

### xukong_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | qishi_zhijian_grant | `xukong_wancang` | `qishi_zhijian` | `event_gunkill` ×1（枪械击杀，`target: entity:minecraft:ender_dragon`，`gunTypes` = rpg 或 mg（用火箭筒 / 机枪）） | 佩戴愚戏之匣，使用重型武器击杀末影龙 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | xukong_wancang_yzth_grant | `qishi_zhijian` | `xukong_wancang_yzth` | `event_survival_time` ×21600（连续存活 6 小时） | 获得虚空万藏·雨众天华 | 6 × `minecraft:netherite_block`（下界合金块） |

### yuduchen_tdk

| 阶 | 成就 | 材料 | 产物 | 条件 | 旧原文描述 | 额外素材 |
|---|---|---|---|---|---|---|
| T1→T2 | yuduchen_to_fanchen_nandu | `yuduchen` | `fanchen_nandu` | `event_kill` ×500（击杀任意生物） + 维度 `minecraft:the_nether` | 装备渡尘之羽，在下界击杀任意实体500次 | 6 × `minecraft:netherite_ingot`（下界合金锭） |
| T2→T3 | bushi_shiwu_grant | `fanchen_nandu` | `bushi_shiwu` | `event_kill_ender_dragon` ×1（击杀末影龙） | 获得不识时务 | 6 × `minecraft:netherite_block`（下界合金块） |

---

## 24 条 T1 根节点

| 系列 | T1 饰品 | 中心 target | 基座材料 | 条件饰品一 | 条件饰品二 | 旧原文描述 |
|---|---|---|---|---|---|---|
| aponia_3rd | `aponia` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_gunkill` ×50（枪械击杀，`gunTypes` = shotgun（用霰弹枪）） + 维度 `minecraft:overworld` | `event_mine` ×100（挖掘方块） | 在主世界用霰弹枪击杀任意实体50次 |
| dizang_tdk | `dizang_yuhun` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill` ×300（击杀任意生物） + 维度 `minecraft:the_nether` | `event_survival_time` ×1800（连续存活 30 分钟） | 装备科斯魔，在下界击杀任意实体300次 |
| eden_3rd | `eden` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_gunkill` ×50（枪械击杀，`gunTypes` = pistol（用手枪）） + 维度 `minecraft:overworld` | `event_kill_taller` ×10（击杀比自己高的生物） | 在主世界用手枪击杀任意实体50次 |
| eden_tdk | `eden_star` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_trade` ×200（与村民交易） | `event_kill_shorter` ×10（击杀比自己矮的生物） | 装备伊甸，与村民交易200次 |
| griseo_3rd | `griseo` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_breed` ×200（繁殖动物） | `event_kill_arthropod` ×20（击杀节肢动物） | 繁殖动物达到200次 |
| heaven_fire_3rd | `summer_beach` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill_wither` ×1（击杀凋零，且击杀时自身 `attacker.healthMin` ≥10） | `event_kill_illager` ×5（击杀灾厄村民） | 佩戴天火圣裁，被凋灵击杀 |
| heaven_fire_tdk | `heaven_fire_judgment` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_gunkill` ×100（枪械击杀，`target: entity:minecraft:wither_skeleton`，`gunTypes` = pistol（用手枪）） | `event_mine` ×100（挖掘方块） | 使用手枪击杀凋零骷髅100次 |
| hua_3rd | `hua` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill` ×200（击杀任意生物） + 维度 `minecraft:overworld` | `event_survival_time` ×1800（连续存活 30 分钟） | 在主世界击杀任意实体200次 |
| huanmeng_tdk | `wangshi_de_huanmeng` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_fish_eaten` ×333（吃鱼） | `event_kill_taller` ×10（击杀比自己高的生物） | 装备帕朵菲利斯，食用鱼类食物333次 |
| imer_tdk | `imer` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill` ×30（击杀任意生物） + 维度 `minecraft:the_nether` | `event_kill_shorter` ×10（击杀比自己矮的生物） | 佩戴千劫，承受伤害达到10000，并在下界击杀任意实体30次 |
| kalpas_3rd | `kalpas` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill_undead` ×30（击杀亡灵） | `event_kill_arthropod` ×20（击杀节肢动物） | 造成伤害达到10000，并击杀30只亡灵生物 |
| kosma_3rd | `kosma` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill` ×200（击杀任意生物） + 维度 `minecraft:overworld` | `event_kill_illager` ×5（击杀灾厄村民） | 在主世界击杀任意实体200次 |
| kuqiu_tdk | `wangshi_de_kuqiu` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill` ×200（击杀僵尸，`target: entity:minecraft:zombie`） | `event_mine` ×100（挖掘方块） | 装备阿波尼亚，击杀僵尸200只 |
| mebius_3rd | `mebius` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_gunkill` ×40（枪械击杀，`gunTypes` = sniper（用狙击枪）） + 维度 `minecraft:overworld` | `event_survival_time` ×1800（连续存活 30 分钟） | 在主世界用狙击枪击杀任意实体40次 |
| pado_3rd | `pado_philipis` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_fishing` ×333（钓上鱼） | `event_kill_taller` ×10（击杀比自己高的生物） | 钓鱼333次 |
| qianjie_tdk | `qianjie_yicheng` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_dimension_visit` + NBT `{"dimension": "minecraft:the_nether"}`（在 `minecraft:the_nether` 佩戴过） | `event_kill_shorter` ×10（击杀比自己矮的生物） | 佩戴格蕾修，访问下界 |
| raven_3rd | `xiora` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_headshot` ×10（爆头击杀，`gunTypes` = sniper（用狙击枪）） + 自身 `attacker.effects` = qi_xi_zhe_bi 或 invisibility（任一即可） | `event_kill_arthropod` ×20（击杀节肢动物） | 佩戴涤罪七雷，隐身后使用狙击枪爆头击杀任意实体10次 |
| seven_thunders_tdk | `seven_thunders` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_headshot` ×30（爆头击杀） | `event_kill_illager` ×5（击杀灾厄村民） | 爆头击杀任意实体30次 |
| sheying_tdk | `wangshi_de_sheying` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_gunkill` ×25（枪械击杀，维度 `dimension` = minecraft:the_nether，`gunTypes` = sniper（用狙击枪）） | `event_mine` ×100（挖掘方块） | 装备梅比乌斯，使用狙击枪击杀下界生物25次（僵尸猪灵/凋灵骷髅/恶魂/烈焰人/岩浆怪） |
| su_3rd | `su` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_gunkill` ×100（枪械击杀，`target: mob_type:undead`，`gunTypes` = rifle（用步枪）） | `event_survival_time` ×1800（连续存活 30 分钟） | 使用步枪击杀亡灵生物100次 |
| vill_v_3rd | `vill_v` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_craft` ×1200（合成物品） | `event_kill_taller` ×10（击杀比自己高的生物） | 合成物品达到1200次 |
| wanwu_tdk | `wanwu_xiumian` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_kill` ×100（击杀僵尸村民，`target: entity:minecraft:zombie_villager`） | `event_kill_shorter` ×10（击杀比自己矮的生物） | 佩戴苏，治愈僵尸村民达到20次 |
| xukong_tdk | `xukong_wancang` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_trade` ×200（与村民交易） | `event_kill_arthropod` ×20（击杀节肢动物） | 佩戴维尔薇，与村民交易达到200次 |
| yuduchen_tdk | `yuduchen` | `minecraft:netherite_ingot` | 6 × `minecraft:diamond`（钻石） | `event_raid` ×2（击退袭击） | `event_kill_illager` ×5（击杀灾厄村民） | 装备华，袭击胜利2次 |
