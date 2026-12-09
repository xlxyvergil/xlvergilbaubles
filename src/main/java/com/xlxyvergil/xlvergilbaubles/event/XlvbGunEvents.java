package com.xlxyvergil.xlvergilbaubles.event;

import net.neoforged.neoforge.common.NeoForge;
import javax.annotation.Nullable;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import com.xlxyvergil.xlvergilbaubles.items.Aponia;
import com.xlxyvergil.xlvergilbaubles.items.HeavenFireJudgment;
import com.xlxyvergil.xlvergilbaubles.items.HeiyuanBaihua;
import com.xlxyvergil.xlvergilbaubles.items.QianjieYicheng;
import com.xlxyvergil.xlvergilbaubles.items.SevenThunders;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeHuanmeng;
import com.xlxyvergil.xlvergilbaubles.items.WangshiDeSheying;
import com.xlxyvergil.xlvergilbaubles.items.WanwuXiumian;
import com.xlxyvergil.xlvergilbaubles.items.XukongWancang;
import com.xlxyvergil.xlvergilbaubles.network.XlvbNet;
import com.xlxyvergil.xlvergilbaubles.util.AimChargeTracker;
import com.xlxyvergil.xlvergilbaubles.util.SplashMagic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.LogicalSide;

/**
 * S5 的枪械事件分派器。
 *
 * <p><b>为什么 Post / Kill 都在 LOWEST</b>：tcclib 的 {@code GunTriggers} 在 NORMAL 读
 * 「开镜蓄力 / 待清零状态」，其类 javadoc 明确要求读这些状态的处理器优先级不得低于 NORMAL；
 * 本分派器只做命中后效（附加伤害、施加崩解、施加负面），属于观察者，放晚档 LOWEST
 * 既满足该约束，也保证读到的是 {@link XlvbImaginaryHandler#onGunHurtPost}（NORMAL）
 * 施加侵染之后的最终状态。</p>
 *
 * <p><b>为什么 Pre 在 LOW</b>：{@link XlvbImaginaryHandler#onGunHurtPre} 在 HIGH 做转虚数，
 * 燃烧加成必须看到转换后的基础伤害，所以只能挂在它之后；LOW 在枪械事件上未被占用。
 * 天火审判三档的枪伤 / 点燃加成与燃烧加成串在<b>同一个</b> LOW 处理器里（燃烧先读、点燃后写），
 * 两者改的都是 {@code baseAmount}，相乘次序无关。</p>
 *
 * <p><b>为什么这里还有一个 {@code LivingIncomingDamageEvent}</b>：TACZ 的弹药爆炸在
 * {@code ProjectileExplosion} 里逐实体 {@code hurt}，<b>完全不经过枪械事件</b>，Pre 改不到；
 * 所以天火三档的爆伤只能挂在 {@code LivingIncomingDamageEvent}（见
 * {@link HeavenFireJudgment#applyVariantExplosionBonus}）。这是本类唯一一个非枪械事件。</p>
 *
 * <p><b>为什么致死一击也跑同一套后效</b>：TACZ 对致死命中只发
 * {@link EntityKillByGunEvent}，非致死才发 {@link EntityHurtByGunEvent.Post}，两者互斥。
 * 天火审判的三档后效是「攻击者自付代价 + 给周围上 buff」，按命中次数结算，
 * 致死命中漏掉会让消耗凭空消失，故两个事件共用 {@link #dispatchGunAftermath}。</p>
 */
public final class XlvbGunEvents {

    /**
     * 上一次已结算的致死目标与游戏刻，用于抵御 Kill 事件的重复投递
     * （子弹穿透 / 多弹丸在同一刻连续投递 Kill 时，同一次死亡会被结算两遍）。
     *
     * <p><b>为什么只对 Kill 去重</b>：霰弹枪的多颗弹丸在同一 tick 内多次命中同一目标
     * 是<b>合法行为</b>，按 (攻击者, 受击者) 全局去重会把多弹丸收益砍掉一颗；
     * 而「同一次死亡」在语义上只能结算一次，所以只在 Kill 上做单点去重。</p>
     */
    private static LivingEntity lastKilledEntity;

    private static long lastKillGameTime = Long.MIN_VALUE;

    private XlvbGunEvents() {
    }

    // ------------------------------------------------------------------ Pre

    /**
     * 天火审判三档的枪伤 / 点燃加成，以及「目标正在燃烧」的枪伤加成。
     *
     * <p>规格来自 {@link HeavenFireJudgment#applyBurningBonus} 与
     * {@link HeavenFireJudgment#applyVariantHitBonuses} 的 javadoc：
     * {@code EntityHurtByGunEvent.Pre}、LOW、服务端、攻击者佩戴天火系列、手持手枪；
     * 三档那条还要在<b>本事件这一刻</b>满足档位的生命值门。守卫全部写在物品方法内部，
     * 这里只做「服务端 + 攻击者非空」的早退。</p>
     *
     * <p>顺序：先燃烧加成（读的是命中前的燃烧状态与该发子弹的基础伤害），再档位加成
     * （它同时负责在命中时点燃目标，写在后面才不会污染燃烧判据）。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onGunHurtPreBonuses(EntityHurtByGunEvent.Pre event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide) {
            return;
        }
        HeavenFireJudgment.applyBurningBonus(event);
        HeavenFireJudgment.applyVariantHitBonuses(event);
        // 七雷：开镜蓄力增幅作用于本发子弹的基础伤害（旧 RavenKeyAimHandler#onGunHurtPre）。
        // Pre 先于 Post/Kill 的 dispatchGunAftermath，AimChargeTracker 尚未清零，读到的就是本次命中前的蓄力值。
        SevenThunders.applyAimDamage(event);
    }

    // ------------------------------------------------------------------ LivingHurt（仅爆炸）

    /**
     * 天火审判三档的爆伤加成：TACZ 的弹药爆炸不经过本类的枪械事件，只能在这里改
     * （识别方式与等价推导见 {@link HeavenFireJudgment#applyVariantExplosionBonus}）。
     *
     * <p>取 NORMAL 而不是 LOW：{@link XlvbImaginaryHandler#onLivingHurtResistance} 在 LOW 结算虚数
     * 抗性，爆炸伤害不带虚数标签、两者不会互相干扰，但排在它之后能让「先抗性、后增伤」的顺序
     * 与近战流水线（{@code XlvbMeleeEvents#onLivingHurtAmount}，NORMAL）保持一致。</p>
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingHurtExplosion(LivingIncomingDamageEvent event) {
        HeavenFireJudgment.applyVariantExplosionBonus(event);
    }

    // ------------------------------------------------------------------ Post

    /** 非致死命中：跑完整的命中后效链。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGunHurtPost(EntityHurtByGunEvent.Post event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide) {
            return;
        }
        LivingEntity target = resolveLivingEntity(event.getHurtEntity());
        dispatchGunAftermath(attacker, target, event.isHeadShot(), event.getHeadshotMultiplier());
    }

    // ------------------------------------------------------------------ Kill

    /** 致死命中：与非致死命中走同一套后效（见类注释的理由），并做同一刻去重。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGunKill(EntityKillByGunEvent event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        LivingEntity attacker = event.getAttacker();
        if (attacker == null || attacker.level().isClientSide) {
            return;
        }
        LivingEntity killed = event.getKilledEntity();
        if (killed == null) {
            return;
        }
        long gameTime = attacker.level().getGameTime();
        if (killed == lastKilledEntity && lastKillGameTime == gameTime) {
            return;
        }
        lastKilledEntity = killed;
        lastKillGameTime = gameTime;
        dispatchGunAftermath(attacker, killed, event.isHeadShot(), event.getHeadshotMultiplier());
        // 事件饰品：枪械爆头击杀。这里已是「同一 killed + 同一 gameTime」去重之后，
        // 且 TACZ 只有这条事件带 isHeadShot()，所以 headshot 计数挂在这里而不是死亡事件。
        if (attacker instanceof ServerPlayer serverPlayer) {
            XlvbEventCurioEvents.onGunHeadshot(serverPlayer, killed, event.getGunId());
        }
    }

    // ------------------------------------------------------------------ 派发

    /**
     * 命中后效链。
     *
     * <p>顺序理由：天火三档后效是「攻击者自付代价」，先结算；随后按饰品种类逐个转调，
     * 每个被调方法自己判断「是否佩戴、是否手持对应枪种」，因此同时戴多件也不会漏。
     * 最后是两件带溅射的饰品——溅射伤害走独立 {@code hurt}，放在最后可以保证
     * 溅射造成的二次 {@code LivingIncomingDamageEvent} 不会反过来污染本次命中的后效链
     * （溅射源是 {@code magic} 类型，近战白名单不会把它识别为近战，已双重兜底）。</p>
     *
     * @param attacker           已确认非空、服务端的攻击者
     * @param target             受击者，非生物（如载具）时为 null
     * @param headshot           本次命中是否爆头（TACZ 事件原值）
     * @param headshotMultiplier 本次命中的爆头倍率（TACZ 事件原值）
     */
    /** 受击者可能是多部位实体（如末影龙部位），解析到本体后再计算后效。 */
    @Nullable
    private static LivingEntity resolveLivingEntity(@Nullable Entity entity) {
        if (entity instanceof LivingEntity living) {
            return living;
        }
        if (entity instanceof PartEntity<?> part && part.getParent() instanceof LivingEntity living) {
            return living;
        }
        return null;
    }

    private static void dispatchGunAftermath(LivingEntity attacker, @Nullable LivingEntity target,
                                             boolean headshot, float headshotMultiplier) {
        // 开镜蓄力：先把「清零前」的连续开镜 tick 数取走，再立刻归零。
        // 清零口径照旧工程 RavenKeyAimHandler#onGunHurtPost / onGunKill（都在 LOWEST、无条件清零）：
        // 任何一次枪械命中之后都要重新蓄力，不看这一发是否真的触发了七雷的后效。
        // 取到的 tick 数只供第 4 步的七雷溅射增幅使用（旧工程也是在这一档读、然后清零）。
        int aimTicks = 0;
        if (attacker instanceof Player player) {
            aimTicks = AimChargeTracker.chargeTicks(player);
            AimChargeTracker.clear(player);
            // 服务端已清零，客户端 HUD 必须同步归零：不发这一包，本地还会继续画到满。
            // 只有真的蓄过力才发（aimTicks == 0 说明本来就是个空条，没必要占一个包）。
            if (aimTicks > 0 && player instanceof ServerPlayer serverPlayer) {
                XlvbNet.sendResetRavenCharge(serverPlayer);
            }
        }

        // 1. 天火审判：三档命中后效（审判 / 天启 / 无尽）
        HeavenFireJudgment.applyJudgmentAftermath(attacker);
        HeavenFireJudgment.applyApocalypseAftermath(attacker);
        HeavenFireJudgment.applyEndlessAftermath(attacker, target);

        if (target == null || target == attacker) {
            return;
        }

        // 2. 后效类饰品（各自内部判定佩戴 + 枪种）
        HeiyuanBaihua.onGunHurt(attacker, target);
        QianjieYicheng.onGunHurtPost(attacker, target);
        WanwuXiumian.onGunHurtPost(attacker, target);
        XukongWancang.onGunHurtPost(attacker, target);
        WangshiDeHuanmeng.onGunHurtPost(attacker, target);
        WangshiDeSheying.onGunHurtPost(attacker, target);

        // 3. 阿波尼亚：霰弹枪命中上负面（含一次掷骰，一次命中只调一次）
        Aponia.applyDebuffsOnGunHit(attacker, target, attacker.getRandom());

        // 4. 七雷：爆头溅射 + 崩解
        //    蓄力增幅的真实来源：AimChargeTracker（服务端每 tick 读 TACZ 的
        //    IGunOperator#getSynIsAiming() 累加连续开镜 tick，松镜/命中清零），
        //    aimTicks 是本次命中结算前一刻的值 —— 与旧工程 RavenKeyAimHandler 的分发时机一致。
        //    溅射与崩解是两次独立掷骰（旧 JudgementKey：崩解在溅射之后无条件再掷一次），
        //    不能把崩解嵌在 shouldProc 里，否则概率被叠成 0.1×0.1。
        if (SevenThunders.shouldProc(attacker, target, headshot)) {
            double aimAmp = SevenThunders.computeAimAmp(attacker, aimTicks);
            float splash = SevenThunders.computeSplashAmount(attacker, target, headshotMultiplier, aimAmp);
            SplashMagic.apply(attacker, target, SevenThunders.splashRadius(attacker), splash);
        }
        if (SevenThunders.shouldCollapse(attacker, target, headshot)) {
            XlvbImaginaryHandler.applyCollapse(target, attacker);
        }

        // 5. 王士的蛇影：狙击溅射（崩解与移除增益已在 onGunHurtPost 内部完成）
        float sheyingSplash = WangshiDeSheying.computeSplashAmount(attacker);
        SplashMagic.apply(attacker, target, WangshiDeSheying.splashRadius(attacker), sheyingSplash);
    }
}
