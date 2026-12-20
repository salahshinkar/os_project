package racing.model;

/**
 * Represents special zones placed along the track (Bonus Feature):
 * - BOOST: Increases car movement for a short duration.
 * - OBSTACLE: Slows down the car or temporarily blocks it for the next turn.
 *
 * @author Salah Saber (ID: 24102100)
 */
public class TrackZone {

    public enum ZoneType {
        BOOST,
        OBSTACLE
    }

    private final int startPos;
    private final int endPos;
    private final ZoneType type;
    private final String name;

    public TrackZone(int startPos, int endPos, ZoneType type, String name) {
        this.startPos = startPos;
        this.endPos = endPos;
        this.type = type;
        this.name = name;
    }

    public boolean contains(int position) {
        return position >= startPos && position <= endPos;
    }

    public int getStartPos() {
        return startPos;
    }

    public int getEndPos() {
        return endPos;
    }

    public ZoneType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return String.format("%s [%s: %d-%d units]", name, type, startPos, endPos);
    }
}
