package com.example.helloandroid;

/** One sample per initial Activity launch. Timestamps use elapsedRealtime in milliseconds. */
final class StartupTiming {
    private long startedAt = -1;
    private static final String PLATFORM = "{\"platform\":\"RUSTORE\"}";
    private String snapshot = PLATFORM;

    void start(long now) {
        startedAt = now;
    }

    synchronized void cancel() {
        startedAt = -1;
        snapshot = PLATFORM;
    }

    synchronized void beforeLoad(long now) {
        long start = startedAt;
        cancel();
        if (start < 0 || now < start) return;
        long nativeMs = now - start;
        snapshot = "{\"platform\":\"RUSTORE\",\"nativeMs\":" + nativeMs + "}";
    }

    // WebView runs JavascriptInterface calls on a separate thread.
    synchronized String take() {
        String result = snapshot;
        snapshot = PLATFORM;
        return result;
    }
}
