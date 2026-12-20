package racing.threads;

import racing.model.RaceConfig;
import racing.sync.SharedRaceState;

import java.util.Random;

/**
 * Represents a single racing car running on its own dedicated OS/JVM Thread.
 *
 * Thread Responsibilities:
 * 1. Block on its condition variable until the Round-Robin scheduler grants it a turn.
 * 2. Check if temporarily BLOCKED (e.g., recovering from an obstacle); if not, enter RUNNING state.
 * 3. Advance step-by-step for the allocated Time Quantum (measured in simulation steps).
 * 4. Stop advancing immediately if it reaches or passes the finish line, marking itself FINISHED.
 * 5. Yield control at the end of the time quantum and signal the Round-Robin scheduler.
 *
 * @author Mohamed Abdelrahman (ID: 24100448)
 */
public class CarTask implements Runnable {

    private final int carIndex;
    private final SharedRaceState raceState;
    private final Random random;

    public CarTask(int carIndex, SharedRaceState raceState, long randomSeed) {
        this.carIndex = carIndex;
        this.raceState = raceState;
        this.random = new Random(randomSeed);
    }

    @Override
    public void run() {
        RaceConfig config = raceState.getConfig();
        int quantumSteps = config.getTimeQuantum();
        long stepDelayMs = config.getStepDelayMs();

        try {
            while (!Thread.currentThread().isInterrupted()) {
                // Wait (without busy waiting) until the scheduler signals this car's turn
                boolean turnGranted = raceState.waitForCarTurn(carIndex);
                if (!turnGranted) {
                    break;
                }

                // Transition to RUNNING (or handle temporary BLOCKED penalty turn)
                boolean isBlockedThisTurn = raceState.beginCarTurn(carIndex);

                if (isBlockedThisTurn) {
                    if (stepDelayMs > 0 && !raceState.isRaceStopped()) {
                        Thread.sleep(stepDelayMs);
                    }
                } else {
                    // Execute movement for the allocated Time Quantum
                    for (int step = 1; step <= quantumSteps; step++) {
                        if (raceState.isRaceStopped()) {
                            break;
                        }
                        if (stepDelayMs > 0) {
                            Thread.sleep(stepDelayMs);
                        }
                        boolean reachedFinish = raceState.advanceCarOneStep(carIndex, step, random);
                        if (reachedFinish) {
                            // Car reached or passed finish line; stop immediately and yield remaining slice
                            break;
                        }
                    }
                }

                // Yield control back to the Round-Robin scheduler
                boolean carFinished = raceState.completeCarTurn(carIndex);
                if (carFinished) {
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
