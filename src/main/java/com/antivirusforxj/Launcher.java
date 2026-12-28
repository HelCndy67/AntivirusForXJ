package com.antivirusforxj;

/**
 * 普通 main 入口。
 * <p>
 * JavaFX 对模块系统有特殊处理：当应用以普通 classpath（fat jar）方式启动时，
 * 直接继承 {@link javafx.application.Application} 的主类会导致 JavaFX 报错
 * "Missing JavaFX application components"。因此使用一个不继承 Application 的
 * Launcher 作为 Main-Class，由它转发到 {@link App}。
 */
public final class Launcher {

    public static void main(String[] args) {
        App.main(args);
    }

    private Launcher() {
    }
}
