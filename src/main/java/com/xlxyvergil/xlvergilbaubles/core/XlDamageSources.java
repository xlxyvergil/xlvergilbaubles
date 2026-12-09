package com.xlxyvergil.xlvergilbaubles.core;

import net.minecraft.world.entity.ai.attributes.Attribute;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

import java.util.List;

/**
 * 本 mod 的伤害类型入口。
 *
 * <p>两个自定义伤害类型 {@code imaginary_damage} / {@code imaginary_damage_melee} 的数据在
 * {@code data/xlvergilbaubles/damage_type/*.json}，8 个原版 {@code damage_type} 标签把它们
 * 标成"无视护甲 / 无视抗性 / 无视无敌帧"等，标签内容必须与数据文件同步维护。</p>
 *
 * <p>归属（attribution）必须保留：{@code new DamageSource(holder, attacker, attacker)} ——
 * 击杀计分、死亡提示的 {@code %2$s} 变体、以及后续进化 / 成就监听都靠它拿攻击者。</p>
 */
public final class XlDamageSources {
    /** 虚数伤害（远程 / 通用来源）。 */
    public static final ResourceKey<DamageType> IMAGINARY_DAMAGE = key("imaginary_damage");
    /** 虚数伤害（近战来源）。 */
    public static final ResourceKey<DamageType> IMAGINARY_DAMAGE_MELEE = key("imaginary_damage_melee");

    /** 上面两个类型共同的标签：xlvergilbaubles:imaginary_damage。 */
    public static final TagKey<DamageType> IMAGINARY_DAMAGE_TAG =
            TagKey.create(Registries.DAMAGE_TYPE, Xlvergilbaubles.id("imaginary_damage"));

    /** TACZ 子弹伤害标签（判定"这是枪械打出来的伤害"）。 */
    public static final TagKey<DamageType> TACZ_BULLETS_TAG =
            TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("tacz", "bullets"));

    /** TACZ 旧版本没有标签时的四种子弹类型兜底键。 */
    private static final List<ResourceKey<DamageType>> TACZ_BULLET_KEYS = List.of(
            taczKey("bullet"),
            taczKey("bullet_ignore_armor"),
            taczKey("bullet_void"),
            taczKey("bullet_void_ignore_armor"));

    private XlDamageSources() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Xlvergilbaubles.id(name));
    }

    private static ResourceKey<DamageType> taczKey(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("tacz", name));
    }

    /** 虚数伤害，归属 attacker。 */
    public static DamageSource imaginaryDamage(Level level, LivingEntity attacker) {
        return attributed(level, IMAGINARY_DAMAGE, attacker);
    }

    /**
     * 虚数伤害，归属 attacker，并把 {@code directEntity} 保留为子弹
     * （旧 {@code TccDamageSources.imaginaryDamage(level, bullet, attacker)} 的三参形态）。
     * 枪杀计数靠 {@code getDirectEntity() instanceof EntityKineticBullet}，必须保留子弹。
     */
    public static DamageSource imaginaryDamage(Level level, @Nullable Entity directEntity, LivingEntity attacker) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(IMAGINARY_DAMAGE);
        return new DamageSource(holder, directEntity, attacker);
    }

    /** 虚数近战伤害，归属 attacker。 */
    public static DamageSource imaginaryDamageMelee(Level level, LivingEntity attacker) {
        return attributed(level, IMAGINARY_DAMAGE_MELEE, attacker);
    }

    /** 魔法伤害（走原版 {@code magic} 类型），归属 attacker。 */
    public static DamageSource magicDamage(Level level, LivingEntity attacker) {
        return attributed(level, DamageTypes.MAGIC, attacker);
    }

    /** 通用构造：直接实体 = 造成伤害的实体 = attacker，保证击杀与死亡提示归属正确。 */
    public static DamageSource attributed(Level level, ResourceKey<DamageType> type, LivingEntity attacker) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(type);
        return new DamageSource(holder, attacker, attacker);
    }

    /** 该伤害是否来自 TACZ 子弹：先查标签，再退回四个旧键（跨 TACZ 版本兜底）。 */
    public static boolean isTaczBulletSource(DamageSource source) {
        if (source.is(TACZ_BULLETS_TAG)) {
            return true;
        }
        for (ResourceKey<DamageType> bulletKey : TACZ_BULLET_KEYS) {
            if (source.is(bulletKey)) {
                return true;
            }
        }
        return false;
    }
}
