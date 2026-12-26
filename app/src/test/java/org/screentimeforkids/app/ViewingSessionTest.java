package org.screentimeforkids.app;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.screentimeforkids.app.ViewingSession.State.*;

public class ViewingSessionTest {
    private static final int MIN = 60_000;
    private static final int START = 420 * MIN;
    private static final int BED = 1260 * MIN;
    private static final long WALL = 1_800_000_000_000L;
    private final ViewingSession.Rules rules = new ViewingSession.Rules(420, 1260, 120, 60, 15);
    private ViewingSession session = new ViewingSession("today", 0, 0, 0, "today");

    private ViewingSession.State tick(int time) {
        return session.update("today", time, time, WALL + time, true, true, rules);
    }

    @Test public void onlySameDayOrderedTimesAreAllowed() {
        assertTrue(ViewingSession.Rules.validWindow(0, 1439));
        assertFalse(ViewingSession.Rules.validWindow(-1, 60));
        assertFalse(ViewingSession.Rules.validWindow(60, 1440));
        assertFalse(ViewingSession.Rules.validWindow(60, 60));
        assertFalse(ViewingSession.Rules.validWindow(120, 60));
    }

    @Test public void firstTickIsFreeAndStartIsInclusive() {
        assertEquals(BEFORE_START, tick(START - 1));
        assertEquals(WATCHING, tick(START));
        assertEquals(0, session.todayMs());
        assertEquals(WATCHING, tick(START + 1400));
        assertEquals(1400, session.todayMs());
    }

    @Test public void delayedTickDoesNotChargePastBedtime() {
        assertEquals(WATCHING, tick(BED - 1500));
        assertEquals(BEDTIME, tick(BED + 6300));
        assertEquals(1500, session.todayMs());
        assertEquals(0, session.continuousMs());
    }

    @Test public void lightWaitsForScreenAndPausesAccountingUntilConfirmed() {
        session = new ViewingSession("", 0, 0, 0, "");
        assertEquals(BEFORE_START, tick(START - 1));
        assertEquals(PAUSED, session.update("today", START, START, WALL + START, false, true, rules));
        assertEquals(LIGHT_PROMPT, tick(START + MIN));
        assertEquals(LIGHT_PROMPT, tick(START + 2 * MIN));
        assertEquals(0, session.todayMs());
        session.confirmLight();
        assertEquals(WATCHING, tick(START + 2 * MIN));
        tick(START + 3 * MIN);
        assertEquals(MIN, session.todayMs());
        session = new ViewingSession(session.day(), session.todayMs(), session.continuousMs(),
                session.restUntil(), session.lightConfirmedDay());
        assertEquals(WATCHING, tick(START + 10 * MIN));
        assertEquals(MIN, session.todayMs());
    }

    @Test public void screenOffAndUnselectedAppsPauseBothCounters() {
        tick(START);
        assertEquals(PAUSED, session.update("today", START + 500, START + 500, WALL + START + 500,
                true, false, rules));
        assertEquals(PAUSED, session.update("today", START + MIN, START + MIN, WALL + START + MIN,
                false, true, rules));
        assertEquals(WATCHING, tick(START + 3 * MIN));
        tick(START + 3 * MIN + 750);
        assertEquals(1250, session.todayMs());
        assertEquals(1250, session.continuousMs());
    }

    @Test public void restRequiresConfirmationAndKeepsDailyTotal() {
        tick(START);
        int rest = START + 60 * MIN;
        assertEquals(REST, tick(rest));
        assertEquals(WALL + rest + 15 * MIN, session.restUntil());
        assertEquals(REST, tick(rest + 16 * MIN));
        session.finishRest();
        assertEquals(WATCHING, tick(rest + 16 * MIN));
        assertEquals(0, session.continuousMs());
        assertEquals(60 * MIN, session.todayMs());
        assertEquals(DAILY_LIMIT, tick(rest + 76 * MIN));
    }

    @Test public void dailyLimitWinsWhenBothLimitsAreReached() {
        session = new ViewingSession("today", 119 * MIN, 59 * MIN, 0, "today");
        tick(START);
        assertEquals(DAILY_LIMIT, tick(START + MIN + 200));
        assertEquals(120 * MIN, session.todayMs());
        assertEquals(0, session.restUntil());
        assertEquals(BEDTIME, tick(BED));
    }

    @Test public void zeroAllowanceBlocksImmediately() {
        ViewingSession.Rules zero = new ViewingSession.Rules(420, 1260, 0, 30, 10);
        assertEquals(DAILY_LIMIT, session.update("today", START, START, WALL + START, true, true, zero));
    }

    @Test public void restoredRestEndsAtBedtimeAndNewDayResetsUsageAndLight() {
        session = new ViewingSession("today", 60 * MIN, 60 * MIN, WALL + BED + MIN, "today");
        assertEquals(REST, tick(BED - 1));
        assertEquals(BEDTIME, tick(BED));
        assertEquals(0, session.restUntil());
        assertEquals(BEFORE_START, session.update("tomorrow", 0, BED + 1, WALL + BED + 1, true, true, rules));
        assertEquals(0, session.todayMs());
        assertEquals(LIGHT_PROMPT, session.update("tomorrow", START, BED + START, WALL + BED + START,
                true, true, rules));
    }

    @Test public void earlyAccessLastsUntilStartWithoutChargingEitherCounter() {
        int unlockAt = START - 30 * MIN;
        assertEquals(BEFORE_START, tick(unlockAt));
        session.unlock(unlockAt);
        assertEquals(PAUSED, tick(unlockAt + 5 * MIN));
        assertTrue(session.earlyAccess());
        assertEquals(PAUSED, tick(START - 1));
        assertEquals(WATCHING, tick(START));
        assertFalse(session.temporarilyUnlocked());
        assertEquals(0, session.todayMs());
        assertEquals(0, session.continuousMs());
        tick(START + 1000);
        assertEquals(1000, session.todayMs());
        assertEquals(1000, session.continuousMs());
    }

    @Test public void earlyAccessSurvivesScreenOffButStillRequiresLightAtStart() {
        session = new ViewingSession("today", 0, 0, 0, "");
        tick(0);
        session.unlock(0);
        assertEquals(PAUSED, session.update("today", MIN, MIN, WALL + MIN, false, false, rules));
        assertEquals(PAUSED, tick(START - 1));
        assertEquals(LIGHT_PROMPT, tick(START));
        assertFalse(session.earlyAccess());
        session.confirmLight();
        assertEquals(WATCHING, tick(START + MIN));
        assertEquals(0, session.todayMs());
    }

    @Test public void earlyAccessEndsAtUpdatedStartAndDoesNotReturnIfClockMovesBack() {
        tick(0);
        session.unlock(0);
        assertEquals(PAUSED, tick(10 * MIN));
        ViewingSession.Rules earlier = new ViewingSession.Rules(30, 1260, 120, 60, 15);
        assertEquals(WATCHING, session.update("today", 30 * MIN, 30 * MIN, WALL + 30 * MIN,
                true, true, earlier));
        assertFalse(session.earlyAccess());
        assertEquals(BEFORE_START, session.update("today", 29 * MIN, 30 * MIN, WALL + 29 * MIN,
                true, true, earlier));
    }

    @Test public void earlyAccessDoesNotCarryOverToTomorrow() {
        tick(0);
        session.unlock(0);
        assertEquals(PAUSED, tick(10 * MIN));
        assertEquals(BEFORE_START, session.update("tomorrow", 0, 1440 * MIN, WALL + 1440 * MIN,
                true, true, rules));
        assertFalse(session.temporarilyUnlocked());
    }

    @Test public void earlyAccessCannotBypassDailyLimitAtStart() {
        session = new ViewingSession("today", 120 * MIN, 0, 0, "today");
        tick(0);
        session.unlock(0);
        assertEquals(PAUSED, tick(START - 1));
        assertEquals(DAILY_LIMIT, tick(START));
        assertFalse(session.temporarilyUnlocked());
        assertEquals(120 * MIN, session.todayMs());
    }

    @Test public void dailyAndBedtimeOverridesStillExpireAfterFiveMinutes() {
        session = new ViewingSession("today", 120 * MIN, 0, 0, "today");
        assertEquals(DAILY_LIMIT, tick(START));
        session.unlock(START);
        assertEquals(PAUSED, tick(START + 5 * MIN - 1));
        assertFalse(session.earlyAccess());
        assertEquals(DAILY_LIMIT, tick(START + 5 * MIN));
        assertEquals(BEDTIME, tick(BED));
        session.unlock(BED);
        assertEquals(PAUSED, tick(BED + 5 * MIN - 1));
        assertFalse(session.earlyAccess());
        assertEquals(BEDTIME, tick(BED + 5 * MIN));
        assertEquals(120 * MIN, session.todayMs());
    }

    @Test public void updatedSettingsApplyWithoutRestarting() {
        tick(START);
        tick(START + 10 * MIN);
        ViewingSession.Rules shortened = new ViewingSession.Rules(420, 1260, 5, 60, 15);
        int now = START + 10 * MIN;
        assertEquals(DAILY_LIMIT, session.update("today", now, now, WALL + now, true, true, shortened));
        assertEquals(WATCHING, tick(now));
    }
}
