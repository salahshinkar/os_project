package racing.model;

/**
 * Dynamic weather conditions (Bonus Feature) that affect car movement speed.
 *
 * @author Salah Saber (ID: 24102100)
 */
public enum WeatherType {
    CLEAR("Clear Sky", 1.00, "Normal grip (100% speed)"),
    RAIN("Heavy Rain", 0.75, "Wet track (75% speed)"),
    FOG("Dense Fog", 0.85, "Low visibility (85% speed)");

    private final String displayName;
    private final double speedMultiplier;
    private final String description;

    WeatherType(String displayName, double speedMultiplier, String description) {
        this.displayName = displayName;
        this.speedMultiplier = speedMultiplier;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public String getDescription() {
        return description;
    }
}
