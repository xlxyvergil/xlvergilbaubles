package com.xlxyvergil.xlvergilbaubles.weapon;

import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallRules;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自己的武器改装件系列配对规则（双端通用安装校验器，不改动 XLVLib）。
 *
 * <p><b>判定粒度是载体变体 NBT 的变体 path</b>：逐火之蛾 / 神之键安装件共用通用宿主物品
 * （{@code flame_moth} / {@code divine_key}），具体变体记录在载体上的变体 NBT（{@code xlvlib_variant}）里；
 * 本规则读取该变体 id 的 path，经 {@link XlvbSeriesTable} 的 {@code BY_VARIANT} 绑定查 13 组
 * （旧宿主物品 path 仅作兼容回落），同组内允许任意档位/变体互相搭配；不使用等级或系列字符串参与判定。
 * 逐火之蛾与神之键按主题及武器限制配成 13 组：</p>
 * <ol>
 *   <li>狙击：{@code xiora} ↔ {@code seven_thunders}</li>
 *   <li>狙击：{@code mebius} ↔ {@code wangshi_de_sheying}</li>
 *   <li>手枪：{@code eden} ↔ {@code eden_star}</li>
 *   <li>手枪：{@code summer_beach} ↔ {@code heaven_fire_judgment}</li>
 *   <li>冲锋枪：{@code griseo} ↔ {@code qianjie_yicheng}</li>
 *   <li>步枪：{@code su} ↔ {@code wanwu_xiumian}</li>
 *   <li>重武器：{@code vill_v} ↔ {@code xukong_wancang}</li>
 *   <li>近战：{@code hua} ↔ {@code yuduchen}</li>
 *   <li>近战：{@code kosma} ↔ {@code dizang_yuhun}</li>
 *   <li>近战：{@code kalpas} ↔ {@code imer}</li>
 *   <li>霰弹：{@code aponia} ↔ {@code wangshi_de_kuqiu}</li>
 *   <li>霰弹：{@code pado_philipis} ↔ {@code wangshi_de_huanmeng}</li>
 *   <li>终章特殊件：{@code zhen_wo} ↔ {@code heiyuan_baihua}</li>
 * </ol>
 *
 * <p><b>安装顺序：先逐火之蛾、再同组神之键。</b>安装逐火之蛾件时检查神之键槽：为空或只有同组物品时放行，
 * 已有跨组神之键则拒绝。安装神之键件时必须已在同一把武器的逐火之蛾槽安装同组逐火之蛾件：逐火槽为空或
 * 只有其它组/无法识别的占用时拒绝，且神之键槽已有跨组逐火之蛾时仍拒绝。事件计数件与 TCC 的普通/特殊/
 * 赋能组不参与本规则；非 xlvb 或未注册宿主保持放行。同组不同变体按变体 path 归组自然放行。</p>
 *
 * <p><b>卸下联动：</b>由 {@link XlvbModUninstallRules} 监听 XLVLib 的已安装槽位变动事件
 * （{@code WeaponModSlotChangeHooks}）。逐火之蛾槽的旧件被取下或替换时，先检查点击前玩家主背包 + 快捷栏
 * 是否至少有两格空位；不足则取消整笔点击（库回滚到点击前状态）；足够则调用 XLVLib 的卸载 API 联动卸下
 * 神之键槽，原物由库返还背包并随本次点击统一写回。安装顺序已保证逐火之蛾与神之键只能同组搭配，
 * 因此联动不再区分系列。事件与卸载 API 由 XLVLib 提供，实际移除、返还和回滚都在库的点击事务内完成。</p>
 */
public final class XlvbModInstallRules {

    /** TCC 自己的容量规则为 100；xlvb 系列配对随后执行，不改其它校验器。 */
    public static final int PRIORITY = 200;

    private static final String FLAME_MOTH_GROUP = "flame_moth";
    private static final String DIVINE_KEY_GROUP = "divine_key";

    private static boolean registered;

    private XlvbModInstallRules() {
    }

    /** 在模组公共构造期调用一次：双端注册到 XLVLib 的通用安装校验器链，并注册槽位变动监听器（联动卸载）。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        WeaponModInstallRules.register(PRIORITY, XlvbModInstallRules::canInstall);
        XlvbModUninstallRules.register();
    }

    /**
     * 载体上的变体 path → 系列组号；非 xlvb 载体、事件记录件或尚未绑定的变体返回 0（本规则不限制）。
     * 读取载体上的变体 NBT（{@code xlvlib_variant}）取变体 path，经 {@code BY_VARIANT} 绑定查 13 组；
     * 旧宿主物品 path 仅作兼容回落。
     */
    public static int groupOf(ItemStack stack) {
        return XlvbSeriesTable.groupOfPath(hostPath(stack));
    }

    /**
     * 载体上的变体 NBT（{@code xlvlib_variant}）中变体 id 的 path 部分（仅 xlvb 命名空间）；
     * 空栈、非 {@code WeaponModItem} 载体，或变体 id 缺失/属其它命名空间时返回 {@code null}。
     * 只读取物品栈现成的变体 id，不修改物品栈。
     */
    static String hostPath(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (!(stack.getItem() instanceof com.xlxyvergil.xlvlib.weapon.api.WeaponModItem)) {
            return null;
        }
        ResourceLocation id = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
        if (id == null || !Xlvergilbaubles.MODID.equals(id.getNamespace())) {
            return null;
        }
        return id.getPath();
    }

    /**
     * XLVLib 通用校验器入口。仅当候选卡进入 xlvb 的逐火之蛾或神之键组时检查另一侧槽位；
     * 其它目标组、移除/空候选、未知宿主一律放行，交由库原本的准入检查处理。
     * 本校验器只约束安装方向，不拦截卸下；卸下联动由 {@link XlvbModUninstallRules} 监听槽位变动事件处理。
     */
    public static boolean canInstall(WeaponModInstallContext context) {
        if (context == null) {
            return true;
        }
        // 本校验器只做系列配对与「先逐火、再同组神之键」的安装顺序判定，不在 mayPlace 试探时采样或写任何状态。
        return checkSeriesPair(context);
    }

    private static boolean checkSeriesPair(WeaponModInstallContext context) {
        boolean targetFlame = isOwnGroup(context.group(), FLAME_MOTH_GROUP);
        boolean targetDivine = isOwnGroup(context.group(), DIVINE_KEY_GROUP);
        if (!targetFlame && !targetDivine) {
            return true;
        }
        int candidateGroup = groupOf(context.candidate());
        if (candidateGroup == 0) {
            return true;
        }
        String oppositePath = targetFlame ? DIVINE_KEY_GROUP : FLAME_MOTH_GROUP;
        boolean sameGroupFlameInstalled = false;
        for (int ordinal = 0; ordinal < context.slotCount(); ordinal++) {
            WeaponModSlotGroup installedGroup = WeaponModSlots.groupOfOrdinal(ordinal);
            if (installedGroup == null || !isOwnGroup(installedGroup.id(), oppositePath)) {
                continue;
            }
            ItemStack installed = context.slot(ordinal);
            int installedGroupNumber = groupOf(installed);
            if (installedGroupNumber != 0 && installedGroupNumber != candidateGroup) {
                return false;
            }
            if (targetDivine && installedGroupNumber == candidateGroup) {
                sameGroupFlameInstalled = true;
            }
        }
        // 安装神之键前，同组逐火之蛾改装件必须已经实际位于这把武器的逐火槽中。
        if (targetDivine && !sameGroupFlameInstalled) {
            return false;
        }
        return true;
    }

    private static boolean isOwnGroup(ResourceLocation id, String path) {
        return id != null && Xlvergilbaubles.MODID.equals(id.getNamespace()) && path.equals(id.getPath());
    }
}
