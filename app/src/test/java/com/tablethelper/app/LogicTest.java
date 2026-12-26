package com.tablethelper.app;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class LogicTest {
    @Test public void everySegmentSurvivesRoundTrip() {
        for (int max : new int[]{10, 15, 25, 30, 100})
            for (int s = 0; s <= 10; s++)
                assertEquals("max " + max, s, Logic.toSegment(Logic.toIndex(s, max), max));
    }
    @Test public void quietButAudibleIsNotShownAsSilent() { assertEquals(1, Logic.toSegment(1, 100)); }
    @Test public void outOfRangeIsClamped() {
        assertEquals(15, Logic.toIndex(11, 15));
        assertEquals(0, Logic.toIndex(-1, 15));
    }
    @Test public void warnsOncePerThreshold() {
        int fired = 0, alerts = 0;
        for (int l = 30; l >= 0; l--) {
            int n = Logic.nextFired(l, false, 20, 10, fired);
            if (n > fired) alerts++;
            fired = n;
        }
        assertEquals(2, alerts);
    }
    @Test public void jumpOverFirstThresholdWarnsOnce() { assertEquals(2, Logic.nextFired(7, false, 20, 10, 0)); }
    @Test public void smallBounceDoesNotRepeat() { assertEquals(1, Logic.nextFired(22, false, 20, 10, 1)); }
    @Test public void chargingResets() { assertEquals(0, Logic.nextFired(15, true, 20, 10, 1)); }
    @Test public void advice() {
        assertEquals(25, Logic.suggestedFirst(14, 20));
        assertEquals(0, Logic.suggestedFirst(3, 20));
        assertEquals(0, Logic.suggestedFirst(80, 20));
        assertEquals(0, Logic.suggestedFirst(-1, 20));
    }
}
