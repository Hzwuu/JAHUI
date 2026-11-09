# database/ — 数据库脚本

本目录存放 MoonTarot 的 MySQL 8 建库、建表与基础数据初始化脚本。

## 当前状态(第 2 阶段)

✅ 表结构(schema.sql,9 张表)
✅ 基础数据(seed.sql:78 张塔罗牌 + 156 条牌义 + 4 个牌阵 + 19 个位置定义)

## 文件清单

| 文件 | 说明 |
|------|------|
| `init.sql` | 建库(utf8mb4) |
| `schema.sql` | 建表(9 张,含外键/索引/唯一约束/CHECK) |
| `seed.sql` | 基础数据初始化(**幂等**,可重复执行) |

## 执行方式(本机需 MySQL 8)

```bash
mysql -u root -p < init.sql
mysql -u root -p < schema.sql
mysql -u root -p < seed.sql
```

执行顺序不可颠倒:init → schema → seed。

## 后端连接配置

连接信息全部经环境变量注入,见 `backend/src/main/resources/application.yml`:
- `DB_HOST` / `DB_PORT`(默认 localhost:3306)
- `DB_NAME`(默认 moontarot)
- `DB_USERNAME`(默认 root)
- `DB_PASSWORD`(环境变量,不写入任何文件)

## 设计说明

- 表结构设计、ER 关系与关键决策见 [docs/database-design.md](../docs/database-design.md)。
- `seed.sql` 采用 `INSERT ... ON DUPLICATE KEY UPDATE` 幂等写入,重复执行不会产生重复数据,也不会影响会话/抽牌/解读等业务数据。
