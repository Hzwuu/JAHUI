# database/ — 数据库脚本

本目录存放 MySQL 8 的建库与初始化脚本。

## 当前状态

第 1 阶段(项目骨架):仅提供建库语句 `init.sql`,表结构设计属于第 2 阶段。

## 使用

```sql
-- 在 MySQL 8 中执行
SOURCE database/init.sql;
```

后端连接配置使用环境变量(见 `backend/src/main/resources/application.yml`):
- `DB_USERNAME`(默认 root)
- `DB_PASSWORD`
- `DB_HOST` / `DB_PORT`(默认 localhost:3306)
- 数据库名:`moontarot`

## 规划(第 2 阶段细化)

| 表(拟定) | 说明 |
|----------|------|
| `tarot_card` | 78 张塔罗牌:编号、名称、正逆位牌义、关键词、牌面图片 |
| `spread` | 牌阵定义:张数、各位置含义 |
| `reading_record` | 占卜记录:问题、所抽牌组、AI 解读、创建时间 |

约定:字符集 `utf8mb4`,InnoDB,时间字段 `datetime`,所有表含 `id` 主键与 `create_time`。
