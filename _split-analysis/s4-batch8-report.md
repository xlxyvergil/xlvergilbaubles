# S4 第 8 批报告 —— 天火线（3 变体）+ 黑渊白花（special）

范围：`items\HeavenFireJudgment.java`（由骨架填实，3 变体）、`items\HeiyuanBaihua.java`（由骨架填实，special）、`config\XlvbConfig.java`（末尾连续区域新增 4 段 19 键）。未改资源文件、未碰 tcclib、无 git 操作。

## 1. 逐变体对照（旧文件均为 `TaczCurios\...\com\xlxyvergil\tcc\`）

| 变体 / 档 | 属性（门） | 效果与触发 | 旧实现 |
|---|---|---|---|
| `heaven_fire_judgment` T1 | BULLET_GUNDAMAGE ×MULTIPLY_BASE(damageBoost 0.5)、EXPLOSION_DAMAGE 0.0、IGNITE +2.0；门 = 手枪 && 生命>40% | Post：扣当前生命 30%（当前生命 > 扣量才扣）+ 给**自己**挂 5s 天火流血；Pre(LOW)：目标燃烧时枪伤 +50%（系列共用一份） | HeavenFireJudgment.java:51,103,121-122,191-201；HeavenFireBurningBonusHandler.java:32 |
| `heaven_fire_apocalypse` T2 | BULLET_GUNDAMAGE 1.0、EXPLOSION_DAMAGE 1.0、IGNITE +2.0；门 = 手枪 && **满血** | Post：生命透支到 `1-min(-healthCost,0.99)`（默认只留 1%，最少 1 点）+ 3s 天启延迟 + 半径 32 格内玩家（含自己）15s I 级天启增益；梵天百兽减免 0.6 | HeavenFireApocalypse.java:63,125,141-142,205-215 |
| `heaven_fire_apocalypse_endless` special | BULLET_GUNDAMAGE 1.0 + 虚数抗性×1.0%/点、EXPLOSION_DAMAGE 1.0、IGNITE +2.0；门 = 手枪（无血门） | Pre：枪伤转虚数（已登记转伤门）；Post：命中必崩解 + 半径 32 格内玩家 15s III 级天启增益 | HeavenFireApocalypseEndless.java:69,160,176 |
| `heiyuan_baihua` special | 无属性 | 近战/枪械各追加 `最大生命 × 虚数抗性% × 1.0` 虚数伤害；枪械路径再崩解；侵染由全局 LOWEST 观察者按 special 档自动 9 级 | HeiyuanBaihua.java:62,92,53 |

档位一律从 JSON 读（1 / 2 / special / special，`tier` 字段），Java 侧用 `definitionOf(stack).id().getPath()` 判定，无自建表。

## 2. 有意偏离

1. **属性门改写而非删除**：旧 T1/T2 在血门不满足时 `removeModifiers`；本类三档始终声明三条属性，不满足写 `0.0`（声明通道只增改，`removeModifier` 在收集模式下是空操作）。
2. **血门驱动换位**：旧靠 `HeavenFireHealthListener`（LivingHurt/LivingHeal）摘挂属性；本类 `curioTick` 每 20 tick `refreshEffects` 重算，另留 `onHealthChanged` 供 S5 补调。不调 TACZ `AttachmentPropertyManager`（只走 `refreshEffects`→`TaczCache.refreshHands`）。
3. **不重复施加侵染**：黑渊白花与 endless 的旧 `applyInfection(...,9)` 删除，改由 `XlvbImaginaryHandler.onLivingHurtObserve`（LOWEST，一切虚数伤害）按档位解析（special=9），避免双份。
4. **旧 bug 未照抄**：① 旧天启把暴击/爆伤口径写在同一把属性上并依赖满血才生效，导致「开火后立刻掉血 → 下一 tick 属性消失」，本类把门改成「每 20 tick 重算 + 事件后即时重算」但保留原公式；② 旧 `endless` 的 `fireResistant()` 无法保留（注册在 `registry\XlItems.java:90-91`，不在本批可改文件内）；③ 旧 `explosionRadius` 是死键，本批不建键。
5. **endless 虚数抗性不写进 tooltip 数值**：客户端属性不可靠（旧实现在客户端直接读抗性），改为显示基础枪伤% + `affected_by_imaginary_resistance` 提示行。
6. **燃烧加成的配置键只建一份**（放在 T1 段），三档共用，避免三份键互相漂移。

## 3. 新增配置键（19，段名=变体 id；比例单位）

| 段 | 键 | 默认 | 范围 | 单位 |
|---|---|---|---|---|
| heaven_fire_judgment | damageBoost | 0.5 | 0..1000 | 比例 |
| heaven_fire_judgment | healthCost | -0.3 | -1..1 | 比例（负=扣血） |
| heaven_fire_judgment | bleedingDurationSeconds | 5 | 1..600 | 秒 |
| heaven_fire_judgment | burningDamageBonus | 0.5 | 0..1000 | 比例（系列共用） |
| heaven_fire_apocalypse | damageBoost | 1.0 | 0..1000 | 比例 |
| heaven_fire_apocalypse | explosionDamage | 1.0 | 0..1000 | 比例 |
| heaven_fire_apocalypse | healthCost | -1.0 | -1..1 | 比例 |
| heaven_fire_apocalypse | brahmaBeastsHealthCostReduction | 0.6 | 0..1 | 比例 |
| heaven_fire_apocalypse | delaySeconds | 3 | 1..60 | 秒 |
| heaven_fire_apocalypse | nearbyRadius | 32.0 | 1..512 | 格 |
| heaven_fire_apocalypse | nearbyPotionAmplifier | 0 | 0..99 | 等级 |
| heaven_fire_apocalypse | nearbyDurationSeconds | 15 | 1..3600 | 秒 |
| heaven_fire_apocalypse_endless | damageBoost | 1.0 | 0..1000 | 比例 |
| heaven_fire_apocalypse_endless | explosionDamage | 1.0 | 0..1000 | 比例 |
| heaven_fire_apocalypse_endless | imaginaryResistanceDamagePerPoint | 1.0 | 0..1000 | 比例/点 |
| heaven_fire_apocalypse_endless | nearbyRadius | 32.0 | 1..512 | 格 |
| heaven_fire_apocalypse_endless | nearbyPotionAmplifier | 2 | 0..99 | 等级 |
| heaven_fire_apocalypse_endless | nearbyDurationSeconds | 15 | 1..3600 | 秒 |
| heiyuan_baihua | imaginaryDamageScale | 1.0 | 0..1000 | 比例 |

IGNITE 固定 +2.0（`taa:ignitefire` 需 ≥2.0 才点燃，旧实现同样无键）。

## 4. S5 入口

- `HeavenFireJudgment.shouldConvert(EntityHurtByGunEvent.Pre)` — Pre，任意优先级（已在静态块登记 `ImaginaryConversionHelper.registerConversionGate`）。
- `HeavenFireJudgment.applyBurningBonus(EntityHurtByGunEvent.Pre)` — Pre，**EventPriority.LOW**，返回是否改写。
- `applyJudgmentAftermath(LivingEntity)` / `applyApocalypseAftermath(LivingEntity)` / `applyEndlessAftermath(LivingEntity, @Nullable Entity)` — Post，默认优先级，按档位分派。
- `HeavenFireJudgment.onHealthChanged(@Nullable LivingEntity)` — LivingHurtEvent / LivingHealEvent，默认优先级。
- `HeiyuanBaihua.onMeleeHurt(@Nullable LivingEntity, @Nullable LivingEntity)` — LivingHurtEvent **LOWEST**（分派器须先跳过 `XlDamageSources.IMAGINARY_DAMAGE_TAG` 与 `isActiveAttackSource` 判定）。
- `HeiyuanBaihua.onGunHurt(@Nullable LivingEntity, @Nullable Entity)` — Post，**LOWEST**。

## 5. TODO

- `// TODO(S5)`：未添加（无造桩、无 `UnsupportedOperationException`）。缺口仅两处，均属注册处：endless 缺 `fireResistant()`、`explosionRadius` 旧死键不建。

## 6. 构建

`mc_gradle clean` → exit 0（4s）；`build` → **exit 0，13s**；`build\libs\xlvergilbaubles-0.1.0.jar` = **281365 字节**（含 reobf）。14 条既有 `[removal]` 过时 API 警告为工程原有。

待补 lang key（本批新引入，en_us/zh_cn 当前均无任何物品键，S6 统一补）：
`item.xlvergilbaubles.{heaven_fire_judgment,heaven_fire_apocalypse,heaven_fire_apocalypse_endless,heiyuan_baihua}`（物品名）、`item.xlvergilbaubles.heaven_fire_tdk.burning_bonus`、`item.xlvergilbaubles.heaven_fire_judgment.{health_cost,bleeding}`、`item.xlvergilbaubles.heaven_fire_apocalypse.{health_cost,delay,nearby}`、`item.xlvergilbaubles.heaven_fire_apocalypse_endless.nearby`、`item.xlvergilbaubles.heiyuan_baihua.attack_imaginary`、修饰符名 `xlvergilbaubles.{heaven_fire_judgment,heaven_fire_apocalypse,heaven_fire_apocalypse_endless}.{damage_boost,explosion_damage,ignite}`。
