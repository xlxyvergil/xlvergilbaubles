package com.xlxyvergil.xlvergilbaubles.client.jei;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 祭坛 JEI「变体目标 → 对应产物」配对核心（纯 JDK，不引用任何 Minecraft 类型）。
 *
 * <p>背景：铭刻类配方的 target 只写 {@code item: event_charm}，不带 {@code xlvlib_variant}；
 * 真实合成时产物无条件继承投入底符的变体（只追加 {@code eventCond} 等铭刻条件）。旧预览
 * 只塞了一个默认示例栈（{@link com.xlxyvergil.xlvergilbaubles.variant.VariantDisplay} 兜底的
 * {@code event_kill}），让玩家误以为 {@code event_gunkill} / {@code event_headshot} 等底符
 * 不适用。</p>
 *
 * <p>这里不做任何「哪些变体值得展示」的挑选：按物品声明的变体顺序，逐个用真实定义构造
 * 候选输入，只剔除构造失败（{@code null}）、未被目标槽接受、或真实组装不出产物的项；剩下
 * 的输入与产物按同一顺序一一成对，保证两张表等长、等序，供 JEI 同 ticker 轮播和焦点联动。</p>
 */
final class AltarPreviewPairing {

    private AltarPreviewPairing() {
    }

    /** 等长、等序、不可变的输入/产物对照表。 */
    record Paired<I, O>(List<I> inputs, List<O> outputs) {

        Paired {
            inputs = List.copyOf(inputs);
            outputs = List.copyOf(outputs);
            if (inputs.size() != outputs.size()) {
                throw new IllegalArgumentException(
                        "paired preview lists must have equal length: " + inputs.size() + " != " + outputs.size());
            }
        }

        boolean isEmpty() {
            return inputs.isEmpty();
        }

        int size() {
            return inputs.size();
        }
    }

    /**
     * 按 {@code allowedKeys} 的声明顺序逐个构造候选输入，过滤后与真实产物配对。
     *
     * @param allowedKeys      物品声明的变体顺序（path 部分；重复项只取首次出现）
     * @param candidateFactory 由 key 构造真实输入；定义未加载或构造失败返回 {@code null}
     * @param accepted         目标槽的安全判定（即 {@code ItemReq#test}）
     * @param assembler        真实组装入口（即 {@code AltarRecipe#assembleWithTarget}）；失败返回 {@code null}
     */
    static <I, O> Paired<I, O> enumerate(List<String> allowedKeys,
                                         Function<String, I> candidateFactory,
                                         Predicate<I> accepted,
                                         Function<I, O> assembler) {
        List<I> inputs = new ArrayList<>();
        List<O> outputs = new ArrayList<>();
        if (allowedKeys == null) {
            return new Paired<>(inputs, outputs);
        }
        Set<String> seen = new HashSet<>();
        for (String key : allowedKeys) {
            if (key == null || key.isBlank() || !seen.add(key)) {
                continue;
            }
            I input = candidateFactory.apply(key);
            if (input == null || !accepted.test(input)) {
                continue;
            }
            O output = assembler.apply(input);
            if (output == null) {
                // 配不出产物就不展示这条输入，避免出现「左边有输入、右边空白」的错位轮播。
                continue;
            }
            inputs.add(input);
            outputs.add(output);
        }
        return new Paired<>(inputs, outputs);
    }
}
