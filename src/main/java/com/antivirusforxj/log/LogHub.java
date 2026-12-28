package com.antivirusforxj.log;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * 日志分发中枢：解耦 Logback 与 JavaFX。
 * <p>
 * {@code UiLogAppender} 调用 {@link #publish(String)}，界面侧通过
 * {@link #addSink(Consumer)} 订阅并追加到日志控制台。
 */
public final class LogHub {

    private static final List<Consumer<String>> SINKS = new CopyOnWriteArrayList<>();

    public static void addSink(Consumer<String> sink) {
        SINKS.add(sink);
    }

    public static void publish(String line) {
        for (Consumer<String> sink : SINKS) {
            sink.accept(line);
        }
    }

    private LogHub() {
    }
}
