package com.moontarot.module.spread.controller;

import com.moontarot.common.api.Result;
import com.moontarot.module.spread.dto.SpreadDetail;
import com.moontarot.module.spread.dto.SpreadSummary;
import com.moontarot.module.spread.service.SpreadService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 牌阵 API(公开访问)。
 *
 * <ul>
 *   <li>GET /api/spreads 启用牌阵列表</li>
 *   <li>GET /api/spreads/{code} 牌阵详情(位置按顺序)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/spreads")
public class SpreadController {

    private final SpreadService spreadService;

    public SpreadController(SpreadService spreadService) {
        this.spreadService = spreadService;
    }

    @GetMapping
    public Result<List<SpreadSummary>> list() {
        return Result.ok(spreadService.list());
    }

    @GetMapping("/{code}")
    public Result<SpreadDetail> detail(@PathVariable String code) {
        return Result.ok(spreadService.detail(code));
    }
}
