package racing.model;

/**
 * Represents the execution state of a car thread during the race.
 *
 * @author Mohamed Abdelrahman (ID: 24100448)
 */
public enum CarStatus {
    WAITING("WAITING"),
    RUNNING("RUNNING"),
    FINISHED("FINISHED"),
    BLOCKED("BLOCKED");

    private final String label;

    CarStatus(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
