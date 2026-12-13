package com.example.asyncprocessing.weather;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import javax.net.ssl.HttpsURLConnection;

/** Synchronous client. Use one instance per background request. */
public final class MeteoClient {
    private static final String PLACES_URL = "https://api.meteo.lt/v1/places";
    private final BooleanSupplier authorized;
    private volatile boolean cancelled;
    private volatile HttpsURLConnection active;

    public MeteoClient(String owner, Supplier<String> currentUid, BooleanSupplier verified) {
        authorized = () -> owner != null && verified.getAsBoolean() && owner.equals(currentUid.get());
    }

    public List<Place> places() throws IOException {
        List<Place> places = MeteoParser.places(get(PLACES_URL));
        checkAccess();
        return places;
    }

    public List<Forecast> forecast(String code) throws IOException {
        if (!MeteoParser.isPlaceCode(code)) {
            throw new IOException("Invalid place code");
        }
        List<Forecast> rows = MeteoParser.forecast(get(PLACES_URL + "/" + code + "/forecasts/long-term"));
        checkAccess();
        return rows;
    }

    public void cancel() {
        cancelled = true;
        HttpsURLConnection connection = active;
        if (connection != null) {
            connection.disconnect();
        }
    }

    void checkAccess() throws IOException {
        if (cancelled || Thread.currentThread().isInterrupted()) {
            throw new IOException("Request cancelled");
        }
        try {
            if (!authorized.getAsBoolean()) {
                throw new IOException("Sign-in required");
            }
        } catch (RuntimeException e) {
            throw new IOException("Could not verify sign-in", e);
        }
    }

    private String get(String url) throws IOException {
        checkAccess();
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        active = connection;
        try {
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            // Opening a URLConnection is lazy. Recheck just before the GET goes out.
            checkAccess();
            int status = connection.getResponseCode();
            if (status != HttpsURLConnection.HTTP_OK) {
                throw new IOException("Meteo.lt returned HTTP " + status);
            }
            try (Reader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                StringBuilder body = new StringBuilder();
                char[] buffer = new char[8192];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    if (cancelled) {
                        throw new IOException("Request cancelled");
                    }
                    body.append(buffer, 0, count);
                }
                return body.toString();
            }
        } finally {
            active = null;
            connection.disconnect();
        }
    }
}
