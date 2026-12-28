package com.antivirusforxj;

import com.antivirusforxj.service.ElevationService;
import com.antivirusforxj.ui.MainController;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

import java.util.Optional;

/**
 * JavaFX 应用入口。
 * <p>
 * 界面布局：顶部状态卡（感染状态检测）→ 中部两大操作卡片（进程终止 / 目录清除）
 * → 底部内嵌日志控制台。默认 PrimerDark 主题，支持一键切换 PrimerLight。
 */
public class App extends Application {

    @Override
    public void start(Stage stage) {
        Application.setUserAgentStylesheet(new PrimerDark().getUserAgentStylesheet());

        boolean admin = ElevationService.isAdministrator();
        MainController controller = new MainController(admin);

        Scene scene = new Scene(controller.buildView(), 920, 680);
        scene.getStylesheets().add(java.util.Objects.requireNonNull(
                App.class.getResource("/css/app.css"), "缺少 css/app.css").toExternalForm());

        stage.setTitle("AntivirusForXJ — XJ 病毒清除工具");
        stage.setMinWidth(760);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();

        if (!admin) {
            promptElevation();
        }
    }

    /** 启动时检测管理员权限，不足则询问是否触发 UAC 重新提权启动。 */
    private void promptElevation() {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("权限不足");
        alert.setHeaderText("当前未以管理员身份运行");
        alert.setContentText("结束系统级进程、删除系统目录需要管理员权限。"
                + "是否现在通过 UAC 重新以管理员身份启动？");
        Optional<ButtonType> choice = alert.showAndWait();
        if (choice.isPresent() && choice.get() == ButtonType.OK) {
            if (ElevationService.relaunchAsAdmin()) {
                javafx.application.Platform.exit();
            } else {
                new Alert(Alert.AlertType.ERROR, "提权启动失败，请右键以管理员身份运行程序。").show();
            }
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
