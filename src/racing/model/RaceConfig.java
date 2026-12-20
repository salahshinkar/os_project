package racing.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Holds immutable race setup parameters.
 *
 * Time Quantum Measurement Definition:
 * The time quantum is measured in discrete Simulation Steps (1 step = stepDelayMs milliseconds).
 * During one granted Round-Robin turn, a car executes for {@code timeQuantum} simulation steps.
 * In each simulation step, the car advances by its effective speed (in distance units/step)
 * and sleeps for {@code stepDelayMs} ms to simulate CPU/track execution time.
 *
 * @author Ahmed Abdalwahed (ID: 24102305)
 */
public class RaceConfig {
    private final int finishLineDistance;
    private final int timeQuantum;
    private final long stepDelayMs;
    private final boolean bonusFeaturesEnabled;
    private final List<TrackZone> trackZones;

    public RaceConfig(int finishLineDistance, int timeQuantum, long stepDelayMs, boolean bonusFeaturesEnabled) {
        if (finishLineDistance <= 0) {
            throw new IllegalArgumentException("Finish-line distance must be positive.");
        }
        if (timeQuantum <= 0) {
            throw new IllegalArgumentException("Time quantum must be at least 1 simulation step.");
        }
        if (stepDelayMs < 0) {
            throw new IllegalArgumentException("Step delay cannot be negative.");
        }
        this.finishLineDistance = finishLineDistance;
        this.timeQuantum = timeQuantum;
        this.stepDelayMs = stepDelayMs;
        this.bonusFeaturesEnabled = bonusFeaturesEnabled;
        this.trackZones = bonusFeaturesEnabled
                ? createDefaultZones(finishLineDistance)
                : Collections.emptyList();
    }

    private static List<TrackZone> createDefaultZones(int finishDistance) {
        List<TrackZone> zones = new ArrayList<>();
        if (finishDistance >= 40) {
            int boost1Start = Math.max(10, finishDistance / 5);
            zones.add(new TrackZone(boost1Start, boost1Start + 5, TrackZone.ZoneType.BOOST, "Nitro Pad A"));

            int obs1Start = Math.max(22, (finishDistance * 2) / 5);
            zones.add(new TrackZone(obs1Start, obs1Start + 4, TrackZone.ZoneType.OBSTACLE, "Oil Slick"));

            int boost2Start = Math.max(35, (finishDistance * 3) / 5);
            zones.add(new TrackZone(boost2Start, boost2Start + 5, TrackZone.ZoneType.BOOST, "Turbo Strip B"));

            int obs2Start = Math.max(48, (finishDistance * 4) / 5);
            if (obs2Start + 3 < finishDistance) {
                zones.add(new TrackZone(obs2Start, obs2Start + 3, TrackZone.ZoneType.OBSTACLE, "Debris Hazard"));
            }
        }
        return Collections.unmodifiableList(zones);
    }

    public int getFinishLineDistance() {
        return finishLineDistance;
    }

    public int getTimeQuantum() {
        return timeQuantum;
    }

    public long getStepDelayMs() {
        return stepDelayMs;
    }

    public long getTotalQuantumMillis() {
        return timeQuantum * stepDelayMs;
    }

    public boolean isBonusFeaturesEnabled() {
        return bonusFeaturesEnabled;
    }

    public List<TrackZone> getTrackZones() {
        return trackZones;
    }
}
