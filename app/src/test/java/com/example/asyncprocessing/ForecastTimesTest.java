package com.example.asyncprocessing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.asyncprocessing.weather.Forecast;

import org.junit.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

public class ForecastTimesTest {
    private Forecast at(String time) {
        return new Forecast(time, 12, null, null, null, "");
    }

    @Test public void showsEarliestUpcomingPredictionFirst() {
        Forecast before = at("2026-03-30 23:00:00");
        Forecast now = at("2026-03-31 00:00:00");
        Forecast next = at("2026-03-31 01:00:00");
        long time = Instant.parse("2026-03-31T00:00:00Z").toEpochMilli();
        assertEquals(Arrays.asList(now, next), ForecastTimes.upcoming(Arrays.asList(next, before, now), time));
        assertTrue(ForecastTimes.upcoming(Collections.singletonList(before), time).isEmpty());
    }

    @Test public void refreshStartsExactlyWhenFirstPredictionStopsBeingUpcoming() {
        Forecast first = at("2026-03-31 00:00:00");
        long midnight = Instant.parse("2026-03-31T00:00:00Z").toEpochMilli();
        long now = midnight - 90_000;
        long delay = ForecastTimes.millisUntilRefresh(first, now);
        assertEquals(91_000, delay);
        assertEquals(1, ForecastTimes.upcoming(Collections.singletonList(first), now + delay - 1).size());
        assertTrue(ForecastTimes.upcoming(Collections.singletonList(first), now + delay).isEmpty());
    }

    @Test public void returningToAnExpiredForecastRequiresImmediateRefresh() {
        Forecast first = at("2026-12-13 12:00:00");
        long resumed = Instant.parse("2026-12-13T16:30:00Z").toEpochMilli();
        assertEquals(0, ForecastTimes.millisUntilRefresh(first, resumed));
    }

    @Test public void lithuanianTimeFollowsSummerAndWinterOffsets() {
        assertEquals("14:00", ForecastTimes.local(at("2026-12-13 12:00:00"), Locale.US, false));
        assertEquals("15:00", ForecastTimes.local(at("2026-07-13 12:00:00"), Locale.US, false));
    }
}
