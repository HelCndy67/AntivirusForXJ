package com.antivirusforxj.ui;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import com.antivirusforxj.config.ThreatDefinition;
import com.antivirusforxj.log.LogHub;
import com.antivirusforxj.service.DirectoryCleanerService;
import com.antivirusforxj.service.ProcessKillerService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.List;
import java.util.Optional;

/**
 * 主界面（纯代码构建）。
 * <p>
 * 布局：顶部状态卡（感染状态检测结果）→ 中部两大操作卡片
 * （进程终止 / 目录清除）→ 底部内嵌日志控制台。全中文界面。
 */
public class MainController {

    /** 日志控制台最多保留的段落数，超出后从头裁剪 */
    private static final int MAX_LOG_LINES = 4000;

    private final ProcessKillerService processService = new ProcessKillerService();
    private final DirectoryCleanerService directoryService = new DirectoryCleanerService();
    private final ThreatDefinition threat = ThreatDefinition.get();
    private final boolean adminMode;

    private Label statusLabel;
    private Label statusIcon;
    private ProgressIndicator progress;
    private Button scanButton;
    private Button killButton;
    private Button cleanButton;
    private CheckBox backupCheckBox;
    private TextArea logArea;

    private boolean darkTheme = true;

    public MainController(boolean adminMode) {
        this.adminMode = adminMode;
    }

    /** 构建主界面根节点 */
    public VBox buildView() {
        // ---------- 顶部标题栏：标题块 | 弹簧 | 权限徽标 + 主题按钮 ----------
        Label title = new Label("🛡 AntivirusForXJ");
        title.getStyleClass().add("header-title");
        Label subtitle = new Label("XJ 病毒专用清除工具");
        subtitle.getStyleClass().add("muted");
        VBox titleBlock = new VBox(2, title, subtitle);

        Label adminBadge = new Label(adminMode ? "管理员权限" : "普通权限");
        adminBadge.getStyleClass().addAll("badge", adminMode ? "badge-ok" : "badge-warn");
        Tooltip.install(adminBadge, new Tooltip(adminMode
                ? "以管理员身份运行，可以结束系统级进程并删除系统目录"
                : "普通权限下，结束系统进程或删除系统目录可能失败"));

        Button themeButton = new Button("☀");
        themeButton.getStyleClass().add("ghost-button");
        themeButton.setTooltip(new Tooltip("切换深色 / 浅色主题"));
        themeButton.setOnAction(e -> toggleTheme());

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox header = new HBox(12, titleBlock, headerSpacer, adminBadge, themeButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(4, 4, 4, 4));

        // ---------- 状态横幅：图标 + 状态文字（自适应宽度）+ 进度圈 + 检测按钮 ----------
        statusIcon = new Label("🛡");
        statusIcon.getStyleClass().add("status-icon");
        statusLabel = new Label(adminMode
                ? "点击「开始检测」扫描系统中的 XJ 痕迹"
                : "当前未以管理员身份运行，结束进程 / 删除系统目录可能失败");
        statusLabel.setWrapText(true);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);
        progress = new ProgressIndicator();
        progress.setVisible(false);
        progress.setPrefSize(20, 20);
        scanButton = new Button("开始检测");
        scanButton.getStyleClass().addAll("big-button", "accent-button");
        scanButton.setTooltip(new Tooltip("扫描病毒进程与病毒目录，只检测不删除"));
        scanButton.setOnAction(e -> runScan());
        HBox statusBanner = new HBox(14, statusIcon, statusLabel, progress, scanButton);
        statusBanner.setAlignment(Pos.CENTER_LEFT);
        statusBanner.getStyleClass().addAll("card", "status-banner");
        statusBanner.setPadding(new Insets(14, 18, 14, 18));

        // ---------- 操作卡片区：两张等高卡片，按钮全宽沉底 ----------
        killButton = new Button("🛑 终止病毒进程");
        killButton.getStyleClass().addAll("big-button", "danger-button");
        killButton.setTooltip(new Tooltip("按病毒特征结束 XJ 进程，含子进程与守护进程"));
        killButton.setOnAction(e -> runKillProcesses());
        VBox processCard = actionCard("进程终止", "🛑",
                "按病毒特征终止 XJ 进程（含子进程、守护进程）。\n先尝试温和终止，失败后强杀进程树。",
                killButton);

        backupCheckBox = new CheckBox("删除前备份到隔离区");
        backupCheckBox.setSelected(true);
        cleanButton = new Button("🗑 清除病毒目录");
        cleanButton.getStyleClass().addAll("big-button", "danger-button");
        cleanButton.setTooltip(new Tooltip("删除病毒落盘目录及其中全部文件，可先备份到隔离区"));
        cleanButton.setOnAction(e -> runCleanDirectories());
        VBox dirCard = actionCard("目录清除", "🗑",
                "删除病毒落盘的目录与残留文件。\n删除前解除文件占用，并校验删除结果。",
                backupCheckBox, cleanButton);

        HBox actions = new HBox(16, processCard, dirCard);
        actions.setPadding(new Insets(0));

        // ---------- 日志控制台：标题行（含清空按钮）+ 终端 ----------
        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.getStyleClass().add("log-area");
        logArea.setWrapText(true);
        LogHub.addSink(this::appendLog);
        Label logTitle = new Label("日志控制台");
        logTitle.getStyleClass().add("card-title");
        Button clearLogButton = new Button("清空");
        clearLogButton.getStyleClass().add("ghost-button");
        clearLogButton.setTooltip(new Tooltip("清空日志显示（不影响日志文件）"));
        clearLogButton.setOnAction(e -> logArea.clear());
        Region logSpacer = new Region();
        HBox.setHgrow(logSpacer, Priority.ALWAYS);
        HBox logHeader = new HBox(8, logTitle, logSpacer, clearLogButton);
        logHeader.setAlignment(Pos.CENTER_LEFT);
        VBox logCard = new VBox(8, logHeader, logArea);
        logCard.getStyleClass().add("card");
        VBox.setVgrow(logCard, Priority.ALWAYS);

        VBox root = new VBox(14, header, statusBanner, actions, logCard);
        root.setPadding(new Insets(14));
        return root;
    }

    /**
     * 操作卡片：图标 + 标题、弱化描述文字、中部弹簧把控件压到卡片底部，
     * 使两卡片的按钮在水平方向上对齐。
     */
    private VBox actionCard(String title, String icon, String description, Node... controls) {
        Label titleLabel = new Label(icon + " " + title);
        titleLabel.getStyleClass().add("card-title");
        Label desc = new Label(description);
        desc.getStyleClass().add("muted");
        desc.setWrapText(true);
        VBox box = new VBox(10, titleLabel, desc);
        Region spring = new Region();
        VBox.setVgrow(spring, Priority.ALWAYS);
        box.getChildren().add(spring);
        for (Node control : controls) {
            box.getChildren().add(control);
        }
        box.getStyleClass().add("card");
        return box;
    }

    // ------------------------------------------------------------------
    // 操作
    // ------------------------------------------------------------------

    private void runScan() {
        setBusy(true);
        setStatus("正在扫描……", "info");
        Task<String> task = new Task<>() {
            @Override
            protected String call() {
                int processes = processService.findThreatProcesses().size();
                long dirs = directoryService.checkDirectories().stream()
                        .filter(DirectoryCleanerService.DirStatus::exists).count();
                return "%d|%d".formatted(processes, dirs);
            }
        };
        task.setOnSucceeded(e -> {
            String[] parts = task.getValue().split("\\|");
            int processes = Integer.parseInt(parts[0]);
            long dirs = Long.parseLong(parts[1]);
            if (processes == 0 && dirs == 0) {
                setStatus("检测完成：未发现 XJ 痕迹，系统看起来是干净的。", "ok");
            } else {
                setStatus("检测完成：发现 %d 个可疑进程，%d 个病毒目录存在。"
                        .formatted(processes, dirs), "warn");
            }
            setBusy(false);
        });
        task.setOnFailed(e -> {
            setStatus("扫描失败：" + task.getException().getMessage(), "error");
            setBusy(false);
        });
        startTask(task);
    }

    private void runKillProcesses() {
        Optional<ButtonType> confirmed = confirm("确认终止进程？",
                "将终止所有匹配的 XJ 病毒进程（含子进程），是否继续？");
        if (confirmed.isEmpty()) {
            return;
        }
        setBusy(true);
        setStatus("正在终止病毒进程……", "info");
        Task<ProcessKillerService.Result> task = new Task<>() {
            @Override
            protected ProcessKillerService.Result call() {
                return processService.killAll();
            }
        };
        task.setOnSucceeded(e -> {
            ProcessKillerService.Result r = task.getValue();
            String text = "进程终止完成：检测 %d 个，结束 %d 个，残留 %d 个。"
                    .formatted(r.detected(), r.killed(), r.remaining());
            if (r.remaining() > 0) {
                setStatus(text, "warn");
                warn("仍有 %d 个病毒进程残留，可能存在守护进程互相拉起，请重试或反馈样本。".formatted(r.remaining()));
            } else {
                setStatus(text, "ok");
            }
            setBusy(false);
        });
        task.setOnFailed(e -> {
            setStatus("进程终止失败：" + task.getException().getMessage(), "error");
            error("进程终止失败：" + task.getException().getMessage());
            setBusy(false);
        });
        startTask(task);
    }

    private void runCleanDirectories() {
        showPreventionTips();
        Optional<ButtonType> confirmed = confirm("确认清除目录？",
                "将删除病毒落盘目录及其中全部文件"
                        + (backupCheckBox.isSelected() ? "（已开启隔离区备份）" : "（未备份，不可恢复）")
                        + "，是否继续？");
        if (confirmed.isEmpty()) {
            return;
        }
        setBusy(true);
        setStatus("正在清除病毒目录……", "info");
        Task<DirectoryCleanerService.CleanResult> task = new Task<>() {
            @Override
            protected DirectoryCleanerService.CleanResult call() {
                return directoryService.cleanAll(backupCheckBox.isSelected());
            }
        };
        task.setOnSucceeded(e -> {
            DirectoryCleanerService.CleanResult r = task.getValue();
            String text = "目录清除完成：检测 %d 个，删除 %d 个，失败 %d 个。"
                    .formatted(r.total(), r.deleted(), r.errors().size());
            setStatus(text, r.errors().isEmpty() ? "ok" : "warn");
            if (!r.errors().isEmpty()) {
                warn("部分目录删除失败，详见日志控制台。");
            }
            setBusy(false);
        });
        task.setOnFailed(e -> {
            setStatus("目录清除失败：" + task.getException().getMessage(), "error");
            error("目录清除失败：" + task.getException().getMessage());
            setBusy(false);
        });
        startTask(task);
    }

    /** 更新状态横幅：文字 + 图标 + 严重级配色（info/ok/warn/error） */
    private void setStatus(String text, String severity) {
        statusLabel.setText(text);
        statusIcon.setText(switch (severity) {
            case "ok" -> "✅";
            case "warn" -> "⚠️";
            case "error" -> "❌";
            default -> "🛡";
        });
        statusLabel.getStyleClass().removeAll("status-ok", "status-warn", "status-error");
        if (!"info".equals(severity)) {
            statusLabel.getStyleClass().add("status-" + severity);
        }
    }

    /** 忙碌开关：显示进度圈，任务执行期间禁用全部操作按钮，避免并发触发 */
    private void setBusy(boolean busy) {
        progress.setVisible(busy);
        scanButton.setDisable(busy);
        killButton.setDisable(busy);
        cleanButton.setDisable(busy);
    }

    /**
     * 预防再次感染提示窗口（模态）。
     * <p>
     * 用户点击「一键清除病毒目录」时弹出，关闭后继续清除流程。
     * 提示文字来自 threat.yaml 的 preventionTips（当前为占位符 📍）。
     */
    private void showPreventionTips() {
        Stage tipsStage = new Stage();
        tipsStage.setTitle("预防再次感染提示");
        tipsStage.initModality(Modality.APPLICATION_MODAL);
        tipsStage.setResizable(false);

        Label title = new Label("🛡 清除完成后，请注意以下预防措施");
        title.getStyleClass().add("tips-title");
        title.setWrapText(true);

        VBox tipList = new VBox(10);
        List<String> tips = threat.getPreventionTips();
        for (int i = 0; i < tips.size(); i++) {
            Label tip = new Label(i + 1 + ".  " + tips.get(i));
            tip.setWrapText(true);
            tip.getStyleClass().add("tips-item");
            tip.setMinHeight(Region.USE_PREF_SIZE);
            tipList.getChildren().add(tip);
        }

        Button okButton = new Button("我知道了，继续清除");
        okButton.getStyleClass().addAll("big-button", "accent-button");
        okButton.setOnAction(e -> tipsStage.close());

        VBox content = new VBox(14, title, new Separator(), tipList,
                new Separator(), okButton);
        content.getStyleClass().add("tips-root");
        content.setPadding(new Insets(20));

        Scene scene = new Scene(content, 520, 380);
        scene.getStylesheets().add(java.util.Objects.requireNonNull(
                getClass().getResource("/css/app.css"), "缺少 css/app.css").toExternalForm());
        tipsStage.setScene(scene);
        tipsStage.showAndWait();
    }

    private void toggleTheme() {
        darkTheme = !darkTheme;
        Application.setUserAgentStylesheet(
                (darkTheme ? new PrimerDark() : new PrimerLight()).getUserAgentStylesheet());
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private void startTask(Task<?> task) {
        Thread thread = new Thread(task, "ui-task");
        thread.setDaemon(true);
        thread.start();
    }

    private Optional<ButtonType> confirm(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(content);
        return alert.showAndWait().filter(b -> b.getButtonData() == ButtonBar.ButtonData.OK_DONE);
    }

    private void warn(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING, message);
        alert.show();
    }

    private void error(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.show();
    }

    /** 追加一行日志（自动滚动到底部，超出上限后裁剪） */
    private void appendLog(String line) {
        Platform.runLater(() -> {
            logArea.appendText(line + System.lineSeparator());
            if (logArea.getParagraphs().size() > MAX_LOG_LINES) {
                int half = logArea.getLength() / 2;
                logArea.deleteText(0, half);
            }
        });
    }
}
