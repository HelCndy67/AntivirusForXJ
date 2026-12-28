package com.antivirusforxj.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 病毒特征定义。
 * <p>
 * 所有病毒具体信息集中在 classpath 下的 {@code threat.yaml} 中（占位符集中管理），
 * 以 {@code <...>} 包裹的值视为"未配置"，程序会自动忽略，避免误删。
 */
public class ThreatDefinition {

    private static final Logger log = LoggerFactory.getLogger(ThreatDefinition.class);

    /** %ENV_VAR% 环境变量占位（如 %APPDATA%） */
    private static final Pattern ENV_PATTERN = Pattern.compile("%([A-Za-z_][A-Za-z0-9_]*)%");

    private String name = "XJ";
    private List<String> processes = new ArrayList<>();
    private List<String> directories = new ArrayList<>();
    private List<String> registryKeys = new ArrayList<>();
    private List<String> fileHashes = new ArrayList<>();
    private List<String> scheduledTasks = new ArrayList<>();
    private List<String> preventionTips = new ArrayList<>();

    private static ThreatDefinition instance;

    public static synchronized ThreatDefinition get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    static ThreatDefinition load() {
        String resource = "/threat.yaml";
        try (InputStream in = ThreatDefinition.class.getResourceAsStream(resource)) {
            if (in == null) {
                log.warn("未找到 {}，使用空的默认病毒特征（占位符未配置）", resource);
                return new ThreatDefinition();
            }
            Object root = new Yaml().load(in);
            if (root instanceof Map<?, ?> map && map.get("threat") instanceof Map<?, ?> t) {
                ThreatDefinition d = new ThreatDefinition();
                d.name = str(t.get("name"), d.name);
                d.processes = strList(t.get("processes"));
                d.directories = strList(t.get("directories"));
                d.registryKeys = strList(t.get("registryKeys"));
                d.fileHashes = strList(t.get("fileHashes"));
                d.scheduledTasks = strList(t.get("scheduledTasks"));
                d.preventionTips = strList(t.get("preventionTips"));
                log.info("已加载病毒特征「{}」：{} 个进程、{} 个目录",
                        d.name, d.configuredProcesses().size(), d.configuredDirectories().size());
                return d;
            }
            log.warn("{} 格式不符合预期（缺少 threat 节点），使用默认特征", resource);
            return new ThreatDefinition();
        } catch (IOException e) {
            throw new UncheckedIOException("读取病毒特征配置失败", e);
        }
    }

    // ------------------------------------------------------------------
    // 便捷访问（自动过滤未配置的占位符并展开环境变量）
    // ------------------------------------------------------------------

    /** 已配置的病毒进程名列表 */
    public List<String> configuredProcesses() {
        return processes.stream().filter(ThreatDefinition::isConfigured)
                .map(ThreatDefinition::expandEnv).toList();
    }

    /** 已配置的病毒目录列表（支持 %ENV% 展开） */
    public List<Path> configuredDirectories() {
        return directories.stream().filter(ThreatDefinition::isConfigured)
                .map(ThreatDefinition::expandEnv).map(Path::of).toList();
    }

    public String getName() {
        return name;
    }

    public List<String> getProcesses() {
        return processes;
    }

    public List<String> getDirectories() {
        return directories;
    }

    public List<String> getRegistryKeys() {
        return registryKeys;
    }

    public List<String> getFileHashes() {
        return fileHashes;
    }

    public List<String> getScheduledTasks() {
        return scheduledTasks;
    }

    /**
     * 预防再次感染提示。
     * <p>
     * 与其它占位符不同：即使仍是占位文本也会原样展示（提示窗口本身就用于展示占位内容），
     * 若配置缺失则回退到内置占位文案。
     */
    public List<String> getPreventionTips() {
        if (preventionTips.isEmpty()) {
            return List.of("【占位】预防提示：请在此处填写预防再次感染 XJ 病毒的措施。");
        }
        return preventionTips;
    }

    // ------------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------------

    /** {@code <...>} 包裹的值视为未配置的占位符 */
    private static boolean isConfigured(String s) {
        return s != null && !s.isBlank() && !(s.startsWith("<") && s.endsWith(">"));
    }

    private static String expandEnv(String s) {
        Matcher m = ENV_PATTERN.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String value = System.getenv(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(value != null ? value : m.group()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String str(Object o, String fallback) {
        return o instanceof String s && !s.isBlank() ? s : fallback;
    }

    private static List<String> strList(Object o) {
        if (!(o instanceof List<?> list)) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof String s) {
                result.add(s);
            }
        }
        return result;
    }
}
