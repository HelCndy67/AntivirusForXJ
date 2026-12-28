package com.antivirusforxj.service;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * UAC 提权服务。
 * <p>
 * 权限检测基于 JNA 的 {@code IsUserAnAdmin}；提权重启通过
 * {@code ShellExecuteW} + {@code runas} 动词触发系统 UAC 弹窗。
 */
public final class ElevationService {

    private static final Logger log = LoggerFactory.getLogger(ElevationService.class);

    private static final int SW_SHOWNORMAL = 1;
    /** ShellExecuteW 返回值 <= 32 表示失败 */
    private static final int SE_SUCCESS_THRESHOLD = 32;

    /** shell32 最小绑定：仅声明需要的方法 */
    public interface Shell32 extends StdCallLibrary {
        Shell32 INSTANCE = Native.load("shell32", Shell32.class);

        /** 返回当前进程是否属于管理员组（微软标记为废弃但仍可用） */
        boolean IsUserAnAdmin();

        Pointer ShellExecuteW(Pointer hwnd, WString verb, WString file,
                              WString parameters, WString directory, int showCmd);
    }

    private ElevationService() {
    }

    /** 当前进程是否以管理员身份运行 */
    public static boolean isAdministrator() {
        try {
            return Shell32.INSTANCE.IsUserAnAdmin();
        } catch (Throwable t) {
            log.warn("管理员权限检测失败：{}", t.getMessage());
            return false;
        }
    }

    /**
     * 通过 UAC 以管理员身份重新启动当前程序。
     *
     * @return 是否成功发起提权重启（成功后调用方应退出当前实例）
     */
    public static boolean relaunchAsAdmin() {
        ProcessHandle.Info info = ProcessHandle.current().info();
        String command = info.command().orElse(null);
        if (command == null) {
            log.error("无法获取当前程序路径，提权重启失败");
            return false;
        }
        String arguments = info.arguments().map(a -> String.join(" ", a)).orElse("");
        log.info("正在请求管理员权限重新启动：{} {}", command, arguments);
        Pointer result = Shell32.INSTANCE.ShellExecuteW(
                null,
                new WString("runas"),
                new WString(command),
                arguments.isBlank() ? null : new WString(arguments),
                null,
                SW_SHOWNORMAL);
        boolean ok = result != null
                && Pointer.nativeValue(result) > SE_SUCCESS_THRESHOLD;
        if (!ok) {
            log.error("ShellExecuteW(runas) 失败，用户可能取消了 UAC 弹窗");
        }
        return ok;
    }
}
