# MoonTarot 数据库设计文档

> 版本:v1(第 2 阶段,2026-11-09)
> 目标数据库:MySQL 8(InnoDB,utf8mb4 / utf8mb4_unicode_ci)

## 1. 设计目标与原则

1. 主键统一 `BIGINT UNSIGNED AUTO_INCREMENT`;时间字段统一 `DATETIME` + `CURRENT_TIMESTAMP` 默认值。
2. 字符集统一 `utf8mb4`(牌义、解读均为中文文本,必须支持完整 Unicode)。
3. 用户数据严格隔离:历史记录按注册用户(`user_id`)或游客设备标识(`client_token`)归属。
4. 抽牌记录保存"实际抽到的牌 + 正逆位 + 位置顺序",历史可完整还原,不依赖解读文本。
5. 基础牌义与 AI 解读分表,绝不混存。
6. 单体架构,不引入 Redis、消息队列等额外组件;需要时(如解读缓存)再评估。

## 2. 表清单(9 张)

| 表 | 职责 | 关键约束 |
|----|------|----------|
| `users` | 注册用户 | username/email 唯一 |
| `tarot_cards` | 78 张牌基础信息 | code 唯一;(suit, number) 唯一 |
| `tarot_card_meanings` | 牌义(正/逆位) | (card_id, orientation) 唯一 |
| `tarot_spreads` | 牌阵定义 | code 唯一 |
| `tarot_spread_positions` | 牌阵位置定义 | (spread_id, position_order) 唯一 |
| `tarot_sessions` | 占卜会话 | 归属 CHECK 约束;user/client 索引 |
| `tarot_draws` | 抽牌记录 | (session_id, position_order) 唯一 |
| `tarot_interpretations` | AI 解读 | session_id 唯一(重生成覆盖) |
| `user_settings` | 注册用户设置 | user_id 唯一 |

## 3. ER 关系

```
users ──< tarot_sessions >── tarot_spreads ──< tarot_spread_positions
             │      │
             │      └──< tarot_draws >── tarot_cards ──< tarot_card_meanings
             │
             └──< tarot_interpretations

users ──< user_settings
```

## 4. 关键设计决策

### 4.1 游客与注册用户模型

- `users` 表**只存注册用户**;游客不创建用户行。
- `tarot_sessions` 通过双通道归属:
  - `user_id`:注册用户(外键 `ON DELETE SET NULL`,删号不级联删除会话数据,匿名留存)
  - `client_token`:游客匿名标识(前端生成 UUID 持久化于 localStorage)
- `CHECK (user_id IS NOT NULL OR client_token IS NOT NULL)` 保证每个会话必有归属。
- 游客升级注册后可选择将历史会话迁移绑定(后续阶段提供合并接口)。

### 4.2 牌基础信息与牌义分表

- `tarot_cards`(78 行)存稳定标识、名称、分类、牌序、关键词等元数据。
- `tarot_card_meanings`(156 行 = 78 × 正/逆)存牌义正文。
- 理由:元数据与长文本生命周期不同;牌义后续可按需扩展语言、流派维度,不污染基础表。

### 4.3 历史可还原

`tarot_draws` 完整记录每张实际抽到的牌(`card_id`)、正逆位(`orientation`)、位置顺序(`position_order`),配合 `tarot_sessions.spread_id` 与 `tarot_spread_positions`,任何历史会话都能精确重建当时的牌阵布局,解读文本丢失也不影响还原。

### 4.4 AI 解读独立

`tarot_interpretations` 与会话一对一(唯一键),重生成时 UPDATE 覆盖;与牌义表、抽牌表完全分离,符合"AI 内容不混入基础牌义"的要求。

### 4.5 外键删除策略

| 关系 | 策略 | 理由 |
|------|------|------|
| sessions → users | `SET NULL` | 用户注销不删除占卜数据 |
| draws/interpretations → sessions | `CASCADE` | 会话删除连带清理 |
| settings → users | `CASCADE` | 随用户清理 |
| sessions → spreads、draws → cards | `RESTRICT`(默认) | 基础数据受业务引用保护,防误删 |

### 4.6 幂等初始化

`seed.sql` 全部使用 `INSERT ... AS new ON DUPLICATE KEY UPDATE`(依赖唯一键),重复执行是更新而非报错,且**不触碰会话/抽牌/解读等业务数据**。

## 5. 索引设计

| 索引 | 类型 | 支撑场景 |
|------|------|----------|
| uk_cards_code | 唯一 | 按稳定标识取牌(seed 引用、API 查询) |
| uk_cards_suit_number | 唯一 | 同花色牌序不重复 |
| idx_cards_arcana | 普通 | 按大类列牌 |
| uk_meanings_card_orientation | 唯一 | 一牌一方位仅一条牌义 |
| uk_spreads_code / uk_positions_spread_order | 唯一 | 牌阵与位置唯一性 |
| idx_sessions_user (user_id, created_at) | 联合 | 注册用户历史列表 |
| idx_sessions_client (client_token, created_at) | 联合 | 游客历史列表 |
| uk_draws_session_position | 唯一 | 同一位置只能抽一张牌 |
| idx_draws_card | 普通 | 牌的使用统计 |

## 6. 与后端映射的对应

实体包结构与表一一对应,见 `backend/src/main/java/com/moontarot/module/{user,card,spread,reading}/entity/`。枚举(`Arcana`、`Suit`、`Orientation`、`SessionStatus`、`InterpretationStatus`)经 MyBatis-Plus `@EnumValue` 与 `VARCHAR` 列互转。

## 7. 后续阶段衔接

- 第 3 阶段:塔罗牌/牌阵查询 API、占卜会话创建与抽牌落库。
- 牌面图片素材接入后填充 `tarot_cards.image_path`。
- AI 解读接入后写入 `tarot_interpretations`(provider=deepseek)。
