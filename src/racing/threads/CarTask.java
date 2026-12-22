package racing.threads;

import racing.model.RaceConfig;
import racing.sync.SharedRaceState;

import java.util.Random;

/**
 * Runnable executed by each car thread.
 * Waits for its turn from the scheduler, advances for up to timeQuantum steps
 * (stopping early if it reaches the finish line), then yields control back.
 *
 * @author Mahmoud Abdelrahman Ahmed (ID: 24100448)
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
                // Wait until the scheduler signals this car's turn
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
