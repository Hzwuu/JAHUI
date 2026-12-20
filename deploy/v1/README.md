# JAHUI V1 生产部署

`compose.yml` 保留上线时的资源限制、健康检查与持久化卷。基础配置仅在宿主机回环地址开放前端，默认关闭 AI。公网覆盖使用 `JAHUI_DOMAIN`，由 Caddy 提供 HTTPS 与同源 API。MySQL 和后端没有宿主机端口。`compose.public.yml` 使用 Compose 2.24.4 或更新版本支持的 `!override`。

## 使用封存镜像

平台为 `linux/amd64`。独立镜像备份包含以下标签及 Docker 镜像 ID。

| 标签 | 镜像 ID（SHA256） |
| --- | --- |
| `jahui-rehearsal-backend:20261219` | `96fb9d9418054d77a5e14010ab40655298a10ecfbd74bdbebf799a810a2d15d6` |
| `jahui-rehearsal-frontend:20261219` | `d20e757074552db4e6dbb044dbe6482714067ee853acf65cd35cb9aa36a7a9fb` |
| `mysql:8.4.9` | `c6967b1a5cd460a674aa3e5020e30942adc2cbc4dcb89bcf605a6b9e7db0a981` |

按随包清单校验 `jahui-v1.0.0-linux-amd64-images.tar.gz` 后使用 `docker load -i` 加载镜像，再通过 `docker image inspect` 核对上述 ID。项目根目录的 `.dockerignore` 和 `deploy/Dockerfile.*` 用于另行构建源码。正式运行使用封存镜像。

在此目录的受限服务器副本中准备 `0600` 的 `.env`。数据库密码和独立 JWT 密钥由运维人员安全录入。正式域名填写在 `JAHUI_DOMAIN`，关闭注册时保持 `APP_REGISTRATION_INVITE_CODE` 为空。先只使用基础配置验证私有入口。仅对全新空库按顺序导入 `../../database/schema.sql` 与 `../../database/seed.sql`。已有库沿用原卷。只有私有联调时才临时设置注册邀请码并创建指定账号，完成后清空邀约值、重建后端并核对注册关闭。

```bash
docker compose --env-file .env -f compose.yml config --quiet
docker compose --env-file .env -f compose.yml up -d --no-build --pull never --wait
```

启用公网入口需要域名解析和入站 TCP 80、443。此覆盖将回环入口换为 Caddy 的 HTTPS 入口。保留 `mysql_data`、`caddy_data` 与 `caddy_config`。

```bash
docker compose --env-file .env -f compose.yml -f compose.public.yml up -d --no-build --pull never --wait
```

## 月下心语启停

`ai.override.yml` 使用 `deepseek-flash` 和 DeepSeek Responses API。启用模式下应用没有累计、每日或每账号次数上限，既有预算文件无需挂载或改动。客户端关闭连接重试和 POST 自动重发，对账器只结束超时任务。生成由已登录的会话所有者主动触发。

在服务器受限目录内保存密钥文件，宿主机文件权限为 `0400`，所有者 UID `10001`，组 GID `999`。`JAHUI_AI_KEY_FILE` 填写绝对路径。启动容器时只读绑定此文件，Java 进程从启动器获得密钥。避免在命令行、终端输出或 Compose 环境文件中填写密钥值。

启用之前，通过已有安全数据库认证只读确认以下查询返回 `0`。若有遗留任务，先处理其状态再启用。

```sql
SELECT COUNT(*) FROM tarot_interpretations
WHERE status = 'PENDING' OR execution_lease_until IS NOT NULL;
```

启用时加入 AI 覆盖，只重建后端。健康检查通过后，由用户决定何时生成首条正式解读。

```bash
docker compose --env-file .env -f compose.yml -f compose.public.yml -f ai.override.yml \
  up -d --no-build --pull never --no-deps --wait backend
```

关闭时移除 AI 覆盖，只重建后端。基础配置关闭 Worker 和 Reconciler，MySQL 与 Caddy 继续使用原有卷。

```bash
docker compose --env-file .env -f compose.yml -f compose.public.yml \
  up -d --no-build --pull never --no-deps --wait backend
```

## 仅验证模板

两条命令只渲染配置，使用占位值，可在没有 Docker 引擎的环境执行。

```bash
docker compose --env-file .env.example -f compose.yml -f compose.public.yml config --quiet
docker compose --env-file .env.example -f compose.yml -f compose.public.yml -f ai.override.yml config --quiet
```
