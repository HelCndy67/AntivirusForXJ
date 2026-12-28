package com.antivirusforxj.log;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Logback Appender：把日志行发布到 {@link LogHub}，
 * 由界面订阅后渲染到内嵌日志控制台。
 */
public class UiLogAppender extends AppenderBase<ILoggingEvent> {

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    @Override
    protected void append(ILoggingEvent event) {
        String line = TS.format(Instant.ofEpochMilli(event.getTimeStamp()))
                + " [" + event.getLevel() + "] "
                + event.getFormattedMessage();
        LogHub.publish(line);
    }
}
