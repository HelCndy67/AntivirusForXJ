package com.antivirusforxj.service;

import com.antivirusforxj.config.ThreatDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 进程终止服务。
 * <p>
 * 按 {@link ThreatDefinition} 中配置的进程名枚举匹配；先尝试温和终止
 * （{@link ProcessHandle#destroy()}），失败后用 {@code taskkill /F /T} 强杀进程树；
 * 最后按进程名整体兜底清扫，覆盖"守护进程互相拉起"的场景（📍 细节待病毒行为确认）。
 */
public class ProcessKillerService {

    private static final Logger log = LoggerFactory.getLogger(ProcessKillerService.class);

    /** 匹配到的目标进程信息 */
    public record ProcessInfo(long pid, String name, String command) {
    }

    /** 一次终止操作的结果摘要 */
    public record Result(int detected, int killed, int remaining) {
    }

    private final ThreatDefinition threat = ThreatDefinition.get();

    /** 枚举所有匹配病毒进程名的进程 */
    public List<ProcessInfo> findThreatProcesses() {
        List<String> names = threat.configuredProcesses();
        if (names.isEmpty()) {
            log.warn("病毒进程名尚未配置（threat.yaml 占位符未填充），跳过进程扫描");
            return List.of();
        }
        List<ProcessInfo> result = new ArrayList<>();
        ProcessHandle.allProcesses().forEach(ph -> {
            String command = ph.info().command().orElse("");
            if (command.isBlank()) {
                return; // 无权限读取的进程
            }
            String name = command.substring(command.replace('\\', '/').lastIndexOf('/') + 1);
            for (String target : names) {
                if (name.equalsIgnoreCase(target)) {
                    result.add(new ProcessInfo(ph.pid(), name,
                            ph.info().commandLine().orElse(command)));
                    break;
                }
            }
        });
        log.info("进程扫描完成：匹配到 {} 个目标进程", result.size());
        return result;
    }

    /** 一键终止所有病毒进程（温和 → 强杀 → 按名清扫） */
    public Result killAll() {
        List<ProcessInfo> targets = findThreatProcesses();
        int killed = 0;
        for (ProcessInfo target : targets) {
            log.info("正在终止进程 {} (PID {})", target.name(), target.pid());
            if (tryGraceful(target.pid()) || killTree(target.pid())) {
                killed++;
            } else {
                log.warn("进程 {} (PID {}) 终止失败", target.name(), target.pid());
            }
        }

        // 兜底：按进程名整体强杀（覆盖守护进程拉起的子进程）
        for (String name : threat.configuredProcesses()) {
            runCommand("taskkill", "/F", "/T", "/IM", name);
        }

        int remaining = findThreatProcesses().size();
        log.info("进程终止完成：检测 {}，结束 {}，残留 {}", targets.size(), killed, remaining);
        return new Result(targets.size(), killed, remaining);
    }

    /** 温和终止：destroy() 后等待最多 3 秒 */
    private boolean tryGraceful(long pid) {
        Optional<ProcessHandle> handle = ProcessHandle.of(pid);
        if (handle.isEmpty()) {
            return true; // 进程已退出
        }
        ProcessHandle ph = handle.get();
        ph.destroy();
        // ProcessHandle 没有 waitFor，轮询等待最多 3 秒
        for (int i = 0; i < 30; i++) {
            if (!ph.isAlive()) {
                return true;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return !ph.isAlive();
    }

    /** 强杀进程树：taskkill /F /T /PID */
    private boolean killTree(long pid) {
        return runCommand("taskkill", "/F", "/T", "/PID", String.valueOf(pid));
    }

    private boolean runCommand(String... command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            // Windows 控制台输出通常为 GBK 编码
            Charset charset = System.getProperty("os.name", "").toLowerCase().contains("win")
                    ? Charset.forName("GBK")
                    : Charset.defaultCharset();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), charset))) {
                reader.lines().forEach(line -> log.debug("{} 输出: {}", command[0], line));
            }
            boolean ok = process.waitFor() == 0;
            if (!ok) {
                log.debug("{} 退出码非 0", String.join(" ", command));
            }
            return ok;
        } catch (IOException e) {
            log.warn("执行命令失败 {}: {}", String.join(" ", command), e.getMessage());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
