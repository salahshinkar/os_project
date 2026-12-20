package racing.test;

import racing.model.CarSnapshot;
import racing.model.CarStatus;
import racing.model.RaceConfig;
import racing.sync.RoundRobinScheduler;
import racing.sync.SharedRaceState;

import java.util.Arrays;
import java.util.List;

/**
 * Automated verification suite executing all 6 required test cases specified
 * in Section 3 ("Testing Requirements") of the project specification:
 *
 * 1. Normal race            - At least 3 cars; verifies turns strictly follow cyclic Round-Robin order.
 * 2. Different time quantum - Compares progress per turn across two different time quantum values.
 * 3. Car finishes early     - Verifies a fast car that finishes early is skipped in later cycles.
 * 4. Simultaneous access    - Multiple car threads + weather thread; verifies zero race conditions.
 * 5. Race termination       - Verifies scheduling stops immediately when ending condition is met.
 * 6. Thread cleanup         - Verifies every created thread transitions to TERMINATED via join().
 *
 * @author Rana Kamal (ID: 24100545)
 */
public class RaceTestSuite {

    public static boolean runAllTests() {
        System.out.println("================================================================================");
        System.out.println("          AUTOMATED VERIFICATION SUITE - CSE233 TESTING REQUIREMENTS            ");
        System.out.println("================================================================================");

        int passed = 0;
        int total = 6;

        if (test1NormalRaceCyclicOrder()) passed++;
        if (test2DifferentTimeQuantum()) passed++;
        if (test3CarFinishesEarlySkipped()) passed++;
        if (test4SimultaneousAccessSafety()) passed++;
        if (test5RaceTermination()) passed++;
        if (test6ThreadCleanup()) passed++;

        System.out.println("================================================================================");
        System.out.printf(" TEST SUMMARY: %d / %d TEST CASES PASSED%n", passed, total);
        System.out.println("================================================================================");
        return passed == total;
    }

    private static boolean test1NormalRaceCyclicOrder() {
        System.out.println("\n[Test Case 1] Normal Race (Cyclic Turn Order with 3 Cars)");
        RaceConfig config = new RaceConfig(30, 1, 2, false);
        SharedRaceState state = new SharedRaceState(
                config,
                Arrays.asList("Alpha", "Bravo", "Charlie"),
                Arrays.asList(10, 10, 10)
        );
        RoundRobinScheduler scheduler = new RoundRobinScheduler(state, 42L);
        scheduler.runRace();

        List<Integer> history = state.getGrantedTurnHistory();
        List<Integer> expected = Arrays.asList(1, 2, 3, 1, 2, 3, 1, 2, 3);
        boolean ok = history.equals(expected);

        System.out.println("  Observed Turn Sequence : " + history);
        System.out.println("  Expected Cyclic Order  : " + expected);
        System.out.println("  Result                 : " + (ok ? "PASS" : "FAIL"));
        return ok;
    }

    private static boolean test2DifferentTimeQuantum() {
        System.out.println("\n[Test Case 2] Different Time Quantum (Quantum = 1 step vs Quantum = 3 steps)");
        // Run A: Quantum = 1 step, finish = 30, speed = 5 -> requires 6 turns per car (18 total turns)
        RaceConfig q1Config = new RaceConfig(30, 1, 1, false);
        SharedRaceState q1State = new SharedRaceState(
                q1Config,
                Arrays.asList("Car-A", "Car-B", "Car-C"),
                Arrays.asList(5, 5, 5)
        );
        new RoundRobinScheduler(q1State, 100L).runRace();
        int turnsWithQ1 = q1State.getAllCarSnapshots().get(0).getTurnsTaken();
        double progressPerTurnQ1 = 30.0 / turnsWithQ1;

        // Run B: Quantum = 3 steps, finish = 30, speed = 5 -> moves 15 units/turn -> 2 turns per car
        RaceConfig q3Config = new RaceConfig(30, 3, 1, false);
        SharedRaceState q3State = new SharedRaceState(
                q3Config,
                Arrays.asList("Car-A", "Car-B", "Car-C"),
                Arrays.asList(5, 5, 5)
        );
        new RoundRobinScheduler(q3State, 100L).runRace();
        int turnsWithQ3 = q3State.getAllCarSnapshots().get(0).getTurnsTaken();
        double progressPerTurnQ3 = 30.0 / turnsWithQ3;

        boolean ok = (turnsWithQ1 == 6) && (turnsWithQ3 == 2) && (progressPerTurnQ3 > progressPerTurnQ1);
        System.out.printf("  Quantum = 1 step  -> Progress/Turn: %.1f units | Turns needed per car: %d%n",
                progressPerTurnQ1, turnsWithQ1);
        System.out.printf("  Quantum = 3 steps -> Progress/Turn: %.1f units | Turns needed per car: %d%n",
                progressPerTurnQ3, turnsWithQ3);
        System.out.println("  Result            : " + (ok ? "PASS" : "FAIL"));
        return ok;
    }

    private static boolean test3CarFinishesEarlySkipped() {
        System.out.println("\n[Test Case 3] Car Finishes Early (Skipped in Subsequent Cycles)");
        // Car #1 has speed 25 (finishes in Cycle 1 with quantum=2 -> 50 units!), Cars #2 and #3 have speed 10
        RaceConfig config = new RaceConfig(50, 2, 1, false);
        SharedRaceState state = new SharedRaceState(
                config,
                Arrays.asList("FastJet", "SteadyOne", "SteadyTwo"),
                Arrays.asList(25, 10, 10)
        );
        new RoundRobinScheduler(state, 77L).runRace();

        List<Integer> history = state.getGrantedTurnHistory();
        long car1Turns = history.stream().filter(id -> id == 1).count();
        long car2Turns = history.stream().filter(id -> id == 2).count();
        // Cycle 1: [1, 2, 3], Cycle 2: [2, 3], Cycle 3: [2, 3] -> Car 1 never scheduled after Cycle 1!
        boolean skippedInLaterCycles = (car1Turns == 1) && (car2Turns == 3)
                && history.indexOf(1) == 0 && history.lastIndexOf(1) == 0;

        System.out.println("  Granted Turn History : " + history);
        System.out.printf("  Car #1 (FastJet) turns: %d | Car #2 turns: %d (Car #1 skipped after Cycle 1)%n",
                car1Turns, car2Turns);
        System.out.println("  Result               : " + (skippedInLaterCycles ? "PASS" : "FAIL"));
        return skippedInLaterCycles;
    }

    private static boolean test4SimultaneousAccessSafety() {
        System.out.println("\n[Test Case 4] Simultaneous Access & Synchronization Safety (5 Cars + Weather Thread)");
        RaceConfig config = new RaceConfig(80, 2, 2, true);
        SharedRaceState state = new SharedRaceState(
                config,
                Arrays.asList("Racer-1", "Racer-2", "Racer-3", "Racer-4", "Racer-5"),
                Arrays.asList(7, 8, 6, 9, 7)
        );
        new RoundRobinScheduler(state, 2026L).runRace();

        int violations = state.getSynchronizationViolations();
        List<CarSnapshot> order = state.getFinishingOrderSnapshots();
        boolean allFinishedValid = order.size() == 5
                && order.stream().allMatch(c -> c.getStatus() == CarStatus.FINISHED && c.getPosition() >= 80);

        boolean ok = (violations == 0) && allFinishedValid;
        System.out.println("  Concurrent Threads Active  : 5 Car Threads + 1 WeatherUpdateThread + 1 Main Scheduler");
        System.out.println("  Turn Exclusivity Violations: " + violations);
        System.out.println("  All Shared Positions Valid : " + allFinishedValid);
        System.out.println("  Result                     : " + (ok ? "PASS" : "FAIL"));
        return ok;
    }

    private static boolean test5RaceTermination() {
        System.out.println("\n[Test Case 5] Race Termination (Stops Scheduling When All Cars Finish & On Stop Signal)");
        // Part A: Natural race completion
        RaceConfig config = new RaceConfig(20, 2, 1, false);
        SharedRaceState stateA = new SharedRaceState(
                config,
                Arrays.asList("C1", "C2", "C3"),
                Arrays.asList(10, 10, 10)
        );
        new RoundRobinScheduler(stateA, 11L).runRace();
        boolean naturalStopOk = stateA.isRaceOver() && stateA.getTotalTurnsGranted() == 3;

        // Part B: Explicit early stop signal mid-race
        RaceConfig longConfig = new RaceConfig(500, 3, 15, false);
        SharedRaceState stateB = new SharedRaceState(
                longConfig,
                Arrays.asList("C1", "C2", "C3"),
                Arrays.asList(2, 2, 2)
        );
        RoundRobinScheduler schedulerB = new RoundRobinScheduler(stateB, 22L);
        Thread stopper = new Thread(() -> {
            try {
                Thread.sleep(60L);
                stateB.stopRace();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }, "TestStopperThread");
        stopper.start();
        schedulerB.runRace();
        boolean earlyStopOk = stateB.isRaceOver() && stateB.isRaceStopped();

        boolean ok = naturalStopOk && earlyStopOk;
        System.out.println("  Natural Completion Terminated Cleanly : " + naturalStopOk + " (Total turns: " + stateA.getTotalTurnsGranted() + ")");
        System.out.println("  Early Stop Signal Terminated Cleanly  : " + earlyStopOk);
        System.out.println("  Result                                : " + (ok ? "PASS" : "FAIL"));
        return ok;
    }

    private static boolean test6ThreadCleanup() {
        System.out.println("\n[Test Case 6] Thread Cleanup (All Car & Weather Threads Joined and TERMINATED)");
        RaceConfig config = new RaceConfig(45, 2, 2, true);
        SharedRaceState state = new SharedRaceState(
                config,
                Arrays.asList("Falcon", "Viper", "Comet", "Titan"),
                Arrays.asList(8, 9, 7, 10)
        );
        RoundRobinScheduler scheduler = new RoundRobinScheduler(state, 999L);
        scheduler.runRace();

        boolean allCarsTerminated = true;
        for (Thread t : scheduler.getCarThreads()) {
            boolean term = (t.getState() == Thread.State.TERMINATED) && !t.isAlive();
            System.out.printf("  %-18s -> State: %-12s | isAlive: %s%n", t.getName(), t.getState(), t.isAlive());
            if (!term) {
                allCarsTerminated = false;
            }
        }

        Thread wt = scheduler.getWeatherThread();
        boolean weatherTerminated = (wt != null) && (wt.getState() == Thread.State.TERMINATED) && !wt.isAlive();
        if (wt != null) {
            System.out.printf("  %-18s -> State: %-12s | isAlive: %s%n", wt.getName(), wt.getState(), wt.isAlive());
        }

        boolean ok = allCarsTerminated && weatherTerminated;
        System.out.println("  Result             : " + (ok ? "PASS" : "FAIL"));
        return ok;
    }
}
