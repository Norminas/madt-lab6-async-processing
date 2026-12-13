package com.example.asyncprocessing.weather;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Place {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    public final String code;
    public final String name;
    public final String municipality;
    public final double latitude;
    public final double longitude;

    // Normalize the directory only once, since filtering runs on every keystroke.
    private final String searchName;
    private final String searchMunicipality;

    public Place(String code, String name, String municipality, double latitude, double longitude) {
        this.code = code;
        this.name = name;
        this.municipality = municipality;
        this.latitude = latitude;
        this.longitude = longitude;
        searchName = normalize(name);
        searchMunicipality = normalize(municipality);
    }

    public static List<Place> filter(List<Place> all, String query) {
        String term = normalize(query.trim());
        List<Place> matches = new ArrayList<>();
        for (Place place : all) {
            if (place.searchName.contains(term) || place.searchMunicipality.contains(term)) {
                matches.add(place);
            }
        }
        return matches;
    }

    private static String normalize(String text) {
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return MARKS.matcher(decomposed).replaceAll("");
    }
}
