# Round-Robin Racing Game - Project Report

**University:** Alamein International University - Faculty of Computer Science & Engineering  
**Course:** CSE233 - Operating Systems  
**Due Date:** 21/12/2026  

## Team Members & Responsibilities

| Student Name | University ID | Assigned Role | Owned Files |
| :--- | :---: | :--- | :--- |
| Ahmed Elsayed Elsayed | `24100483` | Shared state monitor, mutex & condition variables | `SharedRaceState.java`, `RaceObserver.java` |
| Ahmed Abdalwahed | `24102305` | Main-thread Round-Robin scheduler & race config | `RoundRobinScheduler.java`, `Main.java`, `RaceConfig.java` |
| Mahmoud Abdelrahman Ahmed | `24100448` | Car thread loop, state machine & snapshots | `CarTask.java`, `CarStatus.java`, `CarSnapshot.java` |
| Salah Saber | `24102100` | Weather thread, weather types & track zones (bonus) | `WeatherThread.java`, `WeatherType.java`, `TrackZone.java` |
| Rana Kamal | `24100545` | Console output, Swing GUI & test suite | `ConsoleRenderer.java`, `RaceGuiFrame.java`, `RaceTestSuite.java` |

## 1. Project Overview

This project is a multithreaded Java racing simulation built for CSE233 (Operating Systems). Each racing car runs in its own thread, while the `main` thread acts as the Round-Robin scheduler. Cars move along a shared track toward a common finish line (default 100 units), taking turns of a fixed, user-configurable time quantum until every car finishes or the user stops the race.

When the first car reaches or crosses the finish line, it is declared the winner immediately, and the remaining cars continue racing in Round-Robin order so the program can print a complete finishing order.

## 2. Thread Design & Responsibilities

- **Main Thread (Scheduler):** Calls `RoundRobinScheduler.runRace()` in all modes (including GUI mode, where the Swing Event Dispatch Thread sends start commands over a `BlockingQueue<GuiCommand>`). It spawns the car threads (and `WeatherThread` if bonus features are enabled), cycles through cars, skips finished cars, grants turns, waits for each turn to finish, and calls `join()` on every spawned thread before returning.
- **Car Threads (`CarTask`, named `CarThread-1` ... `CarThread-N`):** One thread per car. Each car blocks on its own `Condition` until granted a turn, checks if it is temporarily `BLOCKED`, advances up to `timeQuantum` simulation steps, marks itself `FINISHED` if it crosses the finish line, and signals the scheduler that its turn ended.
- **Weather Thread (`WeatherThread`, named `WeatherUpdateThread`, bonus):** Runs periodically while the race is active. It waits on `weatherWakeCondition.awaitNanos(...)`, switches `currentWeather` between `CLEAR`, `RAIN`, and `FOG` under `mutex`, and notifies observers (`onWeatherChanged`). It does not signal sleeping car threads mid-cycle because that would break Round-Robin turn exclusivity; instead, each car picks up the updated weather multiplier safely under `mutex` on its next granted step.

## 3. Round-Robin Scheduling & Time Quantum

The **Time Quantum** is measured in **discrete simulation steps**, where `1 step = stepDelayMs` milliseconds (default `100 ms` in custom console setup, `60 ms` in `--console`, and `130 ms` in the GUI).

In each cycle, the scheduler iterates `carIdx = 0 .. N-1`:
1. If the race is finished or stopped, exit the loop.
2. Call `tryGrantTurn(carIdx, cycle)`. If `statuses[carIdx] == FINISHED`, log a skip and immediately move to the next car.
3. Otherwise set `activeCarIndex = carIdx`, `turnActive = true`, and call `carTurnConditions[carIdx].signal()`.
4. Call `waitForTurnCompletion()`, which blocks on `turnCompleteCondition.await()` until the active car yields.
5. The active car runs up to `timeQuantum` steps (stopping early if it reaches `finishLineDistance`), updates its status, and signals `turnCompleteCondition` (or broadcasts to all threads if the race just finished).
6. After the loop ends, `joinAllThreads()` joins every car thread and the weather thread (up to 5s timeout each).

## 4. Shared Variables & Synchronization

All shared mutable state lives inside `SharedRaceState`, protected by a single fair `ReentrantLock` (`mutex = new ReentrantLock(true)`). Every read or write of these fields happens inside `mutex.lock() ... finally { mutex.unlock(); }`:

| Variable(s) | Purpose | Protection Mechanism |
| :--- | :--- | :--- |
| `carIds[]`, `carNames[]`, `baseSpeeds[]` | Per-car identity and base movement speed (units/step) | Initialized in constructor; read under `mutex` when building snapshots or stepping |
| `positions[]`, `statuses[]`, `turnsTaken[]` | Current distance, state (`WAITING`, `RUNNING`, `FINISHED`, `BLOCKED`), and completed turns | Read/updated strictly under `mutex`; only `activeCarIndex` may advance while `turnActive == true` |
| `currentCycle`, `totalTurnsGranted`, `activeCarIndex`, `turnActive` | Scheduler state and active turn ownership | Guarded by `mutex`; enforced by `verifyActiveTurnLocked(carIndex)` |
| `raceFinished`, `raceStopped`, `winnerCarIndex`, `finishingOrder`, `grantedTurnHistory`, `synchronizationViolations` | Termination flags, winner, final ranking, turn history, and violation counter | Guarded by `mutex`; external readers receive immutable snapshots or defensive copies |
| `currentWeather` | Active weather (`CLEAR` 100%, `RAIN` 75%, `FOG` 85%) | Updated by `WeatherThread` and read by car threads under `mutex` |
| `boostTurnsRemaining[]`, `blockedTurnsRemaining[]`, `lastEvents[]` | Bonus buff/penalty counters and latest event message | Updated only by the active car under `mutex` |
| `observers` | Registered Console/GUI listeners | `CopyOnWriteArrayList<RaceObserver>` (notified outside `mutex` using immutable `CarSnapshot` objects); `ConsoleRenderer` methods are `synchronized` |

Three `Condition` objects attached to `mutex` prevent busy waiting:
- `carTurnConditions[i]`: each car waits in a `while` loop until its turn is granted or the race ends.
- `turnCompleteCondition`: the scheduler waits until `turnActive` becomes `false` or `raceStopped` becomes `true`.
- `weatherWakeCondition`: `WeatherThread` sleeps with `awaitNanos(interval)` and wakes immediately when the race ends or stops.

## 5. Bonus Features & UI

- **Dynamic Weather & Weather Thread:** `CLEAR` (`1.00x`), `RAIN` (`0.75x`), and `FOG` (`0.85x`), updated periodically by `WeatherUpdateThread`.
- **Track Zones (`TrackZone`):** Placed proportionally along the track when `finishDistance >= 40`:
  - Boost zones (`Nitro Pad A`, `Turbo Strip B`): `+2` immediate units and `+2` bonus per step for 2 turns.
  - Obstacle zones (`Oil Slick`, `Debris Hazard`): `-2` units on entry and a 50% random chance of losing the next turn (`BLOCKED`). Zone entry checks interval overlap so fast cars cannot skip over a narrow zone in one step.
- **Random Individual Events:** On step 1 of a turn, a car has a 7% chance of a minor engine stutter (`-2` units) and a 7% chance of an overtake surge (`+3` units).
- **Console & Swing GUI:** Console mode prints the initial configuration table, per-turn ASCII track, skip events, winner banner, and final standings. The Swing GUI displays a live cyclic Round-Robin queue strip (`RUNNING`, `WAITING`, `BLOCKED`, `SKIP(#rank)`), highlighted active lane, boost/hazard overlays, weather status, and a synchronized log. `Locale.US` is set at startup so numeric formatting stays consistent across locales.

## 6. Testing & Verification

The project compiles cleanly with `javac -Xlint:all` (0 errors, 0 warnings) on JDK 17. Running `java -cp out racing.Main --test` executes all 6 required test cases and saves the output in `Report/testing_evidence.txt`:

| # | Test Case | What It Verifies | Result |
| :---: | :--- | :--- | :---: |
| 1 | Normal race | 3 cars strictly follow cyclic order `[1, 2, 3, 1, 2, 3, 1, 2, 3]` | PASS |
| 2 | Different time quantum | `Q=1` gives 5.0 u/turn (6 turns/car, 18 total) vs `Q=3` giving 15.0 u/turn (2 turns/car) | PASS |
| 3 | Car finishes early | Fast car finishes in Cycle 1 and is skipped in Cycles 2 and 3 (`[1, 2, 3, 2, 3, 2, 3]`) | PASS |
| 4 | Simultaneous access | 5 car threads + `WeatherUpdateThread` finish with 0 turn-exclusivity violations and valid positions | PASS |
| 5 | Race termination | Stops cleanly both on natural completion (3 turns) and on an external `stopRace()` call | PASS |
| 6 | Thread cleanup | All 4 car threads and `WeatherUpdateThread` end in `TERMINATED` state (`isAlive == false`) | PASS |

**Summary:** 6 / 6 test cases passed. See `Report/testing_evidence.txt` for the complete captured console output and `Screenshots/` for visual evidence of the GUI and test runs.
