package com.schemathesis.service;

import com.schemathesis.model.domain.RunCaseResult;
import com.schemathesis.model.domain.RunCaseResult.CaseFailure;
import com.schemathesis.model.domain.RunStats;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 解析 Schemathesis 生成的 JUnit XML 报告，得到统计与用例列表。
 */
@Component
@Slf4j
public class JUnitReportParser {

    private static final DocumentBuilderFactory DBF = DocumentBuilderFactory.newDefaultInstance();
    /** Schemathesis failure/error message 中的 "Test Case ID: xxx" 模式（不要求前面有编号） */
    private static final Pattern TEST_CASE_ID_PATTERN = Pattern.compile(
        "Test\\s+Case\\s+ID:\\s*([a-zA-Z0-9]+)", Pattern.CASE_INSENSITIVE);

    /**
     * 解析报告目录中的 JUnit 报告文件路径。
     * 查找顺序：当前目录的 junit.xml / junit → 子目录 schemathesis-report（CLI 默认）→ 递归查找任意 junit / junit.xml。
     */
    public static Path resolveJunitReportPath(Path reportDir) {
        if (reportDir == null || !Files.isDirectory(reportDir)) return null;
        // 1. 当前目录
        Path withXml = reportDir.resolve("junit.xml");
        if (Files.exists(withXml)) return withXml;
        Path noExt = reportDir.resolve("junit");
        if (Files.exists(noExt)) return noExt;
        // 2. 子目录 schemathesis-report（uvx/schemathesis 默认输出目录）
        Path subWithXml = reportDir.resolve("schemathesis-report").resolve("junit.xml");
        if (Files.exists(subWithXml)) return subWithXml;
        Path subNoExt = reportDir.resolve("schemathesis-report").resolve("junit");
        if (Files.exists(subNoExt)) return subNoExt;
        // 3. 递归查找任意名为 junit 或 junit.xml 的文件
        Path found = findJunitFileRecursive(reportDir);
        if (found != null) return found;
        return null;
    }

    private static Path findJunitFileRecursive(Path dir) {
        try (Stream<Path> walk = Files.walk(dir, 4)) {
            return walk
                .filter(Files::isRegularFile)
                .filter(p -> {
                    String name = p.getFileName().toString();
                    return "junit".equals(name) || "junit.xml".equals(name);
                })
                .findFirst()
                .orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 对 JUnit XML 报告就地去重：同一 testcase 下多个 failure/error 中，
     * 后面的 failure 里与前面已出现的 Test Case ID 重复的块会被删掉；
     * 若一条 failure 去重后为空则整个节点删除。最后更新 failures/errors 计数。
     */
    public void deduplicateReport(Path junitPath) {
        try {
            Document doc = DBF.newDocumentBuilder().parse(junitPath.toFile());
            doc.getDocumentElement().normalize();
            boolean changed = false;

            NodeList testcases = doc.getElementsByTagName("testcase");
            for (int i = 0; i < testcases.getLength(); i++) {
                Element tc = (Element) testcases.item(i);
                List<Element> elements = collectChildElements(tc, "failure", "error");
                if (elements.size() < 2) continue;

                Set<String> seenIds = new LinkedHashSet<>();
                for (Element el : elements) {
                    String msg = el.getAttribute("message");
                    if (msg == null || msg.isBlank()) msg = el.getTextContent();
                    if (msg == null || msg.isBlank()) continue;

                    List<String> idsInBlock = extractAllTestCaseIds(msg);
                    List<String> duplicateIds = idsInBlock.stream().filter(seenIds::contains).toList();
                    seenIds.addAll(idsInBlock);

                    if (duplicateIds.isEmpty()) continue;

                    String cleaned = removeDuplicateBlocks(msg, duplicateIds);
                    if (cleaned.isBlank()) {
                        tc.removeChild(el);
                        changed = true;
                    } else if (!cleaned.equals(msg)) {
                        el.setAttribute("message", cleaned);
                        changed = true;
                    }
                }
            }

            if (changed) {
                recalculateCounts(doc);
                writeDocument(doc, junitPath);
                log.info("JUnit 报告已去重: {}", junitPath.getFileName());
            } else {
                log.debug("JUnit 报告无需去重: {}", junitPath.getFileName());
            }
        } catch (Exception e) {
            log.warn("JUnit 报告去重失败: {}", e.getMessage());
        }
    }

    private static final Pattern BLOCK_SPLIT_PATTERN = Pattern.compile(
        "(\\d+\\.\\s*Test\\s+Case\\s+ID:\\s*([a-zA-Z0-9]+))", Pattern.CASE_INSENSITIVE);

    private List<String> extractAllTestCaseIds(String text) {
        List<String> ids = new ArrayList<>();
        Matcher m = BLOCK_SPLIT_PATTERN.matcher(text);
        while (m.find()) {
            String id = m.group(2);
            if (id != null && !id.isBlank() && !ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    private String removeDuplicateBlocks(String text, List<String> duplicateIds) {
        Set<String> toRemove = new HashSet<>(duplicateIds);
        Matcher m = BLOCK_SPLIT_PATTERN.matcher(text);
        List<int[]> regionsToRemove = new ArrayList<>();
        while (m.find()) {
            String id = m.group(2);
            if (toRemove.contains(id)) {
                int start = m.start();
                Matcher next = BLOCK_SPLIT_PATTERN.matcher(text);
                int end = text.length();
                if (next.find(m.end())) end = next.start();
                regionsToRemove.add(new int[]{start, end});
            }
        }
        if (regionsToRemove.isEmpty()) return text;
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        for (int[] region : regionsToRemove) {
            sb.append(text, pos, region[0]);
            pos = region[1];
        }
        sb.append(text, pos, text.length());
        String result = renumberBlocks(sb.toString().strip());
        return result;
    }

    private String renumberBlocks(String text) {
        Matcher m = BLOCK_SPLIT_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        int num = 1;
        while (m.find()) {
            sb.append(text, pos, m.start());
            sb.append(num).append(". Test Case ID: ").append(m.group(2));
            pos = m.end();
            num++;
        }
        sb.append(text, pos, text.length());
        return sb.toString();
    }

    private List<Element> collectChildElements(Element parent, String... tagNames) {
        Set<String> tags = Set.of(tagNames);
        List<Element> result = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element el && tags.contains(el.getTagName())) {
                result.add(el);
            }
        }
        return result;
    }

    private void recalculateCounts(Document doc) {
        Element root = doc.getDocumentElement();
        int totalF = 0, totalE = 0;
        NodeList suites = doc.getElementsByTagName("testsuite");
        for (int i = 0; i < suites.getLength(); i++) {
            Element suite = (Element) suites.item(i);
            int fc = collectChildElementsDeep(suite, "failure");
            int ec = collectChildElementsDeep(suite, "error");
            suite.setAttribute("failures", String.valueOf(fc));
            suite.setAttribute("errors", String.valueOf(ec));
            totalF += fc;
            totalE += ec;
        }
        root.setAttribute("failures", String.valueOf(totalF));
        root.setAttribute("errors", String.valueOf(totalE));
    }

    private int collectChildElementsDeep(Element parent, String tagName) {
        return parent.getElementsByTagName(tagName).getLength();
    }

    private void writeDocument(Document doc, Path path) throws Exception {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.ENCODING, "utf-8");
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        try (OutputStream os = Files.newOutputStream(path)) {
            transformer.transform(new DOMSource(doc), new StreamResult(os));
        }
    }

    public RunStats parseStats(Path junitPath) {
        try {
            Document doc = DBF.newDocumentBuilder().parse(junitPath.toFile());
            doc.getDocumentElement().normalize();
            Element root = doc.getDocumentElement();
            int tests = parseInt(root.getAttribute("tests"), 0);
            int failures = parseInt(root.getAttribute("failures"), 0);
            int errors = parseInt(root.getAttribute("errors"), 0);
            int skipped = 0;
            try {
                skipped = parseInt(root.getAttribute("skipped"), 0);
            } catch (Exception ignored) {}
            int passed = Math.max(0, tests - failures - errors - skipped);
            return new RunStats(tests, passed, failures, errors, skipped);
        } catch (Exception e) {
            log.warn("Parse JUnit stats failed: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 解析 JUnit XML 为用例列表（用于报告仪表盘与执行中心）。
     */
    public List<RunCaseResult> parseCases(Path junitPath) {
        List<RunCaseResult> list = new ArrayList<>();
        try {
            Document doc = DBF.newDocumentBuilder().parse(junitPath.toFile());
            doc.getDocumentElement().normalize();
            NodeList testsuites = doc.getElementsByTagName("testsuite");
            for (int i = 0; i < testsuites.getLength(); i++) {
                Element suite = (Element) testsuites.item(i);
                NodeList cases = suite.getElementsByTagName("testcase");
                for (int j = 0; j < cases.getLength(); j++) {
                    Element tc = (Element) cases.item(j);
                    RunCaseResult r = parseTestCase(tc);
                    if (r != null) list.add(r);
                }
            }
            // 若根是 testsuites，其子 testsuite 也可能包含 testcase
            NodeList testcases = doc.getElementsByTagName("testcase");
            if (list.isEmpty() && testcases.getLength() > 0) {
                for (int i = 0; i < testcases.getLength(); i++) {
                    RunCaseResult r = parseTestCase((Element) testcases.item(i));
                    if (r != null) list.add(r);
                }
            }
        } catch (Exception e) {
            log.warn("Parse JUnit cases failed: {}", e.getMessage());
        }
        return list;
    }

    private RunCaseResult parseTestCase(Element tc) {
        String name = tc.getAttribute("name");
        String classname = tc.getAttribute("classname");
        double time = parseDouble(tc.getAttribute("time"), 0);
        String status = "passed";
        String check = null;
        List<CaseFailure> failures = new ArrayList<>();
        List<String> allTestCaseIds = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();

        NodeList failureNodes = tc.getElementsByTagName("failure");
        NodeList errorNodes = tc.getElementsByTagName("error");
        for (int i = 0; i < failureNodes.getLength(); i++) {
            Element el = (Element) failureNodes.item(i);
            String msg = el.getAttribute("message");
            if (msg == null || msg.isBlank()) msg = el.getTextContent();
            if (msg != null && !msg.isBlank()) {
                List<String> ids = extractTestCaseIds(msg);
                failures.add(new CaseFailure("failure", truncateMessage(msg), ids));
                for (String id : ids) if (seenIds.add(id)) allTestCaseIds.add(id);
                if (check == null) check = el.getAttribute("type");
                if ("passed".equals(status)) status = "failed";
            }
        }
        for (int i = 0; i < errorNodes.getLength(); i++) {
            Element el = (Element) errorNodes.item(i);
            String msg = el.getAttribute("message");
            if (msg == null || msg.isBlank()) msg = el.getTextContent();
            if (msg != null && !msg.isBlank()) {
                List<String> ids = extractTestCaseIds(msg);
                failures.add(new CaseFailure("error", truncateMessage(msg), ids));
                for (String id : ids) if (seenIds.add(id)) allTestCaseIds.add(id);
                if ("passed".equals(status)) status = "error";
            }
        }
        if (failures.isEmpty() && tc.getElementsByTagName("skipped").getLength() > 0) {
            status = "skipped";
        }

        String failureMessage = failures.isEmpty() ? null
            : (failures.get(0).getMessage() != null && failures.get(0).getMessage().length() > 2000
                ? failures.get(0).getMessage().substring(0, 2000) + "..." : failures.get(0).getMessage());

        RunCaseResult r = new RunCaseResult();
        r.setId(UUID.randomUUID().toString());
        r.setOperationId(classname);
        r.setMethod(parseMethodFromName(name));
        r.setPath(parsePathFromName(name));
        r.setStatus(status);
        r.setDuration(time);
        r.setCheck(check);
        r.setFailureMessage(failureMessage);
        r.setTestCaseIds(allTestCaseIds.isEmpty() ? null : allTestCaseIds);
        r.setFailures(failures.isEmpty() ? null : failures);
        return r;
    }

    private static String truncateMessage(String msg) {
        if (msg == null) return null;
        return msg.length() > 5000 ? msg.substring(0, 5000) + "..." : msg;
    }

    /**
     * 从 failure/error 的 message 中提取所有 "Test Case ID: xxx" 的 ID，保持出现顺序并去重。
     */
    private List<String> extractTestCaseIds(String message) {
        if (message == null || message.isBlank()) return Collections.emptyList();
        Set<String> seen = new LinkedHashSet<>();
        Matcher m = TEST_CASE_ID_PATTERN.matcher(message);
        while (m.find()) {
            String id = m.group(1);
            if (id != null && !id.isBlank()) seen.add(id);
        }
        return new ArrayList<>(seen);
    }

    private String parseMethodFromName(String name) {
        if (name == null) return "";
        // Schemathesis 用例名常见形式: "GET /api/foo" 或 "[GET] /api/foo"
        int slash = name.indexOf('/');
        if (slash > 0) {
            String prefix = name.substring(0, slash).trim();
            return prefix.replace("[", "").replace("]", "").trim();
        }
        return "";
    }

    private String parsePathFromName(String name) {
        if (name == null) return "";
        int slash = name.indexOf('/');
        if (slash >= 0) return name.substring(slash).trim();
        return name;
    }

    private Element firstChild(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        return list.getLength() > 0 ? (Element) list.item(0) : null;
    }

    private static int parseInt(String s, int def) {
        if (s == null || s.isBlank()) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double parseDouble(String s, double def) {
        if (s == null || s.isBlank()) return def;
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
