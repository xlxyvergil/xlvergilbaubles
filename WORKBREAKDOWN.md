# xlvergilbaubles 施工工作分解（WORKBREAKDOWN v2）

> 目标：把 TaczCurios 旧工程里属于「神之键 / 逐火之蛾」的 74 个饰品类，折叠成 **26 个物品 ID × NBT 变体**，落到独立模组 `xlvergilbaubles`。
> 本文件只做规划与事实登记，不含任何可编译源码。所有签名均来自实读源文件（xlvlib P1 已交付 + 旧工程），未凭记忆书写。
>
> **v2 修订摘要（本次 7 处，逐条对应下文）**：①归属边界更正，`evolution`/`capability`/`link`/`tcc_defaults` 全部归 xlvb（§0.1）；②作废自建进化执行器与 xlvlib 缺口 G1（§0.1、§3 S6、§4）；③新增 capability/link/数据迁移三个切片并细化 evolution 切片（§3、§7）；④`key_tiers.json` 新契约 + `KeyTierRegistry.tierOf` 改法 + `isTierRemovable` 落地（§8）；⑤`evolution_rules.json` 的 `Progress_*` 键定案（§9）；⑥75 个 advancement 归属与 special 阶第二处硬编码查清（§10）；⑦S9 配置逐键切分（§11）。
> 自 v1 保留且未改动的结论：26 个物品 ID 清单（§1.3）、74 个变体 id 全集（§1.2）、`series` 规则、稀有度映射、三个最难施工点（§2.2）、S0–S12 骨架、R1–R8 与 R11/R12。

---

## 0.00 迁移红线修正（用户 m03431：不兼容旧存档）

**用户已明确：不管旧存档，也不考虑兼容旧存档。** 因此下列原本为了"让旧存档继续能用"而设的约束**全部作废**，后续切片一律按新模组自洽设计：

| 原约束 | 状态 | 现行做法 |
|---|---|---|
| 属性 UUID 逐字照抄旧工程 | **作废** | 统一用 `com.xlxyvergil.xlvlib.variant.VariantModifier.derive(variantId, attributeId)`（`UUID.nameUUIDFromBytes` RFC 4122 v3，同一变体+同一属性恒定）。**要求只剩一条：同一 (变体, 属性) 必须永远算出同一个 UUID**，否则重装会叠加修饰符 |
| 配置段/键名与旧 `tacz-common.toml` 1:1 | **作废** | 新键表自由设计，只要求语义不丢、默认值合理；`s4-config-keys.md` 只登记"用途 / 类型 / 默认值"，不再登记"旧段.键"作为兼容依据 |
| 语言键沿用 `tcc.` 前缀 | **作废** | 一律 `item.xlvergilbaubles.*` / `tooltip.xlvergilbaubles.*` / `advancement.xlvergilbaubles.*`，可重新起名，不必与旧键对应 |
| NBT 键沿用旧名（`IsBound`/`BoundPlayer`/`Progress_*` 等） | **作废** | 可改为 `xl_` 前缀；只要本模组内部读写一致 |
| 空白之键 `hasSnapshot` 回落"已绑定"、带 NBT 的崩坏结晶不算钥匙等旧栈兼容分支 | **作废** | 直接按新语义实现：绑定标记独立布尔 `XlKongbaiBound`；结晶要求 NBT 为空（保持"带数据的结晶不能当钥匙"这条**语义**，但不是为了兼容旧栈） |
| 变体 id 沿用旧物品 id | **保留** | 26 个物品 id 与 74 个变体 id 已由 §1.2/§1.3 固定，改动成本大于收益；但这是"已定决策"，不再是兼容性约束 |
| 槽位 id 保持 `tcc_3rd`/`tcc_tdk`/`tcc_kb` | **保留** | 槽位名对玩家不可见，改名要动 50 处 JSON 且无收益 |

---

## 0. 事实基线（施工前必须认账的 10 条）

| # | 事实 | 来源 |
|---|---|---|
| 1 | 旧工程 74 个 bound 类全部在 `src/main/java/com/xlxyvergil/tcc/items/curios/bound/`，合计 **8728 行**，最大 `ZhenWo.java` 400 行，最小 `QianjieYicheng.java` 58 行 | 实测 |
| 2 | 74 = 12 系列 × (3rd 链 3 档 + tdk 链 3 档) + `ZhenWo` + `HeiyuanBaihua` | 槽位标签 + 进化链双向交叉验证 |
| 3 | 进化链唯一权威数据是 `tcc_defaults/achievement_definitions.json` 的 `reward.type=="evolve"`（37 条）与 `linkedEvolves[]`（14 条）。`evolution_rules.json`（804 行）**不含任何 from→to 链**，只含 25 条 `attribute` 类型成长规则 | 实读 |
| 4 | `AnvilEvolutionHandler` 用「左槽已绑定饰品 + 右槽无 NBT 崩坏结晶」在铁砧产出进化结果，`AchievementRewards.execute` 对 `evolve` **直接 return false**（不再自动替换） | 实读 110 行 / 28 行 |
| 5 | xlvlib 已交付：9 个变体类 + `VariantPredicateRegistry` + `VariantModelProperties` + `VariantSubtypeInterpreter`，以及 `AttributeHelper` / `CurioSearchHelper` / `FluidWalkHelper` / `GuardedEffectMap` / `LibConflicts` / `LibAttributeBonus` / `LibEffectValues` / `LibTooltipValues` / `LibEffectGuard` / `MobEffectPoolHelper` / `GunTypeChecker` / `GunTriggers` / `WeaponGate` / `HurtCooldownTracker` / `CurioEffectRefresher` / `ItemNbtHelper` / `EntityConditionHelper` / `TooltipBuilder` / `LibClientTooltip` / `CurioTooltipHandler` / `MaidCompat` / `LibNet` / `LibNetSync` / `LibConfig` / `TabFillingRegistry` / `LibRarities` / `LibMobEffects` / `LibAttributes` / `LibDamageSources` | 目录实读 |
| 6 | **24 个 bound 类自己就是 `@Mod.EventBusSubscriber` + 静态 `@SubscribeEvent`**，不是被动被 tick 调用。旧工程 166 处订阅里仅 39 处写了 priority：`LOWEST` 31 / `LOW` 4 / `NORMAL` 2 / `HIGH` 1 / `HIGHEST` 1 —— **不是"混用"，是 31 个全挤 `LOWEST` 靠类扫描顺序**。拆分时按 §2.0 契约重排，不再逐文件抄 | grep `EventPriority` + 逐处实读 |
| 7 | 自定义槽位由 `InterModEnqueueEvent` + `InterModComms.sendTo("curios", SlotTypeMessage.REGISTER_TYPE, ...)` 注册，图标 `ResourceLocation(MODID,"slot/<id>")`，贴图在 `assets/<ns>/textures/slot/<id>.png` | 实读 `TaczCurios.java:150-165` |
| 8 | `CollapseCrystalData.isRecorded/record` **按物品注册 id 去重，不看 tier** | 实读 105 行 |
| 9 | 旧工程 .java/.json 是双重编码（UTF-8 中文被 GBK 存盘），读取需转码，写盘用写文件工具即可 | 实测 |
| 10 | `key_tiers.json` 的 `special` 阶（`zhen_wo` / `heiyuan_baihua` / `heaven_fire_apocalypse_endless` / `shenen_jiejie`）在 xlvlib `VariantDefinition.Tier` 里**没有对应枚举**（只有 NONE/T1/T2/T3） | 实读两侧 |

### 0.1 归属边界（v2 更正 —— 上一版此处判断错误，已修正）

v1 依据一条**给错的约束**（「`evolution`/`capability` 不归 xlvb」）裁定 xlvb 不搬运这两套，并据此设计了「数据 + 60 行执行器」的替代方案。**该裁定作废**，正确边界如下。

实测依据（`grep` 全工程，命中即证明归属）：`BoundCurioItem.isTierRemovable` → `KeyTierRegistry`；`ImaginaryInfectionHelper.resolveMaxLevel` → `KeyTierRegistry`；`evolution` 包的外部 import 只有 `capability.TccPlayerDataCapability`、`items.BaseCurioItem`、`network.NetworkHandler`、`registries.TccItems`、`util.{AttributeHelper,CurioEffectRefresher,CurioGrantHelper,CurioSearchHelper,EntityConditionHelper,EvolutionNbtKeys,GunTypeChecker,KillEventDedupe}`、`compat.maid.MaidCompat`——**没有任何 tcc_slot / shop / riven 侧代码反向引用 evolution 或 capability**。这两套只服务神之键。

**归 xlvergilbaubles（改写包名后整目录搬运）**

| 来源 | 文件数 | 行数 | 目标包 | 备注 |
|---|---|---|---|---|
| `evolution/` | 14 | 3004 | `...xlvergilbaubles.evolution` | 逐文件清单见 §7.1 |
| `capability/` | 2 | 627 | `...xlvergilbaubles.capability` | `TccPlayerDataCapability`(411) / `CurioAdaptationCapability`(216) |
| `link/` | 2 | 228 | `...xlvergilbaubles.link` | `AttributeLinkRegistry`(211) / `AttributeLinkData`(17) |
| `resources/tcc_defaults/` | 3 json | 2304+804+86 | `resources/xlvergilbaubles_defaults/` | 数据要重写，见 §8/§9/§10 |
| `util/` 三小件 | 3 | 164 | `...xlvergilbaubles.util` | `CurioGrantHelper`(122) / `KillEventDedupe`(34) / `EvolutionNbtKeys`(8) |
| `resources/data/tcc/advancements/` | 75 json | — | `resources/data/xlvergilbaubles/advancements/` | 见 §10.1 |

**不归 xlvb（归 tcc）**：`shop/`、`client/shop/`、`blocks/`、`menu/`、`client/menu/`、`registries/TeshinWorkbenchBlock`、`capabilities/IKuvaStorage` + `capabilities/KuvaStorage`。判据：`fusion_*` / `riven_*` / `teshin_shop` 配置段与暗影工作台 GUI 全部在 tcc 侧，xlvb 的 26 个物品不经过它们（对应 §11 的剔除清单 148 键）。

**因此作废的两项（v1 的 §0.1 冲突 A 与 §4 G1）**

1. ~~xlvb 自建 ~60 行 `VariantEvolution.tryEvolve` / `VariantEvolutionHandler`~~ → **删除**。直接用原 `EvolutionRegistry`(783) + `AnvilEvolutionHandler`(100) + `AchievementRewards`(35) + `AchievementDefinitions`(432) + `RuleAdvancementMapping`(180)。解锁判定、`linkedEvolves` 联动进化、铁砧 NBT 复制/清理语义，旧实现全都已经写好并在跑，重新发明只会引入差异。
2. ~~xlvlib 缺口 G1「变体进化执行器」~~ → **不存在**（理由同上），见 §4。

`VariantDefinition.evolutionTargetId()` 仍然保留，但降级为**变体数据的自描述字段**（供 tooltip / 调试 / 校验用），**不是**进化执行权威——权威是 `evolution_rules` + `achievement_definitions`。

### 0.2 虚数成长进度存哪（连带修正，含一处 v1 的事实错误）

v1 说「`ImaginaryResistanceHelper.getExtraResistanceFromProgress(CompoundTag)` 读的就是物品 NBT，所以零 capability」——**结论对，理由链要换**，且顺手写了一处错事实：v1 §2.2.1 称梅比乌斯的击杀种类计数存在 `TccPlayerDataCapability`，实际不在。

- 虚数抗性进度：物品 NBT 键（`Progress_*`，命名与迁移见 §9）。
- 梅比乌斯击杀种类计数：**物品 NBT 的 `tcc_kill_count_` 前缀键**。`Mebius.java:34` `public static final String KILL_KEY_PREFIX = "tcc_kill_count_";`，`getKilledTypeCount(ItemStack)`（:62）遍历 `tag.getAllKeys()` 数前缀键，写入在 `:147-149`（`tag.contains(key)` 去重 → `tag.putString(key, encodeId)`）。与 `TccPlayerDataCapability` 无关。
- 折叠后同一物品 id 三档共用同一个 stack，该计数**天然跨档继承**；旧版 `AnvilEvolutionHandler` 做 `result.setTag(tag.copy())` 且只 `remove(EvolutionNbtKeys.KILL_COUNTS)`（值 `"KillCounts"`，是一个**别的**键），同样清不掉 `tcc_kill_count_*`。**这是旧版既有行为，折叠后等价，不要顺手"修"成进化清零**（会改难度曲线）。
- `capability` 归 xlvb 后，`RuleAdvancementMapping` / `StatPollingEventHandler` / `ItemCraftedEventHandler` 用的玩家级成就进度、`getCustomStat`/`incrementCustomStat`、访问过的群系/维度集合全部**零改造**直接沿用；v1 设想的 `player.getPersistentData()` 替代方案**不再需要**。

---

## 1. 74 → 26 映射总表

### 1.1 命名与编码约定（先定死，后面全表引用）

- **物品 id（26 个）** = 该链 T1 的旧 id + 终章 2 件。理由：① 旧 `lang` / `textures/item` 文件名直接复用；② `achievement_definitions.json` 里 `item` 字段指向的就是链头 id；③ 物品 id 与 T1 变体 id 同名是有意为之——无 NBT 时 `VariantNbt.read` 返回 `null`，物品回退到 `item.xlvergilbaubles.<id>`，正好是 T1 的名字。
- **变体 id（74 个）** = 旧 74 个物品 id 全集，`data/xlvergilbaubles/curio_variants/<旧id>.json` 一文件一变体。
- **`series` 字符串（24 + 2 个）** = `<family>_<slot>`，例如 `raven_3rd` / `raven_tdk`。**不能用纯系列名**——`VariantStacks.build(item, series)` 会把同 series 的全部变体挂到一个物品下，3rd 与 tdk 混同一个 series 会让 6 个变体挤进一个物品，槽位互相打架。
- **槽位标签归属**：`data/curios/tags/items/tcc_3rd.json`(13) / `tcc_tdk.json`(13) / `tcc_kb.json`(1)。命名空间必须是 `curios`。
- **稀有度**：T1 → `minecraft:rare`，T2 → `minecraft:epic`，T3 → `xlvlib:rift`（用 `LibRarities.RIFT`，**不要自己 `Rarity.create`**）。终章 2 件 → `xlvlib:rift`。
- **tier 映射**：`key_tiers.json` 的 `special` 组共 4 个 id，但它们**不是 4 个物品**——`heaven_fire_apocalypse_endless`、`shenen_jiejie` 分别是 `heaven_fire_judgment` / `wangshi_de_kuqiu` 的 T3 变体，只有 `zhen_wo`、`heiyuan_baihua` 是独立终章物品。所以 `special` 的真实语义是**「不可直接卸下的变体白名单」**，不是第 4 个档位。变体 JSON 里 4 个都写 `tier: 3`，**不扩 `Tier` 枚举**；`isTierRemovable` 的落地见 §8.3。（算术校验：24 条链各有 3 档 = 72，其中 2 条链的 T3 进了 `special`，故 tier 组是 24/24/22、`special` 4，24+24+22+4 = 74 ✓）

### 1.2 系列 1–12 与终章（74 行）

列说明：`旧类(行数)` → `variant id` → `series` → `新物品 id`(=26 之一) → 槽位 → 档 → 旧行为要点 / 旧 config 键数。

**系列 1 · 涤罪七雷 / 渡鸦**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Xiora(95) | `xiora` | `raven_3rd` | **xiora** | tcc_3rd | T1 | curioTick 雷暴计时 + findEquippedStack / 4 |
| Raven(99) | `raven` | `raven_3rd` | xiora | tcc_3rd | T2 | 同上，数值放大 / 4 |
| IslandBoomRaven(109) | `island_boom_raven` | `raven_3rd` | xiora | tcc_3rd | T3 | 同上 + `isBoundItem` 判定 / 5 |
| SevenThunders(82) | `seven_thunders` | `seven_thunders_tdk` | **seven_thunders** | tcc_tdk | T1 | 纯属性，无机制 / 5 |
| SevenThundersThunderSeen(143) | `seven_thunders_thunder_seen` | `seven_thunders_tdk` | seven_thunders | tcc_tdk | T2 | onGunHurt + onGunKill + handleHit / 8 |
| JudgementKey(150) | `judgement_key` | `seven_thunders_tdk` | seven_thunders | tcc_tdk | T3 | onGunHurtPre/Post + onGunKill + handleHit，`@SubscribeEvent(NORMAL)`×2 / 8 |

**系列 2 · 天火**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| SummerBeach(81) | `summer_beach` | `heaven_fire_3rd` | **summer_beach** | tcc_3rd | T1 | 附魔性 + getBaseResistance，**0 键**（纯属性） |
| BrahmaBeasts(87) | `brahma_beasts` | `heaven_fire_3rd` | summer_beach | tcc_3rd | T2 | 同 T1，**0 键** |
| Salvation(158) | `salvation` | `heaven_fire_3rd` | summer_beach | tcc_3rd | T3 | applySideEffects + onPlayerTick + retainFactor + 附魔 / 2 |
| HeavenFireJudgment(191) | `heaven_fire_judgment` | `heaven_fire_tdk` | **heaven_fire_judgment** | tcc_tdk | T1 | onGunHurt + onBleedingSettlement + onHealthChanged / 2 |
| HeavenFireApocalypse(203) | `heaven_fire_apocalypse` | `heaven_fire_tdk` | heaven_fire_judgment | tcc_tdk | T2 | onEquip + onGunHurt + onHealthChanged / 8 |
| HeavenFireApocalypseEndless(196) | `heaven_fire_apocalypse_endless` | `heaven_fire_tdk` | heaven_fire_judgment | tcc_tdk | T3 | onGunHurtPre + onGunHurt + isEventDriven / 7 |

**系列 3 · 格蕾修**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Griseo(74) | `griseo` | `griseo_3rd` | **griseo** | tcc_3rd | T1 | `IDamageMitigation.hurtCooldownTicks` / 1 |
| HuishiZhijuan(93) | `huishi_zhijuan` | `griseo_3rd` | griseo | tcc_3rd | T2 | 同上 + getCooldownTicks / 3 |
| Fanxing(118) | `fanxing` | `griseo_3rd` | griseo | tcc_3rd | T3 | 同上 + computeCooldownTicks / 4 |
| QianjieYicheng(58) | `qianjie_yicheng` | `qianjie_tdk` | **qianjie_yicheng** | tcc_tdk | T1 | 纯属性 / 1 |
| YongjieZhijian(91) | `yongjie_zhijian` | `qianjie_tdk` | qianjie_yicheng | tcc_tdk | T2 | isEventDriven + dependsOnOtherAttributes / 3 |
| ShijieFanyan(149) | `shijie_fanyan` | `qianjie_tdk` | qianjie_yicheng | tcc_tdk | T3 | onUnequip + onGunHurtPre/Post，`@SubscribeEvent(LOWEST)` / 5 |

**系列 4 · 千劫**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Kalpas(96) | `kalpas` | `kalpas_3rd` | **kalpas** | tcc_3rd | T1 | applySideEffects + unregisterAdaptation / 2 |
| HuajieZhiyan(120) | `huajie_zhiyan` | `kalpas_3rd` | kalpas | tcc_3rd | T2 | 同上 / 3 |
| AoMie(125) | `aomie` | `kalpas_3rd` | kalpas | tcc_3rd | T3 | + declareModifiers/removeModifiers/getWeaponTypeRestriction / 3 |
| Imer(61) | `imer` | `imer_tdk` | **imer** | tcc_tdk | T1 | 纯属性 / 1 |
| DominanceKey(119) | `dominance_key` | `imer_tdk` | imer | tcc_tdk | T2 | isEventDriven + onLivingHurt，`@SubscribeEvent(LOWEST)` / 0 |
| MetaMorph(130) | `meta_morph` | `imer_tdk` | imer | tcc_tdk | T3 | 同上 / 2 |

**系列 5 · 苏**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Su(100) | `su` | `su_3rd` | **su** | tcc_3rd | T1 | retainFactor + curioTick / 3 |
| Juezhe(104) | `juezhe` | `su_3rd` | su | tcc_3rd | T2 | 同上 / 3 |
| Tianhui(122) | `tianhui` | `su_3rd` | su | tcc_3rd | T3 | 同上 + calculateRetainFactor / 4 |
| WanwuXiumian(76) | `wanwu_xiumian` | `wanwu_tdk` | **wanwu_xiumian** | tcc_tdk | T1 | curioTick 时间停止 / 2 |
| TingzhiZhijian(96) | `tingzhi_zhijian` | `wanwu_tdk` | wanwu_xiumian | tcc_tdk | T2 | 同上 / 3 |
| YinguoZhuanlun(139) | `yinguo_zhuanlun` | `wanwu_tdk` | wanwu_xiumian | tcc_tdk | T3 | + onGunHurtPre/Post，`@SubscribeEvent(LOWEST)` / 3 |

**系列 6 · 维尔薇**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| VillV(82) | `vill_v` | `vill_v_3rd` | **vill_v** | tcc_3rd | T1 | curioTick / 2 |
| YuxiZhixia(82) | `yuxi_zhixia` | `vill_v_3rd` | vill_v | tcc_3rd | T2 | curioTick / 2 |
| Luoxuan(82) | `luoxuan` | `vill_v_3rd` | vill_v | tcc_3rd | T3 | curioTick / 2 |
| XukongWancang(114) | `xukong_wancang` | `xukong_tdk` | **xukong_wancang** | tcc_tdk | T1 | onGunHurtPost + curioTick，`@SubscribeEvent(LOWEST)` / 4 |
| QishiZhijian(118) | `qishi_zhijian` | `xukong_tdk` | xukong_wancang | tcc_tdk | T2 | 同上 / 4 |
| XukongWancangYZTH(153) | `xukong_wancang_yzth` | `xukong_tdk` | xukong_wancang | tcc_tdk | T3 | + onGunHurtPre，`@SubscribeEvent(LOWEST)` / 5 |

**系列 7 · 阿波尼亚**（虚数感染主载体）

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Aponia(116) | `aponia` | `aponia_3rd` | **aponia** | tcc_3rd | T1 | `IFluidWalk` + debuffChance/Duration/Count + onGunHurtPost，`@SubscribeEvent(LOWEST)` / 3 |
| ShenzuiZhijian(116) | `shenzui_zhijian` | `aponia_3rd` | aponia | tcc_3rd | T2 | `IFluidWalk`（无 debuff），`@SubscribeEvent(LOWEST)` / 3 |
| Jielv(116) | `jielv` | `aponia_3rd` | aponia | tcc_3rd | T3 | `IFluidWalk` + onGunHurtPost，`@SubscribeEvent(LOWEST)` / 3 |
| WangshiDeKuqiu(78) | `wangshi_de_kuqiu` | `kuqiu_tdk` | **wangshi_de_kuqiu** | tcc_tdk | T1 | curioTick + applyInfectionAura / 3 |
| WangshiDeKuqiuMingzhiqi(78) | `wangshi_de_kuqiu_mingzhiqi` | `kuqiu_tdk` | wangshi_de_kuqiu | tcc_tdk | T2 | 同上 / 3 |
| ShenenJiejie(95) | `shenen_jiejie` | `kuqiu_tdk` | wangshi_de_kuqiu | tcc_tdk | T3 | + onGunHurtPre / 3 |

**系列 8 · 伊甸**（光环 + 传送）

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Eden(123) | `eden` | `eden_3rd` | **eden** | tcc_3rd | T1 | auraRange/skillCooldownSeconds/buffDuration/buffAmplifier/applyAura / 5 |
| CuiyaoZhiGe(123) | `cuiyao_zhi_ge` | `eden_3rd` | eden | tcc_3rd | T2 | 同上 / 5 |
| Huangjin(123) | `huangjin` | `eden_3rd` | eden | tcc_3rd | T3 | applyAura / 5 |
| EdenStar(116) | `eden_star` | `eden_tdk` | **eden_star** | tcc_tdk | T1 | 6 个传送钩子（末影/珍珠/紫颂/teleport 命令/spreadplayers）+ handleTeleport / 1 |
| TuntianZhijian(116) | `tuntian_zhijian` | `eden_tdk` | eden_star | tcc_tdk | T2 | 同 T1 / 1 |
| QidianChonggou(133) | `qidian_chonggou` | `eden_tdk` | eden_star | tcc_tdk | T3 | 同 T1 + onGunHurtPre / 1 |

**系列 9 · 科斯魔**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Kosma(102) | `kosma` | `kosma_3rd` | **kosma** | tcc_3rd | T1 | `IFluidWalk` + attackSpeedPct/attackDamagePct + isEventDriven / 2 |
| LimingZhiShao(117) | `liming_zhi_shao` | `kosma_3rd` | kosma | tcc_3rd | T2 | + critChance / 3 |
| Xuguang(116) | `xuguang` | `kosma_3rd` | kosma | tcc_3rd | T3 | + critDamage / 3 |
| DizangYuhun(111) | `dizang_yuhun` | `dizang_tdk` | **dizang_yuhun** | tcc_tdk | T1 | stripPercent + onLivingHurt，`@SubscribeEvent(LOWEST)` / 1 |
| QinshiZhijian(111) | `qinshi_zhijian` | `dizang_tdk` | dizang_yuhun | tcc_tdk | T2 | 同上 / 1 |
| YuhunShixian(113) | `yuhun_shixian` | `dizang_tdk` | dizang_yuhun | tcc_tdk | T3 | + resolveAttacker，`@SubscribeEvent(LOWEST)` / 0 |

**系列 10 · 梅比乌斯**（按击杀种类成长）

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Mebius(150) | `mebius` | `mebius_3rd` | **mebius** | tcc_3rd | T1 | perTypeBonus + getKilledTypeCount + onLivingDeath / 1 |
| ShijieZhiShe(150) | `shijie_zhi_she` | `mebius_3rd` | mebius | tcc_3rd | T2 | 同上 / 1 |
| Wuxian(148) | `wuxian` | `mebius_3rd` | mebius | tcc_3rd | T3 | 同上 / 1 |
| WangshiDeSheying(106) | `wangshi_de_sheying` | `sheying_tdk` | **wangshi_de_sheying** | tcc_tdk | T1 | removeChance + onGunHurtPost，`@SubscribeEvent(LOWEST)` / 3 |
| SiZhiYi(106) | `si_zhi_yi` | `sheying_tdk` | wangshi_de_sheying | tcc_tdk | T2 | 同上 / 3 |
| Shesha(125) | `shesha` | `sheying_tdk` | wangshi_de_sheying | tcc_tdk | T3 | + onGunHurtPre，`@SubscribeEvent(LOWEST)` / 3 |

**系列 11 · 华**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| Hua(87) | `hua` | `hua_3rd` | **hua** | tcc_3rd | T1 | armorPct / 1 |
| DuchenZhiYu(87) | `duchen_zhi_yu` | `hua_3rd` | hua | tcc_3rd | T2 | armorPct + isEventDriven / 1 |
| Fusheng(98) | `fusheng` | `hua_3rd` | hua | tcc_3rd | T3 | isEventDriven + dependsOnOtherAttributes / 0 |
| Yuduchen(115) | `yuduchen` | `yuduchen_tdk` | **yuduchen** | tcc_tdk | T1 | stopChance + armorImaginaryScale + onLivingHurt，`@SubscribeEvent(LOWEST)` / 2 |
| FanchenNandu(115) | `fanchen_nandu` | `yuduchen_tdk` | yuduchen | tcc_tdk | T2 | 同上 / 2 |
| BushiShiwu(118) | `bushi_shiwu` | `yuduchen_tdk` | yuduchen | tcc_tdk | T3 | + resolveAttacker / 1 |

**系列 12 · 帕朵**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| PadoPhilipis(141) | `pado_philipis` | `pado_3rd` | **pado_philipis** | tcc_3rd | T1 | specialFishChance + onItemFished + onLivingDrops / 1 |
| LuejiZhiShou(145) | `lueji_zhi_shou` | `pado_3rd` | pado_philipis | tcc_3rd | T2 | 同上 / 1 |
| Kongmeng(141) | `kongmeng` | `pado_3rd` | pado_philipis | tcc_3rd | T3 | 同上 / 1 |
| WangshiDeHuanmeng(80) | `wangshi_de_huanmeng` | `huanmeng_tdk` | **wangshi_de_huanmeng** | tcc_tdk | T1 | damageMultiplier + onLivingHurt，`@SubscribeEvent(LOWEST)` / 1 |
| YeZhiTong(80) | `ye_zhi_tong` | `huanmeng_tdk` | wangshi_de_huanmeng | tcc_tdk | T2 | 同上 / 1 |
| LaZhiYan(110) | `la_zhi_yan` | `huanmeng_tdk` | wangshi_de_huanmeng | tcc_tdk | T3 | + onGunHurtPre/Post，`@SubscribeEvent(LOWEST)` / 1 |

**终章**

| 旧类(行数) | variant id | series | 新 ID | 槽 | 档 | 旧行为要点 / config 键 |
|---|---|---|---|---|---|---|
| ZhenWo(400) | `zhen_wo` | `finale_3rd` | **zhen_wo** | tcc_3rd | T3(special) | 屏障体系：applyBarrierEffects/isBarrierTarget/startPinkBeam/spawnPinkPillar/healAllies/activateBarrier/activateByKey + `IDamageMitigation` + `IFluidWalk` / 10 |
| HeiyuanBaihua(127) | `heiyuan_baihua` | `finale_tdk` | **heiyuan_baihua** | tcc_tdk | T3(special) | onLivingHurt + 2×onGunHurtPost，`@SubscribeEvent(LOWEST)` / 1 |

### 1.3 26 个新物品 ID 清单

| # | 物品 id | 槽位 | 承载变体（旧 id） | 变体数 | 折叠前类数/行数 | 折叠后预估行数 |
|---|---|---|---|---|---|---|
| 1 | `xiora` | tcc_3rd | xiora, raven, island_boom_raven | 3 | 3 / 303 | ~150 |
| 2 | `seven_thunders` | tcc_tdk | seven_thunders, seven_thunders_thunder_seen, judgement_key | 3 | 3 / 375 | ~200 |
| 3 | `summer_beach` | tcc_3rd | summer_beach, brahma_beasts, salvation | 3 | 3 / 326 | ~170 |
| 4 | `heaven_fire_judgment` | tcc_tdk | heaven_fire_judgment, heaven_fire_apocalypse, heaven_fire_apocalypse_endless | 3 | 3 / 590 | ~260 |
| 5 | `griseo` | tcc_3rd | griseo, huishi_zhijuan, fanxing | 3 | 3 / 285 | ~100 |
| 6 | `qianjie_yicheng` | tcc_tdk | qianjie_yicheng, yongjie_zhijian, shijie_fanyan | 3 | 3 / 298 | ~150 |
| 7 | `kalpas` | tcc_3rd | kalpas, huajie_zhiyan, aomie | 3 | 3 / 341 | ~170 |
| 8 | `imer` | tcc_tdk | imer, dominance_key, meta_morph | 3 | 3 / 310 | ~160 |
| 9 | `su` | tcc_3rd | su, juezhe, tianhui | 3 | 3 / 326 | ~140 |
| 10 | `wanwu_xiumian` | tcc_tdk | wanwu_xiumian, tingzhi_zhijian, yinguo_zhuanlun | 3 | 3 / 311 | ~180 |
| 11 | `vill_v` | tcc_3rd | vill_v, yuxi_zhixia, luoxuan | 3 | 3 / 246 | ~90 |
| 12 | `xukong_wancang` | tcc_tdk | xukong_wancang, qishi_zhijian, xukong_wancang_yzth | 3 | 3 / 385 | ~200 |
| 13 | `aponia` | tcc_3rd | aponia, shenzui_zhijian, jielv | 3 | 3 / 348 | ~160 |
| 14 | `wangshi_de_kuqiu` | tcc_tdk | wangshi_de_kuqiu, wangshi_de_kuqiu_mingzhiqi, shenen_jiejie | 3 | 3 / 251 | ~140 |
| 15 | `eden` | tcc_3rd | eden, cuiyao_zhi_ge, huangjin | 3 | 3 / 369 | ~150 |
| 16 | `eden_star` | tcc_tdk | eden_star, tuntian_zhijian, qidian_chonggou | 3 | 3 / 365 | ~230 |
| 17 | `kosma` | tcc_3rd | kosma, liming_zhi_shao, xuguang | 3 | 3 / 335 | ~140 |
| 18 | `dizang_yuhun` | tcc_tdk | dizang_yuhun, qinshi_zhijian, yuhun_shixian | 3 | 3 / 335 | ~170 |
| 19 | `mebius` | tcc_3rd | mebius, shijie_zhi_she, wuxian | 3 | 3 / 448 | ~200 |
| 20 | `wangshi_de_sheying` | tcc_tdk | wangshi_de_sheying, si_zhi_yi, shesha | 3 | 3 / 337 | ~180 |
| 21 | `hua` | tcc_3rd | hua, duchen_zhi_yu, fusheng | 3 | 3 / 272 | ~120 |
| 22 | `yuduchen` | tcc_tdk | yuduchen, fanchen_nandu, bushi_shiwu | 3 | 3 / 348 | ~180 |
| 23 | `pado_philipis` | tcc_3rd | pado_philipis, lueji_zhi_shou, kongmeng | 3 | 3 / 427 | ~230 |
| 24 | `wangshi_de_huanmeng` | tcc_tdk | wangshi_de_huanmeng, ye_zhi_tong, la_zhi_yan | 3 | 3 / 270 | ~150 |
| 25 | `zhen_wo` | tcc_3rd | zhen_wo | 1 | 1 / 400 | ~400 |
| 26 | `heiyuan_baihua` | tcc_tdk | heiyuan_baihua | 1 | 1 / 127 | ~130 |

合计 74 变体（上限 78 = 26×3，终章占 2 个空位）。折叠前 8728 行 → 预估 ~4500 行（去重的是三档之间复制粘贴的属性声明与 tooltip 拼装）。

---

## 2. 26 个新类的行为分派设计（方法级）

### 2.0 三种分派通道（先统一，后面只写差异）

每个新类继承 `com.xlxyvergil.xlvlib.variant.CurioVariantItem`（`public class CurioVariantItem extends BaseCurioItem`，`public CurioVariantItem(Properties properties)`），可覆写点：

```java
// 属性：声明通道只登记不施加；真正施加走 VariantModifier
protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition)
protected void applySideEffects(LivingEntity entity, ItemStack stack)     // 每 tick 真跑，含 VariantModifier.apply
protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, ...)
public boolean canEquip(SlotContext slotContext, ItemStack stack)         // 变体 slot 与父类标签 AND
// 静态工具
public static VariantDefinition definitionOf(@Nullable ItemStack stack)
public static VariantNbt variantOf(@Nullable ItemStack stack)             // record(series, variantId, tier)
public static void removeAllVariantModifiers(LivingEntity entity, @Nullable ResourceLocation variantId, @Nullable VariantDefinition definition)
```

**通道 A（纯属性，数据驱动）**：只写 `curio_variants/<id>.json` 的 `attributes`，类里**一行代码都不加**。`VariantModifier.apply` 在父类 `applySideEffects` 里按定义施加，UUID 由 `VariantModifier.derive(variantId, attributeId)` 稳定派生，`removeAllVariantModifiers` 精确回收。
**通道 B（每 tick 副作用）**：覆写 `applySideEffects`，先 `super.applySideEffects(entity, stack)`（保证属性施加），再 `switch (CurioVariantItem.variantOf(stack).tier())`。
**通道 C（事件订阅）**：**静态类级监听**——旧工程 24 个 bound 类就是 `@Mod.EventBusSubscriber` + 静态 `@SubscribeEvent`（见 §0 事实 6）。折叠后每个新 ID 保留**一个** `@Mod.EventBusSubscriber(modid = Xlvergilbaubles.MODID, bus = Bus.FORGE)` 静态块，内部按 `CurioSearchHelper.findFirstEquippedStack(entity, s -> s.getItem() == THIS)` 取槽 → 读 `variantOf().tier()` → 分档。优先级**不再逐文件抄旧值**，统一按 §2.0 的契约分配（旧工程是"31 个 handler 全挤 `LOWEST`"，靠类扫描顺序，等于没有序；拆分是修这个的唯一时机）。

### 2.0 事件优先级契约（施工强制）

依据：`xlvlib` 里唯一在伤害数值链上的 handler 是 `event\LifeStealOverhealHandler.java:37`（`@SubscribeEvent(priority = EventPriority.LOWEST)`，`:48` 纯读 `event.getAmount()`）；**全 xlvlib 的 `setAmount` / `setBaseAmount` / `setCanceled(true)` 命中数为 0**，所以库天然是只读层。xlvb 的优先级必须在这个事实之上倒推。

| 阶段 | 事件 | priority | 谁 | 为什么是这一档 |
|---|---|---|---|---|
| 否决·移除 | `MobEffectEvent.Remove` | `HIGHEST` | xlvb | 必须在原版清属性之前取消，晚了属性已清 |
| 修正·基础 | `EntityHurtByGunEvent.Pre` | `HIGH` | xlvb | 开镜增幅、转虚数必须早于伤害构造成型 |
| 修正·倍率 | `LivingHurtEvent` | `NORMAL` | xlvb | 线性乘法，位置自由；放这里是为了不跟抗性挤一档 |
| **修正·抗性** | `LivingHurtEvent` | **`LOW`** | xlvb | 必须晚于所有乘法、**必须早于 xlvlib 的 `LOWEST` 只读层**；`LOWEST` 已被库占用，`LOW` 是 5 档里最后一个允许改写的位置 |
| 只读·结算 | `LivingHurtEvent` | `LOWEST` | **xlvlib** | 吸血/溢疗按最终伤害结算 |
| 只读·观察 | `LivingHurtEvent` | `LOWEST` | xlvb | 加效果、记进度、溅射；全是读结果，不改 amount |
| 只读·死亡 | `LivingDeathEvent` | `LOWEST` | xlvb | 必须晚于所有"能否死亡"的裁决（别的 mod 取消复活/免死），否则会把没死的目标算进击杀、推进化 |
| 只读·枪击后（**早档**） | `EntityHurtByGunEvent.Post` / `EntityKillByGunEvent` | `NORMAL` | **xlvlib `GunTriggers`** + xlvb 中需要读"待清零状态"的处理器 | **这一条反直觉，但被时序逼出来的**：`RavenKeyAimHandler.onGunHurtPost/onGunKill`（旧 `:133`/`:142`）在 `LOWEST` 执行 `clearCharge`，而 `LOWEST` 是最后一档、无法再往后排。要让回调读到"本发尚未清零的蓄力"，分发器就必须早于它 |
| 只读·枪击后（**晚档**） | 同上两个事件 | `LOWEST` | xlvb 的蓄力清零、纯观察处理器 | 清零必须最后；不读被清零状态的观察者也放这里。若要保证与清零的先后，**显式指定优先级，不要依赖注册顺序** |
| 否决·施加 | `MobEffectEvent.Applicable` | `LOWEST` | xlvb | 不涉数值，只需最终发言权 |

**两条硬约束**：
1. **`xlvlib` 永不在 `LOWEST` 改写事件数值**（现状已如此，写成契约防止后人往库里加"LOWEST 补一刀"）。
2. **xlvb 任何改写 `amount` / `baseAmount` 的 handler 禁用 `LOWEST`**；抗性结算固定 `LOW`。违反的后果是新加饰品绕过抗性、且不报错。

**已撤销的旧判据**：不再要求"逐文件照抄旧 priority"。旧工程 `JudgementKey:79/:85` 的 `NORMAL` 属漏写而非设计，统一并入上表。

**与 §2.1 的关系**：§2.1 各 ID 表里出现的 `@SubscribeEvent(LOWEST)` 描述的是"订阅哪个事件"，**不是**最终优先级；凡实际会改写 `amount`/`baseAmount` 的，一律按本表上移（Pre 修正 → `HIGH`，LivingHurt 倍率 → `NORMAL`，抗性 → `LOW`）。同理，凡在 `Post`/`Kill` 里**读开镜蓄力或任何会被清零的状态**的，必须上移到 `NORMAL`。

**一条已纠正的判断（留档防重犯）**：曾试图把 xlvlib `GunTriggers` 与 xlvb 的直接订阅"统一到 `LOWEST`"以消除档位差异——那是错的。`LOWEST` 同时承担"最晚执行"的职责，把分发器放进去等于让它与蓄力清零同档，顺序退化为类扫描顺序（正是旧工程 31 个 handler 全挤 LOWEST 的老毛病）。库的落点是 `NORMAL`。

**统一 tier 取值**：`private static int tierOf(ItemStack s)` 封装 `CurioVariantItem.variantOf(s)` → `tier().nbtValue()`（0..3），`0` 视为无效走降级。

### 2.1 逐 ID 设计

| ID | 通道 A（变体 JSON attributes） | 通道 B（applySideEffects） | 通道 C（事件订阅） | 档位差异性质 |
|---|---|---|---|---|
| **xiora** | 攻速/雷伤三项，T1<T2<T3 | `switch(tier)`：T1 仅计时；T2 计时 + 落雷标记；T3 + `CurioSearchHelper.findFirstEquippedStack` 找同槽共鸣目标 | 无（旧工程走 tick） | **数值 + 频率**，但 T3 的 `findEquippedStack` 是机制分支 |
| **seven_thunders** | 弹道/伤害 | 无 | `@SubscribeEvent(LOWEST)` 一个静态方法：`EntityHurtByGunEvent.Post` / `EntityKillByGunEvent` → `tier` 1 短路返回，2 走 `handleHit`，3 走 `handleHit` + Pre 修正 | **机制不同**（T1 无任何回调，T2/T3 是两套不同的 Pre/Post 组合） |
| **summer_beach** | 抗性/伤害 | T1/T2 **不覆写**（0 键纯属性）；T3 覆写：`onPlayerTick` 等价逻辑 + `retainFactor` | 无 | T1/T2 **纯数值**，T3 **机制不同**（T1/T2 的 0 键配置说明旧代码里本就是纯数据） |
| **heaven_fire_judgment** | 火伤/流血强度 | T1 无；T2 覆写 `onEquip` 等价逻辑（`applySideEffects` 里挂 `LibMobEffects.HEAVEN_FIRE_APOCALYPSE_BUFF`）；T3 追加 `HEAVEN_FIRE_APOCALYPSE_DELAY` | `@SubscribeEvent(LOWEST)`：流血结算走 xlvlib `HeavenFireBleedingHandler` + `LibDamageSources.heavenFireBleeding`，本类只提供 tier → 参数 | **机制不同**（T3 多一条延迟 buff 链 + 斩杀结算 `HeavenFireSettlementHandler` 归 xlvb 自建 ~40 行） |
| **griseo** | 减伤/受击冷却 | 无 | 无（`IDamageMitigation` 由 xlvb 的 `XlvbMitigationHandler` 统一分派，见 §3 S5） | **纯数值**（`hurtCooldownTicks()` / `computeCooldownTicks()` 按 tier 返回；两者都是接口方法，覆盖后 `switch` 一行） |
| **qianjie_yicheng** | 攻速/伤害 | T2/T3 `isEventDriven` → 覆写 `applySideEffects` 走 `CurioEffectRefresher.refreshEventDriven` | `@SubscribeEvent(LOWEST)`：T3 的 `onUnequip` 回收 + `onGunHurtPre/Post` | T1 **纯数值**；T2 **半机制**（依赖派生属性 `dependsOnOtherAttributes`）；T3 **机制不同** |
| **kalpas** | 自伤/增伤 | T1/T2：`applySideEffects` 施加自身 buff；T3：追加 `declareVariantModifiers` 里 `getWeaponTypeRestriction` 前置过滤 | 无 | **机制不同**（T3 有武器类型门槛 + `dependsOnOtherAttributes`） |
| **imer** | 伤害/暴击 | T2/T3 `isEventDriven` | `@SubscribeEvent(LOWEST)`：T2 `onLivingHurt` 单段；T3 双段（含 attacker resolve） | **机制不同**（计数的 0 键说明全是硬编码比例） |
| **su** | 减伤/回血 | T1–T3 均覆写：`curioTick` 等价 + `retainFactor` | 无 | **纯数值**（`calculateRetainFactor` 一个 `switch`） |
| **wanwu_xiumian** | 冷却/时长 | 三档均 `curioTick`：T1 停单体、T2 停范围内、T3 + 枪击延长 | `@SubscribeEvent(LOWEST)`：T3 的 `onGunHurtPre/Post` | T1/T2 **数值+范围**；T3 **机制不同** |
| **vill_v** | 伤害/移速 | 三档 `curioTick`，仅间隔与判定半径不同 | 无 | **纯数值**（246 行 → 90 行的样板；建议此 ID 作为第一个落地的「折叠验证件」） |
| **xukong_wancang** | 枪伤/暴击 | T1/T2 `curioTick` 累积，T3 + Pre 瞬发 | `@SubscribeEvent(LOWEST)`：`onGunHurtPost` ×3 档，T3 多 `onGunHurtPre` | T1/T2 **数值**；T3 **机制不同** |
| **aponia** | 减伤/移速 | 三档都覆写：`FluidWalkHelper` 注册 + T1 的 debuff 三连（`debuffChance/Duration/Count`） | `@SubscribeEvent(LOWEST)`：T1/T3 `onGunHurtPost`（施加 debuff），T2 无 | T1/T3 **机制相同数值不同**，T2 **机制不同**（无 debuff） |
| **wangshi_de_kuqiu** | 虚数抗性/感染强度 | 三档 `applySideEffects` 里 `applyInfectionAura`（走 `ImaginaryConversionHelper.applyInfection`），T3 追加枪击前施加 | `@SubscribeEvent(LOWEST)`：仅 T3 `onGunHurtPre` | **同机制，纯数值**（三档都是 3 键、同方法名 → 合一支柱） |
| **eden** | 光环四参数 | 三档 `applyAura`：每 tick 遍历 `auraRange` 内玩家给 buff | 无事件；但有**技能键**：`EdenSeriesSkillC2SPacket` → 服务端 `applyAura` 立即触发 | **纯数值**（5 键 × 3 档同构） |
| **eden_star** | 传送相关 | 无 tick | 6 个传送钩子（`onEnderEntityTeleport` / `onEnderPearlTeleport` / `onChorusFruitTeleport` / `onTeleportCommand` / `onSpreadPlayersCommand` / `handleTeleport`）→ **三个档共用一个 handler，按 tier 决定范围/次数**；T3 追加 `onGunHurtPre` | T1/T2 **纯数值**；T3 **机制不同** |
| **kosma** | 攻速/伤害/暴击 | `FluidWalkHelper` + T2/T3 的 `isEventDriven` | 无 | **纯数值** |
| **dizang_yuhun** | 削甲比例 | 无 | `@SubscribeEvent(LOWEST)`：`onLivingHurt` ×3 档；T3 多 `resolveAttacker`（区分枪 vs 近战） | T1/T2 **纯数值**；T3 **机制不同** |
| **mebius** | 每种类加成 | 无 | `@SubscribeEvent(LOWEST)`：`EntityLivingDeathEvent` → 记录击杀种类 → `getKilledTypeCount` → 派生属性 | **同机制纯数值**，但需要**玩家级持久数据**（见 §2.2） |
| **wangshi_de_sheying** | 移除概率 | 无 | `@SubscribeEvent(LOWEST)`：`onGunHurtPost` ×3；T3 多 `onGunHurtPre` | T1/T2 **纯数值**；T3 **机制不同** |
| **hua** | 护甲百分比 | `armorPct` 随 tier 变；T2 起 `isEventDriven` | 无 | **纯数值** |
| **yuduchen** | 停手概率 + 虚数护甲 | 无 | `@SubscribeEvent(LOWEST)`：`onLivingHurt` ×3；T3 多 `resolveAttacker` | T1/T2 **纯数值**；T3 **机制不同** |
| **pado_philipis** | 钓鱼概率 | 无 | 无 tick；事件是 `ItemFishedEvent` + `LivingDropsEvent` → 三档共用 handler，`specialFishChance` 按 tier | **纯数值**（427 行 → 230 行是第二大的去重收益） |
| **wangshi_de_huanmeng** | 伤害倍率 | 无 | `@SubscribeEvent(LOWEST)`：`onLivingHurt` ×3；T3 多 Pre/Post | T1/T2 **纯数值**；T3 **机制不同** |
| **zhen_wo** | 屏障参数 | 覆写：`applySideEffects` = 等价旧 `curioTick`，维持屏障 tick；`isBarrierTarget` / `healAllies` / `applyBarrierEffects` 保留为实例方法 | `@SubscribeEvent(LOWEST)` ×2：`ZhenWoImmunityProtectionHandler` 等价 + `DamageResistanceHandler` 等价；另有 C2S `ActivateZhenWoBarrierC2SPacket` 触发 `activateBarrier` | **无档位差异**（单变体），但机制最重（400 行 + 网络 + 客户端渲染） |
| **heiyuan_baihua** | 虚数增伤 | 无 | `@SubscribeEvent(LOWEST)` ×2：`onLivingHurt` + `onGunHurtPost`（两处独立旧监听 → 合并为一个类里的两个静态方法） | **无档位差异**（单变体） |

### 2.2 三个必须单独说的机制点

1. **梅比乌斯的击杀种类计数（ID 19）**。**v2 更正**：既不靠 `TccPlayerDataCapability`，也不需要 `player.getPersistentData()`——计数存在**物品自己**的 NBT 上：`Mebius.KILL_KEY_PREFIX = "tcc_kill_count_"`（`Mebius.java:34`），键 = 前缀 + 编码后的实体 id，`getKilledTypeCount(stack)`（:62）数前缀键个数，写入在 :147-149。因此：①折叠后三档共用一个 stack，计数跨档继承，与旧版 `result.setTag(tag.copy())` 等价；②`AnvilEvolutionHandler` 只删 `EvolutionNbtKeys.KILL_COUNTS`（`"KillCounts"`，别的键），`tcc_kill_count_*` 会留着——**保持现状，别在折叠时"顺手修好"**；③种类数上限读 `shesha_line_kill_type_record_limit`（配置 1 键），必须随物品一起搬进 xlvb（§11）。
2. **天火流血（ID 4）**。`HeavenFireBleedingEffect` / `HeavenFireApocalypseBuffEffect` / `HeavenFireApocalypseDelayEffect` / `HeavenFireBleedingHandler` / `LibDamageSources.heavenFireBleeding` **全部已在 xlvlib**（`registry/LibMobEffects.java`、`event/HeavenFireBleedingHandler.java`）。xlvb 只需 `LibMobEffects.HEAVEN_FIRE_BLEEDING.get()` + xlvb 自建 ~40 行 `HeavenFireSettlementHandler`（旧为 19 行 + 20 行两文件）。别重复写药水效果。
3. **虚数感染（ID 14 载体 + 全体 tdk 输出）**。`ImaginaryConversionHelper`（旧 72 行）做两件事：①`EntityHurtByGunEvent.Pre` 把枪械伤害转成 `imaginary_damage`；②`Post` 时按攻击者 tier 施加 `ImaginaryInfection`。这是**全局单点**，不该散在物品里——xlvb 建 `XlvbImaginaryConversionHandler` 一个类，物品只提供 `resolveMaxLevel(attacker)` 用的 tier 上限（`ImaginaryInfectionHelper.resolveMaxLevel` 旧为 31 行）。

---

## 3. 切片（slice）顺序与文件清单

约定：`SRC` = `D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios\src\main\`，`LIB` = `D:\Mods Engineering\TccMods\1.20.1\xlvlib\src\main\`，`DST` = `D:\Mods Engineering\TccMods\1.20.1\xlvergilbaubles\src\main\`，包根 `com\xlxyvergil\xlvergilbaubles`。

| 片 | 目标 | 来源 | 依赖 | 验收 | 工作量 | 并行 |
|---|---|---|---|---|---|---|
| **S0 主类与骨架** | `DST\java\...\Xlvergilbaubles.java`（~120 行）、`mods.toml`（depends: forge/xlvlib/curios/tacz）、`pack.mcmeta`、`gradle.properties` set `modid=xlvergilbaubles` | `SRC\java\com\xlxyvergil\tcc\TaczCurios.java`(180) | — | `gradlew build` 通过；进服无 crash | 3 文件 / ~150 行 | 串行（all） |
| **S1 属性/伤害类型基座** | `XlvbAttributes.java`（`imaginary_damage_resistance`，默认 0，range 0–100）、`XlvbDamageSources.java`（`IMAGINARY_DAMAGE`/`IMAGINARY_DAMAGE_MELEE` + `IMAGINARY_DAMAGE_TAG` + `TACZ_BULLETS_TAG` + `imaginaryDamage(level, bullet, attacker)`）、`data\xlvergilbaubles\damage_type\{imaginary_damage,imaginary_damage_melee}.json`、`data\minecraft\tags\damage_type\*`（8 个） | `SRC\java\...\core\TccDamageSources.java`(62)、`SRC\java\...\attribute\TccAttributes.java`(46)、`SRC\resources\data\tcc\damage_type\*`、`SRC\resources\data\minecraft\tags\damage_type\*`(8) | S0 | 编译；`/damage` 用自定义类型不崩；实体属性注入成功（`EntityAttributeModificationEvent`） | 4 java / 2 json / 8 json / ~180 行 | 可与 S2 并行 |
| **S2 26 物品 + 槽位 + 变体数据** | `registries\XlvbItems.java`（26 个 `new <Class>()` + `COLLAPSE_CRYSTAL`）、`registries\XlvbCreativeTab.java`、`items\materials\CollapseCrystal.java`、`util\CollapseCrystalData.java`、`items\bound\` 26 个类骨架（先只有 `super(properties)` + `declareVariantModifiers` 空实现）、`data\curio_variants\*.json`（74）、`data\curios\tags\items\{tcc_3rd,tcc_tdk,tcc_kb}.json`、`data\xlvergilbaubles\tags\items\{true_self_materials,heiyuan_baihua_materials}.json`、`assets\xlvergilbaubles\textures\slot\{tcc_3rd,tcc_tdk,tcc_kb}.png` | `SRC\...\registries\TccItems.java`(1026，只取 74+崩坏结晶)、`SRC\...\creativetab\TccCreativeTab.java`(209，只取段 9 + 终章)、`SRC\...\items\BoundCurioItem.java`(218)、`SRC\...\items\materials\CollapseCrystal.java`、`SRC\...\util\CollapseCrystalData.java`(105)、`SRC\resources\data\curios\tags\items\*` | S0, S1 | 26 物品出现在创造页；`/give` 26 个 id 都能拿到；铁砧能放结晶；`curios` 槽位图标显示 | 28 java / 74+5 json / 3 png / ~1200 行 | S2 内部分 3 批可并行（物品注册 / 变体 JSON / 槽位+标签） |
| **S3 虚数体系运行时** | `attribute\XlvbAttributeEvents.java`、`event\DamageResistanceHandler.java`、`util\ImaginaryResistanceHelper.java`、`util\ImaginaryConversionHelper.java`、`util\ImaginaryInfectionHelper.java`、`effect\ImaginaryInfectionEffect.java`、`effect\ImaginaryCollapseEffect.java`、`registries\XlvbMobEffects.java`、`config` 侧 `imaginary_*` 段 | `SRC\...\event\TccAttributeEvents.java`(192)、`SRC\...\event\DamageResistanceHandler.java`(80)、`SRC\...\helpers\ImaginaryResistanceHelper.java`(66)、`SRC\...\util\ImaginaryConversionHelper.java`(72)、`SRC\...\util\ImaginaryInfectionHelper.java`(31)、`SRC\...\effect\ImaginaryInfectionEffect.java`(40)、`SRC\...\effect\ImaginaryCollapseEffect.java`(64) | S1 | 枪伤被转成虚数伤害；虚数抗性减伤生效；感染/坍缩两个效果可给 | 9 java / ~620 行 | 与 S2 并行 |
| **S4a–S4d 26 类机制实现** | `items\bound\<26>.java` 填实（按 §2 表逐 ID） | `SRC\...\items\curios\bound\*.java`(74 文件 7963 行) | S2（骨架）+ S3（虚数助手） | 每批完成即可 `/give` 实测该 ID 三档行为 | 26 java / ~4500 行 | **分 4 批并行**：S4a ID1–7（七雷/天火/格蕾修/千劫）、S4b ID8–13（苏/维尔薇/阿波尼亚）、S4c ID14–19（伊甸/科斯魔/梅比乌斯）、S4d ID20–26（华/帕朵/终章） |
| **S5 事件体系** | `event\XlvbMitigationHandler.java`（`IDamageMitigation` 分派，~60 行）、`event\XlvbGunPreHandler.java`（`EntityHurtByGunEvent.Pre` 虚数转换入口，~50 行）、`event\FluidWalkHandler`（走 lib `FluidWalkHelper`）、`event\TeleportHandler`（`eden_star` 6 钩子）、`event\FishingHandler`（`pado`）、`event\HeavenFireSettlementHandler`（40 行）、`util\XlvbKilledTypeStore.java`（梅比乌斯持久计数）、`compat\maid\MaidCompat` 复用 lib | `SRC\...\event\CurioCombatEventHandler.java`(218)、`SRC\...\event\SerpentSplashHandler.java`(130)、`SRC\...\event\RavenKeyAimHandler.java`(220)、`SRC\...\event\FishCaughtStatHandler.java`(29)、`SRC\...\handlers\HeavenFireSettlementHandler.java`(20)、`SRC\...\event\HeavenFireHealthListener.java`(45) | S3, S4 | 装备后所有被动效果每 tick 正确施加；卸下后属性残留为 0（重点验收） | ~10 java / ~700 行 | 与 S4 并行（接口先定死） |
| **S6 进化 / 成就 / 阶位（搬运，非自建）** | `evolution\` 14 个类（改包名 + 全部 `@Mod.EventBusSubscriber(modid = TaczCurios.MODID, …)` 改 `Xlvergilbaubles.MODID`）、`util\{EvolutionNbtKeys,KillEventDedupe,CurioGrantHelper}.java`、`resources\xlvergilbaubles_defaults\*.json`(3)、`resources\data\xlvergilbaubles\advancements\*.json`(75) | `SRC\java\...\evolution\*.java`(14 文件 3004 行)、`SRC\java\...\util\{CurioGrantHelper(122),KillEventDedupe(34),EvolutionNbtKeys(8)}.java`、`SRC\resources\tcc_defaults\*.json`(2304+804+86)、`SRC\resources\data\tcc\advancements\*.json`(75) | **S2**（evolve 目标要能解析出物品）、**S13**（capability）、S1 | 验收见 §7.2（含「未解锁成就时铁砧不产出」与「T1 + 无 NBT 结晶 → 同一 item id、NBT 变 T2」） | 17 java / 78 json / ~3200 行（≈90% 是改包名与 modid 常量，逻辑一行不改） | 与 S4 并行，但**必须在 S13 之后** |
| **S7 mixin + AT** | `mixin\ImaginaryDeathDropMixin.java`(30)、`mixin\FluidWalkMixin.java`(28)、`mixin\LivingEntityActiveEffectsGuardMixin`+`LivingEntityEffectProtectionMixin`（已在 lib，不搬）、`xlvergilbaubles.mixins.json`、`META-INF\accesstransformer.cfg`（若有） | `SRC\...\mixin\{ImaginaryDeathDropMixin,FluidWalkMixin}.java` | S3 | 专用服务端启动无 mixin 报错；流体行走不崩 | 2 java + 1 json / ~60 行 | 并行 |
| **S8 网络** | `network\XlvbNetwork.java`（channel `xlvergilbaubles:main`，`PROTOCOL_VERSION` 自管）、`SyncXlvbConfigS2CPacket`、`SyncZhenWoBarrierS2CPacket`、`ActivateZhenWoBarrierC2SPacket`、`EdenSeriesSkillC2SPacket`、`ClientPacketHandler` | `SRC\...\network\{NetworkHandler 194, SyncZhenWoBarrierS2CPacket 28, ActivateZhenWoBarrierC2SPacket 26, EdenSeriesSkillC2SPacket 26, ClientPacketHandler 95}`、`SRC\...\config\TaczCuriosConfig.java` 的 `toTomlString` 部分 | S0, S4d（zhen_wo）, S9（config） | 登录时配置整份 TOML 同步成功；按技能键服务端生效 | ~6 java / ~300 行 | 与 S4 并行 |
| **S9 配置** | `config\XlvbConfig.java`（26 个物品段，按 `tier1/tier2/tier3` 三级 + 14 个机制段；键名沿用旧 `snake_case`）、`config` 加载与 `onConfigChanged` 钩子 | `SRC\...\config\TaczCuriosConfig.java`(2360，只取 §1.2 表中 26 个物品段 + `curio_removable_by_tier` / `heaven_fire_*` / `imaginary_*` / `pado_door_easter_egg` / `fish_food_*` / `shesha_line_kill_type` / `golden_buff_blacklist` / `adaptation` 等) | S0 | 生成的 TOML 键与旧工程同名；改键立即生效 | 1 java / ~1100 行 | 与 S4 强耦合，**必须串行于 S4 之后**（或先定 key 常量表再并行） |
| **S10 client** | `client\XlvbClientEvents.java`、`client\VariantModelPropertyBinder.java`（`ItemProperties.register(item, VariantPredicateRegistry.PREDICATE_VARIANT, ...)`）、`client\ZhenWoBarrierRenderer.java`(163)、`client\ZhenWoBarrierClientData.java`(54)、`client\ZhenWoBarrierKeys.java`(25)、`client\EdenSeriesSkillKeys.java`(25)、`client\SkillInput.java`(69)、`client\XlvbTooltipExtension.java`（挂 `LibClientTooltip.registerExtension`） | `SRC\...\client\*` | S4, S8 | 客户端渲染变体贴图（74 外观）；真我屏障可见；F3+H 无纹理缺失 | ~8 java / ~450 行 | 与 S4 并行 |
| **S11 资源与 lang** | `assets\xlvergilbaubles\models\item\*.json`（74 变体模型 + 26 物品基模型）、`textures\item\*.png`（74）、`lang\{zh_cn,en_us}.json`（26 物品名 + 74 变体名 + tooltip 键 + 消息） | `SRC\resources\assets\tcc\models\item\*`(172)、`textures\item\*`(169)、`lang\{zh_cn,en_us}.json` | S2 | 模型/贴图/译名全齐；无 `missing texture` | ~100 json + 74 png / — | 与 S4 并行 |
| **S13 capability（新）** | `capability\TccPlayerDataCapability.java`(411 → 包 `...xlvergilbaubles.capability`)、`capability\CurioAdaptationCapability.java`(216)、主类 `RegisterCapabilitiesEvent` 注册（照抄 `SRC\java\...\TaczCurios.java` 的 capability 注册块）、`PlayerEvent.Clone` 复制钩子 | `SRC\java\com\xlxyvergil\tcc\capability\*.java` | S0 | 死亡重生后成就进度/`customStat`/访问群系集合不丢；`/advancement` 进度可写可读；`CurioAdaptationCapability` 装备/卸下可增删条目 | 3 java / 627 行搬运 + ~30 行代码 | 与 S4 并行 |
| **S14 link（新）** | `link\AttributeLinkRegistry.java`(211)、`link\AttributeLinkData.java`(17)、`AddReloadListenerEvent` 注册 + 与本模组网络（S8）对齐的同步包 | `SRC\java\com\xlxyvergil\tcc\link\*.java`、`SRC\resources\data\tcc\tcc_links\*.json`（若有） | S0、与 S8 联调 | `data/xlvergilbaubles/tcc_links/*.json` 加载后，装上「源 curio」时目标属性按 `ratio` 生效、uuid 稳定、卸下即回滚 | 2 java / 228 行 + 数据 | 与 S4 并行 |
| **S15 数据重写与迁移（新）** | `xlvergilbaubles_defaults\{key_tiers,evolution_rules,achievement_definitions}.json` 按 §8/§9/§10 重写；75 个 advancement 全量改名（`tcc:` → `xlvergilbaubles:`、icon 换 26 个新 id、`tcc_root` 的 icon 换 xlvb 自己的物品）；74 旧 id → 26 新 id 的玩家存档迁移（登录时改 NBT：`xlcc_variant`/`tcc_tier`/`Progress_*`/`tcc_kill_count_*` 前缀换算） | 见 §7.4、§8、§9、§10 | S6 + S2 | 见 §7.2、§8.4、§9.4 的逐条验收 | 3 json 重写(3194 行) + 75 json 改名 + ~120 行迁移器 | **串行于 S6 之后** |
| **S12 冒烟** | 无新代码 | — | S0–S11、S13–S15 | ①专用服务端启动；②客户端连接；③26 个 id `/give` 全出图；④每系列 T1→T2→T3 铁砧进化；⑤崩坏结晶集 12 素材合成终章；⑥装备/卸下后属性归零；⑦`tcc_kb` 槽位单件；⑧75 个 advancement 全部可授（无 `Couldn't load advancement` 日志）；⑨旧存档（74 旧 id）登录后物品与进度正确迁移 | — | 串行（最后） |

**关键串行链**：`S0 → S1 → S2 → S3 → S4 → S5 → S9 → S12`；第二条链 `S2 → S13(capability) → S6(evolution) → S15(数据迁移) → S8(网络同步) → S12`。
**可并行**：S2 / S3 与 S1 之后并行；S4a–S4d 四批并行；S6 / S7 / S8 / S10 / S11 / S13 / S14 / S15 与 S4 并行（S6 需先有 S2 的物品 id 与 S13 的 capability；S15 需先有 S6 的类改完包名）。

---

## 4. xlvlib 侧缺口（v2 复核）

v1 的结论「只有 1 个真缺口（G1）」**两半都错**：G1 不存在（evolution 归 xlvb），而 v1 判「不需要」的 G4 反而才是真缺口。

**结论：xlvlib 没有需要在库里补的机制缺口；xlvb 侧必须自建 1 个 util（G1'），其余 4 项维持不动。**

| # | 项 | 复核结论 | 处理 |
|---|---|---|---|
| ~~G1~~ | ~~变体进化执行器~~ | **作废**。`VariantDefinition.evolutionTarget()` / `evolutionTargetId()` 在 xlvlib 里确实无人消费，但那是因为消费者（`AnvilEvolutionHandler`）在旧工程里——现在它归 xlvb。进化执行权威 = `EvolutionRegistry` 规则表 + `RuleAdvancementMapping` 成就判定，不是变体 JSON 的字段。 | 不补。搬运旧实现（S6），逻辑不改。 |
| **G1'** | **`CurioGrantHelper`（真缺口，v1 判断错误）** | `achievement_definitions.json` 的 reward 实测分布：`evolve` **36** 条、`grant` **24** 条。`AchievementRewards.execute:33` 的 grant 分支直接 `CurioGrantHelper.give(player, stack, reward.getOverflow())`；`AchievementDefinitions:379-382` 的 `getOverflow()` 依赖 `CurioGrantHelper.OverflowMode` 枚举；`EvolutionRegistry:479/697` 的 `Grant` 记录也用它。**所以那 24 条发饰品奖励必须有这个类**，v1 说「xlvb 不需要」是错的。 | **xlvb 自建** `util\CurioGrantHelper.java`（源 122 行，含 `OverflowMode{INVENTORY_THEN_DROP,…}`）。**不上提 xlvlib**：它要判断 xlvb 自己的 curio 槽（`tcc_3rd`/`tcc_tdk`/`tcc_kb`），属内容语义。 |
| G2 | `IDamageMitigation` 无通用分派器 | 维持原判 | 不补；xlvb 自建 `XlvbMitigationHandler`(~60 行) |
| G3 | 无玩家级持久计数工具 | 维持原判，且**现在也不需要**：梅比乌斯计数在物品 NBT（§0.2），玩家级成就进度用搬过来的 `TccPlayerDataCapability` | 不补 |
| G4 | 无 `CurioGrantHelper` | **推翻**，见 G1' | 自建 |
| G5 | 无虚数伤害类型 / 虚数属性 | 维持原判，属内容语义 | 不补；xlvb 自建 `XlvbDamageSources` / `XlvbAttributes` |

**明确不要往 lib 塞的**（v2 扩了这一条）：26 个物品类、虚数三 helper、崩坏结晶、成就/advancement 数据、`tcc_3rd` 槽位注册、**`evolution/` 任何类、`capability/` 任何类、`link/` 任何类、`tcc_defaults` 任何数据**。它们都是「神之键这一套内容」的私产，既非通用机制、也无第二个消费者。

---

## 5. 风险清单

| # | 风险 | 现象 | 触发条件 | 检测方法 |
|---|---|---|---|---|
| R1 | **`@Mod.EventBusSubscriber` modid 静默不匹配** | 类里写了 `@SubscribeEvent` 也编译通过，但事件永不触发；无日志、无异常 | 注解写成 `modid = "xlvlib"` / `"tcc"`，或漏写 `modid`（Forge 猜错），或 `bus` 写成 `MOD` | 在 handlers 首行加 `LOGGER.debug`；启动后用 `/xlvb debug` 或断点确认；**统一用一个常量 `Xlvergilbaubles.MODID`**，禁止字面量 |
| R2 | **变体 `slot` 与 curios 标签是「与」关系** | 变体 JSON 写 `slot: "tcc_3rd"` 但物品没进 `curios/tags/items/tcc_3rd.json` → 装备被拒，tooltip 显示"不允许装备于此槽位" | 折叠后忘改标签（旧 37 条 → 新 13 条），或物品 id 与变体 id 不一致 | 冒烟第 ③ 步逐个 `/give` 后尝试装备；标签用 `tag dump` 或在 JEI/curios 界面确认 |
| R3 | **`Rarity` 重复创建崩服** | `IllegalStateException` / 稀有度颜色错乱；或 `Rarity.create("xlvlib_rift", ...)` 被调用两次 | 自己 `Rarity.create` 而不用 `LibRarities.RIFT`；或 `VariantDefinition.rarity` 指向未 `declare` 的 id | 全局 grep 禁止 `Rarity.create`；`curio_variants` 的 `rarity` 只允许 `minecraft:common|uncommon|rare|epic` 与 `xlvlib:rift` |
| R4 | **事件优先级排错** | 伤害数值偏高/偏低、护盾挡不住、斩杀不触发、吸血虚高；不报错 | 旧工程 166 处订阅里 39 处写了 priority，其中 **31 处挤在 `LOWEST`**，同档顺序等于类扫描顺序。折叠时若不按 §2.0 契约重排，抗性可能落到 `LOWEST` 与 xlvlib 的吸血并肩 → 抗性偶发不生效；或倍率落到吸血之后 → 吸血基数偏小 | 按 §2.0 表分配：抗性固定 `LOW`、倍率 `NORMAL`、Pre 修正 `HIGH`、只读观察 `LOWEST`。冒烟时对比旧版同套装备的伤害数字与回血量 |
| R5 | **config 键改名后静默失效** | 玩家改了配置没效果；`ForgeConfigSpec` 不报错，只生成新旧两份键 | 旧的 `snake_case` 键被"顺手规范化"；或 tier 分档把 `xxx_chance` 拆成 `tier1_chance` 时旧键不再被读 | 保留旧键名，新增档位用**后缀**（`xxx_chance_t1/t2/t3`）并在 `onConfigChanged` 里读旧键做一次性回填；冒烟时逐档改一个键验证生效 |
| R6 | **崩坏结晶素材去重按 item id，不看 tier** | 玩家用 T1 变体也能被结晶记录 → 12 素材门槛被轻松刷满 | 折叠后同一 id 的 T1/T2/T3 都是同一个 Item（现状 `isRecorded/record` 只比 `ForgeRegistries.ITEMS.getKey(item)`） | 冒烟：拿 `xiora` T1 + T2 + T3 各一个喂结晶，必须只记 1 种且**必须是 T3 才记**；`CollapseCrystalData.record` 必须加 `variantOf(stack).tier() == Tier.T3` 前置 |
| R7 | **`true_self_materials` / `heiyuan_baihua_materials` 标签内容过期** | 结晶永远集不满 12 种 | 两个标签里写的是旧 T3 物品 id（`aomie`/`tianhui`/…），折叠后这些 id 已不存在 | 标签必须改写为 12 个**物品 id**（`kalpas`/`su`/`vill_v`/`kosma`/`mebius`/`hua`/`pado_philipis`/`xiora`/`summer_beach`/`griseo`/`aponia`/`eden` 与 `seven_thunders`/`heaven_fire_judgment`/`qianjie_yicheng`/`imer`/`wanwu_xiumian`/`xukong_wancang`/`wangshi_de_kuqiu`/`eden_star`/`dizang_yuhun`/`wangshi_de_sheying`/`yuduchen`/`wangshi_de_huanmeng`）；冒烟时确认 12 条都在 |
| R8 | **属性修饰符残留** | 卸下饰品后攻速/伤害仍高；重登才恢复 | `VariantModifier.apply` 用瞬时修饰符，靠 `applySideEffects` 每 tick 续命；若 `removeAllVariantModifiers` 没在 `onUnequip` 调用，或变体 id 读不到（NBT 被清），UUID 派不出来 | 冒烟第 ⑥ 步：装备→卸下→`/attribute` 查基值；再重载区块；残留即为 bug |
| R9 | **联动的 T3 无路径** | 12 个 tdk 链的 T3 一个都得不到 | `linkedEvolves` 的语义是"另一条链的饰品在主链 T3 成就达成后也能走铁砧进化"。**v2 起由旧 `EvolutionRegistry` + `AchievementDefinitions` 原生支持**（`achievement_definitions.json` 里 37 条 evolve 中有 14 条是 `linkedEvolves[]`，`AnvilEvolutionHandler.resolveEvolutionTarget` 已在处理）——**不要再自建执行器**，也不要试图把联动语义塞进 `curio_variants.evolutionTarget`。 | 冒烟：先完成 3rd 链 T3 成就，再拿对应 tdk 链 T2 + 结晶走铁砧，必须出 T3 |
| R10 | **不可卸下判定丢失** | 终章与 2 个 T3 变体能被扒下来 → 崩坏结晶回收逻辑失效 | `special` 在 xlvlib `Tier` 里不存在；折叠后同一 item id 有 T1/T2/T3 三档，照搬 `KeyTierRegistry.tierOf(String itemId)` 读 item id 的写法会全部返回同一个 tier | 改用 §8.3 的 `tierOf(ItemStack)`：先读 NBT `tcc_tier`，再用「不可卸下变体白名单」把 4 个 id 提升为 `SPECIAL`。冒烟时把 4 个 special 变体都尝试卸下一次 |
| R11 | **客户端 class 在专用服务端被加载** | 专用服务端启动即 `NoClassDefFoundError`（如 `ItemProperties` / `Screen`） | 26 个物品类里写 `import net.minecraft.client...`，或主类直接引 `client.*` | 旧工程的做法是 `Class.forName` 延迟加载（`TaczCurios.java:168`）；xlvb 沿用：`FMLEnvironment.dist == Dist.CLIENT` 才 `Class.forName`；冒烟必须先跑 `runServer` 再跑 `runClient` |
| R12 | **`VariantNbt.read` 返回 null 的静默降级** | 物品显示成 T1 名字、无 tooltip、模型回退 0；看起来"只是没贴图" | 变体 id 拼错、`tcc_tier` 超 0–3、数据包未加载 | `curio_variants` 74 个文件名必须与 `variant id` 完全一致（文件名即 id）；启动日志里 xlvlib 会对非法定义打 `warn`，冒烟时检查日志 |
| R13 | **advancement 父节点缺失导致进化静默锁死** | 铁砧放对了但不产出，无任何报错；玩家以为配方错 | 75 个 advancement 没整体搬家、或改了命名空间没同步改 `parent`。1.20.1 的 `AdvancementList.add` 对父节点缺失的条目会一直 pending，一轮无进展后打 `LOGGER.error("Couldn't load advancement …")` 并**整棵子树丢弃**；`getAdvancement(id)` 返回 `null` → `RuleAdvancementMapping` 全部降级 → 进化永假 | 详见 §10.2。验收：启动后 `/advancement grant @s only <每个 id>` 都能成功，且日志无 `Couldn't load advancement` |
| R14 | **`Progress_*` 键改名后玩家进度凭空归零或一升级就满** | 老存档的虚数抗性增长消失，或新档 T2 一装上就满 | 见 §9。旧版 25 条规则共用一个 `Progress_tcc_imaginary_damage_resistance` 键；折叠后若共用键，则 T1/T2/T3 三条规则命中同一 stack、争同一个 cap 闸门 → 只有先跑的那条活着 | 按 §9 的「每档一份」执行，并写一次性迁移（旧键值 → 按物品当前 tier 写入新键） |
| R15 | **`evolution` 搬运时漏改 modid 常量** | 与 R1 同现象：编译通过、事件永不触发；进阶版是 `SyncDataFilesS2CPacket` 同步了 `KeyTierRegistry.readConfigText()` 但对端 `applySyncedText` 未注册 → 客户端与服务端阶位不一致 | 14 个类里 6 个带 `@Mod.EventBusSubscriber`；`AnvilEvolutionHandler` 用 `bus = FORGE`、其余用默认 bus，逐个核对 | 全量 `grep -n "TaczCurios.MODID\|MODID ="` 清算；脚手架里只留一个 `Xlvergilbaubles.MODID` 常量 |
| R16 | **`tcc_kill_count_*` 在进化时被"顺手清零"** | 梅比乌斯 T3 的击杀种类数被重置，难度曲线变化，且没人知道为什么 | 有人看到 `AnvilEvolutionHandler` 里 `remove(EvolutionNbtKeys.KILL_COUNTS)` 就以为该把前缀键也清了 | 保持旧行为（不清，跨档继承，见 §0.2）；若确要清，先改 `EvolutionNbtKeys` 的语义并写进 PLAN，不要静默改 |

---

## 6. 施工顺序建议（给执行者的一段话）

先做 **S0+S1**（能起服、有虚数伤害类型），再 **S2 只做 `vill_v` 一个物品**（3 变体数据 + 装备 + 属性），把「变体 → NBT → 属性 → tooltip → 模型」这条链端到端跑通；确认无误再一次性铺 26 个。`vill_v` 是 74 个类里最同构的一组（3×82 行、6 个配置键、零事件订阅），拿它当折叠验证件最省事。之后按 S4a→S4d 四批并行推，S9 配置必须等 S4 的键表稳定后再写，否则返工。

S13/S14/S6/S15 这条支线可以**从第一天就并行开工**（它们不依赖 S4 的任何行为实现，只依赖 S2 的物品 id 表）。建议顺序：S13(capability) → S6(evolution 改包名) → S15(数据重写) —— 因为 S6 的 `RuleAdvancementMapping` 直接调 `TccPlayerDataCapability`，S15 又要用 S6 的类去验证 75 个 advancement 能加载。

---

## 7. 新增切片：evolution / capability / link / tcc_defaults（v2）

### 7.1 `evolution/` 14 个文件（全部归 xlvb，改包名搬运）

源目录 `SRC\java\com\xlxyvergil\tcc\evolution\`，目标包 `com.xlxyvergil.xlvergilbaubles.evolution`。

| 文件 | 行数 | 关键对外签名 / 职责 | 前置依赖 |
|---|---|---|---|
| `EvolutionRegistry.java` | 783 | `getRulesByTypeAndItemOrEmpty(RuleType, String)`、`getRule(String)`、`getRulesByTriggerOrEmpty`、`readConfigText()`/`applySyncedText(String)`、`loadOnce()`；内部 `Rule`/`Progress`/`LinkedEvolve`/`Grant` | 数据 `xlvergilbaubles_defaults/evolution_rules.json`；`CurioGrantHelper.OverflowMode` |
| `AchievementDefinitions.java` | 432 | `all()`、`AchievementDef`、`reward.isEvolve()/to()/item()/linkedEvolves()`、`getOverflow()` | 数据 `achievement_definitions.json`；`CurioGrantHelper` |
| `AchievementRewards.java` | 35 | `execute(...)`：grant → `CurioGrantHelper.give`；evolve → `return false`（不替换物品） | `EvolutionRegistry`、`CurioGrantHelper` |
| `AchievementConditionMatcher.java` | 207 | 条件匹配（持有枪型 / 实体 key / AND·OR） | `EntityConditionHelper`、`GunTypeChecker`（lib 已有） |
| `RuleAdvancementMapping.java` | 180 | `isAdvancementDone(ServerPlayer,String)`、`awardSteps/awardNextCriterion/awardAll/awardMultiTypeKill/arePrerequisitesMet` | `TccPlayerDataCapability`（→ S13） |
| `KeyTierRegistry.java` | 251 | `enum KeyTier{NONE,T1,T2,T3,SPECIAL}`、`tierOf(ItemStack)`、`tierOf(String)`、`readConfigText()`/`applySyncedText(String)` | 数据 `key_tiers.json`（**改法见 §8**） |
| `AnvilEvolutionHandler.java` | 100 | `@Mod.EventBusSubscriber(bus = FORGE)` 的 `onAnvilUpdate`：左槽已绑定饰品 + 右槽无 NBT 崩坏结晶 → 查 `AchievementDefinitions` 的 evolve reward + `RuleAdvancementMapping.isAdvancementDone` → 产出新栈（`tag.copy()` + `remove("KillCounts")` + `resetCapCountersForItem`） | `KeyTierRegistry`（间接）、`AchievementDefinitions`、`RuleAdvancementMapping`、`CollapseCrystal` |
| `StatPollingEventHandler.java` | 302 | 统计轮询：把 `progress.nbtKey` / `capCounterKey` 写进载体的物品 NBT，`Math.min(old+value, cap)` | `TccPlayerDataCapability`（customStat/群系/维度） |
| `LivingDeathEventHandler.java` | 269 | 击杀结算 + `resetCapCountersForItem(String itemId, ItemStack)` | **`GunTriggers`（xlvlib 已有）**、`KeyTierRegistry`、`EvolutionRegistry` |
| `GunKillEventHandler.java` | 178 | 枪击杀 → 进度/成就 | **`GunTriggers`（xlvlib 已有）**、`KillEventDedupe`、`MaidCompat` |
| `GunHeadshotEventHandler.java` | 108 | 爆头计数 | 同上 |
| `AchievementEventListener.java` | 67 | 玩家事件 → 成就（含 `ZHEN_WO_ACHIEVEMENT = "tcc:zhen_wo"` 常量） | `RuleAdvancementMapping` |
| `ItemCraftedEventHandler.java` | 34 | 制作统计 → `incrementCustomStat` + `NetworkHandler.syncCustomStat` | `TccPlayerDataCapability`、**网络（S8）** |
| `RaidVictoryEventHandler.java` | 30 | 袭击胜利成就 | `RuleAdvancementMapping` |

合计 14 文件 3004 行。

### 7.2 evolution 切片的验收标准

1. 铁砧左槽 T1 变体 + 右槽**无 NBT** 崩坏结晶 → 产出**同一 item id、`xlcc_variant`/`tcc_tier` 变 T2** 的栈；物品数量 1、经验花费 1、材料消耗 1。
2. 成就未达成时铁砧**不产出**（右侧结果槽为空），且不消耗材料。
3. T2→T3 同样成立；完成 3rd 链 T3 后，对应 tdk 链的 T2 也能进化（`linkedEvolves` 联动）。
4. 右槽结晶若带任何 NBT（`tag` 非空）→ `isPlainCollapseCrystal` 判定失败，不进进化分支（旧行为，别放宽）。
5. `EvolutionNbtKeys.KILL_COUNTS`（`"KillCounts"`）在产出栈上被移除；`tcc_kill_count_*` **保持不动**（§0.2）。
6. 服务端启动日志无 `Couldn't load advancement`；`/advancement grant @s only <id>` 对 75 个 id 逐个成功。
7. `key_tiers.json` / `evolution_rules.json` 服务端下发后客户端 `applySyncedText` 生效，双端阶位一致（`SyncDataFilesS2CPacket`）。

### 7.3 三条必须写死的依赖链

- **`AnvilEvolutionHandler` → `KeyTierRegistry` → `tcc_defaults/key_tiers.json`**：铁砧判定"这个饰品是什么档"依赖阶位表；把 `key_tiers.json` 搬漏 → 所有 T1 都被当成 `NONE` → `isTierRemovable(NONE) = false` → 所有饰品都变成"必须用结晶才能卸"，且铁砧无产出。
- **`AchievementRewards` / `AnvilEvolutionHandler` → `EvolutionRegistry` 的规则表**：grant 奖励靠 `evolution_rules.json` 的 `Grant` 记录 + `achievement_definitions.json` 的 `grant` reward 双份数据，缺一份就少发。
- **`LivingDeathEventHandler` / `GunKillEventHandler` / `GunHeadshotEventHandler` → xlvlib `GunTriggers`**：**这几个类原样保留**，不要改成自己监听 tacz 事件（`GunTriggers` 已处理枪械冷却、弹药、命中归属的边界情况）。

### 7.4 capability / link / 数据的文件清单

| 来源 | 行数 | 目标 | 备注 |
|---|---|---|---|
| `SRC\java\...\capability\TccPlayerDataCapability.java` | 411 | `...xlvergilbaubles.capability` | `ICapabilitySerializable`；`getAchievementProgress`/`setAchievementProgress`、`hasVisitedBiome`/`addVisitedBiome`、`hasVisitedDimension`/`addVisitedDimension`、`getZombieVillagerCured`/`incrementZombieVillagerCured`、`getItemsCrafted`/`incrementItemsCrafted`、`getPlayTimeGriseo`/`HuishiZhijuan`/`Fanxing`/`QishiZhijian`、`copyFrom`、静态 `getCustomStat/setCustomStat/incrementCustomStat` |
| `SRC\java\...\capability\CurioAdaptationCapability.java` | 216 | 同上 | kalpas 适应系统（`adaptation.maxCount` 默认 4） |
| `SRC\java\...\link\AttributeLinkRegistry.java` | 211 | `...xlvergilbaubles.link` | `SimpleJsonResourceReloadListener`，`DIRECTORY = "tcc_links"`（改 `xlvergilbaubles_links` 或保持并改命名空间）；API：`getVersion()`、`onAddReloadListener(AddReloadListenerEvent)`、`getLinksBySlot()`、`getLinks(String slot)`、`toJson()`、`applySyncedJson(String)` |
| `SRC\java\...\link\AttributeLinkData.java` | 17 | 同上 | `record AttributeLinkData(String slot, String curio, String source, String target, double ratio, AttributeModifier.Operation operation, UUID uuid)` |
| `SRC\resources\tcc_defaults\key_tiers.json` | 86 | `resources\xlvergilbaubles_defaults\` | **重写，见 §8** |
| `SRC\resources\tcc_defaults\evolution_rules.json` | 804 | 同上 | **重写键名，见 §9** |
| `SRC\resources\tcc_defaults\achievement_definitions.json` | 2304 | 同上 | 37 条 evolve + 24 条 grant，`item`/`to` 改 26 个新 id |
| `SRC\resources\data\tcc\advancements\*.json` | 75 | `resources\data\xlvergilbaubles\advancements\` | **见 §10** |

---

## 8. `key_tiers.json` 新契约（v2 定案）

### 8.1 旧结构（实测，74 条 id）

```json
{
  "tiers": {
    "1": ["tcc:seven_thunders", "tcc:heaven_fire_judgment", "…共 24 个"],
    "2": ["tcc:seven_thunders_thunder_seen", "…共 24 个"],
    "3": ["tcc:judgement_key", "…共 22 个"],
    "special": ["tcc:heaven_fire_apocalypse_endless", "tcc:shenen_jiejie", "tcc:heiyuan_baihua", "tcc:zhen_wo"]
  }
}
```

- 4 组共 **24 / 24 / 22 / 4 = 74** 条，与 74 个变体一一对应，**键是旧 item id**。
- 文件在运行时被复制/合并到 `config/tcc/key_tiers.json`（`mergeDefaults` 按组追加缺失 id），服务端通过 `SyncDataFilesS2CPacket` 下发，客户端 `KeyTierRegistry.applySyncedText` 应用。

### 8.2 问题

折叠后**同一 item id 有三个 tier**（`xiora` 同时是 T1/T2/T3 的载具），"按 item id 查档位"这件事在数学上已不成立。旧文件的表达力（`id → 单档`）不足，必须改。

### 8.3 新结构（26 物品 + 档位梯度 + 特例）

新文件的职责从「档位登记表」降级为三件事：①**每物品的合法档位梯度**（校验 + 迁移用）；②**不可直接卸下的变体白名单**；③**默认档位**（无 NBT 时回退）。tier 的唯一权威变成 **NBT `tcc_tier`**。

```json
{
  "format": 2,
  "tier_source": "nbt",
  "items": {
    "xiora":                  {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"xiora","2":"raven","3":"island_boom_raven"}},
    "seven_thunders":         {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"seven_thunders","2":"seven_thunders_thunder_seen","3":"judgement_key"}},
    "summer_beach":           {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"summer_beach","2":"brahma_beasts","3":"salvation"}},
    "heaven_fire_judgment":   {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"heaven_fire_judgment","2":"heaven_fire_apocalypse","3":"heaven_fire_apocalypse_endless"},"never_removable_tiers":[3]},
    "griseo":                 {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"griseo","2":"huishi_zhijuan","3":"fanxing"}},
    "qianjie_yicheng":        {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"qianjie_yicheng","2":"yongjie_zhijian","3":"shijie_fanyan"}},
    "kalpas":                 {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"kalpas","2":"huajie_zhiyan","3":"aomie"}},
    "imer":                   {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"imer","2":"dominance_key","3":"meta_morph"}},
    "su":                     {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"su","2":"juezhe","3":"tianhui"}},
    "wanwu_xiumian":          {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"wanwu_xiumian","2":"tingzhi_zhijian","3":"yinguo_zhuanlun"}},
    "vill_v":                 {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"vill_v","2":"yuxi_zhixia","3":"luoxuan"}},
    "xukong_wancang":         {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"xukong_wancang","2":"qishi_zhijian","3":"xukong_wancang_yzth"}},
    "aponia":                 {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"aponia","2":"shenzui_zhijian","3":"jielv"}},
    "wangshi_de_kuqiu":       {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"wangshi_de_kuqiu","2":"wangshi_de_kuqiu_mingzhiqi","3":"shenen_jiejie"},"never_removable_tiers":[3]},
    "eden":                   {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"eden","2":"cuiyao_zhi_ge","3":"huangjin"}},
    "eden_star":              {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"eden_star","2":"tuntian_zhijian","3":"qidian_chonggou"}},
    "kosma":                  {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"kosma","2":"liming_zhi_shao","3":"xuguang"}},
    "dizang_yuhun":           {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"dizang_yuhun","2":"qinshi_zhijian","3":"yuhun_shixian"}},
    "mebius":                 {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"mebius","2":"shijie_zhi_she","3":"wuxian"}},
    "wangshi_de_sheying":     {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"wangshi_de_sheying","2":"si_zhi_yi","3":"shesha"}},
    "hua":                    {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"hua","2":"duchen_zhi_yu","3":"fusheng"}},
    "yuduchen":               {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"yuduchen","2":"fanchen_nandu","3":"bushi_shiwu"}},
    "pado_philipis":          {"slot":"tcc_3rd","default_tier":1,"never_removable":false,"tiers":{"1":"pado_philipis","2":"lueji_zhi_shou","3":"kongmeng"}},
    "wangshi_de_huanmeng":    {"slot":"tcc_tdk","default_tier":1,"never_removable":false,"tiers":{"1":"wangshi_de_huanmeng","2":"ye_zhi_tong","3":"la_zhi_yan"}},
    "zhen_wo":                {"slot":"tcc_3rd","default_tier":3,"never_removable":true, "tiers":{"3":"zhen_wo"}},
    "heiyuan_baihua":         {"slot":"tcc_tdk","default_tier":3,"never_removable":true, "tiers":{"3":"heiyuan_baihua"}}
  },
  "legacy": {
    "tcc:xiora":            {"item":"xiora","tier":1},
    "tcc:raven":            {"item":"xiora","tier":2},
    "tcc:island_boom_raven":{"item":"xiora","tier":3},
    "tcc:seven_thunders":                {"item":"seven_thunders","tier":1},
    "tcc:seven_thunders_thunder_seen":   {"item":"seven_thunders","tier":2},
    "tcc:judgement_key":                 {"item":"seven_thunders","tier":3}
  }
}
```

要点（写实现时逐条对上）：

- `items` 的键是 **26 个短 id**（`xlvergilbaubles:` 前缀省略）；`tiers` 里的值是 **变体 id**，与 §1.2 表逐行一致。
- `never_removable` / `never_removable_tiers`：`zhen_wo`、`heiyuan_baihua` 写前者；`heaven_fire_judgment`、`wangshi_de_kuqiu` 只写后者（**只有 tier 3 那一档不可卸**，T1/T2 可以自由卸）。这样 4 个 `special` id 被精确表达，不需要第 4 个枚举值。
- `default_tier`：无 NBT 时的回退档位。链物品默认 1（与"物品 id = T1 变体 id"一致），终章默认 3。
- `legacy`：**74 条**（示例只列 6 条，其余按 §1.2 表机械生成），服务三件事——登录迁移、`tierOf(String)` 兜底、`Progress_*` 键迁移（§9.4）。
- `format: 2` + `tier_source: "nbt"` 是给读端做版本分支的锚点：读到 `format != 2` 就走旧解析（用户本地 `config/` 里可能还留着旧的 `tiers` 结构）。
- 常量改名：`DIR_NAME = "xlvergilbaubles"`、`FILE_NAME = "key_tiers.json"`、`DEFAULT_RESOURCE = "/xlvergilbaubles_defaults/key_tiers.json"`。`mergeDefaults` 改为"按 `items` 补缺失物品、按 `legacy` 补缺失旧 id"，不再按组追加。

### 8.3.1 `KeyTierRegistry.tierOf(ItemStack)` 的改法

它现在 `ForgeRegistries.ITEMS.getKey(stack.getItem()) → tierOf(String) → TIERS.get(id)`。折叠后必须改成读 NBT：

```java
public static KeyTier tierOf(ItemStack stack) {
    if (stack == null || stack.isEmpty()) return KeyTier.NONE;
    VariantNbt v = CurioVariantItem.variantOf(stack);        // 读 xlcc_variant / tcc_tier
    if (v == null) {                                          // 无变体 → 旧 id / 兜底
        return tierOf(ForgeRegistries.ITEMS.getKey(stack.getItem()).toString());
    }
    if (isNeverRemovable(v.variantId(), v.tier())) return KeyTier.SPECIAL;  // 白名单**优先**
    return switch (v.tier()) {
        case T1 -> KeyTier.T1;
        case T2 -> KeyTier.T2;
        case T3 -> KeyTier.T3;
        case NONE -> KeyTier.NONE;
    };
}

public static KeyTier tierOf(String itemId) {                 // 保留：无 stack 时的兜底
    String path = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
    ItemDef def = ITEMS.get(path);                            // legacy 先查
    if (def != null) return def.tier() == 3 ? KeyTier.T3 : (def.tier() == 2 ? KeyTier.T2 : KeyTier.T1);
    return tierOfLegacy(itemId);                              // 旧 id → KeyTier
}
```

**关键点：`SPECIAL` 只能由「变体 id 白名单」产生，不能由 `tcc_tier` 产生**——因为 4 个 special 里有 2 个的 `tcc_tier` 就是 3，与 22 个普通 T3 无法区分。

**改造面极小（实测 4 个调用点）**：`items\BoundCurioItem.java:77`（`isTierRemovable`）、`util\ImaginaryInfectionHelper.java:25`（`resolveMaxLevel`）、`network\ClientPacketHandler.java:94`（`applySyncedText`）、`network\SyncDataFilesS2CPacket.java:32`（`readConfigText`）。后两个只是透传文本，**不用改逻辑**。

### 8.3.2 `BoundCurioItem.isTierRemovable` 的落地

旧实现（`BoundCurioItem.java:77`）是 `switch (KeyTierRegistry.tierOf(stack))` → 读 `TaczCuriosConfig.COMMON.tier1CurioRemovable` / `tier2…` / `tier3…` / `special…`，`NONE -> false`。**这个结构可以整段保留，只换 `tierOf` 的实现**（上面的 8.3.1），因为：

| 折叠前 | 折叠后 | 判定来源 |
|---|---|---|
| 24 个 T1 旧 id | 26 物品的 `tier==T1` 变体 | NBT `tcc_tier` = 1 |
| 24 个 T2 旧 id | `tier==T2` 变体 | NBT = 2 |
| 22 个 T3 旧 id | `tier==T3` 变体（不含 2 个 special） | NBT = 3 |
| `special` 4 个 id | `never_removable` / `never_removable_tiers` 命中的变体 | **变体 id 白名单** |
| 无（不存在） | 无 `xlcc_variant` 的裸物品 | `NONE` → `false`（与旧 `NONE` 分支一致） |

`requiresCollapseCrystal` = `isBoundItem() && !isTierRemovable(stack)` 不动。旧的 `tier1CurioRemovable`/`tier2CurioRemovable` 默认 `true`（配置注释明写"1阶/2阶默认可直接卸下"），`tier3`/`special` 需在 S9 时从旧 `TaczCuriosConfig.java` 原样抄默认值，**不要重设**。

### 8.4 验收

1. `/give` 一个 `xiora` 无变体物品 → `tierOf` = `T1`（`default_tier`），不是 `NONE`。
2. 三档 `xiora` 各一个 → `tierOf` 分别 T1/T2/T3；`isTierRemovable` 随档位配置变化。
3. `heaven_fire_judgment` 的 T3(`heaven_fire_apocalypse_endless`) → `SPECIAL`（被 `never_removable_tiers:[3]` 命中），但 T1/T2 仍按 tier 配置可卸。
4. `zhen_wo` / `heiyuan_baihua` → `SPECIAL`。
5. 把 `format` 改回数字 1 的旧文件放进 `config/xlvergilbaubles/`，启动不崩、走旧解析分支。

---

## 9. `evolution_rules.json` 的 `Progress_*` 键（v2 定案）

### 9.1 旧命名与一处 v1 的误读

先纠正一个前提：**`Progress_tcc_imaginary_damage_resistance` 里没有物品 id**。`tcc_` 是**属性**命名空间——规则里写的是 `"progress": {"attribute": "tcc:imaginary_damage_resistance", …}`，`EvolutionRegistry.progressKeyFromAttribute` 做的是 `"Progress_" + attribute.replace(':','_')`。真正带旧物品 id 的是 `capCounterKey`（`CapCounter_summer_beach_imaginary`）。

旧数据事实：25 条规则，全部 `type:"attribute"`、`cap:20.0`、**共用同一个 `nbtKey`**，各自独立的 `capCounterKey`（`CapCounter_<旧id>_imaginary`）。

### 9.2 决定：进度**共用一份**（物品级），`capCounter` **每档一份**

- **进度键：`Progress_<item_id>`**（24 条链物品 + 2 终章 = 最多 26 个键），跨档共用。
- **闸门键：`CapCounter_<item_id>_<tier>_<attr>`**，例：`CapCounter_vill_v_t1_imaginary`、`CapCounter_vill_v_t2_imaginary`。
- 每条规则**显式写 `nbtKey` / `capCounterKey`**（不再靠属性名派生），并新增 `"tier": 1|2|3`。

**为什么进度共用而不是每档一份**

1. 旧版本来就是共用的：25 条规则同一个 `nbtKey`、同一个 `cap: 20.0`。折叠成同一 item id 后，同一 stack 上三条规则读同一个键、写同一个上限——**语义反而更自然**（进度跟着物品走）。
2. 每档一份会**凭空改数值平衡**：`AnvilEvolutionHandler` 对产出栈做 `result.setTag(tag.copy())`，进度会跟着 NBT 走到新物品。若改成按档分键，就得二选一——(a) 迁移时把旧值复制进新档键 → 仍是一升级就满，白折腾；(b) 不复制 → 玩家进化后抗性从 20 点归零，等于**进化是惩罚**。两条路都比现状差。
3. "一升级就满"**不是折叠引入的**：旧版 T1 刷满 20 → 进化 → 新栈带着 `Progress_…=20.0`，而 T2 规则的 `capCounter` 从 0 起步、`Math.min(20+x, 20)` 恒为 20 → 旧版同样是"升级即满"。要改这个观感，正确做法是**给每档不同的 `cap` 或不同的成长曲线**（内容平衡单），不要藏在拆分里。
4. 共用键不会让三条规则互相饿死：三条规则的 `capCounterKey` 各不同，各自独立累加到 20；写入侧 `Math.min(old+value, cap)` 只影响同一个键，结果与"谁先跑满"无关。

**为什么 `capCounterKey` 必须每档一份**：折叠后 `summer_beach` 的 T1/T2 两条规则若都写 `CapCounter_summer_beach_imaginary`，T2 规则的闸门会继承 T1 已到 20 的计数 → T2 规则一装就停（永久失效）。这是**必须加 tier 的真实原因**。

### 9.3 新键名模板与示例

| 键 | 模板 | 示例 |
|---|---|---|
| 进度 | `Progress_<item_id>` | `Progress_vill_v`、`Progress_heaven_fire_judgment` |
| 闸门 | `CapCounter_<item_id>_<tier_id>_<attr_short>` | `CapCounter_vill_v_t1_imaginary`、`CapCounter_xiora_t3_imaginary` |

规则数据（`xlvergilbaubles_defaults/evolution_rules.json`）：

```json
{
  "rules": {
    "xlvb_vill_v_t1_gain_imaginary_resistance": {
      "enabled": true, "trigger": "gun_kill", "type": "attribute", "tier": 1,
      "item": "xlvergilbaubles:vill_v",
      "description": {"zh_cn": "…", "en_us": "…"},
      "requirements": {"holdingGunTypes": ["pistol"]},
      "progress": {
        "attribute": "xlvergilbaubles:imaginary_damage_resistance",
        "operation": "ADDITION", "cap": 20.0,
        "nbtKey": "Progress_vill_v",
        "capCounterKey": "CapCounter_vill_v_t1_imaginary"
      },
      "kills": [{"entity": {"key": "minecraft:wither"}, "value": 2.0}]
    }
  }
}
```

规则 id 也从 `tcc_<旧id>_gain_imaginary_resistance` 改为 `xlvb_<item>_<tier>_gain_imaginary_resistance`（`EvolutionRegistry` 用它做 `Steps_` 记账键：`APPLIED_NBT_PREFIX + "Steps_" + ruleId.replace(':','_')`，**换 id 会让 `Steps_` 记账清零一次**，属可接受的迁移代价，写进 §9.4 的迁移单）。

### 9.4 读键的三处代码怎么改

1. **`ImaginaryResistanceHelper`**（`SRC\java\...\helpers\ImaginaryResistanceHelper.java`，71 行）
   - 常量 `IMAGINARY_RESISTANCE_NBT_KEY = "Progress_tcc_imaginary_damage_resistance"` → 改为 `public static String progressKey(ItemStack stack)`，实现 `"Progress_" + itemPath(stack)`。
   - `getExtraResistanceFromProgress(CompoundTag)` → **新增重载 `getExtraResistanceFromProgress(ItemStack stack)`**；旧签名保留为 `getExtraResistanceFromProgress(CompoundTag tag, String key)`（底层）。调用点实测 26 个 bound 类 + `BoundCurioItem:204`，**手上都有 stack**，改签名可行。
   - `getMaxExtraResistanceFromProgressRules(String itemId)` **可以不改**：它只取 `progress.cap` 的 max，25 条规则 cap 都是 20.0 → 仍得 20。
   - `calculateTotalResistance(int, CompoundTag)` → 改 `(int, ItemStack)`；`getResistanceProbability(...)` 内部同样换。
2. **`EvolutionRegistry`**：新增 `getRulesByTypeAndItemAndTierOrEmpty(RuleType, String itemId, KeyTier tier)`（或给 `Rule` 加 `tier()` 后由调用方过滤）。原 `getRulesByTypeAndItemOrEmpty` 保留但**不再用于按装备取规则**——折叠后它会对同一 stack 返回 3 条不同档的规则。
3. **三个写入方**（`GunKillEventHandler:124-125`、`LivingDeathEventHandler:120/170`、`StatPollingEventHandler:191-241`）：把"取规则"换成带 `tier` 的版本；`LivingDeathEventHandler.resetCapCountersForItem(String itemId, ItemStack)` 要改成按 **当前档位** 归零（否则进化后会把新档的闸门也清零，等于白送一次成长）。
4. **`BoundCurioItem.onEquip`** 的 `ensureCapCounters(stack)`：`getRulesByTypeAndItemOrEmpty(ATTRIBUTE, itemId)` → 同上换成带 tier，只补本档的 `capCounterKey`。

### 9.5 迁移与验收

- 迁移：旧 `Progress_tcc_imaginary_damage_resistance` → 新 `Progress_<item>`，**值照搬**（旧键全物品同名，1:1 无歧义）；旧 `CapCounter_<旧id>_imaginary` → `CapCounter_<item>_<tier>_imaginary`（`<旧id> → (item, tier)` 查 §8 的 `legacy` 表）。
- 验收：①T1 刷到 20 → 进化 T2 → 抗性仍是满值且 tooltip 一致；②T2 的 `CapCounter_vill_v_t2_imaginary` 从 0 开始独立计数（日志可验）；③`/data get entity` 里旧键不再出现、新键存在；④26 条链物品的 `Progress_*` 键名与 item id 一一对应。

---

## 10. 两处待确认问题的结论（v2 已查清）

### 10.1 75 个 advancement 的归属：**全部归 xlvb**

逐文件读 `parent` 字段的实测结果（`SRC\resources\data\tcc\advancements\`）：

- 共 **75 个 json**，文件名 = advancement id，命名空间一律 `tcc:`。
- **唯一无父节点的是 `tcc_root.json`**（icon `tcc:soldier_basic_tag`）；其余 74 个的 `parent` **全部以 `tcc:` 开头，无一条指向外部命名空间**。
- 层级：`tcc_root` → {`zhen_wo`, `zhen_wo_series`}；`zhen_wo_series` → 12 个 `*_grant`（aponia/eden/griseo/hua/kalpas/kosma/mebius/pado_philipis/su/vill_v/heaven_fire_judgment + `my_island`）；`my_island` → `xiora_mission` → {`xiora_to_raven`, `thunder_seen`} → {`raven_to_island`, `judgement_key`}；其余为 `X_grant → X_to_Y → Y_to_Z` 链。

**结论：整棵树闭合，全部归 xlvb，一起搬。** 但必须同时做三件改写，缺一件就会静默失效：

1. 目录 `data/tcc/advancements/` → `data/xlvergilbaubles/advancements/`，且**所有** `parent` / `reward.item` / `reward.to` / `criteria` 里的 `tcc:` 改成 `xlvergilbaubles:`。
2. `tcc_root.json` 的 icon 是 **`tcc:soldier_basic_tag`（tcc 侧 tcc_slot 物品，xlvb 里不存在）** → 必须换成 xlvb 自己的物品（建议 `xlvergilbaubles:seven_thunders` 或崩坏结晶 `xlvergilbaubles:collapse_crystal`）。
3. 其余 74 个 icon 全是 `tcc:<旧id>`，折叠后这些 id **全部消失** → 一律换成 26 个新 id 之一（对应链的载具物品）。变体/档位信息**表达不了**（advancement icon 只接受 `"item"`，见下），只能显示 T1 外观，接受。

### 10.2 父节点缺失时 Forge/原版的行为（1.20.1 实机反编译结论）

1.20.1 没有 `AdvancementTree`，逻辑在 `net.minecraft.server.ServerAdvancementManager` + `net.minecraft.advancements.AdvancementList`：

- `ServerAdvancementManager.apply(...)` 逐条 `Advancement.Builder.fromJson(...)` 到 map，解析失败只打 `LOGGER.error("Parsing error loading custom advancement {}: {}", id, msg)`。
- 然后 `new AdvancementList().add(map)`：**反复遍历 pending**，`builder.canBuild(id -> advancements.get(id))` 为真才 `build` 并放进 map/roots；一轮遍历**没有任何进展**时，对剩余条目逐个 `LOGGER.error("Couldn't load advancement {}: {}", id, builder)`，然后**把它们全部丢弃**（不进 `advancements`，不进 `getAllAdvancements()`）。
- `Advancement.Builder.canBuild`：`parentId == null` → `true`；`parent != null` → `true`；否则 `parent(fn.apply(parentId))` 并要求结果非空。

**后果（这才是要防的）**：不崩服、不报崩溃，只是该节点与**整棵子树**从注册表里消失。于是：

- `server.getAdvancements().getAdvancement(id)` 返回 `null`；
- `RuleAdvancementMapping.awardSteps` 在 `adv == null` 时**把进度停在 target-1**、`awardAll` 直接 `return`、`isAdvancementDone` 恒 `false`；
- → **铁砧进化永久锁死，玩家看到的现象是"放对了东西但铁砧不产出"，没有任何报错**。

所以验收必须显式检查：启动日志里 `grep "Parsing error loading custom advancement"` 为空（**注意不是**~~`Couldn't load advancement`~~，1.20.1 的实际文案在 `ServerAdvancementManager` 的 per-file catch 里），且 `/advancement grant @s only <每个id>` 都能成功。

另外两条 icon 事实（`DisplayInfo.fromJson` / `getIcon`）：只接受 `"item"` 键，否则 `JsonSyntaxException: Unsupported icon type, currently only items are supported (add 'item' key)`；`"data"` 键被显式禁止（`JsonParseException: Disallowed data tag found`）；`"nbt"` 允许 SNBT 但 icon 不需要。
**未知 item id（v3 已查实，推翻了 v2 的"回退成 air"）**：1.20.1 的 `DisplayInfo` **没有 CODEC**，`getIcon` → `GsonHelper.getAsItem` → `convertToItem` 最终走 `BuiltInRegistries.ITEM.getOptional(..).orElseThrow(..)`，抛 `JsonSyntaxException: Expected item to be an item, was unknown string '<id>'`。**不会回退到 `Items.AIR`**——整条 advancement 解析失败被丢弃（子节点因 parent 缺失连带丢）。
现状核对：75 个 advancement 全部有 icon、75 个 icon 全带 `tcc:` 前缀、指向的 id 全部已在 `TccItems` 注册（162 项）→ **当前零悬空**。但它仍是搬迁时的头号陷阱：把 icon 里的 `tcc:` 改成 `xlvergilbaubles:` 时漏改任何一个 id，该节点连同子树静默消失，且只留一条 ERROR 日志。

### 10.3 4 个 special 阶物品的"第二处硬编码"：**没有第二份阶位表，但有 6 处按 id/instanceof 的耦合**

grep 全工程（类名 + id 字符串）结论：

- **不存在第二份 `tier 表`**——`key_tiers.json` 是唯一阶位数据源。
- 但有 6 处**硬编码 id / instanceof** 的地方，折叠后必须一起改，否则 2 个 special 物品的行为会掉档：

| 位置 | 内容 | 折叠后处置 |
|---|---|---|
| `evolution\AchievementEventListener.java:21` | `private static final String ZHEN_WO_ACHIEVEMENT = "tcc:zhen_wo"` | → `"xlvergilbaubles:zhen_wo"`（advancement 已改名） |
| `client\SkillInput.java:71` | `ZhenWo.isEquipped(player)` | 换成 `CurioSearchHelper.findFirstEquippedStack(p, s -> s.getItem() == XlvbItems.ZHEN_WO)` 或保留类引用（真我的类仍在 xlvb） |
| `event\ZhenWoImmunityProtectionHandler.java:35` | `ZhenWo.isEquipped(...)` | 同上 |
| `event\DamageResistanceHandler.java:36` | `ZhenWo.isBarrierActiveWearer(entity)` | 同上（该类本身要重写，与 S3 的 `DamageResistanceHandler` 合并看） |
| `event\HeavenFireBurningBonusHandler.java:61` | `HeavenFireApocalypseEndless.isEquipped(entity)` | **变体不再是独立类** → 改成「装备 `heaven_fire_judgment` 且 `variantOf(stack).variantId() == "heaven_fire_apocalypse_endless"`」 |
| `items\bound\HeavenFireApocalypseEndless.java:213`（类内自引用） | `instanceof` / 自身常量 | 合并进 `HeavenFireJudgment` 的 T3 分支后自然消失 |

- 另有 3 处 `TccCreativeTab.java:143/178/216` 的 `output.accept(...)` 与 3 个配置段（`heiyuan_baihua` 1 键 / `zhen_wo` 10 键 / `shenen_jiejie` 3 键）要跟着 §11 的分段走。
- `imaginary_infection_by_tier` 的 `specialMaxLevel`（默认 9，注释写明"黑渊白花、天火劫灭·无烬终焉、第零额定功率·神恩结界可到9级"）——注意注释点了 **3 个名字**、实际是 **4 个 id**，`shenen_jiejie` 就是"第零额定功率·神恩结界"；`ImaginaryInfectionHelper.resolveMaxLevel` 走 `tierOf(stack) == SPECIAL` 拿 9，折叠后靠 §8.3 的白名单仍正确。

---

## 11. S9 配置逐键切分（v2 定案，替代 S9 一句话描述）

旧文件：`SRC\java\com\xlxyvergil\tcc\config\TaczCuriosConfig.java`，**2521 行 / 374 键 / 172 个 `push` 段**，唯一外框 `tcc_curios`。

### 11.1 分组与键数（脚本按段名 + 键名分类，合计校验 374）

| 组 | 段数 | 键数 | 归属 | 处置 |
|---|---|---|---|---|
| `XLVB_item`（26 物品段） | 68 | **193** | xlvb | 保留，按 tier 拆层（§11.2） |
| `XLVB_chain`：`endless`(7)、`heaven_fire_bleeding`(4)、`heaven_fire_ignite`(1)、`imaginary_collapse`(1) | 4 | **13** | xlvb | 保留，**跨档共用** |
| `XLVB_mech`：`adaptation`(1)、`curio_conflicts`(1)、`attribute_bonus_blacklist`(1)、`golden_buff_blacklist`(1)、`discipline_buff_blacklist`(1)、`shesha_line_kill_type`(1)、`pado_door_easter_egg`(3) | 7 | **9** | xlvb | 保留，**跨档共用** |
| `XLVB_tierGlobal`：`curio_removable_by_tier`(4)、`imaginary_infection_by_tier`(4)、`imaginary_infection`(2) | 3 | **10** | xlvb | 保留，**本就是按档键**（键名里已含 tier1/2/3） |
| `TCC_slot`（tcc_slot 饰品段，119 个键分布在 83 段） | 83 | 119 | tcc | **剔除** |
| `TCC_fusionRivenShop`：`fusion_upgrade`(12)、`fusion_vessel_loot`(6)、`riven_cost`(5)、`riven_loot`(4)、`riven_roll`(1)、`teshin_shop`(1) | 6 | 29 | tcc | **剔除** |
| `GUARD`：`coreEffectMapGuard` | 1 | 1 | tcc | **剔除**（它守的是 tcc 自己的效果表 getter，xlvb 不碰） |
| **合计** | 172 | **374** | — | xlvb **225** / tcc **149** |

**xlvb 保留 225 键**（193 + 13 + 9 + 10）。注：`SPLIT-PLAN.md §7.3` 记的是 "xlvb 223 + 跨族 4"，与本表差 2 键，差异落在 `imaginary_infection` 那 2 键的归属口径上——**以本表 225 为准**（脚本可复算）。

### 11.2 26 个物品段的 tier 拆分（193 键）

每条链的 T1/T2/T3 三个旧段**合并为 1 个物品段 + 3 层 `tier1/tier2/tier3` 子段**；键名保持旧 `snake_case`，**默认值逐档沿用各自的旧值**（这是拆分而非统一，见 R5）。

| # | 物品段 | T1 | T2 | T3 | 合计 |
|---|---|---|---|---|---|
| 1 | `xiora` | 4 | 4 | 5 | 13 |
| 2 | `seven_thunders` | 5 | 8 | 8 | 21 |
| 3 | `summer_beach` | 0 | 0 | 2 | 2 |
| 4 | `heaven_fire_judgment` | 2 | 8 | 0 | 10 |
| 5 | `griseo` | 1 | 3 | 4 | 8 |
| 6 | `qianjie_yicheng` | 1 | 3 | 5 | 9 |
| 7 | `kalpas` | 2 | 3 | 3 | 8 |
| 8 | `imer` | 1 | 0 | 2 | 3 |
| 9 | `su` | 3 | 3 | 4 | 10 |
| 10 | `wanwu_xiumian` | 2 | 3 | 3 | 8 |
| 11 | `vill_v` | 2 | 2 | 2 | 6 |
| 12 | `xukong_wancang` | 4 | 4 | 5 | 13 |
| 13 | `aponia` | 3 | 3 | 3 | 9 |
| 14 | `wangshi_de_kuqiu` | 3 | 3 | 3 | 9 |
| 15 | `eden` | 5 | 5 | 5 | 15 |
| 16 | `eden_star` | 1 | 1 | 1 | 3 |
| 17 | `kosma` | 2 | 3 | 3 | 8 |
| 18 | `dizang_yuhun` | 1 | 1 | 0 | 2 |
| 19 | `mebius` | 1 | 1 | 1 | 3 |
| 20 | `wangshi_de_sheying` | 3 | 3 | 3 | 9 |
| 21 | `hua` | 1 | 1 | 0 | 2 |
| 22 | `yuduchen` | 2 | 2 | 1 | 5 |
| 23 | `pado_philipis` | 1 | 1 | 1 | 3 |
| 24 | `wangshi_de_huanmeng` | 1 | 1 | 1 | 3 |
| 25 | `zhen_wo` | — | — | 10 | 10 |
| 26 | `heiyuan_baihua` | — | — | 1 | 1 |
| — | **合计** | — | — | — | **193** ✓ |

**同构证据（为什么必须按 tier 拆成三份、不能取一组默认值）**：同一条链的三档**键名完全相同、默认值逐档递增**。实测：

- `aponia`/`shenzui_zhijian`/`jielv` 的 `debuffChance` = **0.05 / 0.1 / 0.15**。
- `eden`/`cuiyao_zhi_ge`/`huangjin` 的 `buffAmplifier` = **0 / 1 / 2**（其余四键三档相同）。
- `xiora`/`raven`/`island_boom_raven` 的 `armorMultiplier` = **-0.2 / -0.4 / -0.4**、`invisRefreshInterval` = **580 / 480 / 380**（且 `xiora` 的范围是 20–72000，后两档是 1–12000 —— **范围也不同**），T3 多一个 `regenAmplifier`。

所以每段的键必须写成 `tier1/tier2/tier3` 三层，同层共用旧键名、各自带旧默认值与旧 `min/max`。**零键的档位不生成子段**（如 `heaven_fire_judgment` 的 tier3、`dizang_yuhun`/`hua` 的 tier3）。

### 11.3 跨档共用清单（32 键，不拆层）

`endless`(7: damageBoost / imaginaryResistanceDamagePerPoint / explosionDamage / nearbyPlayerDamageBoost / nearbyPlayerPotionAmplifier / nearbyPlayerDuration / nearbyPlayerRadius)、`heaven_fire_bleeding`(4)、`heaven_fire_ignite`(1)、`imaginary_collapse`(1)、`adaptation`(1: maxCount)、`curio_conflicts`(1)、`attribute_bonus_blacklist`(1)、`golden_buff_blacklist`(1)、`discipline_buff_blacklist`(1)、`shesha_line_kill_type`(1)、`pado_door_easter_egg`(3: enabled/chance/radius)、`curio_removable_by_tier`(4: tier1/tier2/tier3/special)、`imaginary_infection_by_tier`(4: tier1MaxLevel=2 / tier2MaxLevel=4 / tier3MaxLevel / specialMaxLevel=9)、`imaginary_infection`(2: maxLevel=99 / duration=15)。

两个判断点：
- `endless`(7) 语义上是 `heaven_fire_judgment` 的 T3 参数 → **建议并入该物品段的 `tier3`**（键名不变，物理位置变）；若照旧留作顶层段也可，但要在段注释里写明"这是 heaven_fire_judgment 的 T3"。
- `curio_removable_by_tier` / `imaginary_infection_by_tier` 的**段结构完全不动**（键名本来就带 tier），只把段名搬到 `xlvergilbaubles/` 下。

### 11.4 剔除清单（149 键）与一个必须做的拆平动作

- 剔除 `TCC_slot` **119 键 / 83 段**：`gilded_*`、`*_prime`、`pistol_mastery`、`steel_slash`、`careful_heart`、`kikaku_ichijin`、`blaze_storm*`、`si_zhi_yi`、`fanchen_nandu`、`ye_zhi_tong`、`qinshi_zhijian`、`tuntian_zhijian`、`wangshi_de_kuqiu_mingzhiqi`、`soldier_*_tag`、`red_movement_tag`、`ural_wolf_tag`、`sword_wind*`、`sacrifice_*`、`prophecy_pact`、`fish_food_*` 等。
  ⚠️ 注意 `si_zhi_yi` / `fanchen_nandu` / `ye_zhi_tong` / `qinshi_zhijian` / `tuntian_zhijian` / `wangshi_de_kuqiu_mingzhiqi` 这些名字**看着像 xlvb 的变体 id，其实是 tcc_slot 饰品**（同名不同物）。别按名字判归属，按 §1.3 的 26 个 id 判。
- 剔除 `TCC_fusionRivenShop` **29 键 / 6 段** 与 `coreEffectMapGuard` **1 键**。
- **必须拆平的一层容器（v3 已重测，v2 的 63/5/9 三个数字作废）**：`tcc_curios/` 下实测 **102 个段 + 1 个裸键**（`coreEffectMapGuard`，源 `TaczCuriosConfig.java:674`）。其中 `vill_v`（源 `:1599`）是一个**容器段**，肚里有 **71 个段 / 184 键**，且没有第三层嵌套；**除它之外的 101 个段共 189 键，直接挂在 `tcc_curios/` 顶层**。`summer_beach`（源 `:1456-1457`）是唯一一个零键空段。总量自校验：174 次 push / 172 次 pop / 374 个 `define`，373+1 对齐。
  所以 v2 的"68 个物品段里 63 个嵌在 `vill_v` 下、5 个在顶层"**不成立**——`vill_v` 只有 71 个段，塞不下 63 个物品段再加 chain/mech。
  **搬迁动作**：`vill_v` 这层壳必须拆掉（它本身只是其中一个物品名），26 个物品段统一提到 `xlvergilbaubles/<item_id>`，否则 TOML 路径会变成 `xlvergilbaubles.vill_v.xiora.*` 这种无意义嵌套。
  **S9 第一步是导出确切清单，不是照抄本段**：重跑一次 push/pop 统计，产出「段路径 → 键数 → 归属（26 个物品 id / 4 chain / 7 mech / 3 tierGlobal / tcc 侧剔除）」的逐行表并附进本文件，再动手。本文档不再给出未经导出的区间数字。

### 11.5 S9 施工注意

1. 物理键数**不变**（225），变的是**层级**：旧 102 个段（含 `vill_v` 容器及其 71 个子段）→ 新 **26 个物品段（24 个含 tier1/2/3 三层，2 个单变体）\+ 4 chain 段 + 7 mech 段 + 3 tierGlobal 段**。段数变化来自"三档合并进一个物品段"，不是键增减。
2. 默认值/范围**逐档照抄**旧文件，禁止"取中间值"或"统一成 T1 的值"。
3. `SyncXlvbConfigS2CPacket`（S8）仍整份 TOML 下发；`SyncDataFilesS2CPacket` 那条（`key_tiers` / `evolution_rules` 文本）**保留**，两套同步不要合并。
4. 键名沿用旧 `snake_case`（R5：改键名 = 玩家配置静默失效）。

---

## 12. v3 核查结论（六条原不确定项，五条已查实结案）

来源：`_split-analysis/wbs-open-questions.md`（只读核查，逐指令/逐文件验证）。

1. ~~未知 item id 的 advancement icon 行为~~ **已查实，v2 的推断是错的**：不回退 `Items.AIR`，而是 `BuiltInRegistries.ITEM.getOptional(..).orElseThrow(..)` 抛 `JsonSyntaxException: Expected item to be an item, was unknown string '<id>'`，`ServerAdvancementManager` 逐文件 catch 打 ERROR 并**整条丢弃**（子节点连带丢）。现状 75 个 icon 全部指向已注册 id、零悬空 → 风险当前未触发，但搬 `tcc:`→`xlvergilbaubles:` 时漏改一个 id 就会静默消失。详见 §10.1。
2. ~~68 个物品段里哪 5 个在顶层~~ **已重测，v2 数字作废**：`tcc_curios/` 下 102 段 + 1 裸键；`vill_v` 是容器段，肚里 71 段 / 184 键；其余 101 段 189 键在顶层。需导出的不是"5 个名单"而是**完整段路径→归属表**，见 §11.4 与 §11.5 第 1 条。
3. ~~`data/tcc/tcc_links/` 是否真有数据文件~~ **已查实：目录不存在、0 个数据文件**（只有 `docs\空白之键示例数据包` 下的空目录）。缺数据时 `AttributeLinkRegistry` 静默装成 `Collections.emptyMap()`，只打 1 行 INFO，不抛异常；消费点 `CuriosItemEventHandler:61/91` 会短路。→ **这是既有设计，不是缺陷**（用户已确认 tcc_links 本来就没有数据）。搬运时**原样保留空表**：不要为它造数据、不要在代码里加"没数据就报警"、也不要因此不搬空白之键。文档里只记一句"链接数据待补"。`docs\空白之键示例数据包` 下的空目录仅作格式参考，不是可用的数据。

**搬 `KongbaiZhijian` 时四个点一个都不能省**（旧版就是靠这套"数据没到位就自我禁用"）：
1. `canEquip` 的空规则门槛（`KongbaiZhijian.java:93-101`：仅 Player、且 `!resolveRules(entity).isEmpty()`），**不能当 bug 删掉**
2. tooltip 两个空分支（`no_link_configured` 未佩戴无配置 / `unbound` 已佩戴无命中，语言键在 `zh_cn.json:746-747`）
3. `CuriosItemEventHandler` 的两处 `isEmpty()` 短路（`:61` 按槽位、`:91` 按全表）
4. `canUnequip` 恒 `true`（免费取回，不适用 `BoundCurioItem` 的 tier 门禁）

**重生/换维度那条例外改成 NBT 标记（v3 决定，替换旧的 `hasSnapshot` 判据）**：旧版 `canEquip` 末尾写的是 `|| hasSnapshot(stack)`，而 `hasSnapshot`（`:352-355`）的语义是"`RULE_TAG` 这个列表键存在"——**把"能不能戴"耦合到了"规则快照缓存还在不在"**。这是错的耦合：将来任何在 `clearModifiers` 里 `tag.remove(RULE_TAG)` 的正常清理都会连带让物品装不上。
改为独立布尔标记 `XlKongbaiBound`：
- 写入点：`onEquip` 成功时写一次；**`onUnequip` 不清除**（清了重生就装不上，正是这条例外要防的场景）
- `canEquip` 用 `!rules.isEmpty() || hasBoundFlag(stack)`；`hasSnapshot` 函数保留给 `:258` 的"是否需要重算"判断，别删
- 兼容：无 flag 但有 `RULE_TAG` 的旧栈回落为"已绑定"，零成本
- `RULE_TAG` / `RULE_VERSION` 快照照旧保留——它是 tick 对齐与卸载回收的缓存，与"绑定标记"用途不同，两者都要
4. ~~`evolution_rules.json` 25 条的 `type` 是否全为 attribute~~ **已查实：25/25 全是 `attribute`，无 `grant`/`evolve`**。`progress` 恒定 5 键（`attribute` / `operation` / `cap` / `nbtKey` / `capCounterKey`），**没有 `target` 字段**（v2 误记），`capCounterKey` 逐条不同。→ §9 映射表不需要补类型行。
5. **每档 `cap` 是否该一直 20.0**：已查实 25/25 全为 `20.0`，无例外。属内容平衡问题，本次只做"不改"，要改另开单（§9.2 第 3 条）。
6. ~~`tier3MaxLevel` 的旧默认值~~ **已查实：6**，源 `TaczCuriosConfig.java:791-793` → `defineInRange("tier3MaxLevel", 6, 1, 99)`，路径 `tcc_curios.imaginary_infection_by_tier.tier3MaxLevel`。对照 `tier1=2` / `tier2=4` / `special=9`（均 min 1 / max 99）。别和 `imaginary_infection.maxLevel=99` 混为一谈。
