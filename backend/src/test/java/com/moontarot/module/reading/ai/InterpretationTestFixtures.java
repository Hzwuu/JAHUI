package com.moontarot.module.reading.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Phase 5.2 测试夹具:真实抽牌快照与合规模型输出。
 */
final class InterpretationTestFixtures {

    private InterpretationTestFixtures() {
    }

    static ReadingSnapshot threeCardSnapshot() {
        return new ReadingSnapshot(
                42L,
                "three",
                "三张牌阵",
                "经典的时间之流牌阵,从过去、现在、未来三个维度梳理问题脉络。",
                "我的事业如何?",
                List.of(
                        new ReadingSnapshot.DrawSnapshot(
                                1, "过去", "过去的经验与影响",
                                "major-00", "愚者", "The Fool", "UPRIGHT",
                                "新的开始与无限可能,带着纯真的勇气踏上未知旅程,不必顾虑成败,信任当下的直觉与机遇。"),
                        new ReadingSnapshot.DrawSnapshot(
                                2, "现在", "当下的状态与挑战",
                                "cups-01", "圣杯一", "Ace of Cups", "REVERSED",
                                "情感的流动受阻,需要先照顾自己的感受。"),
                        new ReadingSnapshot.DrawSnapshot(
                                3, "未来", "未来的趋势与方向",
                                "swords-10", "宝剑十", "Ten of Swords", "UPRIGHT",
                                "一个过度消耗的阶段走到尽头,需要为新的开始腾出空间。")));
    }

    static Map<String, Object> validModelOutput() {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("overallTheme", "在不确定中重新校准方向");
        output.put("summary", """
                从过去到现在,牌面呈现出一条从直觉出发、经过情绪倒置、最终重新凝聚方向的线索。\
                你并不是缺少能力,而是在等待一个足够安全的时机。现在的迟疑值得被理解,但它也可能让你错过本可以尝试的小步行动。\
                未来那张牌提醒你,真正的转机来自把注意力放回可控制的部分,而不是一次解决所有问题。""");
        output.put("cardInterpretations", new ArrayList<>(List.of(
                card(1, "UPRIGHT", """
                        过去的你凭借直觉迈出一步,那份纯真并不是幼稚,而是你仍然愿意相信可能性。\
                        它提醒你,当前的迟疑不必否定过去的勇气。"""),
                card(2, "REVERSED", """
                        现在的圣杯一逆位像一只倒置的杯子,情绪可能被压住或流向了错误的方向。\
                        先照顾自己的感受,再决定是否继续向外付出。"""),
                card(3, "UPRIGHT", """
                        未来的宝剑十正位并不等于失败,而是某个过度消耗的阶段走到尽头。\
                        它邀请你放下已经无法继续的负担,为新的开始腾出空间。"""))));
        output.put("connections", new ArrayList<>(List.of(
                "过去的天真与现在的迟疑形成张力,未来的结束则是这份张力的出口。")));
        output.put("advice", new ArrayList<>(List.of(
                "先完成一个今天就能做到的最小行动,用行动替代反复权衡。",
                "给自己设定一个重新评估的时间点,而不是无限期等待。")));
        output.put("reflectionQuestions", new ArrayList<>(List.of(
                "如果不再等待一个完美时机,你现在愿意尝试什么?",
                "你最想保护的是什么,它是否值得你继续消耗?")));
        output.put("safetyNote", "塔罗解读仅供自我探索与娱乐参考。");
        return output;
    }

    static Map<String, Object> card(int positionOrder, String orientation, String interpretation) {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("positionOrder", positionOrder);
        card.put("orientation", orientation);
        card.put("interpretation", interpretation);
        return card;
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> cards(Map<String, Object> output) {
        return (List<Map<String, Object>>) output.get("cardInterpretations");
    }

    @SuppressWarnings("unchecked")
    static List<String> stringList(Map<String, Object> output, String key) {
        return (List<String>) output.get(key);
    }
}
