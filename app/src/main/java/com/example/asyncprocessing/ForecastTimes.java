package com.example.asyncprocessing;

import com.example.asyncprocessing.weather.Forecast;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

final class ForecastTimes {
    private ForecastTimes() {}

    private static SimpleDateFormat utc() {
        SimpleDateFormat result = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        result.setTimeZone(TimeZone.getTimeZone("UTC"));
        return result;
    }

    static List<Forecast> upcoming(List<Forecast> rows, long now) {
        // Meteo.lt includes a few past hours. Show the next available prediction first.
        String earliest = utc().format(new Date(now));
        List<Forecast> next = new ArrayList<>();
        for (Forecast row : rows) {
            if (row.timeUtc.compareTo(earliest) >= 0) next.add(row);
        }
        next.sort(Comparator.comparing(row -> row.timeUtc));
        return next;
    }

    private static Date predictionTime(Forecast row) {
        return utc().parse(row.timeUtc, new ParsePosition(0));
    }

    static long millisUntilRefresh(Forecast first, long now) {
        // upcoming() includes the prediction throughout its timestamp's whole second.
        return Math.max(0L, predictionTime(first).getTime() + 1000L - now);
    }

    static String local(Forecast row, Locale locale, boolean includeDate) {
        SimpleDateFormat output = new SimpleDateFormat(includeDate ? "EEE, MMM d · HH:mm" : "HH:mm", locale);
        output.setTimeZone(TimeZone.getTimeZone("Europe/Vilnius"));
        return output.format(predictionTime(row));
    }
}
