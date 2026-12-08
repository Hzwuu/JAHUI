# JAHUI 开发交接

更新日期为 2026-12-08。产品主线为 D 工作副本，分支 `codex/jahui-first-release`。D 保留手动选牌、幂等完成、个人历史、正逆位开关、翻牌和手机布局。

## 手动抽牌与 AI

在牌轮完成选牌、翻牌后，经「查看已保存记录」进入历史详情，点「生成 AI 解读」。任务以正式 `sessionId` 为输入。历史列表每页批量读取解读状态，详情可恢复已存结果，失败可在尝试上限内显式重试。

- GET 和 POST `/api/readings/{sessionId}/interpretation` 分别读取状态和创建任务。POST `/api/readings/{sessionId}/interpretation/retry` 重试失败任务。沿用 D 的响应封装，跨账号访问返回业务码 404。
- API 使用 `NONE → PENDING → RUNNING → SUCCESS/FAILED`。已有库中主表保持 PENDING/SUCCESS/FAILED，Worker 领取后由租约识别 RUNNING，attempts 单独记录 QUEUED、RUNNING 与终态。
- 用户行锁限制同一用户并发排队，唯一会话索引与条件领取保障幂等。Reconciler 将到期的排队或中断任务终止，用户可显式重试。
- 前端详情主动生成，等待期间有界轮询。接口基于已完成会话、牌位和实际方向构造快照。旧成功结果以已有 `content_json` 读取。

## 本地配置与验收

后台 Worker 和 Reconciler 默认关闭。隔离验收时为它们设置 `APP_AI_WORKER_ENABLED`、`APP_AI_RECONCILER_ENABLED`，并为 `DEEPSEEK_BASE_URL` 设置回环 Mock 地址。Mock 模型名称、应用登录材料和数据库连接参数由验收进程提供。密钥和令牌值由运行环境管理。

后端 Maven Wrapper 运行单测，前端在 `frontend` 执行 `npm run build`。MySQL 集成测试检查回环端口和 `jahui_ai_it` 库名，需要显式启用 `MOONTAROT_RUN_MYSQL_IT`。隔离脚本会新建临时数据目录并准备合成资料。

本次成果和测试证据见 [AI 解读整合实施报告](../../../outputs/JAHUI_AI解读整合实施报告_20261208.md)。真实库的已应用变更和独立备份见 [数据库说明](../database/README.md)。

## Phase 6.5：真实验收收尾与正常模式（2026-12-08）

sessionId=12、interpretationId=3 已为 SUCCESS，attempt_count=2，content_json 存在且 JSON_VALID=1。attempt 4 保留 INVALID_OUTPUT 失败；attempt 5 为 SUCCESS/COMPLETED，消耗输入 1507、输出 819、总计 2326 tokens。两次历史真实尝试共 5013 tokens。SUCCESS 持久化路径经过 Validator；本轮只查元数据，不重新读取正文或调用模型。用户确认手机端功能全部验证通过，记录 Phase 6 真实端到端验收通过。

服务管理脚本位于工作根 outputs/JAHUI_Phase6_服务管理_20261208.ps1，默认 `-Mode Normal`；专项验收必须显式 `-Mode Acceptance` 并指定正数 AcceptanceSession、CallLimit=1。正常模式 acceptance-session-id=-1，不绑定记录12；现有 JWT 归属检查、正式完成会话校验、成功结果不覆盖、主动点击生成/显式重试机制保留。Worker/Reconciler 开启，并发2、每任务最多3次尝试，失败后不自动重复调用 Provider。

正常模式进程最多5次调用，另有项目外持久预算文件 normal-call-budget.txt（服务状态 JSON 的 BudgetFile 路径）。在 Provider 调用前以文件锁和强制落盘预占额度，失败也计费额；跨进程重启继续累计，脚本不自动清零。文件不可用/损坏时阻止调用，额度耗尽也停止领取；如耗尽后仍主动生成任务，可能等待直至超时失败，后续应补充更清晰的预算耗尽提示。新预算窗口必须单独明确授权，不能通过自动重启补充额度。启动前只读检查 PENDING（也涵盖持有运行租约的主表任务），发现遗留任务即阻止启动，先审查后处理。

重启：在工作根执行 `powershell -NoProfile -ExecutionPolicy Bypass -File outputs/JAHUI_Phase6_服务管理_20261208.ps1 -Action Restart -Mode Normal`。只换后端用 RestartBackend；停止用 Stop；查看用 Status。脚本仅停止已登记且命令行归属匹配的应用进程，不停止 MySQL。重启后手机可能需要重新登录。手机地址 http://192.168.31.92:5173，需同一可信 Wi-Fi；电脑 IPv4 变化后应更新访问地址。

针对性测试覆盖 Worker、任务状态机/归属、持久预算重载/并发/损坏保护、ExecutionStore；本轮未重跑全套测试、未改数据库结构、未主动调用真实模型。最终运行与测试证据见工作根 outputs/JAHUI_Phase6.5_验收收尾与正常运行报告_20261208.md。

## Phase 6.6：预算交互与待提交基线（2026-12-08）

创建/重试任务前共享检查持久预算，额度用尽返回业务码429和「本轮 AI 解读额度已用完」，不会 INSERT 新 PENDING 或将失败任务更新为 PENDING。已有成功结果的 GET 与幂等 create 在预算检查之前返回，预算用尽不影响历史读取。检查不消耗额度，Worker 调用前的文件锁预占仍是最终裁决。

并发创建可能在检查通过后争用最后额度，Worker 继续领取并及时终止无法预占的已排队任务，主表及 attempts 保存 FAILED/BUDGET_EXHAUSTED，不调用 Provider，不等待队列超时。预算文件异常则明确失败且不调用 Provider。前端区分预算拒绝和 Worker 预算失败，显示额度用尽提示，停止等待文案并不自动重试。Phase6.5 中关于耗尽后排队超时的待办由本节替代。任务被领取但未真实调用时也可能消耗一次任务尝试数，保留审计而不手改计数。

正常模式仍为最多5次、并发2、每任务最多3次尝试；预算文件沿用且不重置。源码默认关闭 Worker，服务管理脚本 Normal 模式才显式开启；Acceptance 模式用于限定会话的一次专项验收。前后端测试只使用合成响应/替身与临时预算文件，不调用真实模型。

后端定点验证：PersistentCallBudgetTest、InterpretationWorkerTest、InterpretationTaskServiceTest。前端在 frontend 执行 `node --test tests/ai-budget.test.mjs` 和 `npm run build`，覆盖业务429、HTTP429、安全错误提示、无等待界面与成功历史渲染。

版本清单位于工作根 outputs/JAHUI_phase66_20261208：git-candidates.json/csv 精确记录当前改动路径和 SHA256，三份 *.paths.txt 分别建议后端完整链路、前端及素材、文档与验收脚本分组。存在未提交交叉依赖，后端组包含手动抽牌与AI，不按单个AI类拆成缺依赖提交。清单只是建议，未执行 git add/commit/push。本地源码配置仅允许环境占位符；备份、日志、构建、预算与凭据必须留在版本管理之外。
