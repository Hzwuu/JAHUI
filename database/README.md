# database/ — 数据库脚本

本目录存放 MoonTarot 的 MySQL 8 建库、建表与基础数据初始化脚本。

## 当前状态(第 2 阶段)

✅ 表结构(schema.sql,10 张表)
✅ 基础数据(seed.sql:78 张塔罗牌 + 156 条牌义 + 4 个牌阵 + 19 个位置定义)

## 文件清单

| 文件 | 说明 |
|------|------|
| `init.sql` | 建库(utf8mb4) |
| `schema.sql` | 建表(10 张,含外键/索引/唯一约束/CHECK) |
| `seed.sql` | 基础数据初始化(**幂等**,可重复执行) |

## 执行方式(本机需 MySQL 8)

```bash
mysql -u root -p < init.sql
mysql -u root -p --default-character-set=utf8mb4 moontarot < schema.sql
mysql -u root -p --default-character-set=utf8mb4 moontarot < seed.sql
```

执行顺序不可颠倒:init → schema → seed。

在 `database/` 目录用 CMD 或 Bash 执行。每次调用 mysql 都建立新连接，因此建表和种子导入需要显式选择数据库。上述文件用于初始化空开发库，已存在的表需要通过迁移单独处理。

存在历史记录的账号采用停用而不是直接删除。会话外键保留默认限制，与 MySQL 8 的归属检查约束兼容。

## 后端连接配置

### 既有开发库

阅读 [手动抽牌单表迁移](../../../outputs/JAHUI_tarot_manual_draws_增量迁移草案_20261208.sql) 和 [最终一致性核验](../../../outputs/JAHUI_手动抽牌迁移最终一致性核验报告_20261208.md)。2026-12-08 已在本机 `127.0.0.1:3306/moontarot` 应用该单表迁移。项目外完整备份已在独立实例恢复验证，迁移后原十张表的结构、行数和内容指纹一致。

需要接入另一个已有开发库时，先确认父键和目标表，再按审批后的独立增量脚本与备份流程操作。原实例的 AI 解读表已拥有 Phase 5.1/5.3 字段，已有记录继续保留。全量 `schema.sql` 用于新库初始化，包含手动草稿表及两张 AI 表。

连接信息经环境变量注入，配置入口见 `backend/src/main/resources/application.yml`。
- `DB_HOST` / `DB_PORT`(默认 localhost:3306)
- `DB_NAME`(默认 moontarot)
- `DB_USERNAME`(默认 root)
- `DB_PASSWORD`(环境变量,不写入任何文件)

## 设计说明

- 表结构设计、ER 关系与关键决策见 [docs/database-design.md](../docs/database-design.md)。
- `seed.sql` 采用 `INSERT ... ON DUPLICATE KEY UPDATE` 幂等写入,重复执行不会产生重复数据,也不会影响会话/抽牌/解读等业务数据。
