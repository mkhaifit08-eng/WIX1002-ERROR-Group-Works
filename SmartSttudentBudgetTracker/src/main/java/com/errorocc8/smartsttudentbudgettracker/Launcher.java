package com.errorocc8.smartsttudentbudgettracker;

import com.errorocc8.smartsttudentbudgettracker.frontend.AppLauncher;

/**
 * Plain entry point for {@code java -jar}. It deliberately does not extend
 * {@code javafx.application.Application} so the shade-built fat JAR launches
 * without JavaFX module errors.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        AppLauncher.main(args);
    }
}
