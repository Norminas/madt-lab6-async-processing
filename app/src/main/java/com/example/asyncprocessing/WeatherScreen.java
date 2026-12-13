package com.example.asyncprocessing;

import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.asyncprocessing.databinding.WeatherBinding;
import com.example.asyncprocessing.weather.Forecast;
import com.example.asyncprocessing.weather.Place;

import org.maplibre.android.MapLibre;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class WeatherScreen implements DefaultLifecycleObserver {
    private final MainActivity activity;
    private final WeatherBinding ui;
    private final WeatherModel model;
    private final WeatherMap map;
    private final Runnable refreshForecast = this::refreshIfDue;
    private List<Place> shown;
    private Place focused;
    private boolean started;
    private boolean resumed;
    private boolean disposed;
    private boolean suggesting;

    WeatherScreen(MainActivity activity, ViewGroup content, WeatherModel model) {
        this.activity = activity;
        this.model = model;
        MapLibre.getInstance(activity);
        ui = WeatherBinding.inflate(activity.getLayoutInflater(), content, true);
        ui.map.onCreate(null);
        map = new WeatherMap(ui.map, this::select, () -> ui.mapError.setVisibility(View.VISIBLE));
        activity.getLifecycle().addObserver(this);

        ui.source.setMovementMethod(LinkMovementMethod.getInstance());
        ui.signOut.setOnClickListener(v -> {
            activity.hideKeyboard();
            model.signOut();
        });
        ui.retryMap.setOnClickListener(v -> {
            ui.mapError.setVisibility(View.GONE);
            map.retry();
        });
        ui.retryPlaces.setOnClickListener(v -> model.load(null));
        ui.retryForecast.setOnClickListener(v -> model.load(model.selected));
        ui.close.setOnClickListener(v -> model.closeForecast());
        ui.showAll.setOnClickListener(v -> {
            stopSearch();
            ui.query.setText("");
            ui.map.post(map::overview);
        });
        ui.suggestions.setOnItemClickListener((parent, view, index, id) -> select(model.matches.get(index)));
        ui.query.setText(model.query);
        ui.query.setOnClickListener(view -> {
            suggesting = true;
            showSuggestions();
        });
        ui.query.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            if (model.matches.size() == 1) select(model.matches.get(0));
            else {
                stopSearch();
                ui.map.post(map::overview);
            }
            return true;
        });
        ui.query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                suggesting = ui.query.hasFocus();
                model.search(s.toString());
            }
        });
    }

    private void stopSearch() {
        suggesting = false;
        ui.suggestions.setVisibility(View.GONE);
        ui.query.clearFocus();
        activity.hideKeyboard();
    }

    private void select(Place place) {
        stopSearch();
        model.load(place);
    }

    void render() {
        boolean hasPlace = model.selected != null;
        if (shown != model.matches) {
            shown = model.matches;
            map.show(shown);
            ui.placeCount.setText(activity.getString(R.string.number_places, shown.size()));
            showSuggestions();
        }
        ui.status.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        ui.statusText.setText(model.loading ? R.string.loading_places
                : model.failed ? R.string.places_error : R.string.no_matches);
        ui.retryPlaces.setVisibility(model.failed && !hasPlace ? View.VISIBLE : View.GONE);
        ui.placesProgress.setVisibility(model.loading && !hasPlace ? View.VISIBLE : View.GONE);
        ui.mapFooter.setVisibility(hasPlace ? View.GONE : View.VISIBLE);
        ui.forecastPanel.setVisibility(hasPlace ? View.VISIBLE : View.GONE);
        if (focused != model.selected) {
            focused = model.selected;
            if (focused == null) map.clearFocus();
            else {
                Place target = focused;
                ui.map.post(() -> {
                    if (focused == target) map.focus(target);
                });
            }
        }
        if (hasPlace) renderForecast();
        scheduleRefresh();
    }

    private void scheduleRefresh() {
        ui.forecastPanel.removeCallbacks(refreshForecast);
        if (!resumed || disposed || model.forecast.isEmpty()) return;
        long delay = ForecastTimes.millisUntilRefresh(model.forecast.get(0), System.currentTimeMillis());
        ui.forecastPanel.postDelayed(refreshForecast, delay);
    }

    private void refreshIfDue() {
        if (!resumed || disposed || model.forecast.isEmpty()) return;
        if (ForecastTimes.millisUntilRefresh(model.forecast.get(0), System.currentTimeMillis()) == 0) {
            model.load(model.selected);
        } else {
            scheduleRefresh();
        }
    }

    private void showSuggestions() {
        if (!suggesting || model.query.trim().isEmpty() || shown.isEmpty()) {
            ui.suggestions.setVisibility(View.GONE);
            return;
        }
        // ListView recycles rows even for a municipality containing hundreds of towns.
        ui.suggestions.setAdapter(new ArrayAdapter<Place>(activity, R.layout.result, shown) {
            @Override @NonNull public View getView(int position, View recycled, @NonNull ViewGroup parent) {
                TextView text = recycled == null
                        ? (TextView) activity.getLayoutInflater().inflate(R.layout.result, parent, false)
                        : (TextView) recycled;
                Place place = getItem(position);
                text.setText(place.municipality.isEmpty() ? place.name
                        : activity.getString(R.string.place_row, place.name, place.municipality));
                return text;
            }
        });
        ui.suggestions.setVisibility(View.VISIBLE);
    }

    private void renderForecast() {
        ui.city.setText(model.selected.name);
        ui.forecastPanel.scrollTo(0, 0);
        ui.retryForecast.setVisibility(model.failed ? View.VISIBLE : View.GONE);
        ui.forecastDetails.setVisibility(model.forecast.isEmpty() ? View.GONE : View.VISIBLE);
        if (model.forecast.isEmpty()) {
            ui.forecastTime.setText(model.failed ? R.string.forecast_error : R.string.loading_forecast);
            return;
        }

        Forecast first = model.forecast.get(0);
        Locale locale = activity.getResources().getConfiguration().getLocales().get(0);
        ui.forecastTime.setText(activity.getString(R.string.forecast_time, ForecastTimes.local(first, locale, true)));
        ui.temperature.setText(activity.getString(R.string.temperature, first.temperature));
        ui.condition.setText(condition(first.conditionCode));
        List<String> details = new ArrayList<>();
        if (first.feelsLike != null) details.add(activity.getString(R.string.feels_like, first.feelsLike));
        if (first.windSpeed != null) details.add(activity.getString(R.string.wind, first.windSpeed));
        if (first.precipitation != null) details.add(activity.getString(R.string.precip, first.precipitation));
        ui.metrics.setText(TextUtils.join(activity.getString(R.string.metric_separator), details));
        ui.hours.removeAllViews();
        ui.hoursScroll.scrollTo(0, 0);
        for (Forecast row : model.forecast.subList(0, Math.min(12, model.forecast.size()))) {
            TextView hour = (TextView) activity.getLayoutInflater().inflate(R.layout.hour, ui.hours, false);
            hour.setText(activity.getString(R.string.hourly, ForecastTimes.local(row, locale, false),
                    activity.getString(R.string.temperature, row.temperature)));
            ui.hours.addView(hour);
        }
    }

    private static int condition(String code) {
        switch (code) {
            case "clear": return R.string.clear;
            case "partly-cloudy": return R.string.partly_cloudy;
            case "cloudy-with-sunny-intervals": return R.string.sunny_intervals;
            case "cloudy": return R.string.cloudy;
            case "light-rain": return R.string.light_rain;
            case "rain": return R.string.rain;
            case "heavy-rain": return R.string.heavy_rain;
            case "thunder": return R.string.thunder;
            case "isolated-thunderstorms": return R.string.isolated_thunderstorms;
            case "thunderstorms": return R.string.thunderstorms;
            case "heavy-rain-with-thunderstorms": return R.string.heavy_thunderstorms;
            case "light-sleet": return R.string.light_sleet;
            case "sleet": return R.string.sleet;
            case "freezing-rain": return R.string.freezing_rain;
            case "hail": return R.string.hail;
            case "light-snow": return R.string.light_snow;
            case "snow": return R.string.snow;
            case "heavy-snow": return R.string.heavy_snow;
            case "fog": return R.string.fog;
            default: return R.string.unknown;
        }
    }

    @Override public void onStart(@NonNull LifecycleOwner owner) {
        ui.map.onStart();
        started = true;
    }

    @Override public void onResume(@NonNull LifecycleOwner owner) {
        ui.map.onResume();
        resumed = true;
        scheduleRefresh();
    }

    @Override public void onPause(@NonNull LifecycleOwner owner) {
        ui.forecastPanel.removeCallbacks(refreshForecast);
        ui.map.onPause();
        resumed = false;
    }

    @Override public void onStop(@NonNull LifecycleOwner owner) {
        ui.map.onStop();
        started = false;
    }

    @Override public void onDestroy(@NonNull LifecycleOwner owner) {
        dispose();
    }

    void lowMemory() {
        ui.map.onLowMemory();
    }

    void dispose() {
        if (disposed) return;
        disposed = true;
        ui.forecastPanel.removeCallbacks(refreshForecast);
        activity.getLifecycle().removeObserver(this);
        map.dispose();
        if (resumed) ui.map.onPause();
        if (started) ui.map.onStop();
        ui.map.onDestroy();
    }
}
