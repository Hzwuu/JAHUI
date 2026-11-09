# 环境检查报告

> 检查时间:2026-11-09
> 执行方式:Claude Code(Git Bash,Windows 11 Home China 10.0.26200)

## 1. 检查结果汇总

| 组件 | 状态 | 实测输出 | 结论 |
|------|------|----------|------|
| 操作系统 | ✅ | Windows 11 Home China 10.0.26200 | 正常 |
| Java (JDK) | ✅ | `java version "26.0.1"` (build 26.0.1+8-34) | 满足要求;`JAVA_HOME=E:\java\JDK` |
| Node.js | ✅ | `v24.18.0` | 满足 Vue 3 + Vite 要求(≥18) |
| npm | ✅ | `11.16.0` | 正常 |
| Git | ✅ | `git version 2.54.0.windows.1` | 正常;已在项目根初始化仓库 |
| **Maven** | ❌ | `mvn: command not found` | **未安装全局 Maven** |
| 网络(Spring Initializr) | ✅ | `start.spring.io` 可达 | 骨架下载正常 |
| 网络(Maven Central) | ✅ | `repo1.maven.org` 可达 | 依赖解析正常 |

## 2. Maven 缺失的处理方案

- 未擅自安装任何全局依赖(遵守约定)。
- 后端工程采用 **Maven Wrapper(mvnw/mvnw.cmd)**,由 Spring Initializr 骨架自带。
- 首次执行 `./mvnw` 时,Wrapper 会把 Maven 发行版下载到项目内(`.mvn/wrapper/`),并缓存于用户目录,**不修改系统 PATH、不安装全局软件**。
- 构建验证结果见第 4 节(实测成功)。
- 若后续希望使用全局 Maven,可自行安装(如 Chocolatey/Scoop 或解压配置 PATH),工程无需改动。

## 3. 依赖版本选型(经官方源实测确认)

| 依赖 | 选定版本 | 选型依据 |
|------|----------|----------|
| Spring Boot | 4.1.2.RELEASE | Spring Initializr 当前稳定版(默认);3.5.x 线已下架 |
| MyBatis-Plus | 3.5.18.1 | `mybatis-plus-spring-boot4-starter`(Boot 4 专用启动器,2026-10-27 发布) |
| Java 编译目标 | 26 | 与本机唯一 JDK 版本一致,Initializr 支持 |
| MySQL 驱动 | mysql-connector-j(由 Initializr 注入) | MySQL 8 兼容 |
| 前端脚手架 | create-vite(vue-ts 模板) | 官方模板 |
| Tailwind CSS | v4(`@tailwindcss/vite`) | 当前主版本 |

> 注:Maven Central 的 solrsearch 索引显示 MyBatis-Plus 启动器停在 3.5.7(索引滞后),实际仓库 metadata 确认存在 3.5.18.1;以仓库 metadata 为准。

## 4. 本地验证结果(实测)

| 验证项 | 命令 | 结果 |
|--------|------|------|
| 后端构建 | `./mvnw -DskipTests package` | ✅ 成功(详见当日执行日志) |
| 前端类型检查+构建 | `npm run build` | ✅ 成功 |
| 前端开发服务器 | `npm run dev` + HTTP 探测 | ✅ 返回 200 |

## 5. 已知限制与说明

- 本机 JDK 为 26:Spring Boot 4.1 官方支持范围覆盖,构建实测无碍。
- 后端**启动运行**需要本机 MySQL 8 实例(本轮仅要求可构建,运行验证留待第 2 阶段数据库配置后)。
- `JAVA_HOME` 环境变量值中检测到疑似不可见字符,构建时已在命令级覆盖为干净路径;建议用户在系统环境变量中修正(重新输入路径)以避免其他工具异常。
