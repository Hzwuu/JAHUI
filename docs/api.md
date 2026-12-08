# JAHUI API 文档(第三阶段)

> 基础地址:`http://localhost:8080`(前端开发服务器 `/api` 代理已配置)
> 所有响应体统一为 `Result<T>` 结构;认证方式:`Authorization: Bearer <token>`。

## 统一响应结构

```json
{
  "code": 0,
  "message": "success",
  "data": { }
}
```

| code | 含义 | 说明 |
|------|------|------|
| 0    | 成功 | data 为业务数据 |
| 400  | 参数错误 | 请求体/查询参数校验失败,message 含具体字段 |
| 401  | 未认证 | 未登录、令牌缺失/无效/过期 |
| 403  | 无权限 | 账号被禁用、无权访问 |
| 404  | 资源不存在 | 含"非所属用户访问他人资源"场景(统一 404 防探测) |
| 409  | 状态冲突 | 用户名/邮箱已注册等 |
| 500  | 服务端异常 | 未知错误,message 不泄露内部细节 |

分页响应(`data` 为分页对象时):

```json
{
  "total": 78,
  "page": 1,
  "size": 20,
  "records": [ ]
}
```

## 一、认证 `/api/auth`

### POST /api/auth/register — 注册(公开)

请求体:

```json
{
  "username": "alice_01",
  "password": "password123",
  "email": "alice@example.com",
  "nickname": "小艾"
}
```

| 字段 | 约束 |
|------|------|
| username | 必填,3-32 位字母/数字/下划线 `^[a-zA-Z0-9_]+$` |
| password | 必填,8-64 位 |
| email | 可选,合法邮箱格式 |
| nickname | 可选,最长 32 字符,默认取用户名 |

响应 `data`:`{ "token": "...", "expiresIn": 7200, "user": {...} }`。
用户与默认设置(user_settings)在同一事务中创建。用户名/邮箱重复返回 409。

### POST /api/auth/login — 登录(公开)

请求体:`{ "username": "alice_01", "password": "password123" }`

响应 `data`:同注册。账号不存在与密码错误统一返回 401「用户名或密码错误」(不泄露账号是否存在);账号禁用返回 403。

### GET /api/auth/me — 当前用户信息(需登录)

响应 `data`:`{ "id": 1, "username": "alice_01", "email": "...", "nickname": "...", "role": "USER", "createdAt": "..." }`

## 二、牌库 `/api/cards`(公开)

### GET /api/cards — 分页列表

| 查询参数 | 默认 | 说明 |
|----------|------|------|
| page | 1 | 页码(1 起) |
| size | 20 | 每页大小(1-100) |
| arcana | 无 | 可选:`MAJOR` / `MINOR`(大小写不敏感) |
| suit | 无 | 可选:`WANDS` / `CUPS` / `SWORDS` / `PENTACLES` |

排序:大阿尔卡那(0-21)→ 小阿尔卡那按 权杖→圣杯→宝剑→星币、牌序升序。

### GET /api/cards/{code} — 卡牌详情

`code` 形如 `major-00` / `wands-01`。响应含 `uprightMeaning` / `reversedMeaning` 正逆位牌义。不存在返回 404。

## 三、牌阵 `/api/spreads`(公开)

### GET /api/spreads — 启用牌阵列表

响应 `data`:`[ { "code": "single", "nameZh": "单张牌阵", "nameEn": "...", "description": "...", "cardCount": 1 } ]`(仅 `is_active=1`)

### GET /api/spreads/{code} — 牌阵详情

`positions` 按 `positionOrder` 升序:`{ "positionOrder": 1, "positionName": "过去", "positionMeaning": "..." }`。不存在返回 404。

## 四、抽牌与历史 `/api/readings`(需登录)

### POST /api/readings — 按牌阵抽牌并保存

请求可以附带 `allowReversed: false`，本次抽出的所有牌都为正位。传 `true` 或省略时，各牌的正逆位独立随机。已保存的记录始终以原方向回显。

请求体:

```json
{
  "spreadCode": "three",
  "question": "我的事业如何?"
}
```

- `spreadCode` 必填(需为启用牌阵);`question` 可选,最长 200 字符。
- 从全部 78 张中无重复抽取(SecureRandom + Fisher-Yates),每张牌独立随机正逆位。
- 会话(COMPLETED)与抽牌记录在同一事务中落库。
- 响应 `data`:完整牌面(位置名称、卡牌信息、正逆位、该方位基础牌义),可直接还原。

### POST /api/readings/manual — 开始手动抽牌

请求字段与 `POST /api/readings` 相同。支持单张和三张牌阵。服务器保存预先洗好的牌序，返回 `draftId`、`deckSize`（78）和按顺序排列的 `positions`。完成前不会出现在历史中，牌组 30 分钟后过期。

### POST /api/readings/manual/{draftId}/finish — 保存手动选牌

提交按点选顺序排列的 `slots`。每项是从 0 到 77 的牌背位置。数量必须与牌阵一致，位置不能重复。例如三张牌使用 `{"slots":[71,3,30]}`。

成功后返回与 `POST /api/readings` 相同的完整牌面。会话、抽牌和该草稿的完成状态在同一事务里保存。原样重试返回同一份记录。更换已完成的选择返回业务码 409，过期牌组返回 410，草稿不存在或属于其他账号时返回 404。

### GET /api/readings — 历史分页

查询参数 `page`(默认 1)、`size`(默认 10,上限 100)。仅返回当前登录用户自己的记录,按创建时间倒序。

### GET /api/readings/{id} — 历史详情

仅限记录所属用户;不存在或不属于当前用户统一返回 404。

## 环境变量

| 变量 | 必填 | 默认 | 说明 |
|------|------|------|------|
| `JWT_SECRET` | 生产必填 | 开发:随机临时密钥 | JWT HS256 密钥(任意长度,内部 SHA-256 归一化);开发缺省时安全随机生成,**重启后所有令牌失效**;生产(prod profile)缺失则启动失败 |
| `DB_HOST` | 否 | localhost | MySQL 主机 |
| `DB_PORT` | 否 | 3306 | MySQL 端口 |
| `DB_NAME` | 否 | moontarot | 数据库名 |
| `DB_USER` | 否 | root | 数据库用户 |
| `DB_PASSWORD` | 否 | (空) | 数据库密码 |

## 认证说明

- 令牌有效期 7200 秒(2 小时);**本阶段不实现 Refresh Token**,续期与令牌撤销方案见 `docs/risks.md`。
- JWT 中仅存放 userId/username 等标识;**用户身份必须经后端数据库校验后**才注入认证上下文(过滤器会验证用户存在且启用)。
- 数据归属一律来自后端认证上下文,前端传入的任何 userId 均不参与归属判定。
- 本阶段**未开放游客模式**(数据库保留 client_token 字段,未启用 `X-Client-Token` 认证)。
