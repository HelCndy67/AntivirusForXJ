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
import javafx.scene.control.TextArea;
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
        // ---------- 顶部标题栏 ----------
        Label title = new Label("🛡 AntivirusForXJ");
        title.getStyleClass().add("header-title");
        Label subtitle = new Label("XJ 病毒专用清除工具" + (adminMode ? "（管理员）" : "（普通权限）"));
        Button themeButton = new Button("☀ 切换主题");
        themeButton.setOnAction(e -> toggleTheme());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, title, subtitle, spacer, themeButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(4, 4, 8, 4));

        // ---------- 状态卡 ----------
        statusLabel = new Label(adminMode
                ? "点击「🔍 开始检测」扫描系统中的 XJ 痕迹"
                : "⚠ 当前未以管理员身份运行，结束进程 / 删除系统目录可能失败");
        statusLabel.setWrapText(true);
        scanButton = new Button("🔍 开始检测");
        scanButton.getStyleClass().add("big-button");
        scanButton.setOnAction(e -> runScan());
        VBox statusCard = card("感染状态",
                statusLabel,
                scanButton);

        // ---------- 操作卡片区 ----------
        killButton = new Button("🛑 一键终止病毒进程");
        killButton.getStyleClass().add("big-button");
        killButton.setOnAction(e -> runKillProcesses());
        VBox processCard = card("进程终止",
                new Label("按病毒特征终止 XJ 进程（含子进程、守护进程）。\n"
                        + "先尝试温和终止，失败后强杀进程树。"),
                killButton);

        backupCheckBox = new CheckBox("删除前备份到隔离区");
        backupCheckBox.setSelected(true);
        cleanButton = new Button("🗑 一键清除病毒目录");
        cleanButton.getStyleClass().add("big-button");
        cleanButton.setOnAction(e -> runCleanDirectories());
        VBox dirCard = card("目录清除",
                new Label("删除病毒落盘的目录与残留文件。\n"
                        + "删除前解除文件占用，并校验删除结果。"),
                backupCheckBox,
                cleanButton);

        HBox actions = new HBox(16, processCard, dirCard);
        actions.setPadding(new Insets(0));

        // ---------- 日志控制台 ----------
        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.getStyleClass().add("log-area");
        logArea.setWrapText(true);
        LogHub.addSink(this::appendLog);
        Label logTitle = new Label("日志控制台");
        logTitle.getStyleClass().add("card-title");
        VBox logCard = new VBox(8, logTitle, logArea);
        logCard.getStyleClass().add("card");
        VBox.setVgrow(logCard, Priority.ALWAYS);

        VBox root = new VBox(12, header, statusCard, actions, logCard);
        root.setPadding(new Insets(12));
        return root;
    }

    private VBox card(String title, Node... children) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("card-title");
        VBox box = new VBox(10, titleLabel);
        box.getChildren().addAll(children);
        box.getStyleClass().add("card");
        VBox.setVgrow(box, Priority.NEVER);
        return box;
    }

    // ------------------------------------------------------------------
    // 操作
    // ------------------------------------------------------------------

    private void runScan() {
        scanButton.setDisable(true);
        statusLabel.setText("正在扫描……");
        Task<String> task = new Task<>() {
            @Override
            protected String call() {
                int processes = processService.findThreatProcesses().size();
                long dirs = directoryService.checkDirectories().stream()
                        .filter(DirectoryCleanerService.DirStatus::exists).count();
                return "检测完成：发现 %d 个可疑进程，%d 个病毒目录存在。".formatted(processes, dirs);
            }
        };
        task.setOnSucceeded(e -> {
            statusLabel.setText(task.getValue());
            scanButton.setDisable(false);
        });
        task.setOnFailed(e -> {
            statusLabel.setText("扫描失败：" + task.getException().getMessage());
            scanButton.setDisable(false);
        });
        startTask(task);
    }

    private void runKillProcesses() {
        Optional<ButtonType> confirmed = confirm("确认终止进程？",
                "将终止所有匹配的 XJ 病毒进程（含子进程），是否继续？");
        if (confirmed.isEmpty()) {
            return;
        }
        killButton.setDisable(true);
        Task<ProcessKillerService.Result> task = new Task<>() {
            @Override
            protected ProcessKillerService.Result call() {
                return processService.killAll();
            }
        };
        task.setOnSucceeded(e -> {
            ProcessKillerService.Result r = task.getValue();
            statusLabel.setText("进程终止完成：检测 %d 个，结束 %d 个，残留 %d 个。"
                    .formatted(r.detected(), r.killed(), r.remaining()));
            if (r.remaining() > 0) {
                warn("仍有 %d 个病毒进程残留，可能存在守护进程互相拉起，请重试或反馈样本。".formatted(r.remaining()));
            }
            killButton.setDisable(false);
        });
        task.setOnFailed(e -> {
            error("进程终止失败：" + task.getException().getMessage());
            killButton.setDisable(false);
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
        cleanButton.setDisable(true);
        Task<DirectoryCleanerService.CleanResult> task = new Task<>() {
            @Override
            protected DirectoryCleanerService.CleanResult call() {
                return directoryService.cleanAll(backupCheckBox.isSelected());
            }
        };
        task.setOnSucceeded(e -> {
            DirectoryCleanerService.CleanResult r = task.getValue();
            statusLabel.setText("目录清除完成：检测 %d 个，删除 %d 个，失败 %d 个。"
                    .formatted(r.total(), r.deleted(), r.errors().size()));
            if (!r.errors().isEmpty()) {
                warn("部分目录删除失败，详见日志控制台。");
            }
            cleanButton.setDisable(false);
        });
        task.setOnFailed(e -> {
            error("目录清除失败：" + task.getException().getMessage());
            cleanButton.setDisable(false);
        });
        startTask(task);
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

        VBox content = new VBox(10);
        content.getStyleClass().add("card");
        content.setPadding(new Insets(16));

        Label title = new Label("🛡 清除完成后，请注意以下预防措施");
        title.getStyleClass().add("card-title");
        title.setWrapText(true);
        content.getChildren().add(title);

        List<String> tips = threat.getPreventionTips();
        for (int i = 0; i < tips.size(); i++) {
            Label tip = new Label(i + 1 + ". " + tips.get(i));
            tip.setWrapText(true);
            content.getChildren().add(tip);
        }

        Button okButton = new Button("我知道了，继续清除");
        okButton.getStyleClass().add("big-button");
        okButton.setOnAction(e -> tipsStage.close());
        HBox buttonBar = new HBox(okButton);
        buttonBar.setAlignment(Pos.CENTER_RIGHT);
        content.getChildren().add(buttonBar);

        Scene scene = new Scene(content, 480, 360);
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
