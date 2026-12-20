package racing.threads;

import racing.sync.SharedRaceState;

import java.util.Random;

/**
 * Separate background thread (Bonus Feature) that periodically changes dynamic weather
 * conditions (CLEAR, RAIN, FOG) and notifies shared race state safely using the mutex
 * and condition variable.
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
