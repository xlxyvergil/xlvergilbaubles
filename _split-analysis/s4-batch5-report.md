# S4 第 5 批（神之键 4 系列 / 12 变体）实现报告

档位回读 `key_tiers.json`：T1=rare / T2=epic / T3=rift，与 `_split-analysis/series-map.md` 第 15/21/24/25 行一致。

## 1. 逐变体

| 变体 | 档 | 属性 / 效果 | 旧文件（bound/） |
|---|---|---|---|
| dizang_yuhun | T1 | 近战命中削目标 5% 当前护甲与韧性 | DizangYuhun.java:49 /:67 onLivingHurt |
| qinshi_zhijian | T2 | 同上，10% | QinshiZhijian.java:49 /:67 |
| yuhun_shixian | T3 | 削 `min(虚数抗性/100,1)` + 命中施侵染 | YuhunShixian.java:47 /:65 |
| qianjie_yicheng | T1 | smg 时 LUCK +20 | QianjieYicheng.java:30 |
| yongjie_zhijian | T2 | LUCK +20，暴击率 luck×0.01、暴击伤害 luck×0.02（读属性当前值派生） | YongjieZhijian.java:33 |
| shijie_fanyan | T3 | LUCK +40 + 同派生 + 转虚数 + 崩解 `0.05+(luck/10)×0.01` | ShijieFanyan.java:45 /:98 Pre /:108 Post |
| wanwu_xiumian | T1 | OVERHEAL +0.3，20 tick 补弹 5%（rifle） | WanwuXiumian.java:33 /:49 curioTick |
| tingzhi_zhijian | T2 | OVERHEAL +0.5，补弹 `0.1+抗性×0.005` | TingzhiZhijian.java:35 /:51 |
| yinguo_zhuanlun | T3 | OVERHEAL +1.0，补弹 `抗性×0.01`，转虚数，命中追加 `基础伤害×抗性/100` 后崩解 | YinguoZhuanlun.java:47 /:63 /:90 /:100 |
| xukong_wancang | T1 | HEAT_MAX +50%、HEAT_COOLING +20%，补弹 5%，命中 +10 虚数伤害 | XukongWancang.java:44 /:70 /:88 |
| qishi_zhijian | T2 | +90% / +40%，补弹 10%，+20 | QishiZhijian.java:44 /:75 /:93 |
| xukong_wancang_yzth | T3 | +150% / +80%，补弹 20%，命中 `基础伤害×抗性/100`，转虚数 | XukongWancangYZTH.java:48 /:79 /:89 /:117 |

三档属性一律「全档声明」：不生效档写 `0.0`，`removeVariantModifiers` 只做卸载全摘。
## 2. 与旧实现的有意偏离
1. **UUID**：全部改 `uuidFor(variantId, attribute)` 派生。旧 Qinshi 的 ARMOR 与 ARMOR_TOUGHNESS 共用字面量 `d94c75ed-8fa7-4cdd-94a8-13c5df10776e`（碰撞），现为两条独立 UUID；旧 Dizang 两字面量合法但同样弃用。
2. **`removeModifier` → `0.0` 声明**：Xukong 三档旧 `else removeModifier(...)` 改为无条件 `applyModifier(..., active ? cfg : 0.0D, ...)`，否则切档残留上一档数值。
3. **单位**：旧 tooltip 手写 `cfg*100+"%"`，现统一 `TooltipBuilder.modifierPercent(比例, ...)`；配置存比例，无 ×100 进乘法属性。
4. **T3 削甲封顶**：`yuhun_shixian` 旧 `getResistanceValue/100` 无上限，抗性>100 会一次削光，现 clamp 1.0。
5. **追加伤害走 `applyImaginaryDamage`**（旧 `applyMagicDamage`）：魔法类型不带 `bypasses_cooldown`，紧跟枪伤会被无敌帧吃掉；改用虚数入口后顺带进入虚数抗性结算。
6. **侵染不再手写**：`XlvbImaginaryHandler` 已在 `LivingHurt(LOWEST)`/`Post(NORMAL)` 自动侵染，旧硬编码 level=1 与全局 `resolveMaxLevel` 口径不同。
7. **补弹**：改 `AmmoRegenHelper.regenAmmo(entity, held, percent)` 三参；tcclib 闭膛枪少补 1 发、膛内不再判定。**抗性读取**统一 `ImaginaryResistanceHelper.getResistanceValue`（负值按 0），旧 tingzhi 直读属性可负。

## 3. 新增配置键（`XlvbConfig` 末尾 luoxuan 段之后、`SPEC=builder.build()` 之前）

| 段 | 键 | 默认 | 范围 | 单位 |
|---|---|---|---|---|
| dizang_yuhun | armorStripPercent | 0.05 | 0–1 | 比例 |
| qinshi_zhijian | armorStripPercent | 0.10 | 0–1 | 比例 |
| qianjie_yicheng | luck | 20 | 0–1000 | 点 |
| yongjie_zhijian | luck / critChancePerLuck / critDamagePerLuck | 20 / 0.01 / 0.02 | 0–100 | 点 / 比例 |
| shijie_fanyan | luck / critChancePerLuck / critDamagePerLuck / collapseBaseChance / collapsePerLuck | 40 / 0.01 / 0.02 / 0.05 / 0.01 | 0–100 / 0–1 | 点 / 比例 |
| wanwu_xiumian | overheal / ammoRegenPercent | 0.3 / 0.05 | 0–10 / 0–1 | 比例 |
| tingzhi_zhijian | overheal / ammoBasePercent / ammoResistanceScale | 0.5 / 0.1 / 0.005 | 0–10 / 0–1 | 比例 |
| yinguo_zhuanlun | overheal / ammoResistanceScale / imaginaryDamageScale | 1.0 / 0.01 / 1.0 | 0–10 / 0–1 / 0–1000 | 比例 |
| xukong_wancang | imaginaryDamage / ammoRegenPercent / heatMax / heatCooling | 10.0 / 0.05 / 0.5 / 0.2 | 0–10000 / 0–1 / 0.01–1024 | 点 / 比例 |
| qishi_zhijian | imaginaryDamage / ammoRegenPercent / heatMax / heatCooling | 20.0 / 0.1 / 0.9 / 0.4 | 同上 | 点 / 比例 |
| xukong_wancang_yzth | imaginaryDamageScale / ammoRegenPercent / heatMax / heatCooling | 1.0 / 0.2 / 1.5 / 0.8 | 0–1000 / 0–1 / 0.01–1024 | 比例 |

## 4. S5 入口方法
- `DizangYuhun.onMeleeHurt(LivingEntity attacker, LivingEntity target)` — `LivingHurtEvent` `LOWEST`，源须 `PLAYER_ATTACK`/`MOB_ATTACK`，目标未死。
- `QianjieYicheng.onGunHurtPost(attacker, target)` / `WanwuXiumian.onGunHurtPost(...)` / `XukongWancang.onGunHurtPost(...)` — `EntityHurtByGunEvent.Post` `NORMAL`（须早于终局 `LOWEST`）。
- 转虚数判定 `QianjieYicheng/WanwuXiumian/XukongWancang.shouldConvert(EntityHurtByGunEvent.Pre)` 已在各类 static 块登记进 `ImaginaryConversionHelper.registerConversionGate`，S5 只需在 Pre(HIGH) 走既有 `isConversionRequested`。

## 5. 未搬部分（TODO；源码中无 `TODO(S5)` 桩、无 `UnsupportedOperationException`）
- `xukong_wancang_yzth` 旧 `infectionDuration(10s)` 未搬：新管线侵染时长走全局 `INFECTION_DURATION`；旧 `shijie_fanyan` Post 里的 bullet NBT 侵染判定同样由管线覆盖。
- `dependsOnOtherAttributes` 两遍收集未在 tcclib 侧验证（`CurioAttributeDeclarationHandler:48` 只见单遍），若非两遍，三个暴击派生变体会滞后一 tick 收敛。

## 6. 构建结果与待补 lang
- `mc_gradle clean` → BUILD SUCCESSFUL 5s；`build` → BUILD SUCCESSFUL **12s，exit 0**；`build/libs/xlvergilbaubles-0.1.0.jar` = **219702 字节**。14 条警告全来自既有文件（`XlDamageSources.java:39/56`、`XlBoundCurioItem.java:451`、`Xlvergilbaubles.java:85-98`），本批 4 个饰品类与配置类零警告。
- 待补 lang（两语言文件对 12 个变体检索 0 命中，物品名 + 下列 15 键，前缀 `item.xlvergilbaubles.`）：`dizang_yuhun.armor_strip`、`qinshi_zhijian.armor_strip`、`yuhun_shixian.armor_strip`（各 1 个 %s）、`yuhun_shixian.resistance_scaled`、`shijie_fanyan.gun_to_imaginary`、`shijie_fanyan.collapse_chance`、`wanwu_xiumian.ammo_regen`、`tingzhi_zhijian.ammo_regen`、`yinguo_zhuanlun.ammo_regen`、`yinguo_zhuanlun.gun_to_imaginary`、`yinguo_zhuanlun.resistance_scaled`、`xukong_wancang.imaginary_damage`、`qishi_zhijian.imaginary_damage`、`xukong_wancang_yzth.resistance_scaled`、`xukong_wancang_yzth.gun_to_imaginary`。
