package com.mojian.writer.tests;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

final class TestSupport {
    private TestSupport() {
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void eq(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " — expected <" + expected + "> but was <" + actual + ">");
        }
    }

    static void eqInt(int expected, int actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " — expected <" + expected + "> but was <" + actual + ">");
        }
    }

    static void eqLong(long expected, long actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " — expected <" + expected + "> but was <" + actual + ">");
        }
    }

    static void near(double expected, double actual, double epsilon, String message) {
        if (Math.abs(expected - actual) > epsilon) {
            throw new AssertionError(message + " — expected <" + expected + "> but was <" + actual + ">");
        }
    }

    static String readFixture(String name) throws IOException {
        Path path = Paths.get("tests", "fixtures", name);
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    static void expectThrows(Class<? extends Throwable> type, ThrowingRunnable action,
                             String message) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) return;
            throw new AssertionError(message + " — expected " + type.getSimpleName()
                    + " but got " + t.getClass().getSimpleName(), t);
        }
        throw new AssertionError(message + " — expected " + type.getSimpleName() + " to be thrown");
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }
}
