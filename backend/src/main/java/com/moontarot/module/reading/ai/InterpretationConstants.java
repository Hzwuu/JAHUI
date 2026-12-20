package com.moontarot.module.reading.ai;

/**
 * AI 解读领域常量:用于 Prompt/Schema 版本追溯与固定安全说明。
 */
public final class InterpretationConstants {

    /** Prompt 模板版本;后续变更时递增,便于历史解读追溯。 */
    public static final String PROMPT_VERSION = "phase7.5.2-rws-v1";

    /** 结构化内容 Schema 版本,写入 InterpretationContent.schemaVersion。 */
    public static final int SCHEMA_VERSION = 1;

    /** 服务端固定安全说明,覆盖模型生成的 safetyNote。 */
    public static final String SAFETY_NOTE =
            "塔罗解读仅供自我探索与娱乐参考,不构成医疗、法律、投资或心理诊断建议。";

    /** content_json 的最大长度,防止异常超长输出。 */
    public static final int MAX_CONTENT_JSON_CHARS = 10_000;

    private InterpretationConstants() {
    }
}
