package com.moontarot.common.ai;

import java.time.Duration;

/**
 * 轻量 Provider 接口:只负责一次模型调用,不承载路由、异步或数据库逻辑。
 */
public interface AiProvider {

    /** Provider 标识,例如 deepseek。 */
    String providerId();

    /**
     * 执行一次非流式模型调用。
     *
     * @param request        提示词与输出 Schema
     * @param overallTimeout 整体请求截止时间(包含连接、等待与读取)
     */
    AiProviderResponse generate(AiProviderRequest request, Duration overallTimeout);
}
