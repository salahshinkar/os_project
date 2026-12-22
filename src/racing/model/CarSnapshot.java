package racing.model;

/**
 * Thread-safe immutable snapshot of a single car's state at a point in time,
 * used by the Console Renderer, Swing GUI, and Verification Test Suite.
 *
 * @author Mahmoud Abdelrahman Ahmed (ID: 24100448)
 */
public class CarSnapshot {
    private final int id;
    private final String name;
    private final int baseSpeed;
    private final int position;
    private final CarStatus status;
    private final int turnsTaken;
    private final int finishRank; // 0 if not finished yet, 1 for 1st, 2 for 2nd, etc.
    private final int boostTurnsRemaining;
    private final int blockedTurnsRemaining;
    private final String lastEvent;

    public CarSnapshot(
            int id,
            String name,
            int baseSpeed,
            int position,
            CarStatus status,
            int turnsTaken,
            int finishRank,
            int boostTurnsRemaining,
            int blockedTurnsRemaining,
            String lastEvent) {
        this.id = id;
        this.name = name;
        this.baseSpeed = baseSpeed;
        this.position = position;
        this.status = status;
        this.turnsTaken = turnsTaken;
        this.finishRank = finishRank;
        this.boostTurnsRemaining = boostTurnsRemaining;
        this.blockedTurnsRemaining = blockedTurnsRemaining;
        this.lastEvent = lastEvent;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getBaseSpeed() {
        return baseSpeed;
    }

    public int getPosition() {
        return position;
    }

    public CarStatus getStatus() {
        return status;
    }

    public int getTurnsTaken() {
        return turnsTaken;
    }

    public int getFinishRank() {
        return finishRank;
    }

    public int getBoostTurnsRemaining() {
        return boostTurnsRemaining;
    }

    public int getBlockedTurnsRemaining() {
        return blockedTurnsRemaining;
    }

    public String getLastEvent() {
        return lastEvent;
    }
}
