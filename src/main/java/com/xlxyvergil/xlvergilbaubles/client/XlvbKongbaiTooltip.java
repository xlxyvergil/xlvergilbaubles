package com.xlxyvergil.xlvergilbaubles.client;

import net.minecraft.core.Holder;
import java.util.List;

import com.xlxyvergil.xlvergilbaubles.client.TooltipBuilder;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.items.KongbaiZhijian;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkData;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 空白之键的 tooltip（客户端）。
 *
 * <p>内容全部来自 {@link XlvbClientLinks} —— 也就是服务端下发的那份规则快照。物品类本身只做
 * 物理端隔离（{@code FMLEnvironment.dist.isClient()}），专用服务器不会加载本类。</p>
 *
 * <p>颜色沿用旧版：标题金色、规则行灰色、说明灰色；属性名走原版 {@code attribute.name.*} 翻译键
 * （数据包里的属性 id 在本端注册表里找不到时退化为字面 id，不让 tooltip 变成空白）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class XlvbKongbaiTooltip {

    private static final String PREFIX = "tooltip.xlvergilbaubles.kongbai_zhijian.";

    private XlvbKongbaiTooltip() {
    }

    /** 由 {@link KongbaiZhijian#appendHoverText} 调用。 */
    public static void append(ItemStack stack, List<Component> tooltip) {
        TooltipBuilder builder = TooltipBuilder.of(stack, tooltip);
        builder.blank();

        List<CurioLinkData> links = XlvbClientLinks.links();
        if (!links.isEmpty()) {
            // 只有真的配了规则才打「已配置联动：」——空表时不能留个冒号后面空着
            builder.gold(PREFIX + "header");
            for (CurioLinkData link : links) {
                builder.line(Component.translatable(PREFIX + "link_rule",
                        attributeName(link.source()),
                        Component.literal(CurioLinkData.formatRatio(link.ratio())),
                        attributeName(link.target())).withStyle(ChatFormatting.GRAY));
            }
        } else {
            // 空表是默认形态（与旧工程 tcc_links 零文件一致），照实说明当前不可佩戴
            builder.line(Component.translatable(XlvbClientLinks.isSynced() ? PREFIX + "no_rules"
                    : PREFIX + "awaiting_sync").withStyle(ChatFormatting.DARK_GRAY));
        }

        boolean marked = KongbaiZhijian.isBoundMarkerSet(stack);
        if (marked) {
            builder.line(Component.translatable(PREFIX + "bound_marker").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            // 旧版「装备后按联动规则生效」那一行只在从未佩戴过时出现。
            builder.line(Component.translatable(PREFIX + "hint").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (!builder.isDone()) {
            builder.done();
        }
    }

    /** 属性 id → 显示名；本端没有注册该属性时退回字面 id。 */
    private static Component attributeName(String attributeId) {
        Holder<Attribute> attribute = AttributeHelper.resolveAttribute(attributeId);
        return attribute == null
                ? Component.literal(attributeId)
                : Component.translatable(attribute.value().getDescriptionId());
    }
}
