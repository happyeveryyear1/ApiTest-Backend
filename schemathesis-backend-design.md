# Schemathesis Java 后端服务 — 设计说明

## 一、角色与职责

- **接收前端请求**：提供 REST API，与《Schemathesis 模糊测试前端可视化 — 详细模块设计》中的接口约定一致。
- **与 Schemathesis 交互**：将前端的“测试计划配置”转换为 Schemathesis CLI 参数，调用 `st run` 执行，并收集报告输出。
- **报告解析与存储**：解析 JUnit XML，生成 Run 统计与用例列表，供前端执行中心与报告仪表盘使用。

## 二、架构概览

```
前端 (SPA)
    │
    ▼ HTTP
┌─────────────────────────────────────────────────────────┐
│  Spring Boot 应用                                        │
│  ┌─────────────┐  ┌──────────────┐  ┌─────────────────┐ │
│  │ Controllers │  │   Services   │  │  RunStore        │ │
│  │ Plan/Run/   │──│ Schemathesis │  │  (plans, runs    │ │
│  │ Report/     │  │ CliRunner    │  │   in-memory)     │ │
│  │ Overview    │  │ JUnitParser  │  └─────────────────┘ │
│  └─────────────┘  │ ReportService│                       │
│                   └──────┬───────┘                       │
└──────────────────────────┼──────────────────────────────┘
                           │ ProcessBuilder
                           ▼
                   ┌───────────────┐
                   │  st run ...   │  (Schemathesis CLI)
                   │  → junit.xml  │
                   └───────────────┘
```

## 三、核心模块

### 3.1 计划管理（PlanController + RunStore）

- **CRUD**：计划以 `TestPlan` 形式保存在内存 Map 中，包含 `id`、`name`、`config`（与前端 `TestPlanConfig` 一致）。
- **配置结构**：与前端设计文档中的 `TestPlanConfig`、`FilterConfig`、`NetworkConfig`、`GenerationConfig`、`ReportConfig` 一一对应，便于前端直接提交 JSON。

### 3.2 执行管理（RunController + SchemathesisCliRunner）

- **创建执行**：`POST /api/runs` 支持两种 body：
  - `{ "planId": "xxx" }`：按已有计划执行；
  - `{ "config": { ... } }`：按临时配置执行。
- **异步执行**：创建 Run 后立即返回 `runId`，实际在后台线程中调用 `SchemathesisCliRunner.startRunAsync`，通过 `ProcessBuilder` 执行 `st run ...`。
- **命令行构建**：`SchemathesisCliRunner.buildCommand(config, reportDir)` 根据 `TestPlanConfig` 生成参数列表，包括：
  - Schema（URL 或文件路径）、`--url`、`--report junit`、`--report-dir`、`--report-junit-path`；
  - workers、phases、checks、filters、network、generation 等，与 Schemathesis 官方 CLI 对齐。
- **状态与统计**：执行结束后根据进程退出码设置 `Run.status`（PASSED/FAILED/ERROR/CANCELLED），并从本次 run 目录下的 `junit.xml` 解析 `RunStats` 写入 Run。

### 3.3 报告与用例（ReportController + ReportService + JUnitReportParser）

- **摘要**：`GET /api/runs/{runId}/summary` 返回与执行中心一致的 Run 信息（来自 RunStore）。
- **用例列表**：`GET /api/runs/{runId}/cases?status=failed` 从该 run 的 `junit.xml` 解析 `RunCaseResult` 列表，支持按 `status` 筛选。
- **JUnit 解析**：`JUnitReportParser` 解析 `testsuite`/`testcase`，提取 name、classname、time、failure/error 信息，映射为 `RunCaseResult`（method、path、status、duration、check、failureMessage 等）。method/path 从 testcase name 启发式解析（如 "GET /api/foo"）。
- **制品下载**：`GET /api/runs/{runId}/artifacts/junit` 返回 JUnit XML 文件流；可扩展 `har` 等。

### 3.4 总览（OverviewController）

- **计划列表**：`GET /api/overview/plans` 返回带“最近一次执行”信息的计划摘要，支持按 name、status 筛选。
- **汇总指标**：`GET /api/overview/metrics` 聚合所有 Run 的 tests、failures、errors、耗时，并按日汇总 trend。

## 四、与 Schemathesis 的对应关系

| 前端/后端配置 | Schemathesis CLI |
|---------------|------------------|
| schema.url / schema.fileId | SCHEMA 位置参数 |
| baseUrl | --url |
| workers | --workers |
| phases | --phases |
| checks / excludeChecks | --checks / --exclude-checks |
| maxFailures, continueOnFailure, maxResponseTime | --max-failures, --continue-on-failure, --max-response-time |
| filters (include/exclude path, method, tag, regex, excludeDeprecated) | --include-* / --exclude-* |
| network (headers, auth, proxy, timeout, …) | -H, --auth, --proxy, --request-timeout, … |
| generation (mode, maxExamples, seed, …) | --mode, --max-examples, --seed, … |
| 报告 | --report junit --report-dir --report-junit-path |

敏感信息（如 Basic Auth、API Key Header）建议仅在后端存储与注入，前端仅传占位或标识。

## 五、扩展建议

- **持久化**：将 `RunStore` 改为 JPA Repository，计划与 Run 元数据落库。
- **NDJSON 实时流**：执行时开启 `--report ndjson`，后端读取 NDJSON 行并过 SSE/WebSocket 推送给前端，实现实时日志与用例进度。
- **Schema 文件上传**：支持前端上传 OpenAPI 文件，后端落盘并返回 fileId，`resolveSchema` 时映射为本地路径。
- **取消执行**：为 Run 维护进程引用，提供 `DELETE /api/runs/{runId}` 或 `POST /api/runs/{runId}/cancel` 终止子进程。
