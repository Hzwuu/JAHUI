package com.moontarot.module.reading.controller;

import com.moontarot.common.api.Result;
import com.moontarot.common.security.CurrentUser;
import com.moontarot.module.reading.dto.InterpretationView;
import com.moontarot.module.reading.service.InterpretationTaskService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 解读任务 API(需登录,资源归属由服务层按 JWT 用户校验)。
 *
 * <ul>
 *   <li>POST /api/readings/{sessionId}/interpretation 创建任务(已存在则返回现状)</li>
 *   <li>GET  /api/readings/{sessionId}/interpretation 查询状态/结果</li>
 *   <li>POST /api/readings/{sessionId}/interpretation/retry 显式重试失败任务</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/readings/{sessionId}/interpretation")
public class InterpretationController {

    private final InterpretationTaskService interpretationTaskService;

    public InterpretationController(InterpretationTaskService interpretationTaskService) {
        this.interpretationTaskService = interpretationTaskService;
    }

    @PostMapping
    public Result<InterpretationView> create(@PathVariable Long sessionId) {
        return Result.ok(interpretationTaskService.create(CurrentUser.userId(), sessionId));
    }

    @GetMapping
    public Result<InterpretationView> status(@PathVariable Long sessionId) {
        return Result.ok(interpretationTaskService.status(CurrentUser.userId(), sessionId));
    }

    @PostMapping("/retry")
    public Result<InterpretationView> retry(@PathVariable Long sessionId) {
        return Result.ok(interpretationTaskService.retry(CurrentUser.userId(), sessionId));
    }
}
