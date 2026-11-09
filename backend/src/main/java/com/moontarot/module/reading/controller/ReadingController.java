package com.moontarot.module.reading.controller;

import com.moontarot.common.api.PageResult;
import com.moontarot.common.api.Result;
import com.moontarot.common.security.CurrentUser;
import com.moontarot.module.reading.dto.CreateReadingRequest;
import com.moontarot.module.reading.dto.ReadingDetail;
import com.moontarot.module.reading.dto.ReadingSummary;
import com.moontarot.module.reading.service.ReadingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 抽牌与历史 API(需登录)。
 *
 * <ul>
 *   <li>POST /api/readings 按牌阵抽牌并保存</li>
 *   <li>GET /api/readings?page=1&amp;size=10 历史分页</li>
 *   <li>GET /api/readings/{id} 历史详情(仅限所属用户)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/readings")
@Validated
public class ReadingController {

    private final ReadingService readingService;

    public ReadingController(ReadingService readingService) {
        this.readingService = readingService;
    }

    @PostMapping
    public Result<ReadingDetail> create(@Valid @RequestBody CreateReadingRequest request) {
        return Result.ok(readingService.create(CurrentUser.userId(), request));
    }

    @GetMapping
    public Result<PageResult<ReadingSummary>> list(
            @RequestParam(defaultValue = "1") @Min(1) long page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) long size) {
        return Result.ok(readingService.list(CurrentUser.userId(), page, size));
    }

    @GetMapping("/{id}")
    public Result<ReadingDetail> detail(@PathVariable Long id) {
        return Result.ok(readingService.detail(CurrentUser.userId(), id));
    }
}
