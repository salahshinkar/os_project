package racing.threads;

import racing.sync.SharedRaceState;

import java.util.Random;

/**
 * Background thread (bonus) that periodically switches weather between CLEAR, RAIN, and FOG.
 *
 * @author Salah Saber (ID: 24102100)
 */
public class WeatherThread implements Runnable {

    private final SharedRaceState raceState;
    private final long updateIntervalMs;
    private final Random random;

    public WeatherThread(SharedRaceState raceState, long updateIntervalMs, long seed) {
        this.raceState = raceState;
        this.updateIntervalMs = Math.max(100L, updateIntervalMs);
        this.random = new Random(seed);
    }

    @Override
    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted() && !raceState.isRaceOver()) {
                boolean keepRunning = raceState.waitAndChangeWeather(updateIntervalMs, random);
                if (!keepRunning) {
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
