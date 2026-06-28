package com.example.bradsaucier_eventtracker;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs small database operations away from the Android main thread. */
final class AppExecutors {
    private static final ExecutorService DATABASE_EXECUTOR = Executors.newSingleThreadExecutor();

    private AppExecutors() {
    }

    static void runDatabaseTask(Runnable task) {
        DATABASE_EXECUTOR.execute(task);
    }
}
