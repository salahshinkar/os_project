# Round-Robin Racing Game (CSE233 - Operating Systems)

A multithreaded racing simulation in Java where each car runs in its own thread and the `main` thread acts as a Round-Robin scheduler. Each unfinished car gets a configurable time quantum in cyclic order, synchronized with a fair `ReentrantLock` and `Condition` variables.

## Team Members & Responsibilities

| Student Name | University ID | Assigned Role | Owned Files |
| :--- | :---: | :--- | :--- |
| Ahmed Elsayed Elsayed | `24100483` | Shared state monitor, mutex & condition variables | `SharedRaceState.java`, `RaceObserver.java` |
| Ahmed Abdalwahed | `24102305` | Main-thread Round-Robin scheduler & race config | `RoundRobinScheduler.java`, `Main.java`, `RaceConfig.java` |
| Mahmoud Abdelrahman Ahmed | `24100448` | Car thread loop, state machine & snapshots | `CarTask.java`, `CarStatus.java`, `CarSnapshot.java` |
| Salah Saber | `24102100` | Weather thread, weather types & track zones (bonus) | `WeatherThread.java`, `WeatherType.java`, `TrackZone.java` |
| Rana Kamal | `24100545` | Console output, Swing GUI & test suite | `ConsoleRenderer.java`, `RaceGuiFrame.java`, `RaceTestSuite.java` |

## 1. Requirements
- **JDK**: JDK 17 or newer (tested on Temurin JDK 17.0.15; uses only the Java standard library).
- **IDE (optional)**: IntelliJ IDEA (run configurations are included in `.idea/`).
- **OS**: Windows, macOS, or Linux.

## 2. Project Structure
```text
os_project-2/
  .idea/                              IntelliJ run configurations and project settings
  RoundRobinRacingGame.iml            IntelliJ module file
  README.md                           Build, run, and usage instructions
  Report/
    Round_Robin_Racing_Game_Report.pdf  Final project report (PDF)
    short_report.md                     Markdown source of the report
    testing_evidence.txt                Saved output from running --test
  Screenshots/                        GUI and test-run screenshots
  Recording/
    Race_Demo.mp4                     Short demo recording of the race
  src/racing/
    Main.java                         Entry point and menu/CLI handling
    model/
      CarSnapshot.java                Immutable copy of a car's current state
      CarStatus.java                  WAITING, RUNNING, FINISHED, BLOCKED
      RaceConfig.java                 Distance, quantum, step delay, and track zones
      TrackZone.java                  Boost and obstacle zone ranges
      WeatherType.java                CLEAR, RAIN, and FOG multipliers
    sync/
      RaceObserver.java               Callback interface for Console and GUI
      RoundRobinScheduler.java        Cyclic Round-Robin scheduler on the main thread
      SharedRaceState.java            ReentrantLock + Condition variables monitor
    threads/
      CarTask.java                    Per-car thread execution loop
      WeatherThread.java              Periodic weather updater (bonus)
    ui/
      ConsoleRenderer.java            ASCII track and standings printer
      RaceGuiFrame.java               Swing track window and live log (bonus)
    test/
      RaceTestSuite.java              Automated runner for the 6 required test cases
```

## 3. Running in IntelliJ IDEA
1. Open IntelliJ IDEA and select **File -> Open...** on this project folder.
2. Make sure a JDK 17+ SDK is selected under **File -> Project Structure -> Project -> SDK**.
3. Pick one of the run configurations from the top-right dropdown:
   - `1. Run Interactive Menu (Main)` — opens the 4-option console menu.
   - `2. Run GUI + Live Console (--gui)` — opens the Swing window and prints the same trace to the console.
   - `3. Run All 6 Verification Tests (--test)` — runs all 6 tests and prints pass/fail results.

## 4. Compiling and Running from the Terminal

### Compile
**Windows PowerShell:**
```powershell
javac -encoding UTF-8 -d out (Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName })
```

**Linux / macOS / Git Bash:**
```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src -name "*.java")
```

### Run
```bash
# Interactive menu (GUI, custom console race, default race, or tests)
java -cp out racing.Main

# Swing GUI + live console trace
java -cp out racing.Main --gui

# Default console race (4 cars, finish=100, quantum=2 steps, bonus on)
java -cp out racing.Main --console

# Automated verification tests (6 test cases)
java -cp out racing.Main --test
```

## 5. Controls & Input Format

### Time Quantum Definition
The time quantum `Q` is measured in **simulation steps**, where `1 step = stepDelayMs` milliseconds (default `100 ms` in custom console mode, `60 ms` in `--console`, and `130 ms` in the GUI). During a turn, the selected car executes up to `Q` steps before yielding back to the scheduler. If it reaches or passes the finish line mid-turn, it marks itself `FINISHED` and ends its turn immediately.

### Interactive Console Prompts (Menu Option 2)
Press `Enter` at any prompt to keep the default value:
1. Number of cars (`>= 3`, default `4`)
2. Finish-line distance in units (default `100`)
3. Step duration in ms (default `100`)
4. Time quantum in simulation steps (default `2`)
5. Bonus features enabled (`Y`/`N`, default `Y`)
6. Custom car names and base speeds (`Y`/`N`, default `N`)

### GUI Controls (`--gui` or Menu Option 1)
- **Cars**: `3` to `6` car threads.
- **Finish (units)**: `40` to `300` units.
- **Time Quantum (steps)**: `1` to `10` simulation steps.
- **Step (ms)**: `20` to `500` ms per step.
- **Bonus checkbox**: toggles `WeatherThread`, boost/obstacle zones, and random step-1 events.
- **Start Race / Stop Race**: starts scheduling on the `main` thread, or stops the race and safely wakes and joins all threads.
