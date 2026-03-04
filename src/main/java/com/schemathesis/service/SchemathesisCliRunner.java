package com.schemathesis.service;

import com.schemathesis.config.SchemathesisProperties;
import com.schemathesis.model.domain.Run;
import com.schemathesis.model.domain.RunStatus;
import com.schemathesis.model.domain.RunStats;
import com.schemathesis.model.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 调用 Schemathesis CLI（st run）执行模糊测试，并管理 Run 状态与报告目录。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SchemathesisCliRunner {

    private final SchemathesisProperties properties;
    private final RunStore runStore;
    private final JUnitReportParser junitReportParser;

    /**
     * 异步启动一次执行。立即返回 runId，实际执行在后台进行。
     */
    @Async
    public void startRunAsync(String runId, String planId, String planName, TestPlanConfig config) {
        Path reportDir = Path.of(properties.getReportDir()).resolve(runId);
        try {
            Files.createDirectories(reportDir);
        } catch (IOException e) {
            log.warn("Create report dir failed: {}", e.getMessage());
        }
        runStore.updateRun(runId, run -> {
            run.setStatus(RunStatus.RUNNING);
            run.setReportDir(reportDir.toAbsolutePath().toString());
        });

        List<String> command = buildCommand(config, reportDir);
        log.info("Executing: {}", String.join(" ", command));

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);
        pb.directory(reportDir.toFile());
        StringBuilder output = new StringBuilder();
        try {
            Process process = pb.start();
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                    if (output.length() > 20_000) {
                        output.delete(0, 10_000);
                    }
                }
            }
            boolean timedOut = false;
            if (properties.getRunTimeoutSeconds() > 0) {
                timedOut = !process.waitFor(properties.getRunTimeoutSeconds(), TimeUnit.SECONDS);
                if (timedOut) {
                    process.destroyForcibly();
                }
            } else {
                process.waitFor();
            }

            Instant finishedAt = Instant.now();
            RunStatus status;
            RunStats stats = new RunStats(0, 0, 0, 0, 0);

            if (timedOut) {
                status = RunStatus.CANCELLED;
                log.warn("[Schemathesis] runId={} 执行超时被取消", runId);
            } else {
                int exitCode = process.exitValue();
                if (exitCode == 0 || exitCode == 1) {
                    // 模糊测试执行完成即视为成功；exitCode 1 表示有用例未通过，统计由 JUnit 报告体现
                    status = RunStatus.PASSED;
                    log.info("[Schemathesis] runId={} 执行完成 exitCode={}（成功）", runId, exitCode);
                } else {
                    status = RunStatus.ERROR;
                    log.error("[Schemathesis] runId={} 执行异常 exitCode={}（非 0/1 表示 Schemathesis 或环境错误），输出尾部:\n{}", runId, exitCode, tailOutput(output, 2000));
                }
                // 进程结束后稍等，确保报告文件已落盘（uvx 等可能在退出时写入）
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                // 解析 JUnit 报告路径，先去重再解析统计
                Path junitPath = JUnitReportParser.resolveJunitReportPath(reportDir);
                if (junitPath != null) {
                    junitReportParser.deduplicateReport(junitPath);
                    try {
                        RunStats parsed = junitReportParser.parseStats(junitPath);
                        if (parsed != null) stats = parsed;
                    } catch (Exception e) {
                        log.debug("Parse JUnit stats failed: {}", e.getMessage());
                    }
                }
            }

            final RunStatus finalStatus = status;
            final RunStats finalStats = stats;
            final String logTailStr = output.length() > 2000
                    ? output.substring(output.length() - 2000) : output.toString();
            runStore.updateRun(runId, run -> {
                run.setStatus(finalStatus);
                run.setFinishedAt(finishedAt);
                run.setDurationSeconds(run.getStartedAt() != null
                    ? (double) (finishedAt.getEpochSecond() - run.getStartedAt().getEpochSecond())
                    : null);
                run.setStats(finalStats);
                run.setLogTail(logTailStr);
            });
        } catch (Exception e) {
            log.error("[Schemathesis] runId={} 执行过程异常（如 st 未安装、进程启动失败等）: {}", runId, e.getMessage(), e);
            String tail = output.length() > 0 ? tailOutput(output, 1500) : "";
            String logTail = tail + (tail.isEmpty() ? "" : "\n") + "Exception: " + e.getMessage();
            runStore.updateRun(runId, run -> {
                run.setStatus(RunStatus.ERROR);
                run.setFinishedAt(Instant.now());
                run.setLogTail(logTail);
            });
        }
    }

    private static String tailOutput(StringBuilder sb, int maxChars) {
        if (sb == null || sb.length() == 0) return "(无输出)";
        String s = sb.length() > maxChars ? sb.substring(sb.length() - maxChars) : sb.toString();
        return s.isEmpty() ? "(空)" : s;
    }

    /**
     * 构建命令行参数，顺序为：uvx schemathesis run &lt;SCHEMA&gt; --header '...' --checks all --report junit ...
     */
    public List<String> buildCommand(TestPlanConfig config, Path reportDir) {
        List<String> args = new ArrayList<>();
        String cli = properties.getCliCommand();
        if (cli.contains(" ")) {
            args.addAll(Arrays.asList(cli.split(" ")));
        } else {
            args.add(cli);
        }
        args.add("run");

        String schema = resolveSchema(config);
        if (schema == null || schema.isBlank()) {
            throw new IllegalArgumentException("Schema URL or path is required");
        }

        // 1. schema 放在 run 之后、其余选项之前
        args.add(schema);

        // 2. --header 'Name: Value'（每个 header 两个参数）
        addHeaders(args, config.getNetwork());

        // 3. --checks
        if (config.getChecks() != null && !config.getChecks().isEmpty()) {
            args.add("--checks");
            args.add(String.join(",", config.getChecks()));
        } else {
            args.add("--checks");
            args.add("all");
        }

        // 4. --report junit，并指定输出路径（uvx schemathesis 支持时报告会写入 reportDir）
        args.add("--report");
        args.add("junit");
        if (cli.contains("uvx")) {
            args.add("--report-dir");
            args.add(reportDir.toAbsolutePath().toString());
            args.add("--report-junit-path");
            args.add(reportDir.resolve("junit.xml").toAbsolutePath().toString());
        }

        // 5. --base-url（若配置了）
        if (config.getBaseUrl() != null && !config.getBaseUrl().isBlank()) {
            args.add("--url");
            args.add(config.getBaseUrl());
        }

        // 6. 其余选项
        addOptional(args, "--workers", config.getWorkers(), Object::toString);
        addList(args, "--suppress-health-check", config.getSuppressHealthCheck(), ",");
        addList(args, "--exclude-checks", config.getExcludeChecks(), ",");
        addOptional(args, "--max-failures", config.getMaxFailures(), Object::toString);
        if (Boolean.TRUE.equals(config.getContinueOnFailure())) args.add("--continue-on-failure");
        addOptional(args, "--max-response-time", config.getMaxResponseTime(), Object::toString);
        addOptional(args, "--wait-for-schema", config.getWaitForSchema(), Object::toString);

        addFilters(args, config.getFilters());
        addNetworkOther(args, config.getNetwork());
        addGeneration(args, config.getGeneration());

        return args;
    }

    /** 仅添加 --header 'Name: Value' 参数（供 uvx schemathesis 等） */
    private void addHeaders(List<String> args, NetworkConfig n) {
        if (n == null || n.getHeaders() == null) return;
        for (NetworkConfig.HeaderEntry e : n.getHeaders()) {
            if (e.getName() != null && !e.getName().isBlank()) {
                String value = e.getValue() != null ? e.getValue() : "";
                args.add("--header");
                args.add(e.getName().trim() + ": " + value);
            }
        }
    }

    private String resolveSchema(TestPlanConfig config) {
        if (config == null || config.getSchema() == null) return null;
        SchemaSource s = config.getSchema();
        if ("url".equals(s.getType())) return s.getUrl();
        if ("file".equals(s.getType()) && s.getFileId() != null) {
            // 可选：从上传目录根据 fileId 解析路径
            return Path.of(properties.getReportDir()).getParent().resolve("uploads").resolve(s.getFileId()).toString();
        }
        return null;
    }

    private static void addOptional(List<String> args, String flag, Object value,
                                    java.util.function.Function<Object, String> fn) {
        if (value == null) return;
        args.add(flag);
        args.add(fn.apply(value));
    }

    private static void addList(List<String> args, String flag, List<String> list, String delimiter) {
        if (list == null || list.isEmpty()) return;
        args.add(flag);
        args.add(String.join(delimiter, list));
    }

    private static void addWarnings(List<String> args, Object warnings) {
        if (warnings == null) return;
        args.add("--warnings");
        if (warnings instanceof String s && "off".equals(s)) {
            args.add("off");
        } else if (warnings instanceof List<?> list) {
            args.add(String.join(",", list.stream().map(Object::toString).toList()));
        } else {
            args.add(warnings.toString());
        }
    }

    private void addFilters(List<String> args, FilterConfig f) {
        if (f == null) return;
        addList(args, "--include-path", f.getIncludePath(), ",");
        addList(args, "--include-method", f.getIncludeMethod(), ",");
        addList(args, "--include-tag", f.getIncludeTag(), ",");
        addList(args, "--include-operation-id", f.getIncludeOperationId(), ",");
        addList(args, "--exclude-path", f.getExcludePath(), ",");
        addList(args, "--exclude-method", f.getExcludeMethod(), ",");
        addList(args, "--exclude-tag", f.getExcludeTag(), ",");
        addList(args, "--exclude-operation-id", f.getExcludeOperationId(), ",");
        addOptional(args, "--include-path-regex", f.getIncludePathRegex(), Object::toString);
        addOptional(args, "--exclude-path-regex", f.getExcludePathRegex(), Object::toString);
        addOptional(args, "--include-by", f.getIncludeBy(), Object::toString);
        addOptional(args, "--exclude-by", f.getExcludeBy(), Object::toString);
        if (Boolean.TRUE.equals(f.getExcludeDeprecated())) args.add("--exclude-deprecated");
    }

    /** 添加 network 中除 headers 外的选项（headers 已在 addHeaders 中按 --header 添加） */
    private void addNetworkOther(List<String> args, NetworkConfig n) {
        if (n == null) return;
        addOptional(args, "--auth", n.getAuth(), Object::toString);
        addOptional(args, "--proxy", n.getProxy(), Object::toString);
        addOptional(args, "--tls-verify", n.getTlsVerify(), Object::toString);
        addOptional(args, "--rate-limit", n.getRateLimit(), Object::toString);
        addOptional(args, "--max-redirects", n.getMaxRedirects(), Object::toString);
        addOptional(args, "--request-timeout", n.getRequestTimeout(), Object::toString);
        addOptional(args, "--request-cert", n.getRequestCert(), Object::toString);
        addOptional(args, "--request-cert-key", n.getRequestCertKey(), Object::toString);
    }

    private void addGeneration(List<String> args, GenerationConfig g) {
        if (g == null) return;
        // addOptional(args, "--mode", g.getMode(), Object::toString);
        // addOptional(args, "--max-examples", g.getMaxExamples(), Object::toString);
        addOptional(args, "--seed", g.getSeed(), Object::toString);
        if (Boolean.TRUE.equals(g.getNoShrink())) args.add("--no-shrink");
        if (Boolean.TRUE.equals(g.getGenerationDeterministic())) args.add("--generation-deterministic");
        addOptional(args, "--generation-allow-x00", g.getGenerationAllowX00(), Object::toString);
        addOptional(args, "--generation-codec", g.getGenerationCodec(), Object::toString);
        addOptional(args, "--generation-with-security-parameters", g.getGenerationWithSecurityParameters(), Object::toString);
        if (Boolean.TRUE.equals(g.getGenerationUniqueInputs())) args.add("--generation-unique-inputs");
        addOptional(args, "--generation-database", g.getGenerationDatabase(), Object::toString);
    }
}
