package com.example.helloandroid;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class StartupTimingTest {
    private final StartupTiming timing = new StartupTiming();

    @Test public void durationIsReturnedOnceAndStoreRemainsKnown() {
        timing.start(9000000000L);
        assertEquals("{\"platform\":\"RUSTORE\"}", timing.take());
        timing.beforeLoad(9000000310L);
        assertEquals("{\"platform\":\"RUSTORE\",\"nativeMs\":310}", timing.take());
        assertEquals("{\"platform\":\"RUSTORE\"}", timing.take());
    }

    @Test public void noSampleAfterRestoringActivityOrWaitingOffline() {
        timing.beforeLoad(30);
        assertEquals("{\"platform\":\"RUSTORE\"}", timing.take());
        timing.start(100);
        timing.cancel();
        timing.beforeLoad(60000);
        assertEquals("{\"platform\":\"RUSTORE\"}", timing.take());
    }

    @Test public void secondNavigationDropsUnreadData() {
        timing.start(10);
        timing.beforeLoad(150);
        timing.beforeLoad(200);
        assertEquals("{\"platform\":\"RUSTORE\"}", timing.take());
    }
}
