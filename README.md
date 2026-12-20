# Round-Robin Racing Game (CSE233 - Operating Systems)

A multithreaded racing simulation in Java where each racing car runs on its own dedicated thread and the `main` thread acts as a **Round-Robin Scheduler**, allocating configurable time slices (Time Quantum) in cyclic order using explicit mutex locks and condition variables.

---

## Team Members & Assigned Responsibilities

| Student Name | University ID | Assigned Module & Role | Owned Source Files |
| :--- | :---: | :--- | :--- |
| **Ahmed Elsayed Elsayed** | `24100483` | Shared Memory Monitor & Mutex/Condition Synchronization | `SharedRaceState.java`, `RaceObserver.java` |
| **Ahmed Abdalwahed** | `24102305` | Main-Thread Round-Robin Scheduler & Race Configuration | `RoundRobinScheduler.java`, `Main.java`, `RaceConfig.java` |
| **Mohamed Abdelrahman** | `24100448` | Car Thread Lifecycle, State Machine & Movement Logic | `CarTask.java`, `CarStatus.java`, `CarSnapshot.java` |
| **Salah Saber** | `24102100` | Concurrent Weather Thread, Boost Zones & Obstacles (Bonus) | `WeatherThread.java`, `WeatherType.java`, `TrackZone.java` |
| **Rana Kamal** | `24100545` | Console Renderer, Java Swing GUI & 6-Case Verification Suite | `ConsoleRenderer.java`, `RaceGuiFrame.java`, `RaceTestSuite.java` |

---

## 1. Required Environment
- **Java Development Kit (JDK)**: Java 17 or newer (compatible with Java 11 through Java 26; zero external libraries required).
- **Recommended IDE**: IntelliJ IDEA (Community or Ultimate Edition).
- **Operating System**: Windows, macOS, or Linux.

---

## 2. Project Structure
```text
RoundRobinRacingGame/
├── RoundRobinRacingGame.iml              # IntelliJ IDEA module definition
├── .idea/                                # Pre-configured IntelliJ Run Configurations
├── README.md                             # Setup, compilation, and usage guide
└── src/
    └── racing/
        ├── Main.java                     # Entry point & main-thread Round-Robin driver
        ├── model/
        │   ├── CarSnapshot.java          # Immutable thread-safe snapshot of car state
        │   ├── CarStatus.java            # WAITING, RUNNING, FINISHED, BLOCKED states
        │   ├── RaceConfig.java           # Finish distance, time quantum & track zones
        │   ├── TrackZone.java            # Boost zones & obstacle zones (Bonus)
        │   └── WeatherType.java          # CLEAR, RAIN, FOG speed modifiers (Bonus)
        ├── sync/
        │   ├── RaceObserver.java         # Event listener interface for Console & GUI
        │   ├── RoundRobinScheduler.java  # Cyclic Round-Robin scheduler run by main thread
        │   └── SharedRaceState.java      # ReentrantLock Mutex & Condition variables monitor
        ├── threads/
        │   ├── CarTask.java              # Car thread execution logic
        │   └── WeatherThread.java        # Periodic weather update thread (Bonus)
        ├── ui/
        │   ├── ConsoleRenderer.java      # ASCII track visualization & standings tables
        │   └── RaceGuiFrame.java         # Java Swing animated race track & RR queue UI (Bonus)
        └── test/
            └── RaceTestSuite.java        # Automated runner for all 6 rubric test cases
```

---

## 3. How to Open and Run in IntelliJ IDEA
1. Open **IntelliJ IDEA**.
2. Click **File -> Open...** and select the `RoundRobinRacingGame` folder.
3. Verify a Project SDK is selected under **File -> Project Structure -> Project -> SDK** (e.g., JDK 17+).
4. Use the Run Configuration dropdown in the top-right toolbar (or open `src/racing/Main.java` and click the green **Run** triangle):
   - **`1. Run Interactive Menu (Main)`**: Displays an interactive 4-option menu in the console.
   - **`2. Run GUI + Live Console (--gui)`**: Opens the graphical Swing race window while simultaneously printing the Round-Robin trace to the console.
   - **`3. Run All 6 Verification Tests (--test)`**: Executes all 6 required rubric test cases and prints pass/fail evidence.

---

## 4. How to Compile and Run via Command Line (Terminal / PowerShell)

From inside the `RoundRobinRacingGame` directory:

### Compile
**Linux / macOS / Git Bash:**
```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java")
```

**Windows PowerShell:**
```powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName })
```

### Run Modes
```bash
# 1. Interactive Menu (choose GUI, custom console setup, default race, or test suite)
java -cp out racing.Main

# 2. Launch Swing Graphical UI + Live Console Output directly
java -cp out racing.Main --gui

# 3. Run Default Console Race directly (non-interactive)
java -cp out racing.Main --console

# 4. Run Automated Verification Suite for all 6 required test cases
java -cp out racing.Main --test
```

---

## 5. Controls and Input Format

### A. Time Quantum Measurement
The **Time Quantum** ($Q$) is measured in **discrete Simulation Steps**:
- `1 simulation step` = `stepDelayMs` milliseconds of execution time (default `100 ms` in interactive console, `130 ms` in GUI).
- During a single granted Round-Robin turn, the active car executes up to $Q$ simulation steps before yielding control back to the scheduler.
- If a car reaches or crosses the finish line mid-quantum (e.g., on step 1 of a 3-step quantum), it immediately marks itself `FINISHED` and yields the remainder of its slice.

### B. Interactive Console Input Format (Option `[2]` in Menu)
Pressing `Enter` at any prompt accepts the default value shown in parentheses:
1. **Number of cars**: Integer `>= 3` (e.g., `4`).
2. **Finish-line distance**: Integer in distance units (e.g., `100`).
3. **Time Quantum**: Integer simulation steps per turn (e.g., `2`).
4. **Simulation step duration**: Milliseconds per step (e.g., `100`).
5. **Enable Bonus Features**: `Y` or `N` (toggles `WeatherUpdateThread`, Boost Zones, Obstacles, and Random Events).
6. **Customize individual cars**: `Y` or `N` (if `Y`, enter custom name and base speed in `units/step` for each car).

### C. Graphical User Interface Controls (`--gui` or Option `[1]`)
- **Cars Spinner**: Select between `3` and `6` car threads.
- **Finish (units)**: Set track finish-line distance (`40` to `300` units).
- **Time Quantum (steps)**: Adjust the Round-Robin time quantum (`1` to `10` steps).
- **Step (ms)**: Adjust animation/simulation step speed (`20` to `500` ms).
- **Bonus Checkbox**: Enable or disable dynamic weather, boost pads, and track hazards.
- **Start Race / Stop Race Buttons**: Spawn car threads and start scheduling on the `main` thread, or safely interrupt and join all threads early.
