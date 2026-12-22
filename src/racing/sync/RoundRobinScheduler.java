package racing.sync;

import racing.model.RaceConfig;
import racing.threads.CarTask;
import racing.threads.WeatherThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Runs the Round-Robin scheduler on the caller thread (main thread).
 * Starts one thread per car (and WeatherThread when bonus is enabled),
 * cycles through unfinished cars granting one time quantum each, and
 * joins all spawned threads when the race finishes or is stopped.
 *
 * @author Ahmed Abdalwahed (ID: 24102305)
 */
public class RoundRobinScheduler {

    private final SharedRaceState raceState;
    private final List<Thread> carThreads = new ArrayList<>();
    private Thread weatherThread = null;
    private final long baseSeed;

    public RoundRobinScheduler(SharedRaceState raceState) {
        this(raceState, System.currentTimeMillis());
    }

    public RoundRobinScheduler(SharedRaceState raceState, long baseSeed) {
        this.raceState = raceState;
        this.baseSeed = baseSeed;
    }

    /**
     * Runs the complete race lifecycle on the caller thread (the main thread).
     */
    public void runRace() {
        RaceConfig config = raceState.getConfig();
        int carCount = raceState.getCarCount();

        // Step 1: Create and start one Thread per car
        carThreads.clear();
        for (int i = 0; i < carCount; i++) {
            CarTask task = new CarTask(i, raceState, baseSeed + (i * 997L));
            Thread carThread = new Thread(task, "CarThread-" + (i + 1));
            carThreads.add(carThread);
            carThread.start();
        }

        // Start optional Weather Update Thread if bonus features are enabled
        if (config.isBonusFeaturesEnabled()) {
            long weatherInterval = Math.max(250L, config.getTotalQuantumMillis() * 2 + 100L);
            WeatherThread weatherTask = new WeatherThread(raceState, weatherInterval, baseSeed + 500L);
            weatherThread = new Thread(weatherTask, "WeatherUpdateThread");
            weatherThread.start();
        }

        // Step 2: Main thread executes the Round-Robin cyclic scheduling loop
        int cycle = 1;
        try {
            while (!raceState.isRaceOver()) {
                raceState.notifyCycleStarted(cycle);

                for (int carIdx = 0; carIdx < carCount; carIdx++) {
                    if (raceState.isRaceOver()) {
                        break;
                    }

                    SharedRaceState.TurnGrantResult result = raceState.tryGrantTurn(carIdx, cycle);
                    if (result == SharedRaceState.TurnGrantResult.RACE_OVER) {
                        break;
                    } else if (result == SharedRaceState.TurnGrantResult.GRANTED) {
                        // Wait until the active car finishes its time quantum
                        raceState.waitForTurnCompletion();
                    }
                    // If SKIPPED_FINISHED, immediately move to next car in cyclic order
                }
                cycle++;
            }
        } catch (InterruptedException e) {
            raceState.stopRace();
            Thread.currentThread().interrupt();
        } finally {
            // Step 3: Ensure all waiting threads wake up and join safely
            joinAllThreads();
        }
    }

    private void joinAllThreads() {
        for (Thread t : carThreads) {
            try {
                t.join(5000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (weatherThread != null) {
            try {
                weatherThread.join(5000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public List<Thread> getCarThreads() {
        return Collections.unmodifiableList(carThreads);
    }

    public Thread getWeatherThread() {
        return weatherThread;
    }
}
