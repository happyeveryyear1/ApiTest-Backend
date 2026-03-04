# Schemathesis 后端服务

Java 后端服务：接收前端请求，与 Schemathesis CLI 交互执行模糊测试，并解析报告供前端展示。

## 技术栈

- **Java 17** + **Spring Boot 3.2**
- **Maven**
- 调用 **Schemathesis CLI**（`st run`）执行测试
- 解析 **JUnit XML** 报告生成用例列表与统计

## 前置条件

1. 已安装 **Schemathesis**，且 `st` 命令在 PATH 中可用：
   ```bash
   pip install schemathesis
   st --version
   ```
2. 若使用自定义命令（如 `python -m schemathesis`），在 `application.yml` 中配置 `schemathesis.cli-command`。

## 构建与运行

```bash
cd schemathesis-backend
mvn clean package
java -jar target/schemathesis-backend-1.0.0-SNAPSHOT.jar
```

或使用 Spring Boot Maven 插件：

```bash
mvn spring-boot:run
```

服务默认端口 **8080**。前端可配置代理或直接请求 `http://localhost:8080/api`。

## API 概览

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/plans` | 计划列表 |
| GET | `/api/plans/{id}` | 计划配置（用于编辑） |
| POST | `/api/plans` | 创建计划 |
| PUT | `/api/plans/{id}` | 更新计划 |
| DELETE | `/api/plans/{id}` | 删除计划 |
| POST | `/api/runs` | 创建并启动一次执行（body: `{ "planId": "..." }` 或 `{ "config": { ... } }`） |
| GET | `/api/runs` | 执行列表（可选 query: planId, status, from, to） |
| GET | `/api/runs/{runId}` | 单次执行状态与摘要 |
| GET | `/api/runs/{runId}/summary` | 同 run 摘要（与报告模块一致） |
| GET | `/api/runs/{runId}/cases` | 用例列表（可选 query: status） |
| GET | `/api/runs/{runId}/artifacts/{artifact}` | 下载报告文件（artifact: junit, har） |
| GET | `/api/overview/plans` | 总览用计划列表（可选筛选） |
| GET | `/api/overview/metrics` | 总览汇总指标与趋势 |

## 配置说明

`src/main/resources/application.yml`：

- **schemathesis.cli-command**：CLI 可执行名，默认 `st`。
- **schemathesis.report-dir**：报告根目录，每次 run 在其下创建 `{runId}` 子目录。
- **schemathesis.run-timeout-seconds**：单次执行超时（秒），0 表示不限制。
- **schemathesis.check-cli-on-startup**：是否在启动时检查 CLI 是否可用。

## 数据与存储

- **计划**与**执行元数据**当前为**内存存储**（`RunStore`），重启后丢失。可后续接入 JPA + 数据库。
- **报告文件**（JUnit XML 等）写在 `report-dir/{runId}/` 下，按需保留或定期清理。

## 与 Schemathesis 的交互流程

1. 前端提交执行请求（计划 ID 或完整配置）。
2. 后端根据配置拼装 `st run [OPTIONS] SCHEMA` 命令行，并指定 `--report junit --report-dir ...`。
3. 使用 `ProcessBuilder` 启动子进程执行 Schemathesis，异步等待结束。
4. 执行结束后从 `{reportDir}/{runId}/junit.xml` 解析统计与用例列表，更新 Run 状态并供报告 API 使用。

## 项目结构

```
src/main/java/com/schemathesis/
├── SchemathesisBackendApplication.java
├── config/          # 配置与 CORS
├── controller/      # REST 控制器
├── model/
│   ├── api/         # 请求/响应 DTO
│   ├── domain/      # 领域实体
│   └── dto/         # 计划配置 DTO
└── service/         # 计划存储、CLI 执行、JUnit 解析、报告查询
```
