package com.schemathesis.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

@Component
@ConfigurationProperties(prefix = "schemathesis")
public class SchemathesisProperties {
    /** CLI 命令：st 或 schemathesis 或 "python -m schemathesis" 等 */
    private String cliCommand = "st";
    /** 报告根目录 */
    private String reportDir = "schemathesis-reports";
    /** 单次执行超时秒数，0 表示不限制 */
    private long runTimeoutSeconds = 0;
    private boolean checkCliOnStartup = false;

    public String getCliCommand() {
        return cliCommand;
    }

    public void setCliCommand(String cliCommand) {
        this.cliCommand = cliCommand;
    }

    public String getReportDir() {
        return reportDir;
    }

    public void setReportDir(String reportDir) {
        this.reportDir = reportDir;
    }

    public long getRunTimeoutSeconds() {
        return runTimeoutSeconds;
    }

    public void setRunTimeoutSeconds(long runTimeoutSeconds) {
        this.runTimeoutSeconds = runTimeoutSeconds;
    }

    public boolean isCheckCliOnStartup() {
        return checkCliOnStartup;
    }

    public void setCheckCliOnStartup(boolean checkCliOnStartup) {
        this.checkCliOnStartup = checkCliOnStartup;
    }
}
