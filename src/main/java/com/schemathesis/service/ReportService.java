package com.schemathesis.service;

import com.schemathesis.model.domain.Run;
import com.schemathesis.model.domain.RunCaseResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final RunStore runStore;
    private final JUnitReportParser junitReportParser;

    public Run getRunSummary(String runId) {
        return runStore.getRun(runId);
    }

    /**
     * 获取某次 run 的用例列表（从 JUnit 解析）。支持按 status 筛选。
     * 报告文件支持 junit.xml 或无扩展名的 junit（与 uvx schemathesis 输出一致）。
     */
    public List<RunCaseResult> getRunCases(String runId, String statusFilter) {
        Run run = runStore.getRun(runId);
        if (run == null || run.getReportDir() == null) return List.of();
        Path junitPath = JUnitReportParser.resolveJunitReportPath(Path.of(run.getReportDir()));
        if (junitPath == null) return List.of();
        List<RunCaseResult> list = junitReportParser.parseCases(junitPath);
        if (statusFilter != null && !statusFilter.isBlank()) {
            String s = statusFilter.toLowerCase();
            list = list.stream().filter(c -> s.equals(c.getStatus())).toList();
        }
        return list;
    }

    /**
     * 获取报告文件路径（供下载或读取）。artifact 如 "junit", "har" 等。
     */
    public Path getReportArtifactPath(String runId, String artifact) {
        Run run = runStore.getRun(runId);
        if (run == null || run.getReportDir() == null) return null;
        Path base = Path.of(run.getReportDir());
        return switch (artifact.toLowerCase()) {
            case "junit" -> {
                Path p = JUnitReportParser.resolveJunitReportPath(base);
                yield p;
            }
            case "har" -> findFileWithExtension(base, ".har", ".json");
            default -> null;
        };
    }

    private Path findFileWithExtension(Path dir, String... extensions) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                .filter(p -> {
                    String name = p.getFileName().toString().toLowerCase();
                    for (String ext : extensions) {
                        if (name.endsWith(ext)) return true;
                    }
                    return false;
                })
                .findFirst()
                .orElse(null);
        } catch (Exception e) {
            return null;
        }
    }
}
