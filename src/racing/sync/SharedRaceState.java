package racing.sync;

import racing.model.CarSnapshot;
import racing.model.CarStatus;
import racing.model.RaceConfig;
import racing.model.TrackZone;
import racing.model.WeatherType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Central shared race monitor managing all shared race data and thread synchronization.
 *
 * Synchronization Design:
 * - A fair {@link ReentrantLock} (Mutex) protects all shared variables (car positions,
 *   car statuses, active turn index, cycle/turn counters, weather state, and finishing order).
 * - Per-car {@link Condition} variables ({@code carTurnConditions[i]}) block waiting car threads
 *   with zero busy waiting until the Round-Robin scheduler signals their specific turn.
 * - {@code turnCompleteCondition} blocks the Round-Robin scheduler thread while the active car
 *   executes its allocated time quantum, waking the scheduler once the car yields control.
 * - {@code weatherWakeCondition} allows the bonus WeatherUpdateThread to sleep/wait cleanly
 *   and wake immediately when the race concludes.
 *
 * @author Ahmed Elsayed Elsayed (ID: 24100483)
 */
public class SharedRaceState {

    public enum TurnGrantResult {
        GRANTED,
        SKIPPED_FINISHED,
        RACE_OVER
    }

    private final RaceConfig config;
    private final int carCount;

    // Explicit Mutex protecting all shared race state below
    private final ReentrantLock mutex = new ReentrantLock(true);
    private final Condition[] carTurnConditions;
    private final Condition turnCompleteCondition;
    private final Condition weatherWakeCondition;

    // Per-car shared data (protected by mutex)
    private final int[] carIds;
    private final String[] carNames;
    private final int[] baseSpeeds;
    private final int[] positions;
    private final CarStatus[] statuses;
    private final int[] turnsTaken;
    private final int[] boostTurnsRemaining;
    private final int[] blockedTurnsRemaining;
    private final String[] lastEvents;

    // Shared Round-Robin scheduling state (protected by mutex)
    private int currentCycle = 0;
    private int totalTurnsGranted = 0;
    private int activeCarIndex = -1;
    private boolean turnActive = false;

    // Shared race lifecycle & results state (protected by mutex)
    private boolean raceFinished = false;
    private boolean raceStopped = false;
    private int winnerCarIndex = -1;
    private final List<Integer> finishingOrder = new ArrayList<>();
    private final List<Integer> grantedTurnHistory = new ArrayList<>();
    private int synchronizationViolations = 0;

    // Shared dynamic weather (protected by mutex, updated by WeatherThread)
    private WeatherType currentWeather = WeatherType.CLEAR;

    // Registered UI/Console observers
    private final List<RaceObserver> observers = new CopyOnWriteArrayList<>();

    public SharedRaceState(RaceConfig config, List<String> names, List<Integer> speeds) {
        if (names == null || speeds == null || names.size() < 3 || names.size() != speeds.size()) {
            throw new IllegalArgumentException("At least 3 cars with matching names and base speeds are required.");
        }
        this.config = config;
        this.carCount = names.size();

        this.carTurnConditions = new Condition[carCount];
        this.turnCompleteCondition = mutex.newCondition();
        this.weatherWakeCondition = mutex.newCondition();

        this.carIds = new int[carCount];
        this.carNames = new String[carCount];
        this.baseSpeeds = new int[carCount];
        this.positions = new int[carCount];
        this.statuses = new CarStatus[carCount];
        this.turnsTaken = new int[carCount];
        this.boostTurnsRemaining = new int[carCount];
        this.blockedTurnsRemaining = new int[carCount];
        this.lastEvents = new String[carCount];

        for (int i = 0; i < carCount; i++) {
            this.carTurnConditions[i] = mutex.newCondition();
            this.carIds[i] = i + 1;
            this.carNames[i] = names.get(i);
            this.baseSpeeds[i] = Math.max(1, speeds.get(i));
            this.positions[i] = 0;
            this.statuses[i] = CarStatus.WAITING;
            this.turnsTaken[i] = 0;
            this.boostTurnsRemaining[i] = 0;
            this.blockedTurnsRemaining[i] = 0;
            this.lastEvents[i] = "Ready at start line";
        }
    }

    public void addObserver(RaceObserver observer) {
        if (observer != null) {
            observers.add(observer);
        }
    }

    public RaceConfig getConfig() {
        return config;
    }

    public int getCarCount() {
        return carCount;
    }

    public void notifyCycleStarted(int cycleNumber) {
        mutex.lock();
        try {
            if (raceFinished || raceStopped) {
                return;
            }
            this.currentCycle = cycleNumber;
        } finally {
            mutex.unlock();
        }
        for (RaceObserver obs : observers) {
            obs.onCycleStarted(cycleNumber);
        }
    }

    /**
     * Called by the Round-Robin Scheduler (main thread) to grant a turn to the car at {@code carIndex}.
     * Skips cars that have already reached the finish line.
     */
    public TurnGrantResult tryGrantTurn(int carIndex, int cycleNumber) {
        CarSnapshot skippedSnapshot = null;
        CarSnapshot activeSnapshot = null;
        List<CarSnapshot> allSnapshots = null;
        WeatherType weatherSnap = null;
        int turnNum = 0;

        mutex.lock();
        try {
            if (raceFinished || raceStopped) {
                return TurnGrantResult.RACE_OVER;
            }
            if (statuses[carIndex] == CarStatus.FINISHED) {
                skippedSnapshot = buildSnapshotLocked(carIndex);
            } else {
                this.currentCycle = cycleNumber;
                this.totalTurnsGranted++;
                turnNum = this.totalTurnsGranted;
                activeSnapshot = buildSnapshotLocked(carIndex);
                allSnapshots = buildAllSnapshotsLocked();
                weatherSnap = this.currentWeather;
            }
        } finally {
            mutex.unlock();
        }

        if (skippedSnapshot != null) {
            for (RaceObserver obs : observers) {
                obs.onCarSkipped(cycleNumber, skippedSnapshot);
            }
            return TurnGrantResult.SKIPPED_FINISHED;
        }

        // Notify observers of turn grant before waking the car thread so logs stay strictly chronological
        for (RaceObserver obs : observers) {
            obs.onTurnGranted(cycleNumber, turnNum, activeSnapshot, allSnapshots, weatherSnap);
        }

        mutex.lock();
        try {
            if (raceFinished || raceStopped) {
                return TurnGrantResult.RACE_OVER;
            }
            this.activeCarIndex = carIndex;
            this.turnActive = true;
            this.grantedTurnHistory.add(carIds[carIndex]);
            // Signal ONLY the selected car thread to begin its quantum
            carTurnConditions[carIndex].signal();
        } finally {
            mutex.unlock();
        }

        return TurnGrantResult.GRANTED;
    }

    /**
     * Called by the Round-Robin Scheduler to block until the active car thread finishes its time quantum.
     */
    public void waitForTurnCompletion() throws InterruptedException {
        mutex.lock();
        try {
            while (turnActive && !raceStopped) {
                turnCompleteCondition.await();
            }
        } finally {
            mutex.unlock();
        }
    }

    /**
     * Called by a Car thread to block (without busy waiting) until the scheduler grants it a turn
     * or the race ends.
     *
     * @return true if a turn was granted to this car; false if the car/race is finished or stopped.
     */
    public boolean waitForCarTurn(int carIndex) throws InterruptedException {
        mutex.lock();
        try {
            while (!raceStopped
                    && !raceFinished
                    && statuses[carIndex] != CarStatus.FINISHED
                    && !(turnActive && activeCarIndex == carIndex)) {
                carTurnConditions[carIndex].await();
            }
            return !raceStopped
                    && !raceFinished
                    && statuses[carIndex] != CarStatus.FINISHED
                    && turnActive
                    && activeCarIndex == carIndex;
        } finally {
            mutex.unlock();
        }
    }

    /**
     * Checks at the start of a car's granted turn whether the car is temporarily BLOCKED
     * (from an obstacle or breakdown on its previous turn). If blocked, consumes one blocked turn.
     * Otherwise sets the car's status to RUNNING.
     *
     * @return true if the car is BLOCKED for this turn and cannot move; false if RUNNING normally.
     */
    public boolean beginCarTurn(int carIndex) {
        CarSnapshot activeSnap = null;
        List<CarSnapshot> allSnaps = null;
        WeatherType weatherSnap = null;
        int cycleSnap;
        int turnSnap;
        boolean blockedThisTurn = false;

        mutex.lock();
        try {
            if (raceStopped || raceFinished) {
                return true;
            }
            verifyActiveTurnLocked(carIndex);
            cycleSnap = this.currentCycle;
            turnSnap = this.totalTurnsGranted;
            weatherSnap = this.currentWeather;

            if (blockedTurnsRemaining[carIndex] > 0) {
                blockedTurnsRemaining[carIndex]--;
                statuses[carIndex] = CarStatus.BLOCKED;
                lastEvents[carIndex] = "Temporarily BLOCKED (recovering, loses turn)";
                blockedThisTurn = true;
                activeSnap = buildSnapshotLocked(carIndex);
                allSnaps = buildAllSnapshotsLocked();
            } else {
                statuses[carIndex] = CarStatus.RUNNING;
                if (boostTurnsRemaining[carIndex] > 0) {
                    lastEvents[carIndex] = "Running with active boost!";
                } else {
                    lastEvents[carIndex] = "Running time quantum";
                }
            }
        } finally {
            mutex.unlock();
        }

        if (blockedThisTurn) {
            for (RaceObserver obs : observers) {
                obs.onStepUpdated(cycleSnap, turnSnap, 1, config.getTimeQuantum(),
                        activeSnap, allSnaps, weatherSnap, activeSnap.getLastEvent());
            }
        }
        return blockedThisTurn;
    }

    /**
     * Advances the active car by one simulation step within its granted time quantum.
     * Strictly protected by the mutex so only the active car can update its position.
     *
     * @return true if the car has reached or passed the finish line (ending its turn early).
     */
    public boolean advanceCarOneStep(int carIndex, int stepNumber, Random random) {
        CarSnapshot activeSnap;
        List<CarSnapshot> allSnaps;
        CarSnapshot newlyDeclaredWinner = null;
        WeatherType weatherSnap;
        int cycleSnap;
        int turnSnap;
        String eventNote;
        boolean finishedNow = false;

        mutex.lock();
        try {
            if (raceStopped || raceFinished) {
                return true;
            }
            verifyActiveTurnLocked(carIndex);

            int oldPosition = positions[carIndex];
            double rawSpeed = baseSpeeds[carIndex];

            // Apply dynamic weather multiplier if bonus features are enabled
            if (config.isBonusFeaturesEnabled()) {
                rawSpeed *= currentWeather.getSpeedMultiplier();
            }

            int delta = Math.max(1, (int) Math.round(rawSpeed));
            List<String> stepNotes = new ArrayList<>();

            // Apply active boost from a prior boost zone
            if (config.isBonusFeaturesEnabled() && boostTurnsRemaining[carIndex] > 0) {
                delta += 2;
                stepNotes.add("+2 Boost");
            }

            // Bonus random individual events (low probability per step)
            if (config.isBonusFeaturesEnabled() && stepNumber == 1) {
                int roll = random.nextInt(100);
                if (roll < 7) {
                    // Temporary mechanical hiccup reduces this step's movement
                    delta = Math.max(1, delta - 2);
                    stepNotes.add("Minor engine stutter (-2)");
                } else if (roll >= 93) {
                    // Short individual burst of speed
                    delta += 3;
                    stepNotes.add("Overtake surge (+3)");
                }
            }

            int newPosition = oldPosition + delta;

            // Check track zones (Boost Zones & Obstacles) entered during this step
            if (config.isBonusFeaturesEnabled()) {
                for (TrackZone zone : config.getTrackZones()) {
                    boolean enteredZone = !zone.contains(oldPosition) && zone.contains(newPosition);
                    if (enteredZone) {
                        if (zone.getType() == TrackZone.ZoneType.BOOST) {
                            boostTurnsRemaining[carIndex] = Math.max(boostTurnsRemaining[carIndex], 2);
                            newPosition += 2;
                            stepNotes.add("Hit " + zone.getName() + " (+2 & boost)");
                        } else if (zone.getType() == TrackZone.ZoneType.OBSTACLE) {
                            newPosition = Math.max(oldPosition + 1, newPosition - 2);
                            if (random.nextBoolean()) {
                                blockedTurnsRemaining[carIndex] = 1;
                                stepNotes.add("Hit " + zone.getName() + " (-2 & BLOCKED next turn)");
                            } else {
                                stepNotes.add("Hit " + zone.getName() + " (slowed -2)");
                            }
                        }
                    }
                }
            }

            positions[carIndex] = newPosition;
            int effectiveMove = newPosition - oldPosition;

            if (newPosition >= config.getFinishLineDistance()) {
                statuses[carIndex] = CarStatus.FINISHED;
                finishingOrder.add(carIndex);
                int rank = finishingOrder.size();
                stepNotes.add("CROSSED FINISH LINE (Rank #" + rank + ")");
                finishedNow = true;

                if (winnerCarIndex == -1) {
                    winnerCarIndex = carIndex;
                    newlyDeclaredWinner = buildSnapshotLocked(carIndex);
                }
            }

            eventNote = String.format("+%d units -> %d/%d%s",
                    effectiveMove,
                    newPosition,
                    config.getFinishLineDistance(),
                    stepNotes.isEmpty() ? "" : " [" + String.join(", ", stepNotes) + "]");
            lastEvents[carIndex] = eventNote;

            cycleSnap = this.currentCycle;
            turnSnap = this.totalTurnsGranted;
            weatherSnap = this.currentWeather;
            activeSnap = buildSnapshotLocked(carIndex);
            allSnaps = buildAllSnapshotsLocked();
        } finally {
            mutex.unlock();
        }

        for (RaceObserver obs : observers) {
            obs.onStepUpdated(cycleSnap, turnSnap, stepNumber, config.getTimeQuantum(),
                    activeSnap, allSnaps, weatherSnap, eventNote);
        }

        if (newlyDeclaredWinner != null) {
            for (RaceObserver obs : observers) {
                obs.onWinnerDeclared(newlyDeclaredWinner, cycleSnap, turnSnap);
            }
        }

        return finishedNow;
    }

    /**
     * Called by the active Car thread at the end of its allocated time quantum to yield control
     * back to the Round-Robin scheduler.
     *
     * @return true if this car has finished the race (so its thread can exit cleanly).
     */
    public boolean completeCarTurn(int carIndex) {
        CarSnapshot carAfterSnap;
        List<CarSnapshot> allSnaps;
        List<CarSnapshot> finalOrderSnaps = null;
        WeatherType weatherSnap;
        int cycleSnap;
        int turnSnap;
        boolean thisCarFinished;

        mutex.lock();
        try {
            if (raceStopped) {
                this.turnActive = false;
                this.activeCarIndex = -1;
                turnCompleteCondition.signalAll();
                return true;
            }
            verifyActiveTurnLocked(carIndex);
            turnsTaken[carIndex]++;

            if (boostTurnsRemaining[carIndex] > 0 && statuses[carIndex] != CarStatus.BLOCKED) {
                boostTurnsRemaining[carIndex]--;
            }

            if (statuses[carIndex] == CarStatus.FINISHED) {
                thisCarFinished = true;
            } else {
                thisCarFinished = false;
                if (blockedTurnsRemaining[carIndex] > 0) {
                    statuses[carIndex] = CarStatus.BLOCKED;
                } else {
                    statuses[carIndex] = CarStatus.WAITING;
                }
            }

            // Check whether every car has finished the race
            if (finishingOrder.size() == carCount) {
                this.raceFinished = true;
                finalOrderSnaps = buildFinishingOrderSnapshotsLocked();
            }

            cycleSnap = this.currentCycle;
            turnSnap = this.totalTurnsGranted;
            weatherSnap = this.currentWeather;
            carAfterSnap = buildSnapshotLocked(carIndex);
            allSnaps = buildAllSnapshotsLocked();
        } finally {
            mutex.unlock();
        }

        // Notify observers before signaling scheduler so console/UI logs stay strictly ordered per turn
        for (RaceObserver obs : observers) {
            obs.onTurnCompleted(cycleSnap, turnSnap, carAfterSnap, allSnaps, weatherSnap);
        }

        if (finalOrderSnaps != null) {
            for (RaceObserver obs : observers) {
                obs.onRaceFinished(finalOrderSnaps, cycleSnap, turnSnap);
            }
        }

        mutex.lock();
        try {
            this.turnActive = false;
            this.activeCarIndex = -1;
            if (this.raceFinished || this.raceStopped) {
                signalAllWaitingThreadsLocked();
            } else {
                // Signal the Round-Robin Scheduler that this quantum is complete
                turnCompleteCondition.signal();
            }
        } finally {
            mutex.unlock();
        }

        return thisCarFinished;
    }

    /**
     * Called periodically by the Bonus WeatherUpdateThread to change weather conditions safely.
     */
    public boolean waitAndChangeWeather(long intervalMs, Random random) throws InterruptedException {
        WeatherType oldWeather = null;
        WeatherType newWeather = null;

        mutex.lock();
        try {
            if (raceFinished || raceStopped) {
                return false;
            }
            weatherWakeCondition.awaitNanos(intervalMs * 1_000_000L);
            if (raceFinished || raceStopped) {
                return false;
            }
            WeatherType[] values = WeatherType.values();
            oldWeather = this.currentWeather;
            WeatherType candidate = values[random.nextInt(values.length)];
            if (candidate == oldWeather) {
                candidate = values[(candidate.ordinal() + 1) % values.length];
            }
            this.currentWeather = candidate;
            newWeather = candidate;
        } finally {
            mutex.unlock();
        }

        if (newWeather != null && newWeather != oldWeather) {
            for (RaceObserver obs : observers) {
                obs.onWeatherChanged(oldWeather, newWeather);
            }
        }
        return true;
    }

    /**
     * Stops the race safely and wakes all blocked threads so they can terminate cleanly.
     */
    public void stopRace() {
        mutex.lock();
        try {
            this.raceStopped = true;
            this.turnActive = false;
            this.activeCarIndex = -1;
            signalAllWaitingThreadsLocked();
        } finally {
            mutex.unlock();
        }
    }

    public boolean isRaceOver() {
        mutex.lock();
        try {
            return raceFinished || raceStopped;
        } finally {
            mutex.unlock();
        }
    }

    public boolean isRaceStopped() {
        mutex.lock();
        try {
            return raceStopped;
        } finally {
            mutex.unlock();
        }
    }

    public WeatherType getCurrentWeather() {
        mutex.lock();
        try {
            return currentWeather;
        } finally {
            mutex.unlock();
        }
    }

    public int getCurrentCycle() {
        mutex.lock();
        try {
            return currentCycle;
        } finally {
            mutex.unlock();
        }
    }

    public int getTotalTurnsGranted() {
        mutex.lock();
        try {
            return totalTurnsGranted;
        } finally {
            mutex.unlock();
        }
    }

    public List<Integer> getGrantedTurnHistory() {
        mutex.lock();
        try {
            return new ArrayList<>(grantedTurnHistory);
        } finally {
            mutex.unlock();
        }
    }

    public int getSynchronizationViolations() {
        mutex.lock();
        try {
            return synchronizationViolations;
        } finally {
            mutex.unlock();
        }
    }

    public List<CarSnapshot> getAllCarSnapshots() {
        mutex.lock();
        try {
            return buildAllSnapshotsLocked();
        } finally {
            mutex.unlock();
        }
    }

    public List<CarSnapshot> getFinishingOrderSnapshots() {
        mutex.lock();
        try {
            return buildFinishingOrderSnapshotsLocked();
        } finally {
            mutex.unlock();
        }
    }

    private void verifyActiveTurnLocked(int carIndex) {
        if (!turnActive || activeCarIndex != carIndex) {
            synchronizationViolations++;
            throw new IllegalStateException(
                    "Turn exclusivity violation: Car #" + (carIndex + 1)
                            + " attempted to update state while activeCarIndex=" + activeCarIndex);
        }
    }

    private void signalAllWaitingThreadsLocked() {
        for (Condition c : carTurnConditions) {
            c.signalAll();
        }
        turnCompleteCondition.signalAll();
        weatherWakeCondition.signalAll();
    }

    private CarSnapshot buildSnapshotLocked(int idx) {
        int rankIndex = finishingOrder.indexOf(idx);
        int finishRank = (rankIndex >= 0) ? (rankIndex + 1) : 0;
        return new CarSnapshot(
                carIds[idx],
                carNames[idx],
                baseSpeeds[idx],
                positions[idx],
                statuses[idx],
                turnsTaken[idx],
                finishRank,
                boostTurnsRemaining[idx],
                blockedTurnsRemaining[idx],
                lastEvents[idx]
        );
    }

    private List<CarSnapshot> buildAllSnapshotsLocked() {
        List<CarSnapshot> list = new ArrayList<>(carCount);
        for (int i = 0; i < carCount; i++) {
            list.add(buildSnapshotLocked(i));
        }
        return Collections.unmodifiableList(list);
    }

    private List<CarSnapshot> buildFinishingOrderSnapshotsLocked() {
        List<CarSnapshot> list = new ArrayList<>(carCount);
        for (int idx : finishingOrder) {
            list.add(buildSnapshotLocked(idx));
        }
        for (int i = 0; i < carCount; i++) {
            if (!finishingOrder.contains(i)) {
                list.add(buildSnapshotLocked(i));
            }
        }
        return Collections.unmodifiableList(list);
    }
}
