package com.moontarot.module.card.controller;

import com.moontarot.common.api.PageResult;
import com.moontarot.common.api.Result;
import com.moontarot.module.card.dto.CardDetail;
import com.moontarot.module.card.dto.CardSummary;
import com.moontarot.module.card.service.CardService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 牌库 API(公开访问)。
 *
 * <ul>
 *   <li>GET /api/cards?page=1&amp;size=20&amp;arcana=MAJOR&amp;suit=WANDS 分页列表</li>
 *   <li>GET /api/cards/{code} 卡牌详情(含正逆位牌义)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/cards")
@Validated
public class CardController {

    private final CardService cardService;

    public CardController(CardService cardService) {
        this.cardService = cardService;
    }

    @GetMapping
    public Result<PageResult<CardSummary>> list(
            @RequestParam(defaultValue = "1") @Min(1) long page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) long size,
            @RequestParam(required = false) String arcana,
            @RequestParam(required = false) String suit) {
        return Result.ok(cardService.list(arcana, suit, page, size));
    }

    @GetMapping("/{code}")
    public Result<CardDetail> detail(@PathVariable String code) {
        return Result.ok(cardService.detail(code));
    }
}
