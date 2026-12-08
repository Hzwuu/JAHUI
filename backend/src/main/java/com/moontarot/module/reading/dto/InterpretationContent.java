package com.moontarot.module.reading.dto;

import java.util.List;

/**
 * AI 解读的结构化内容(正式存储于 tarot_interpretations.content_json)。
 *
 * @param schemaVersion       内容结构版本
 * @param overallTheme        整体主题
 * @param summary             整体解读
 * @param cardInterpretations 每张牌的独立解读
 * @param connections         牌与牌之间的联系(单张牌阵允许为空)
 * @param advice              温和、可执行的建议
 * @param reflectionQuestions 自我反思问题
 * @param safetyNote          娱乐与非确定性说明
 */
public record InterpretationContent(
        int schemaVersion,
        String overallTheme,
        String summary,
        List<CardInterpretation> cardInterpretations,
        List<String> connections,
        List<String> advice,
        List<String> reflectionQuestions,
        String safetyNote) {

    public InterpretationContent {
        cardInterpretations = cardInterpretations == null
                ? List.of() : List.copyOf(cardInterpretations);
        connections = connections == null ? List.of() : List.copyOf(connections);
        advice = advice == null ? List.of() : List.copyOf(advice);
        reflectionQuestions = reflectionQuestions == null
                ? List.of() : List.copyOf(reflectionQuestions);
    }

    /**
     * 单张牌的解读。服务端根据真实抽牌补全位置、牌名与正逆位。
     */
    public record CardInterpretation(
            int positionOrder,
            String positionName,
            String cardCode,
            String cardName,
            String orientation,
            String interpretation) {
    }
}
