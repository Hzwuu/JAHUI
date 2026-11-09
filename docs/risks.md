# 风险与遗留事项(第三阶段)

> 如实记录:只有真实执行并通过的验证才标记为通过;未执行的项明确标记为未验证。

## 一、数据库:真实 MySQL 8 尚未实测 ⚠️

**状态:未验证。**

- 开发机未安装 MySQL/Docker,`3306` 端口无监听。按阶段约束未擅自安装,因此 **schema.sql / seed.sql 未在真实 MySQL 8 上执行过**。
- 单元测试全部基于 Mockito 模拟 Mapper,**没有以任何 H2 等替代数据库冒充 MySQL 验证**。
- schema/seed 已通过静态检查:9 张表、78 张牌 code 唯一、156 条牌义(每张正逆各 1)、4 牌阵 19 位置、幂等 seed 语法。
- **上线前必须**:在 MySQL 8 上执行 `database/schema.sql` + `database/seed.sql`,跑一遍注册→抽牌→历史流程。
- 潜在风险点(写入时已规避,但未经真实库确认):
  - `card_rank` 列名(`rank` 为 MySQL 8 保留字);
  - CHECK 约束(需 8.0.16+);
  - seed 幂等语法 `INSERT ... AS new ON DUPLICATE KEY UPDATE`(需 8.0.19+);
  - 枚举 `@EnumValue` 与列存储值的一致性。

## 二、JWT 密钥管理

- **开发环境**:未配置 `JWT_SECRET` 时使用安全随机临时密钥,启动时输出 WARN;**每次重启后所有已签发令牌失效**(用户需重新登录)。
- **生产环境(prod profile)**:缺失 `JWT_SECRET` 直接启动失败(已实现,有单测覆盖)。
- 密钥经 SHA-256 归一化为 32 字节 HS256 密钥,任意长度配置均可;建议生产使用至少 32 字节随机值。

## 三、令牌续期与撤销(后续阶段计划)

本阶段仅实现 2 小时 Access Token,**未实现**:

- **Refresh Token**:2 小时后用户必须重新登录。计划:第四/五阶段引入 refresh token(HTTP-only Cookie 或轮换短链),Access Token 缩短至 15-30 分钟。
- **令牌撤销**:注销/改密后旧令牌仍有效至过期。计划:引入 `token_version` 字段或服务端会话表;改密/注销时使旧令牌失效。
- **风险级别**:中等(对当前无支付、无敏感数据的业务可接受,但需在正式开放前补齐)。

## 四、游客模式(本阶段明确不开放)

- 数据库保留 `tarot_sessions.client_token`、`users` 表 CHECK 约束等游客相关字段,**未启用 `X-Client-Token` 游客认证**,未实现游客抽牌 API。
- 开放时计划:游客抽牌仅本机可查(前端 localStorage 存 client_token),注册后可凭 client_token 认领历史。届时再引入对应认证代码,不提前铺复杂逻辑。

## 五、依赖与技术选型注意点(实测确认)

- **Spring Boot 4.1.2 + Jackson 3**:`spring-boot-starter-webmvc` 不再传递 Jackson;JSON 处理需显式引入 `spring-boot-starter-json`,自动配置的 Bean 是 `tools.jackson.databind.json.JsonMapper`(Jackson 3 新包名),**不是** `com.fasterxml.jackson.databind.ObjectMapper`。后续写自定义 JSON 序列化时务必用 Jackson 3 的 API。
- **jjwt 0.13.0**:`compact()` 必须通过 ServiceLoader 找到 Serializer 实现;选用 `jjwt-gson`(避免 Jackson 2.x 与 Jackson 3 并存)。若未来需要 JSON 对象 claims,再评估替换。
- **JDK 26 + Mockito**:测试运行时有「Mockito self-attaching agent」警告(Mockito 5 在 JDK 21+ 动态加载 byte-buddy-agent)。当前仅警告、测试全部通过;未来 JDK 默认禁止动态加载 agent 时,需按 Mockito 文档在 surefire 显式配置 agent。建议后续在 surefire `argLine` 加 `-XX:+EnableDynamicAgentLoading` 消除噪音。

## 六、尚未实现 / 本阶段明确排除

- AI 解读(DeepSeek API):未调用、未开发,`tarot_interpretations` 表已就绪。
- 前端:本阶段未改动。
- 牌面图片:`image_path` 字段已就绪,图片资源与展示由前端阶段处理。
- 集成测试:无真实 MySQL,**未执行**;启动级 contextLoads 测试已移除(无数据库必然失败),由 Mockito 单元测试覆盖业务逻辑。

## 七、验证情况汇总

| 项 | 状态 |
|----|------|
| 后端编译(Java 26 / Boot 4.1.2) | ✅ `mvnw compile` 通过 |
| 单元测试 | ✅ 17/17 通过(JwtServiceTest 6 + ReadingServiceTest 4 + AuthServiceTest 7) |
| 真实 MySQL 集成测试 | ❌ 未执行(无 MySQL 环境) |
| 注册/登录真实可用 | ❌ 需 MySQL 后验证(Service 逻辑有单测覆盖) |
| 抽牌真实落库 | ❌ 需 MySQL 后验证(事务与无重复逻辑有单测覆盖) |
