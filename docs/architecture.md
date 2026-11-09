# MoonTarot 架构说明

> 版本:v1(第 1 阶段,2026-11-09)

## 1. 总体架构

前后端分离的**模块化单体(Modular Monolith)**架构。后端为单 Maven 模块应用,内部按业务域拆分包结构,模块间通过服务接口通信,保持边界清晰,为将来按需拆分微服务预留空间。

```
┌─────────────────────────────┐        ┌──────────────────────────────────────┐
│  前端 (Vue 3 SPA / 后续 PWA)  │  HTTP  │  后端 (Spring Boot 模块化单体)         │
│                             │ ─────► │                                      │
│  Vue Router  Pinia          │  JSON  │  Controller → Service → Mapper       │
│  Tailwind CSS  Axios        │ ◄───── │        │                             │
│  组件 / 组合式函数            │        │        ▼                             │
└─────────────────────────────┘        │  ┌──────────┐    ┌───────────────┐   │
                                       │  │  MySQL 8 │    │ DeepSeek API  │   │
                                       │  └──────────┘    └───────────────┘   │
                                       │  (牌库/牌阵/解读记录)  (AI 解读生成)     │
                                       └──────────────────────────────────────┘
```

### 关键决策

| 决策 | 理由 |
|------|------|
| 模块化单体 | 单人/小团队起步,部署运维成本低;包级模块化保留拆分能力 |
| AI 仅在后端调用 | 密钥不暴露给浏览器;便于统一限流、缓存、审计 |
| Maven Wrapper | 本机无全局 Maven,Wrapper 保证构建环境一致且无需全局安装 |
| Spring Boot 4.1.2 + MyBatis-Plus 3.5.18(boot4 启动器) | 当前稳定版本线,官方 Boot 4 支持 |

## 2. 后端结构(规划)

```
backend/
├── pom.xml                    # Maven 构建(含 mvnw Wrapper)
└── src/main/java/com/moontarot/
    ├── MoontarotApplication.java
    ├── common/                # 统一响应 Result<T>、错误码、全局异常、常量
    ├── config/                # MyBatis-Plus、CORS、Web 配置
    ├── module/
    │   ├── card/              # 塔罗牌域:78 张牌、牌义、牌面
    │   ├── spread/            # 牌阵域:牌阵定义(单张/三张/凯尔特十字…)
    │   ├── reading/           # 占卜域:占卜会话、抽牌、解读记录
    │   └── ai/                # AI 域:DeepSeek 客户端、提示词模板、解读缓存
    └── (后续按需扩展)
```

### 分层规范

- **Controller**:参数校验、DTO 组装,不含业务逻辑
- **Service**:业务编排、事务边界
- **Mapper**:MyBatis-Plus BaseMapper,数据访问
- **Entity/DTO/VO**:按层隔离,不直接暴露实体给前端

### AI 解读流程(规划,后续阶段实现)

1. 用户选择牌阵 + 提问 → 前端提交
2. 后端校验 → 落库占卜记录
3. 后端查询所抽塔罗牌牌义,组装提示词
4. 调用 DeepSeek API(密钥来自环境变量 `DEEPSEEK_API_KEY`;接口走 OpenAI 兼容协议)
5. 解读结果落库 + 返回前端(支持流式输出为可选优化项)
6. 相同"牌组 + 问题摘要"可命中缓存,降低调用成本

## 3. 前端结构(规划)

```
frontend/src/
├── api/          # Axios 封装与接口定义(按域拆分)
├── router/       # 路由与守卫
├── stores/       # Pinia:占卜会话、用户偏好等
├── views/        # 页面:首页、选牌、结果、历史
├── components/   # 通用组件:塔罗牌面、牌阵布局等
├── composables/  # 组合式函数
├── types/        # TypeScript 类型(与后端 DTO 对应)
└── assets/       # 样式、图片、牌面素材
```

### 设计要点

- 移动优先响应式;桌面端居中宽版式
- Tailwind CSS 统一设计令牌(月夜主题:深蓝紫 + 星光点缀)
- PWA 通过 `vite-plugin-pwa` 实现(第 6 阶段),前端资源全部本地化

## 4. 数据库规划(第 2 阶段细化)

| 表(拟定) | 说明 |
|----------|------|
| `tarot_card` | 78 张塔罗牌:名称、正逆位牌义、关键词、牌面图 |
| `spread` | 牌阵定义:张数、各位置含义 |
| `reading_record` | 占卜记录:问题、牌组、AI 解读、时间 |

## 5. 安全与合规

- 密钥仅存环境变量(`DEEPSEEK_API_KEY`、`DB_PASSWORD` 等),`.env`/`application*.yml` 敏感项一律占位
- 前端不持有任何密钥;AI 调用统一经后端
- 用户提问与解读按隐私数据处理,提供删除入口(后续阶段)
- 面向公众开放前需补充:请求限流、内容安全审核提示、服务条款

## 6. 环境约束(本机实测)

见 [environment-report.md](environment-report.md)。要点:JDK 26、Node 24、无全局 Maven(用 Wrapper)。
