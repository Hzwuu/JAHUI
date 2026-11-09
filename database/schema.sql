-- =====================================================================
-- MoonTarot 数据库结构(第 2 阶段)
-- 目标:MySQL 8,字符集 utf8mb4,引擎 InnoDB
-- 执行顺序:init.sql(建库) → schema.sql(建表) → seed.sql(基础数据)
-- 说明:所有时间字段统一 DATETIME + CURRENT_TIMESTAMP 默认值
-- =====================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- 1. users 注册用户
-- 游客不创建用户行:游客身份由 tarot_sessions.client_token 承载(见设计文档)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    username      VARCHAR(64)     NOT NULL                COMMENT '用户名',
    email         VARCHAR(128)    NULL                    COMMENT '邮箱(可空)',
    password_hash VARCHAR(255)    NULL                    COMMENT '密码哈希(BCrypt;预留第三方登录场景可为空)',
    nickname      VARCHAR(64)     NULL                    COMMENT '昵称',
    role          VARCHAR(16)     NOT NULL DEFAULT 'USER' COMMENT '角色:USER/ADMIN',
    status        TINYINT         NOT NULL DEFAULT 1      COMMENT '状态:1 正常,0 禁用',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_username (username),
    UNIQUE KEY uk_users_email (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '注册用户';

-- ---------------------------------------------------------------------
-- 2. tarot_cards 塔罗牌基础信息(78 张;不含牌义,牌义见 tarot_card_meanings)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_cards (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    code       VARCHAR(16)     NOT NULL                COMMENT '稳定唯一标识:major-00..major-21 / wands-01..wands-14 / cups-* / swords-* / pentacles-*',
    name_zh    VARCHAR(64)     NOT NULL                COMMENT '中文名称',
    name_en    VARCHAR(64)     NOT NULL                COMMENT '英文名称',
    arcana     VARCHAR(8)      NOT NULL                COMMENT '大类:MAJOR 大阿尔卡那 / MINOR 小阿尔卡那',
    suit       VARCHAR(16)     NULL                    COMMENT '花色:WANDS/CUPS/SWORDS/PENTACLES(大牌为 NULL)',
    number     TINYINT         NOT NULL                COMMENT '牌序:大牌 0-21;小牌 1-10,11 侍从 12 骑士 13 王后 14 国王',
    card_rank  VARCHAR(16)     NULL                    COMMENT '牌阶:ACE..TEN/PAGE/KNIGHT/QUEEN/KING(大牌为 NULL)',
    keywords   VARCHAR(255)    NULL                    COMMENT '关键词,逗号分隔',
    image_path VARCHAR(255)    NULL                    COMMENT '牌面图片路径(后续阶段接入)',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_cards_code (code),
    UNIQUE KEY uk_cards_suit_number (suit, number),
    KEY idx_cards_arcana (arcana)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '塔罗牌基础信息';

-- ---------------------------------------------------------------------
-- 3. tarot_card_meanings 牌义(每张牌正位/逆位各一条,与基础信息分表)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_card_meanings (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    card_id     BIGINT UNSIGNED NOT NULL                COMMENT '塔罗牌 ID → tarot_cards.id',
    orientation VARCHAR(8)      NOT NULL                COMMENT '方位:UPRIGHT 正位 / REVERSED 逆位',
    meaning     TEXT            NOT NULL                COMMENT '牌义正文(通用韦特体系,原创表述)',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_meanings_card_orientation (card_id, orientation),
    CONSTRAINT fk_meanings_card FOREIGN KEY (card_id) REFERENCES tarot_cards (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '塔罗牌牌义(正位/逆位)';

-- ---------------------------------------------------------------------
-- 4. tarot_spreads 牌阵定义
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_spreads (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    code        VARCHAR(32)     NOT NULL                COMMENT '牌阵唯一标识:single/three/five/celtic-cross',
    name_zh     VARCHAR(64)     NOT NULL                COMMENT '中文名称',
    name_en     VARCHAR(64)     NULL                    COMMENT '英文名称',
    description VARCHAR(500)    NULL                    COMMENT '牌阵说明',
    card_count  TINYINT UNSIGNED NOT NULL               COMMENT '所需抽牌数量',
    is_active   TINYINT         NOT NULL DEFAULT 1      COMMENT '是否启用:1 启用,0 停用',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_spreads_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '牌阵定义';

-- ---------------------------------------------------------------------
-- 5. tarot_spread_positions 牌阵位置定义
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_spread_positions (
    id               BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
    spread_id        BIGINT UNSIGNED  NOT NULL                 COMMENT '牌阵 ID → tarot_spreads.id',
    position_order   TINYINT UNSIGNED NOT NULL                 COMMENT '位置顺序,从 1 开始',
    position_name    VARCHAR(64)      NOT NULL                 COMMENT '位置名称(如:过去/现在/未来)',
    position_meaning TEXT             NOT NULL                 COMMENT '位置解释',
    created_at       DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_positions_spread_order (spread_id, position_order),
    CONSTRAINT fk_positions_spread FOREIGN KEY (spread_id) REFERENCES tarot_spreads (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '牌阵位置定义';

-- ---------------------------------------------------------------------
-- 6. tarot_sessions 占卜会话(注册用户与游客的归属模型,见设计文档)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_sessions (
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id      BIGINT UNSIGNED NULL                    COMMENT '注册用户 ID → users.id;游客为 NULL',
    client_token VARCHAR(64)     NULL                    COMMENT '游客匿名标识(前端生成 UUID 存于本地);注册用户为 NULL',
    spread_id    BIGINT UNSIGNED NOT NULL                COMMENT '所用牌阵 → tarot_spreads.id',
    question     TEXT            NULL                    COMMENT '占卜提问(允许为空)',
    status       VARCHAR(16)     NOT NULL DEFAULT 'COMPLETED' COMMENT '状态:DRAFT 草稿 / COMPLETED 已完成',
    created_at   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_sessions_user (user_id, created_at),
    KEY idx_sessions_client (client_token, created_at),
    CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_sessions_spread FOREIGN KEY (spread_id) REFERENCES tarot_spreads (id),
    CONSTRAINT chk_sessions_owner CHECK (user_id IS NOT NULL OR client_token IS NOT NULL)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '占卜会话';

-- ---------------------------------------------------------------------
-- 7. tarot_draws 抽牌记录(保存实际抽到的牌、正逆位与顺序,可完整还原历史)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_draws (
    id             BIGINT UNSIGNED  NOT NULL AUTO_INCREMENT COMMENT '主键',
    session_id     BIGINT UNSIGNED  NOT NULL                 COMMENT '会话 ID → tarot_sessions.id',
    card_id        BIGINT UNSIGNED  NOT NULL                 COMMENT '抽到的牌 → tarot_cards.id',
    position_order TINYINT UNSIGNED NOT NULL                 COMMENT '对应牌阵位置顺序(1 起)',
    orientation    VARCHAR(8)       NOT NULL                 COMMENT '实际抽牌方位:UPRIGHT 正位 / REVERSED 逆位',
    created_at     DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_draws_session_position (session_id, position_order),
    KEY idx_draws_card (card_id),
    CONSTRAINT fk_draws_session FOREIGN KEY (session_id) REFERENCES tarot_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_draws_card FOREIGN KEY (card_id) REFERENCES tarot_cards (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '抽牌记录';

-- ---------------------------------------------------------------------
-- 8. tarot_interpretations AI 解读(与牌义/抽牌分表,一个会话一份,重生成时覆盖)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS tarot_interpretations (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    session_id    BIGINT UNSIGNED NOT NULL                COMMENT '会话 ID → tarot_sessions.id',
    content       TEXT            NOT NULL                COMMENT 'AI 解读全文',
    provider      VARCHAR(32)     NOT NULL DEFAULT 'deepseek' COMMENT 'AI 服务商',
    model         VARCHAR(64)     NULL                    COMMENT '所用模型名',
    status        VARCHAR(16)     NOT NULL DEFAULT 'SUCCESS' COMMENT '状态:PENDING 生成中 / SUCCESS 成功 / FAILED 失败',
    error_message VARCHAR(500)    NULL                    COMMENT '失败原因',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_interp_session (session_id),
    CONSTRAINT fk_interp_session FOREIGN KEY (session_id) REFERENCES tarot_sessions (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 解读';

-- ---------------------------------------------------------------------
-- 9. user_settings 注册用户设置(每用户一行;游客偏好存浏览器 localStorage)
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_settings (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT UNSIGNED NOT NULL                COMMENT '用户 ID → users.id',
    theme      VARCHAR(16)     NOT NULL DEFAULT 'auto' COMMENT '主题:auto/light/dark',
    language   VARCHAR(8)      NOT NULL DEFAULT 'zh-CN' COMMENT '界面语言',
    created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_settings_user (user_id),
    CONSTRAINT fk_settings_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户设置';
