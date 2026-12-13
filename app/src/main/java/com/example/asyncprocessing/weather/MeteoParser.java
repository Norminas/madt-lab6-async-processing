package com.example.asyncprocessing.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

final class MeteoParser {
    private static final Pattern PLACE_CODE = Pattern.compile("[a-z0-9-]+");

    private MeteoParser() {}

    static boolean isPlaceCode(String code) {
        return code != null && PLACE_CODE.matcher(code).matches();
    }

    static List<Place> places(String json) throws IOException {
        JSONArray rows;
        try {
            rows = new JSONArray(json);
        } catch (JSONException e) {
            throw new IOException("Invalid place list", e);
        }

        List<Place> result = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            // The directory also includes towns in neighboring countries.
            if (row == null || !"LT".equals(row.opt("countryCode"))) {
                continue;
            }
            String code = text(row, "code");
            String name = text(row, "name");
            JSONObject coordinates = row.optJSONObject("coordinates");
            if (!isPlaceCode(code) || name.isEmpty() || coordinates == null) {
                continue;
            }
            Double latitude = number(coordinates, "latitude");
            Double longitude = number(coordinates, "longitude");
            if (latitude == null || longitude == null || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                continue;
            }
            result.add(new Place(code, name, text(row, "administrativeDivision"), latitude, longitude));
        }
        if (result.isEmpty()) {
            throw new IOException("No usable Lithuanian places");
        }
        return result;
    }

    static List<Forecast> forecast(String json) throws IOException {
        JSONArray rows;
        try {
            rows = new JSONObject(json).getJSONArray("forecastTimestamps");
        } catch (JSONException e) {
            throw new IOException("Invalid forecast data", e);
        }

        SimpleDateFormat utc = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        utc.setLenient(false);
        List<Forecast> result = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) {
                continue;
            }
            String time = text(row, "forecastTimeUtc");
            Date parsed = utc.parse(time, new ParsePosition(0));
            Double temperature = number(row, "airTemperature");
            if (parsed == null || !time.equals(utc.format(parsed)) || temperature == null) {
                continue;
            }
            result.add(new Forecast(time, temperature, number(row, "feelsLikeTemperature"),
                    number(row, "windSpeed"), number(row, "totalPrecipitation"), text(row, "conditionCode")));
        }
        if (result.isEmpty()) {
            throw new IOException("No usable forecast timestamps");
        }
        return result;
    }

    private static String text(JSONObject row, String key) {
        Object value = row.opt(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static Double number(JSONObject row, String key) {
        Object value = row.opt(key);
        if (!(value instanceof Number)) {
            return null;
        }
        double number = ((Number) value).doubleValue();
        return Double.isFinite(number) ? number : null;
    }
}
