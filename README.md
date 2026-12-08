# MoonTarot · 月影塔罗

面向公众开放的响应式塔罗牌占卜 Web 应用,后续支持 PWA 安装。用户在线选择塔罗牌阵并提问,后端调用 DeepSeek API 生成个性化塔罗解读。

> 当前状态:**第 1 阶段 — 项目初始化与架构骨架**(业务功能将在后续阶段开发)

## 技术栈

| 层 | 技术 |
|----|------|
| 前端 | Vue 3 + TypeScript + Vite + Pinia + Vue Router + Tailwind CSS + Axios |
| 后端 | Java + Spring Boot 4.1.2(模块化单体) |
| 数据库 | MySQL 8 |
| ORM | MyBatis-Plus 3.5.18(Spring Boot 4 专用启动器) |
| AI | DeepSeek API(仅后端调用,密钥通过环境变量注入) |
| 部署 | 后续阶段:Docker + Nginx(PWA 支持规划中) |

## 目录结构

```
MoonTarot/
├── frontend/   # Vue 3 前端
├── backend/    # Spring Boot 后端(模块化单体)
├── database/   # 数据库脚本(建库、初始化)
├── deploy/     # 部署配置(Docker、Nginx 等,后续阶段)
└── docs/       # 架构说明、环境报告、会议记录
```

## 快速开始

当前开发范围和本地验收步骤见 [自用首版开发与验收](docs/first-release.md)。

### 前端

```bash
cd frontend
npm install
npm run dev      # http://localhost:5173
```

### 后端

本机未安装全局 Maven,项目使用 **Maven Wrapper**(首次构建会自动在项目内下载 Maven 二进制,无需全局安装)。

```bash
cd backend
./mvnw -DskipTests package   # 构建(Git Bash 环境)
# 或 Windows CMD: mvnw.cmd -DskipTests package
```

> 启动应用需要本机 MySQL 8 实例(数据库初始化脚本见 `database/`),将在后续阶段配置。

## 文档索引

- [架构说明](docs/architecture.md)
- [环境检查报告](docs/environment-report.md)
- [数据库说明](database/README.md)
- [部署说明](deploy/README.md)

## 开发阶段规划

1. ✅ **项目初始化与架构骨架**(本轮):目录结构、前后端可构建工程、文档
2. 数据库设计:塔罗牌表、牌阵表、解读记录表
3. 后端业务:塔罗牌 API、占卜流程、DeepSeek 解读接入
4. 前端业务:首页、选牌交互、牌阵展示、解读结果页
5. 体验优化:动画、历史记录、响应式打磨
6. PWA:离线支持、可安装、推送
7. 部署:Docker 化、Nginx、生产配置

## 安全约定

- 所有密钥(DeepSeek API Key、数据库密码)一律通过**环境变量**注入,不写入代码、配置或仓库
- AI 调用仅发生在后端,前端不直接接触任何密钥
- 提交前检查 `.gitignore`,杜绝敏感文件入库
