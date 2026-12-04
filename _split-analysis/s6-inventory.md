# S6 盘点：进化链 / 成就 / 相关数据（旧 → 新）

> 本文件由 `_split-analysis/s6-tools/gen_inventory.py` 实读旧工程生成，不含任何推测。
> 旧工程根：`D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios`（只读）
> 新工程根：`D:\Mods Engineering\TccMods\1.20.1\xlvergilbaubles`

## 0. 与 WORKBREAKDOWN 的偏差（实测更正）

| WBS 记录 | 本次实测 | 说明 |
|---|---|---|
| `reward.type==evolve` 37 条 | **36 条** | 逐条枚举见 §2.2 |
| `linkedEvolves` 14 条 | **12 条** | 分布在 12 个 evolve 条目里 |
| achievement_definitions 74 条 | **73 条** | grant 24 / evolve 36 / 无 reward 13 |
| advancement 75 份 | **75 份** | 与旧目录实读一致 |

## 1. 旧工程 advancement 盘点（`data/tcc/advancements`，75 份，扁平）

### 1.1 criteria / trigger 用量

**75 份全部只有 1 个 criterion**，且只有两种 trigger：

| trigger | 份数 | 说明 |
|---|---|---|
| `minecraft:impossible` | 73 | 唯一 criterion 名 `step_1`；**由模组代码 `player.getAdvancements().award(adv, "step_1")` 授予**，不依赖任何原版条件 |
| `minecraft:tick` | 2（tcc_root、zhen_wo_series） | 树根，登录即自动完成，用来点亮 UI |

→ **结论：不需要注册任何自定义 `CriteriaTrigger`。** 旧工程的 13 种 trigger 名（`gun_kill`/`living_death`/…）是 **模组自己的成就触发类型**，住在 `achievement_definitions.json` 的 `trigger` 字段里，由 `evolution/` 包下的 Forge 事件处理器消费后再 `award()`，与原版 `CriteriaTrigger` 无关。

### 1.2 逐文件 parent / icon / frame

| # | advancement | parent | icon（旧物品 id） | frame |
|---|---|---|---|---|
| 1 | `tcc:aponia_grant` | `tcc:zhen_wo_series` | `tcc:aponia` | task |
| 2 | `tcc:aponia_to_shenzui_zhijian` | `tcc:wangshi_de_kuqiu_grant` | `tcc:shenzui_zhijian` | goal |
| 3 | `tcc:brahma_to_salvation` | `tcc:summer_to_brahma` | `tcc:salvation` | goal |
| 4 | `tcc:bushi_shiwu_grant` | `tcc:hua_to_duchen_zhi_yu` | `tcc:bushi_shiwu` | goal |
| 5 | `tcc:cuiyao_zhi_ge_to_huangjin` | `tcc:eden_star_to_tuntian_zhijian` | `tcc:huangjin` | challenge |
| 6 | `tcc:dizang_yuhun_grant` | `tcc:kosma_grant` | `tcc:dizang_yuhun` | goal |
| 7 | `tcc:dizang_yuhun_to_qinshi_zhijian` | `tcc:kosma_to_liming_zhi_shao` | `tcc:qinshi_zhijian` | goal |
| 8 | `tcc:duchen_zhi_yu_to_fusheng` | `tcc:yuduchen_to_fanchen_nandu` | `tcc:fusheng` | challenge |
| 9 | `tcc:eden_grant` | `tcc:zhen_wo_series` | `tcc:eden` | task |
| 10 | `tcc:eden_star_grant` | `tcc:eden_grant` | `tcc:eden_star` | goal |
| 11 | `tcc:eden_star_to_tuntian_zhijian` | `tcc:eden_to_cuiyao_zhi_ge` | `tcc:tuntian_zhijian` | goal |
| 12 | `tcc:eden_to_cuiyao_zhi_ge` | `tcc:eden_star_grant` | `tcc:cuiyao_zhi_ge` | goal |
| 13 | `tcc:griseo_grant` | `tcc:zhen_wo_series` | `tcc:griseo` | goal |
| 14 | `tcc:griseo_to_huishi_zhijuan` | `tcc:qianjie_yicheng_grant` | `tcc:huishi_zhijuan` | goal |
| 15 | `tcc:heaven_fire_apocalypse_endless` | `tcc:summer_to_brahma` | `tcc:heaven_fire_apocalypse_endless` | goal |
| 16 | `tcc:heaven_fire_judgment` | `tcc:zhen_wo_series` | `tcc:heaven_fire_judgment` | goal |
| 17 | `tcc:hua_grant` | `tcc:zhen_wo_series` | `tcc:hua` | task |
| 18 | `tcc:hua_to_duchen_zhi_yu` | `tcc:yuduchen_grant` | `tcc:duchen_zhi_yu` | goal |
| 19 | `tcc:huajie_to_aomie` | `tcc:imer_to_dominance_key` | `tcc:aomie` | challenge |
| 20 | `tcc:huishi_to_fanxing` | `tcc:qianjie_to_yongjie_zhijian` | `tcc:fanxing` | challenge |
| 21 | `tcc:imer_grant` | `tcc:kalpas_grant` | `tcc:imer` | goal |
| 22 | `tcc:imer_to_dominance_key` | `tcc:kalpas_to_huajie_zhiyan` | `tcc:dominance_key` | goal |
| 23 | `tcc:judgement_key` | `tcc:xiora_to_raven` | `tcc:judgement_key` | goal |
| 24 | `tcc:judgment_to_apocalypse` | `tcc:summer_beach_grant` | `tcc:heaven_fire_apocalypse` | goal |
| 25 | `tcc:juezhe_to_tianhui` | `tcc:wanwu_xiumian_to_tingzhi_zhijian` | `tcc:tianhui` | challenge |
| 26 | `tcc:kalpas_grant` | `tcc:zhen_wo_series` | `tcc:kalpas` | goal |
| 27 | `tcc:kalpas_to_huajie_zhiyan` | `tcc:imer_grant` | `tcc:huajie_zhiyan` | goal |
| 28 | `tcc:kosma_grant` | `tcc:zhen_wo_series` | `tcc:kosma` | task |
| 29 | `tcc:kosma_to_liming_zhi_shao` | `tcc:dizang_yuhun_grant` | `tcc:liming_zhi_shao` | goal |
| 30 | `tcc:la_zhi_yan_grant` | `tcc:pado_philipis_to_lueji_zhi_shou` | `tcc:la_zhi_yan` | goal |
| 31 | `tcc:liming_zhi_shao_to_xuguang` | `tcc:dizang_yuhun_to_qinshi_zhijian` | `tcc:xuguang` | challenge |
| 32 | `tcc:lueji_zhi_shou_to_kongmeng` | `tcc:wangshi_de_huanmeng_to_ye_zhi_tong` | `tcc:kongmeng` | challenge |
| 33 | `tcc:luoxuan_grant` | `tcc:qishi_zhijian_grant` | `tcc:luoxuan` | challenge |
| 34 | `tcc:mebius_grant` | `tcc:zhen_wo_series` | `tcc:mebius` | task |
| 35 | `tcc:mebius_to_shijie_zhi_she` | `tcc:wangshi_de_sheying_grant` | `tcc:shijie_zhi_she` | goal |
| 36 | `tcc:meta_morph_grant` | `tcc:imer_to_dominance_key` | `tcc:meta_morph` | goal |
| 37 | `tcc:my_island` | `tcc:zhen_wo_series` | `tcc:seven_thunders` | task |
| 38 | `tcc:pado_philipis_grant` | `tcc:zhen_wo_series` | `tcc:pado_philipis` | task |
| 39 | `tcc:pado_philipis_to_lueji_zhi_shou` | `tcc:wangshi_de_huanmeng_grant` | `tcc:lueji_zhi_shou` | goal |
| 40 | `tcc:qianjie_to_yongjie_zhijian` | `tcc:griseo_to_huishi_zhijuan` | `tcc:yongjie_zhijian` | goal |
| 41 | `tcc:qianjie_yicheng_grant` | `tcc:griseo_grant` | `tcc:qianjie_yicheng` | goal |
| 42 | `tcc:qidian_chonggou_grant` | `tcc:eden_to_cuiyao_zhi_ge` | `tcc:qidian_chonggou` | goal |
| 43 | `tcc:qishi_zhijian_grant` | `tcc:yuxi_zhixia_grant` | `tcc:qishi_zhijian` | goal |
| 44 | `tcc:raven_to_island` | `tcc:xiora_to_raven` | `tcc:island_boom_raven` | challenge |
| 45 | `tcc:shenen_jiejie_grant` | `tcc:aponia_to_shenzui_zhijian` | `tcc:shenen_jiejie` | goal |
| 46 | `tcc:shenzui_zhijian_to_jielv` | `tcc:wangshi_de_kuqiu_to_wangshi_de_kuqiu_mingzhiqi` | `tcc:jielv` | challenge |
| 47 | `tcc:shesha_grant` | `tcc:mebius_to_shijie_zhi_she` | `tcc:shesha` | goal |
| 48 | `tcc:shijie_fanyan_grant` | `tcc:qianjie_to_yongjie_zhijian` | `tcc:shijie_fanyan` | goal |
| 49 | `tcc:shijie_zhi_she_to_wuxian` | `tcc:wangshi_de_sheying_to_si_zhi_yi` | `tcc:wuxian` | challenge |
| 50 | `tcc:su_grant` | `tcc:zhen_wo_series` | `tcc:su` | goal |
| 51 | `tcc:su_to_juezhe` | `tcc:wanwu_xiumian_grant` | `tcc:juezhe` | goal |
| 52 | `tcc:summer_beach_grant` | `tcc:heaven_fire_judgment` | `tcc:summer_beach` | goal |
| 53 | `tcc:summer_to_brahma` | `tcc:judgment_to_apocalypse` | `tcc:brahma_beasts` | goal |
| 54 | `tcc:tcc_root` | —（树根） | `tcc:soldier_basic_tag` | task |
| 55 | `tcc:thunder_seen` | `tcc:xiora_mission` | `tcc:seven_thunders_thunder_seen` | task |
| 56 | `tcc:tingzhi_zhijian_to_yinguo_zhuanlun` | `tcc:wanwu_xiumian_to_tingzhi_zhijian` | `tcc:yinguo_zhuanlun` | goal |
| 57 | `tcc:vill_v_grant` | `tcc:zhen_wo_series` | `tcc:vill_v` | goal |
| 58 | `tcc:wangshi_de_huanmeng_grant` | `tcc:pado_philipis_grant` | `tcc:wangshi_de_huanmeng` | goal |
| 59 | `tcc:wangshi_de_huanmeng_to_ye_zhi_tong` | `tcc:pado_philipis_to_lueji_zhi_shou` | `tcc:ye_zhi_tong` | goal |
| 60 | `tcc:wangshi_de_kuqiu_grant` | `tcc:aponia_grant` | `tcc:wangshi_de_kuqiu` | goal |
| 61 | `tcc:wangshi_de_kuqiu_to_wangshi_de_kuqiu_mingzhiqi` | `tcc:aponia_to_shenzui_zhijian` | `tcc:wangshi_de_kuqiu_mingzhiqi` | goal |
| 62 | `tcc:wangshi_de_sheying_grant` | `tcc:mebius_grant` | `tcc:wangshi_de_sheying` | goal |
| 63 | `tcc:wangshi_de_sheying_to_si_zhi_yi` | `tcc:mebius_to_shijie_zhi_she` | `tcc:si_zhi_yi` | goal |
| 64 | `tcc:wanwu_xiumian_grant` | `tcc:su_grant` | `tcc:wanwu_xiumian` | goal |
| 65 | `tcc:wanwu_xiumian_to_tingzhi_zhijian` | `tcc:su_to_juezhe` | `tcc:tingzhi_zhijian` | goal |
| 66 | `tcc:xiora_mission` | `tcc:my_island` | `tcc:xiora` | goal |
| 67 | `tcc:xiora_to_raven` | `tcc:xiora_mission` | `tcc:raven` | goal |
| 68 | `tcc:xukong_wancang_grant` | `tcc:vill_v_grant` | `tcc:xukong_wancang` | goal |
| 69 | `tcc:xukong_wancang_yzth_grant` | `tcc:qishi_zhijian_grant` | `tcc:xukong_wancang_yzth` | goal |
| 70 | `tcc:yuduchen_grant` | `tcc:hua_grant` | `tcc:yuduchen` | goal |
| 71 | `tcc:yuduchen_to_fanchen_nandu` | `tcc:hua_to_duchen_zhi_yu` | `tcc:fanchen_nandu` | goal |
| 72 | `tcc:yuhun_shixian_grant` | `tcc:kosma_to_liming_zhi_shao` | `tcc:yuhun_shixian` | goal |
| 73 | `tcc:yuxi_zhixia_grant` | `tcc:xukong_wancang_grant` | `tcc:yuxi_zhixia` | goal |
| 74 | `tcc:zhen_wo` | `tcc:tcc_root` | `tcc:zhen_wo` | challenge |
| 75 | `tcc:zhen_wo_series` | `tcc:tcc_root` | `tcc:heiyuan_baihua` | task |

树根 2 个：`tcc:tcc_root`（无 parent）、`tcc:zhen_wo_series`（parent = `tcc:tcc_root`）。全部 75 份的 parent 都指向本目录内的另一份，无跨目录外链。

### 1.3 icon 物品 id 的归属（决定改指新 id 的方式）

| 类别 | 份数 | 处理方式 |
|---|---|---|
| icon 是 74 个变体 id 之一 | 74 | 变体定义里带 `icon` 字段（= 宿主物品 id），据此改指 `xlvergilbaubles:<宿主>` |
| icon 不是变体 id | 1 | 逐条改指（见下表） |

| icon（旧） | 出现处 | 新 icon |
|---|---|---|
| `tcc:soldier_basic_tag` | `tcc_root` | 见 §5.3 |

## 2. `tcc_defaults/achievement_definitions.json`（69 231 字节，73 条）

### 2.1 schema

顶层 `{"achievements": { "<advancement id>": {…} }}`，**key 就是 advancement id**（旧命名空间 `tcc:`）。每条字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `enabled` | bool | 关掉后整条不参与判定 |
| `display` | obj | `title{zh_cn,en_us}` / `description{zh_cn,en_us}` / `icon` / `frame` / `hidden`（**与 advancement 文件里的 display 重复**，仅给客户端进度 tooltip 用） |
| `parent` | string | 上一级 advancement id（与 advancement 文件的 `parent` 一致） |
| `trigger` | string | 模组触发类型，见 §2.4 |
| `playerKilled` | bool | 仅 `living_death` 用：true = 只算玩家击杀 |
| `conditions` | obj/null | 见下 |
| `prerequisites` | string[] | 前置成就，全部完成才允许授予 |
| `reward` | obj/null | 见下 |

`conditions` 子字段：`kills[]{entity,nbt[],criteria_count}`、`equippedCurios[]`、`requiredEffects[]`、`holdingGunTypes[]`、`minDistance`、`attributes[]{attribute,comparator,value}`、`killer`、`mode`("and")、`stat`、`criteria_count`、`biome`、`dimension`、`extraStats[]{stat,criteria_count}`、`healthMin`、`healthMax`、`minHeight`。

`reward` 子字段：`type`("grant"|"evolve")、`item`、`to`、`overflowMode`("INVENTORY_THEN_DROP")、`bindToPlayer`、`linkedEvolves[]{item,to}`、`autoAchievements[]`。

### 2.2 进化定义全表（driver = advancement 达成）

| # | achievement | 源变体 | 目标变体 | bind | linkedEvolves |
|---|---|---|---|---|---|
| 1 | `tcc:aponia_to_shenzui_zhijian` | `tcc:aponia` | `tcc:shenzui_zhijian` | True | — |
| 2 | `tcc:brahma_to_salvation` | `tcc:brahma_beasts` | `tcc:salvation` | None | tcc:heaven_fire_apocalypse → tcc:heaven_fire_apocalypse_endless |
| 3 | `tcc:cuiyao_zhi_ge_to_huangjin` | `tcc:cuiyao_zhi_ge` | `tcc:huangjin` | True | tcc:tuntian_zhijian → tcc:qidian_chonggou |
| 4 | `tcc:dizang_yuhun_to_qinshi_zhijian` | `tcc:dizang_yuhun` | `tcc:qinshi_zhijian` | True | — |
| 5 | `tcc:duchen_zhi_yu_to_fusheng` | `tcc:duchen_zhi_yu` | `tcc:fusheng` | True | tcc:fanchen_nandu → tcc:bushi_shiwu |
| 6 | `tcc:eden_star_to_tuntian_zhijian` | `tcc:eden_star` | `tcc:tuntian_zhijian` | True | — |
| 7 | `tcc:eden_to_cuiyao_zhi_ge` | `tcc:eden` | `tcc:cuiyao_zhi_ge` | True | — |
| 8 | `tcc:griseo_to_huishi_zhijuan` | `tcc:griseo` | `tcc:huishi_zhijuan` | True | — |
| 9 | `tcc:hua_to_duchen_zhi_yu` | `tcc:hua` | `tcc:duchen_zhi_yu` | True | — |
| 10 | `tcc:huajie_to_aomie` | `tcc:huajie_zhiyan` | `tcc:aomie` | True | tcc:dominance_key → tcc:meta_morph |
| 11 | `tcc:huishi_to_fanxing` | `tcc:huishi_zhijuan` | `tcc:fanxing` | True | tcc:yongjie_zhijian → tcc:shijie_fanyan |
| 12 | `tcc:imer_to_dominance_key` | `tcc:imer` | `tcc:dominance_key` | True | — |
| 13 | `tcc:judgment_to_apocalypse` | `tcc:heaven_fire_judgment` | `tcc:heaven_fire_apocalypse` | None | — |
| 14 | `tcc:juezhe_to_tianhui` | `tcc:juezhe` | `tcc:tianhui` | True | tcc:tingzhi_zhijian → tcc:yinguo_zhuanlun |
| 15 | `tcc:kalpas_to_huajie_zhiyan` | `tcc:kalpas` | `tcc:huajie_zhiyan` | True | — |
| 16 | `tcc:kosma_to_liming_zhi_shao` | `tcc:kosma` | `tcc:liming_zhi_shao` | True | — |
| 17 | `tcc:liming_zhi_shao_to_xuguang` | `tcc:liming_zhi_shao` | `tcc:xuguang` | True | tcc:qinshi_zhijian → tcc:yuhun_shixian |
| 18 | `tcc:lueji_zhi_shou_to_kongmeng` | `tcc:lueji_zhi_shou` | `tcc:kongmeng` | True | tcc:ye_zhi_tong → tcc:la_zhi_yan |
| 19 | `tcc:luoxuan_grant` | `tcc:yuxi_zhixia` | `tcc:luoxuan` | True | tcc:qishi_zhijian → tcc:xukong_wancang_yzth |
| 20 | `tcc:mebius_to_shijie_zhi_she` | `tcc:mebius` | `tcc:shijie_zhi_she` | True | — |
| 21 | `tcc:pado_philipis_to_lueji_zhi_shou` | `tcc:pado_philipis` | `tcc:lueji_zhi_shou` | True | — |
| 22 | `tcc:qianjie_to_yongjie_zhijian` | `tcc:qianjie_yicheng` | `tcc:yongjie_zhijian` | True | — |
| 23 | `tcc:qishi_zhijian_grant` | `tcc:xukong_wancang` | `tcc:qishi_zhijian` | True | — |
| 24 | `tcc:raven_to_island` | `tcc:raven` | `tcc:island_boom_raven` | True | tcc:seven_thunders_thunder_seen → tcc:judgement_key |
| 25 | `tcc:shenzui_zhijian_to_jielv` | `tcc:shenzui_zhijian` | `tcc:jielv` | True | tcc:wangshi_de_kuqiu_mingzhiqi → tcc:shenen_jiejie |
| 26 | `tcc:shijie_zhi_she_to_wuxian` | `tcc:shijie_zhi_she` | `tcc:wuxian` | True | tcc:si_zhi_yi → tcc:shesha |
| 27 | `tcc:su_to_juezhe` | `tcc:su` | `tcc:juezhe` | False | — |
| 28 | `tcc:summer_to_brahma` | `tcc:summer_beach` | `tcc:brahma_beasts` | None | — |
| 29 | `tcc:thunder_seen` | `tcc:seven_thunders` | `tcc:seven_thunders_thunder_seen` | True | — |
| 30 | `tcc:wangshi_de_huanmeng_to_ye_zhi_tong` | `tcc:wangshi_de_huanmeng` | `tcc:ye_zhi_tong` | True | — |
| 31 | `tcc:wangshi_de_kuqiu_to_wangshi_de_kuqiu_mingzhiqi` | `tcc:wangshi_de_kuqiu` | `tcc:wangshi_de_kuqiu_mingzhiqi` | True | — |
| 32 | `tcc:wangshi_de_sheying_to_si_zhi_yi` | `tcc:wangshi_de_sheying` | `tcc:si_zhi_yi` | True | — |
| 33 | `tcc:wanwu_xiumian_to_tingzhi_zhijian` | `tcc:wanwu_xiumian` | `tcc:tingzhi_zhijian` | False | — |
| 34 | `tcc:xiora_to_raven` | `tcc:xiora` | `tcc:raven` | True | — |
| 35 | `tcc:yuduchen_to_fanchen_nandu` | `tcc:yuduchen` | `tcc:fanchen_nandu` | True | — |
| 36 | `tcc:yuxi_zhixia_grant` | `tcc:vill_v` | `tcc:yuxi_zhixia` | True | — |

主链 36 + 联动 12 = **48 条进化边**。

### 2.3 grant 奖励（24 条）

| achievement | item | bindToPlayer | overflowMode |
|---|---|---|---|
| `tcc:aponia_grant` | `tcc:aponia` | True | INVENTORY_THEN_DROP |
| `tcc:dizang_yuhun_grant` | `tcc:dizang_yuhun` | True | INVENTORY_THEN_DROP |
| `tcc:eden_grant` | `tcc:eden` | True | INVENTORY_THEN_DROP |
| `tcc:eden_star_grant` | `tcc:eden_star` | True | INVENTORY_THEN_DROP |
| `tcc:griseo_grant` | `tcc:griseo` | False | INVENTORY_THEN_DROP |
| `tcc:heaven_fire_judgment` | `tcc:heaven_fire_judgment` | True | INVENTORY_THEN_DROP |
| `tcc:hua_grant` | `tcc:hua` | True | INVENTORY_THEN_DROP |
| `tcc:imer_grant` | `tcc:imer` | False | INVENTORY_THEN_DROP |
| `tcc:kalpas_grant` | `tcc:kalpas` | False | INVENTORY_THEN_DROP |
| `tcc:kosma_grant` | `tcc:kosma` | True | INVENTORY_THEN_DROP |
| `tcc:mebius_grant` | `tcc:mebius` | True | INVENTORY_THEN_DROP |
| `tcc:my_island` | `tcc:seven_thunders` | False | INVENTORY_THEN_DROP |
| `tcc:pado_philipis_grant` | `tcc:pado_philipis` | True | INVENTORY_THEN_DROP |
| `tcc:qianjie_yicheng_grant` | `tcc:qianjie_yicheng` | False | INVENTORY_THEN_DROP |
| `tcc:su_grant` | `tcc:su` | False | INVENTORY_THEN_DROP |
| `tcc:summer_beach_grant` | `tcc:summer_beach` | True | INVENTORY_THEN_DROP |
| `tcc:vill_v_grant` | `tcc:vill_v` | False | INVENTORY_THEN_DROP |
| `tcc:wangshi_de_huanmeng_grant` | `tcc:wangshi_de_huanmeng` | True | INVENTORY_THEN_DROP |
| `tcc:wangshi_de_kuqiu_grant` | `tcc:wangshi_de_kuqiu` | True | INVENTORY_THEN_DROP |
| `tcc:wangshi_de_sheying_grant` | `tcc:wangshi_de_sheying` | True | INVENTORY_THEN_DROP |
| `tcc:wanwu_xiumian_grant` | `tcc:wanwu_xiumian` | False | INVENTORY_THEN_DROP |
| `tcc:xiora_mission` | `tcc:xiora` | False | INVENTORY_THEN_DROP |
| `tcc:xukong_wancang_grant` | `tcc:xukong_wancang` | False | INVENTORY_THEN_DROP |
| `tcc:yuduchen_grant` | `tcc:yuduchen` | True | INVENTORY_THEN_DROP |

### 2.4 trigger 分布

| trigger | 条数 | 旧实现消费位置 |
|---|---|---|
| `gun_kill` | 20 | `GunKillEventHandler`（`EntityKillByGunEvent`） |
| `living_death` | 19 | `LivingDeathEventHandler`（`LivingDeathEvent`） |
| `auto` | 13 | `AchievementEventListener`（前置齐即授予，如 `tcc:zhen_wo`） |
| `stat_polling` | 5 | `StatPollingEventHandler`（`PlayerTickEvent` 抽查） |
| `raid_victory` | 4 | `RaidVictoryEventHandler`（`LivingDeathEvent` 打 Raid 首领） |
| `gun_headshot_kill` | 3 | `GunHeadshotEventHandler` |
| `biome_visit` | 2 | `StatPollingEventHandler`（群系集合 + 自定义 stat） |
| `fish_caught` | 2 | `StatPollingEventHandler` / `FishCaughtStatHandler` |
| `bleeding_settlement` | 1 | `XlvbMiscEvents` 域内（旧工程由枪械流血结算触发） |
| `fish_food_eaten` | 1 | `StatPollingEventHandler` |
| `items_crafted` | 1 | `ItemCraftedEventHandler`（`PlayerEvent.ItemCraftedEvent`） |
| `play_time` | 1 | `StatPollingEventHandler` |
| `zombie_villager_cured` | 1 | `LivingDeathEventHandler`（`ZombieVillager` 治愈） |

## 3. `tcc_defaults` / `link` / `capability` 盘点

### 3.1 `tcc_defaults/`（3 个文件，位于 `resources/tcc_defaults/`，**不在 `data/tcc/` 下**）

| 文件 | 字节 | 内容 | S6 处理 |
|---|---|---|---|
| `achievement_definitions.json` | 69 231 | 73 条成就定义（trigger/conditions/reward） | **搬运**：改数据包化，见 §5.2 |
| `evolution_rules.json` | 23 944 | 25 条 `attribute` 类型成长规则（**不含任何 from→to 进化链**） | **不在 S6 范围**：与 26 个物品的属性成长耦合（S4/S9），见 §6 待裁决 A |
| `key_tiers.json` | 2 073 | 旧 key_tiers 分档表 | 新工程已用 `registry/KeyTier.java` + 变体 JSON 的 `tier` 字段取代（WBS §8），**不搬** |

### 3.2 `link/`（`AttributeLinkRegistry` 211 行 + `AttributeLinkData` 17 行）

- 数据来源：`AttributeLinkRegistry` 自己读 `config/tcc/links.json`（无默认资源），`resources/` 下**没有任何 link 数据文件**（全工程 `*link*` 目录搜索为空）。
- 语义：装上「源 curio」时把 `ratio × 源属性值` 加到「目标属性」，uuid 稳定，卸下回滚。
- **S6 处理：不搬**。它与神之键成就无任何引用关系，且属 WBS 里独立的 S14 切片；S6 若搬会拖进 228 行与属性注册顺序耦合的代码。

### 3.3 `capability/`（`TccPlayerDataCapability` 411 行 + `CurioAdaptationCapability` 216 行）

| 类 | 行数 | S6 是否依赖 | 说明 |
|---|---|---|---|
| `TccPlayerDataCapability` | 411 | **是**（成就进度计数器：`getAchievementProgress` / `setAchievementProgress`） | S6 用**精简替代**（见 §5.4），不整份搬 |
| `CurioAdaptationCapability` | 216 | 否 | 属 S13，与成就无关 |

## 4. 新工程现状（`src/main/resources/data/xlvergilbaubles/`）

| 目录/文件 | 现状 |
|---|---|
| `curio_variants/*.json` | **74 份**，每份含 `series/tier/modelPredicateValue/icon/slot/rarity/translationKey/evolutionTarget` |
| `curios/entities/*.json` | 4 份（`tcc_3rd` / `tcc_tdk` / `tcc_kb` / `tcc_slot`） |
| `damage_type/*.json` | 2 份 + `tags/damage_type` |
| `advancements/` | **不存在**（本次新建） |
| 进化 / 成就定义 | **不存在**（本次新建） |
| `assets/xlvergilbaubles/lang/{zh_cn,en_us}.json` | 41 / 41 键，**尚无任何 `advancement.*` 键** |

变体 id ↔ 宿主物品的对应关系已经写在变体 JSON 的 `icon` 字段里（例如 `judgement_key` 的 `icon` = `xlvergilbaubles:seven_thunders`），所以「变体 id → 宿主物品」不需要另建映射表。

## 5. 旧 → 新 映射表

### 5.1 advancement（75 份，一对一）

| 旧 | 新 | 规则 |
|---|---|---|
| `data/tcc/advancements/<name>.json` | `data/xlvergilbaubles/advancements/<name>.json` | 文件名（= id 路径）不变 |
| id `tcc:<name>` | id `xlvergilbaubles:<name>` | 前缀替换 |
| `parent: "tcc:<x>"` | `parent: "xlvergilbaubles:<x>"` | 前缀替换；75 份全在本目录内，无悬空 |
| `display.icon.item: "tcc:<变体 id>"` | `"xlvergilbaubles:<宿主物品>"` | 查变体 JSON 的 `icon` 字段 |
| `display.icon.item: "tcc:<非变体>"` | 见 §5.3 | 逐条裁定 |
| `display.title/description.translate: advancement.tcc.<name>.*` | `advancement.xlvergilbaubles.<name>.*` | 同时把 150 条译文键改名后并入新 lang（见 §5.5） |
| `criteria.step_1.trigger: minecraft:impossible` | 不变 | 仍由代码 `award(adv, "step_1")` 授予 |

### 5.2 成就 / 进化定义（数据包化）

| 旧 | 新 | 规则 |
|---|---|---|
| `resources/tcc_defaults/achievement_definitions.json`（配置文件，73 条） | `data/xlvergilbaubles/achievements/definitions.json`（数据包，`SimpleJsonResourceReloadListener` 目录 `achievements`） | 保留 `enabled/trigger/conditions/prerequisites/reward`；`display` 段**丢弃**（与 advancement 文件的 display 重复，客户端 tooltip 由 S8/S10 决定） |
| 同上里的 `reward.type==evolve` + `linkedEvolves` | `data/xlvergilbaubles/achievements/evolves.json`（与 `definitions.json` 同目录，同一个 `SimpleJsonResourceReloadListener` 一次载入） | 只保留进化边：`{"evolves":[{achievement,from,to,bindToPlayer,linked[],autoAchievements[]}]}`，与成就定义分离（读方不同、失败模式不同） |
| id 里的 `item` / `to`（`tcc:<变体 id>`） | `xlvergilbaubles:<变体 id>` → 解析时取裸路径 | 变体 id 的 path 与旧物品 id 一致（WBS §0.00 已定） |

### 5.3 非变体 icon 的裁定

| 旧 icon | 出现处 | 新 icon | 理由 |
|---|---|---|---|
| `tcc:soldier_basic_tag` | `tcc_root` | `xlvergilbaubles:heiyuan_baihua` | 旧 icon 是 TACZ 的士兵基础标签（**不是本模组物品**，新工程没有也不该有）；树根用本模组最高稀有度物品代位 |
| 其余非变体 icon | — | 无 | 实测除 soldier_basic_tag 外**全部**是 74 个变体 id |

### 5.4 成就进度计数器（capability 的精简替代）

| 旧 | 新 | 说明 |
|---|---|---|
| `TccPlayerDataCapability.getAchievementProgress/setAchievementProgress`（411 行 capability 的一部分） | `evolution/XlAchievementMachine` 的四个玩家持久键：`XlvbAchProgress`（CompoundTag：成就 id → 已授予步数）、`XlvbAchCounters`（CompoundTag：`成就id|实体键` → 击杀数；`play_time*`/自定义 stat → 计时/计数）、`XlvbVisitedBiomes`、`XlvbVisitedDimensions`（ListTag），全部存在 `player.getPersistentData()` | 只保留成就进度一张表；击杀统计/群系集合等旧字段按 S6 实际消费面重建。**不注册 Forge Capability**（本工程 S6 无 capability 依赖，capability 化留给 S13） |

### 5.6 触发类型 → 新工程触发点（实现清单）

| trigger | 旧触发点 | 新工程触发点 |
|---|---|---|
| `gun_kill` | `GunKillEventHandler`（LivingDeathEvent + `EntityKineticBullet.getGunId`） | `XlvbMiscEvents#onLivingDeath`(LOWEST) → `XlAchievementHandler.onLivingDeath`（反射取 bullet 的 gunId）；`XlvbGunEvents#onGunKill`(LOWEST) → `onGunKill` |
| `gun_headshot_kill` | `GunHeadshotEventHandler` | 同上（`event.isHeadShot()`） |
| `living_death` | `LivingDeathEventHandler` | `XlvbMiscEvents#onLivingDeath`（击杀者视角 + 被击杀者是玩家时 `playerKilled=true` 视角） |
| `bleeding_settlement` | `HeavenFireSettlementHandler`（旧为**空实现**） | `XlvbMiscEvents#onBleedingSettlement`(NORMAL)（tcclib 同一事件、同一「未死亡玩家」守卫） |
| `stat_polling` | `StatPollingEventHandler#onPlayerTick` | `XlvbTickEvents#onPlayerTick` → 每 20 tick `XlAchievementHandler.onPlayerTick` |
| `play_time` | 同上（自定义计时） | 同上（`play_time*` 走原版 `Stats.PLAY_TIME`） |
| `biome_visit` | 同上（记录 visited biomes/dimensions） | 同上 |
| `fish_caught` | `ItemFishedEvent` | `XlvbMiscEvents#onItemFished`(NORMAL) |
| `fish_food_eaten` | `LivingEntityUseItemEvent.Finish` + 食物标签 | `XlvbMiscEvents#onItemUseFinish`(NORMAL，`ItemTags.FISHES`) |
| `items_crafted` | `PlayerEvent.ItemCraftedEvent` | `XlvbMiscEvents#onItemCrafted`(NORMAL) |
| `zombie_villager_cured` | 转换完成事件 + capability 计数 | `XlvbMiscEvents#onCureZombieVillager`(NORMAL)：金苹果右键虚弱僵尸村民 |
| `raid_victory` | `RaidMixin` | `PlayerAdvancementDoneEvent` 里识别原版 `minecraft:adventure/hero_of_the_village` |
| `auto` | `AchievementEventListener`（advancement 达成后回授） | 同上事件 → `XlEvolutionExecutor.awardAutoAchievements` |

### 5.5 lang

| 旧 | 新 | 数量 |
|---|---|---|
| `assets/tcc/lang/{zh_cn,en_us}.json` 中的 `advancement.tcc.*` | `assets/xlvergilbaubles/lang/{zh_cn,en_us}.json` 的 `advancement.xlvergilbaubles.*` | 各 150 条（75 × title/description），本次**追加**到新 lang，不动其余 41 键 |

## 6. 待裁决（详见交付报告）

1. `evolution_rules.json`（25 条属性成长规则）是否并入 S6。
2. 进化触发点从「铁砧手动合成」改为「成就达成自动替换」（本任务 §3 明确要求）——旧工程是铁砧，二者语义不同。
3. 源 stack 在背包（未佩戴）时的行为。
4. `zhen_wo` 达成时附赠 2 个「纠缠之缘」（`TccItems.JIU_CHAN_ZHI_YUAN`，旧工程代码硬编码）——新工程有无该物品。

## 7. 实现落地记录（2026-12-05）

| 项 | 结果 |
|---|---|
| 新增 Java | 9 个（`evolution/`）：`XlAchievementDefinition` 384 / `XlAchievementDefinitions` 83 / `XlAchievementHandler` 393 / `XlAchievementMachine` 316 / `XlAchievementMatcher` 277 / `XlDefinitionReloadListener` 178 / `XlEvolutionDefinition` 80 / `XlEvolutionExecutor` 344 / `XlEvolutionRegistry` 72（行） |
| 修改 Java | `Xlvergilbaubles` 112 / `event/XlvbMiscEvents` 296 / `event/XlvbGunEvents` 189 / `event/XlvbTickEvents` 120（行） |
| 数据包 | `data/xlvergilbaubles/advancements/*.json` 75；`data/xlvergilbaubles/achievements/{definitions,evolves}.json` 2 |
| lang | `zh_cn` / `en_us` 各 +150 键（总 191） |
| 自定义 `CriteriaTrigger` | **0 个**（旧 advancement 全部用 `minecraft:impossible` + 代码 `award(adv,"step_1")`） |
| `@SubscribeEvent` | 24 → **29**（+5，全 NORMAL） |
| JSON 校验 | `files=170 bad=0`（UTF-8 直读，PowerShell 5.1 的 `Get-Content` 会按 GBK 误解码而误报） |
| 构建 | `clean` 4s + `build` 13s，BUILD SUCCESSFUL，`build/libs/xlvergilbaubles-0.1.0.jar` = 398 356 B |
