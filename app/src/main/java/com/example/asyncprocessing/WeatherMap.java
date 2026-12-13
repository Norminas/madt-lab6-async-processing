package com.example.asyncprocessing;

import static org.maplibre.android.style.expressions.Expression.has;
import static org.maplibre.android.style.layers.PropertyFactory.circleColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleRadius;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor;
import static org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth;
import static org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap;
import static org.maplibre.android.style.layers.PropertyFactory.textColor;
import static org.maplibre.android.style.layers.PropertyFactory.textField;
import static org.maplibre.android.style.layers.PropertyFactory.textFont;
import static org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement;
import static org.maplibre.android.style.layers.PropertyFactory.textSize;

import android.graphics.Color;
import android.graphics.PointF;
import android.graphics.RectF;

import com.example.asyncprocessing.weather.Place;

import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonOptions;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Renders the current search results. The screen owns the MapView lifecycle. */
final class WeatherMap {
    private static final String STYLE = "https://tiles.openfreemap.org/styles/liberty";
    private static final String PLACES = "weather-places";
    private static final String CLUSTERS = "weather-clusters";
    private static final String HIGHLIGHT = "weather-highlight";
    private static final String CODE = "code";
    private static final String COUNT = "point_count";
    private static final int CLUSTER_MAX_ZOOM = 11;

    private final MapView view;
    private final Consumer<Place> selected;
    private final Map<String, Place> matches = new HashMap<>();
    private final MapLibreMap.OnMapClickListener clickListener = this::onTap;
    private final MapView.OnDidFailLoadingMapListener failureListener;
    private MapLibreMap map;
    private GeoJsonSource points;
    private GeoJsonSource highlight;
    private Place focused;
    private boolean disposed;

    WeatherMap(MapView view, Consumer<Place> selected, Runnable onError) {
        this.view = view;
        this.selected = selected;
        failureListener = message -> {
            if (!disposed) onError.run();
        };
        view.addOnDidFailLoadingMapListener(failureListener);
        view.getMapAsync(ready -> {
            if (disposed) return;
            map = ready;
            map.getUiSettings().setAttributionEnabled(true);
            map.addOnMapClickListener(clickListener);
            if (focused == null) overview();
            retry();
        });
    }

    void clearFocus() {
        focused = null;
        if (highlight != null) {
            highlight.setGeoJson(FeatureCollection.fromFeatures(Collections.emptyList()));
        }
    }

    void overview() {
        if (map == null || disposed) return;
        LatLngBounds lithuania = LatLngBounds.from(56.46, 26.84, 53.89, 20.93);
        int padding = Math.round(16 * view.getResources().getDisplayMetrics().density);
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(lithuania, padding));
    }

    void retry() {
        if (disposed || map == null) return;
        // Changing styles detaches all native sources. Keep only the latest search state.
        points = null;
        highlight = null;
        map.setStyle(STYLE, this::onStyleLoaded);
    }

    private void onStyleLoaded(Style style) {
        if (disposed) return;
        GeoJsonOptions options = new GeoJsonOptions().withCluster(true)
                .withClusterRadius(42).withClusterMaxZoom(CLUSTER_MAX_ZOOM);
        points = new GeoJsonSource(PLACES, features(), options);
        style.addSource(points);
        style.addLayer(new CircleLayer(PLACES, PLACES)
                .withFilter(has(CODE))
                .withProperties(circleColor(0xFF007563), circleRadius(7f),
                        circleStrokeColor(Color.WHITE), circleStrokeWidth(2f)));
        style.addLayer(new CircleLayer(CLUSTERS, PLACES)
                .withFilter(has(COUNT))
                .withProperties(circleColor(0xFF13345B), circleRadius(17f),
                        circleStrokeColor(Color.WHITE), circleStrokeWidth(2f)));
        style.addLayer(new SymbolLayer("weather-counts", PLACES)
                .withFilter(has(COUNT))
                .withProperties(textField(Expression.toString(Expression.get(COUNT))),
                        textFont(new String[]{"Noto Sans Bold"}), textColor(Color.WHITE),
                        textSize(12f), textAllowOverlap(true), textIgnorePlacement(true)));

        // Keep the selected point visible even when the user zooms back out to a cluster.
        highlight = new GeoJsonSource(HIGHLIGHT);
        style.addSource(highlight);
        style.addLayer(new CircleLayer(HIGHLIGHT, HIGHLIGHT)
                .withProperties(circleColor(0xFFFF832B), circleRadius(10f),
                        circleStrokeColor(Color.WHITE), circleStrokeWidth(3f)));
        if (focused != null) focus(focused);
    }

    void show(List<Place> places) {
        if (disposed) return;
        matches.clear();
        for (Place place : places) matches.put(place.code, place);
        if (points != null) points.setGeoJson(features());
        if (focused != null && !matches.containsKey(focused.code)) {
            clearFocus();
        }
    }

    private FeatureCollection features() {
        List<Feature> results = new ArrayList<>(matches.size());
        for (Place place : matches.values()) results.add(feature(place));
        return FeatureCollection.fromFeatures(results);
    }

    private static Feature feature(Place place) {
        Feature feature = Feature.fromGeometry(Point.fromLngLat(place.longitude, place.latitude));
        feature.addStringProperty(CODE, place.code);
        return feature;
    }

    void focus(Place place) {
        if (disposed) return;
        focused = place;
        if (highlight == null) return;
        highlight.setGeoJson(feature(place));
        LatLng target = new LatLng(place.latitude, place.longitude);
        double zoom = Math.max(map.getCameraPosition().zoom, CLUSTER_MAX_ZOOM + 1);
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(target, zoom), 450);
    }

    private boolean onTap(LatLng location) {
        if (disposed || points == null) return false;
        PointF tap = map.getProjection().toScreenLocation(location);
        float margin = 12 * view.getResources().getDisplayMetrics().density;
        RectF area = new RectF(tap.x - margin, tap.y - margin, tap.x + margin, tap.y + margin);
        // Prefer the closest marker when several share the enlarged touch target.
        Feature nearest = null;
        LatLng center = null;
        double best = Double.MAX_VALUE;
        for (Feature hit : map.queryRenderedFeatures(area, PLACES, CLUSTERS, HIGHLIGHT)) {
            if (!(hit.geometry() instanceof Point)) continue;
            Point point = (Point) hit.geometry();
            LatLng position = new LatLng(point.latitude(), point.longitude());
            PointF pixel = map.getProjection().toScreenLocation(position);
            double distance = Math.hypot(pixel.x - tap.x, pixel.y - tap.y);
            if (distance < best) {
                nearest = hit;
                center = position;
                best = distance;
            }
        }
        if (nearest == null) return false;
        if (nearest.hasProperty(COUNT)) {
            double zoom = Math.max(map.getCameraPosition().zoom + 1,
                    points.getClusterExpansionZoom(nearest));
            map.easeCamera(CameraUpdateFactory.newLatLngZoom(center, zoom), 350);
            return true;
        }
        // A rendered marker can briefly belong to the previous search result.
        Place place = matches.get(nearest.getStringProperty(CODE));
        if (place == null) return false;
        selected.accept(place);
        return true;
    }

    void dispose() {
        disposed = true;
        view.removeOnDidFailLoadingMapListener(failureListener);
        if (map != null) map.removeOnMapClickListener(clickListener);
    }
}
