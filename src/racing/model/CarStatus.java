package racing.model;

/**
 * Possible states of a car thread during the race.
 *
 * @author Mahmoud Abdelrahman Ahmed (ID: 24100448)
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
