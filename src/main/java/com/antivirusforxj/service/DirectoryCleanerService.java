package com.antivirusforxj.service;

import com.antivirusforxj.config.ThreatDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 目录清除服务。
 * <p>
 * 列出 {@link ThreatDefinition} 中配置的病毒目录并检测存在性；一键删除时
 * 先解除只读占用 → 递归删除 → 校验结果；可选删除前打包备份到隔离区（默认开启）。
 */
public class DirectoryCleanerService {

    private static final Logger log = LoggerFactory.getLogger(DirectoryCleanerService.class);

    /** 目录状态 */
    public record DirStatus(Path path, boolean exists) {
    }

    /** 一次清除操作的结果摘要 */
    public record CleanResult(int total, int deleted, List<String> errors) {
    }

    private final ThreatDefinition threat = ThreatDefinition.get();

    /** 检查所有已配置病毒目录的存在性 */
    public List<DirStatus> checkDirectories() {
        List<String> all = threat.getDirectories();
        List<DirStatus> result = new ArrayList<>();
        for (Path path : threat.configuredDirectories()) {
            boolean exists = Files.exists(path);
            result.add(new DirStatus(path, exists));
            log.info("目录检测：{} — {}", path, exists ? "存在" : "不存在");
        }
        if (all.isEmpty() || threat.configuredDirectories().isEmpty()) {
            log.warn("病毒目录尚未配置（threat.yaml 占位符未填充）");
        }
        return result;
    }

    /**
     * 一键删除所有已存在且已配置的病毒目录。
     *
     * @param backup 是否删除前打包备份到隔离区
     */
    public CleanResult cleanAll(boolean backup) {
        List<String> errors = new ArrayList<>();
        int total = 0;
        int deleted = 0;
        for (Path dir : threat.configuredDirectories()) {
            if (!Files.exists(dir)) {
                continue;
            }
            total++;
            try {
                if (backup) {
                    Path zip = backupToQuarantine(dir);
                    log.info("已备份到隔离区：{}", zip);
                }
                deleteRecursively(dir);
                deleted++;
                log.info("已删除目录：{}", dir);
                if (Files.exists(dir)) {
                    errors.add(dir + ": 删除后仍存在");
                }
            } catch (Exception e) {
                log.error("删除失败 {}: {}", dir, e.getMessage());
                errors.add(dir + ": " + e.getMessage());
            }
        }
        log.info("目录清除完成：检测 {}，删除 {}，失败 {}", total, deleted, errors.size());
        return new CleanResult(total, deleted, errors);
    }

    /** 打包目录内容到隔离区（工作目录下 quarantine/） */
    private Path backupToQuarantine(Path dir) throws IOException {
        Path quarantine = Path.of("quarantine");
        Files.createDirectories(quarantine);
        String timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now());
        String fileName = dir.getFileName() != null ? dir.getFileName().toString() : "root";
        Path target = quarantine.resolve(timestamp + "-" + fileName + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(target));
             Stream<Path> files = Files.walk(dir)) {
            files.filter(Files::isRegularFile).forEach(p -> {
                try {
                    zos.putNextEntry(new ZipEntry(dir.relativize(p).toString().replace('\\', '/')));
                    Files.copy(p, zos);
                    zos.closeEntry();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
        return target;
    }

    /** 递归删除，遇到只读/拒绝访问文件先解除占用再重试 */
    private void deleteRecursively(Path dir) throws IOException {
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public java.nio.file.FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                    throws IOException {
                deleteWithRetry(file);
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult postVisitDirectory(Path dirPath, IOException exc)
                    throws IOException {
                if (exc != null) {
                    throw exc;
                }
                deleteWithRetry(dirPath);
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
    }

    private void deleteWithRetry(Path path) throws IOException {
        try {
            Files.delete(path);
        } catch (AccessDeniedException e) {
            clearReadOnly(path);
            Files.delete(path);
        }
    }

    /** 解除 Windows 只读属性 */
    private void clearReadOnly(Path path) {
        try {
            Files.setAttribute(path, "dos:readonly", false);
        } catch (IOException e) {
            log.debug("解除只读属性失败 {}: {}", path, e.getMessage());
        }
    }
}
