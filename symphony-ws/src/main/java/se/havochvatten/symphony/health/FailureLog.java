package se.havochvatten.symphony.health;

import org.slf4j.Logger;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Logs why a check fails: with the stack trace the first time, and then in one line for each probe until the check has
 * succeeded again. A monitoring system can ask every few seconds, for as long as an outage lasts. Several probes can
 * run at the same time, and only one of them logs the stack trace.
 */
class FailureLog {
    private final Logger log;
    private final AtomicBoolean failing = new AtomicBoolean();

    FailureLog(Logger log) {
        this.log = log;
    }

    void failed(String message, Throwable cause) {
        if (failing.getAndSet(true))
            log.warn("{}: {}", message, firstLine(cause.toString()));
        else
            log.warn(message, cause);
    }

    void succeeded() {
        failing.set(false);
    }

    private static String firstLine(String text) {
        return text.lines().findFirst().orElse("");
    }
}
