package com.moontarot.module.system.controller;

import com.moontarot.common.api.Result;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 根路径:服务状态(骨架验证用)。
 */
@RestController
public class RootController {

    @GetMapping("/")
    public Result<Map<String, Object>> index() {
        return Result.ok(Map.of(
                "name", "moontarot-backend",
                "status", "UP",
                "stage", "skeleton"));
    }
}
