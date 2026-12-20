# Round-Robin Racing Game – Short Project Report

## 1. Project Overview

The Round-Robin Racing Game is a multithreaded Java simulation developed for the CSE233 Operating Systems project. Each racing car runs in its own thread, while the main thread acts as the Round-Robin scheduler. The scheduler gives each active car a fixed time quantum in cyclic order until all cars finish or the race is stopped.

## 2. Thread Design

The project uses multiple threads to simulate the racing process:

- **Main/Scheduler Thread:** Controls the scheduling cycle, selects the next eligible car, grants its turn, and waits until that car completes its time quantum.
- **Car Threads:** Each car has a dedicated `CarTask` thread. A car waits until its turn is granted, performs its allowed movement steps, updates its state, and then yields control.
- **Weather Thread (Bonus):** When bonus features are enabled, `WeatherThread` periodically updates weather conditions while the race is running.

## 3. Round-Robin Scheduling

The scheduler visits cars in cyclic order. Each selected car can execute up to the configured number of simulation steps (the Time Quantum) during one turn.

After completing its time quantum, the active car yields control to the scheduler. The scheduler then selects the next eligible car. Cars that have already finished are skipped in later cycles.

This process continues until all cars finish or the race is stopped.

## 4. Synchronization and Shared Data

The `SharedRaceState` class acts as the central monitor responsible for managing shared race information.

The main shared variables include:

- **Car Information:** Car IDs, names, base speeds, positions, and statuses.
- **Scheduling Information:** Current cycle, total turns granted, active car index, and turn status.
- **Race Information:** Race completion status, stop status, winner index, and finishing order.
- **Bonus Information:** Current weather, remaining boost turns, and blocked turns.

A fair `ReentrantLock` is used as a mutex to protect shared race data. Threads must acquire this lock before accessing or modifying protected variables, preventing unsafe simultaneous updates.

The project uses three types of condition variables:

- **Per-Car Conditions:** Each car thread waits on its own condition until the scheduler signals its turn.
- **Turn-Completion Condition:** Allows the scheduler to wait until the active car finishes its time quantum.
- **Weather Wake Condition:** Allows the weather thread to wait and wake when necessary, including when the race ends.

Condition variables use `await()` and signaling methods to coordinate threads without busy waiting. The project also verifies that only the currently selected car can update its position during an active turn.

## 5. User Interface and Bonus Features

The project provides both a console interface and a Java Swing graphical interface.

Users can configure different race settings, including:

- Number of cars.
- Finish-line distance.
- Time Quantum.
- Simulation step duration.
- Optional bonus features.

The bonus features include dynamic weather conditions, boost zones, obstacles, and random events that affect car movement during the race.

## 6. Testing

The automated verification suite contains six test cases:

1. **Normal Race:** Verifies that at least three cars follow the cyclic Round-Robin order.
2. **Different Time Quantum:** Checks how changing the quantum affects the amount of progress per turn.
3. **Car Finishes Early:** Verifies that a finished car is skipped in later scheduling cycles.
4. **Simultaneous Access:** Checks that shared positions and race information are updated safely.
5. **Race Termination:** Verifies that scheduling stops correctly when the race-ending condition is reached.
6. **Thread Cleanup:** Verifies that created threads are joined or terminated safely.

The project was compiled and the automated verification suite was executed successfully. The observed result was **6 out of 6 test cases passed**. The detailed test output is saved separately in `testing_evidence.txt`.

## 7. Conclusion

The Round-Robin Racing Game demonstrates important Operating Systems concepts, including multithreading, CPU scheduling, mutual exclusion, condition-variable coordination, and thread lifecycle management.

Through this simulation, the project shows how multiple threads can work together safely while following a Round-Robin scheduling policy. The automated tests provide evidence of scheduling correctness, synchronization safety, race termination, and thread cleanup.
