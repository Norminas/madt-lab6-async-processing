package com.example.asyncprocessing.weather;

import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class WeatherTest {
    @Test
    public void searchMatchesNamesAndMunicipalitiesAndPreservesOrder() {
        Place city = new Place("siauliai", "Šiauliai", "Šiaulių miesto savivaldybė", 55.93, 23.31);
        Place town = new Place("kursenai", "Kuršėnai", "Šiaulių rajono savivaldybė", 56.0, 22.93);
        List<Place> all = Arrays.asList(city, town);

        assertEquals(Collections.singletonList(city), Place.filter(all, "  Siauliai  "));
        assertEquals(Collections.singletonList(town), Place.filter(all, "KURS\u030cE\u0307NAI"));
        assertEquals(all, Place.filter(all, "SIAULIU"));
        assertEquals(all, Place.filter(all, "  "));
        assertTrue(Place.filter(all, "Kaunas").isEmpty());
    }

    @Test
    public void directoryKeepsUsableLithuanianPlaces() throws IOException {
        String row = "{\"code\":\"abromiskes\",\"name\":\"Abromiškės\",\"countryCode\":\"LT\","
                + "\"administrativeDivision\":\"Elektrėnų savivaldybė\","
                + "\"coordinates\":{\"latitude\":54.7825,\"longitude\":24.71032}}";
        String json = "[null,{},"
                + row.replace("LT", "LV") + ","
                + row.replace("54.7825", "91") + ","
                + row.replace("24.71032", "null") + ","
                + row.replace("abromiskes", "../bad") + ","
                + row + "]";

        List<Place> result = MeteoParser.places(json);
        assertEquals(1, result.size());
        Place place = result.get(0);
        assertEquals("abromiskes", place.code);
        assertEquals("Abromiškės", place.name);
        assertEquals("Elektrėnų savivaldybė", place.municipality);
        assertEquals(54.7825, place.latitude, 0.00001);
        assertEquals(24.71032, place.longitude, 0.00001);
    }

    @Test
    public void forecastKeepsValidRowsAndDistinguishesZeroFromMissingData() throws IOException {
        String json = "{\"forecastTimestamps\":["
                + "{\"forecastTimeUtc\":\"2026-02-30 12:00:00\",\"airTemperature\":0},"
                + "{\"forecastTimeUtc\":\"2026-12-13 13:00:00\",\"airTemperature\":null},"
                + "{\"forecastTimeUtc\":\"2026-12-13 14:00:00\",\"airTemperature\":-0.5,"
                + "\"feelsLikeTemperature\":-4.9,\"windSpeed\":4,\"totalPrecipitation\":0.2,"
                + "\"conditionCode\":\"light-snow\"},"
                + "{\"forecastTimeUtc\":\"2026-12-13 15:00:00\",\"airTemperature\":0,"
                + "\"windSpeed\":null,\"totalPrecipitation\":0,\"conditionCode\":null}]}";

        List<Forecast> result = MeteoParser.forecast(json);
        assertEquals(2, result.size());
        Forecast first = result.get(0);
        assertEquals("2026-12-13 14:00:00", first.timeUtc);
        assertEquals(-0.5, first.temperature, 0.001);
        assertEquals(-4.9, first.feelsLike, 0.001);
        assertEquals(4, first.windSpeed, 0.001);
        assertEquals(0.2, first.precipitation, 0.001);
        assertEquals("light-snow", first.conditionCode);
        Forecast second = result.get(1);
        assertEquals(0, second.temperature, 0.001);
        assertNull(second.feelsLike);
        assertNull(second.windSpeed);
        assertEquals(0, second.precipitation, 0.001);
        assertEquals("", second.conditionCode);
    }

    @Test
    public void invalidResponsesRaiseErrors() {
        assertThrows(IOException.class, () -> MeteoParser.places("not JSON"));
        assertThrows(IOException.class, () -> MeteoParser.places("[{}]"));
        assertThrows(IOException.class, () -> MeteoParser.forecast("{}"));
        assertThrows(IOException.class, () -> MeteoParser.forecast("{\"forecastTimestamps\":[]}"));
    }

    @Test
    public void bothEndpointsRequireSignInBeforeConnecting() {
        assertAccessDenied(new MeteoClient("owner", () -> null, () -> true));
    }

    @Test
    public void savedUserAloneCannotAuthorizeEitherEndpoint() {
        assertAccessDenied(new MeteoClient("owner", () -> "owner", () -> false));
    }

    @Test
    public void verifiedRequestLosesAccessWhenAccountChanges() throws IOException {
        AtomicReference<String> currentUid = new AtomicReference<>("owner");
        MeteoClient client = new MeteoClient("owner", currentUid::get, () -> true);
        client.checkAccess();
        currentUid.set("other");
        assertAccessDenied(client);
    }

    private static void assertAccessDenied(MeteoClient client) {
        IOException places = assertThrows(IOException.class, client::places);
        IOException forecast = assertThrows(IOException.class, () -> client.forecast("kaunas"));
        assertEquals("Sign-in required", places.getMessage());
        assertEquals("Sign-in required", forecast.getMessage());
    }

    @Test
    public void cancellationAndUnverifiableSignInBlockRequests() {
        MeteoClient cancelled = new MeteoClient("owner", () -> "owner", () -> true);
        cancelled.cancel();
        assertEquals("Request cancelled", assertThrows(IOException.class, cancelled::places).getMessage());

        IllegalStateException failure = new IllegalStateException("Unavailable session");
        MeteoClient unknown = new MeteoClient("owner", () -> { throw failure; }, () -> true);
        assertSame(failure, assertThrows(IOException.class, unknown::places).getCause());
    }
}
