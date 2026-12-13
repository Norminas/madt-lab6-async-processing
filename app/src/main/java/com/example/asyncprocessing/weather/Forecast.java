package com.example.asyncprocessing.weather;

public final class Forecast {
    public final String timeUtc;
    public final double temperature;
    public final Double feelsLike;
    public final Double windSpeed;
    public final Double precipitation;
    public final String conditionCode;

    public Forecast(String timeUtc, double temperature, Double feelsLike, Double windSpeed,
                    Double precipitation, String conditionCode) {
        this.timeUtc = timeUtc;
        this.temperature = temperature;
        this.feelsLike = feelsLike;
        this.windSpeed = windSpeed;
        this.precipitation = precipitation;
        this.conditionCode = conditionCode;
    }
}
