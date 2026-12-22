package racing;

import racing.model.RaceConfig;
import racing.sync.RoundRobinScheduler;
import racing.sync.SharedRaceState;
import racing.test.RaceTestSuite;
import racing.ui.ConsoleRenderer;
import racing.ui.RaceGuiFrame;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * Entry point for the Round-Robin Racing Game.
 *
 * The main thread runs the Round-Robin scheduler directly in every mode
 * (GUI + console, interactive console, default demo, and test suite).
 *
 * Optional CLI flags:
 *   --gui       Launch Swing GUI + console output
 *   --console   Run default console race directly
 *   --test      Run all 6 verification tests and exit
 *
 * @author Ahmed Abdalwahed (ID: 24102305)
 */
public class Main {

    private static final String[] DEFAULT_NAMES = {
            "Red Falcon", "Blue Viper", "Apex Storm", "Solar Drift", "Night Fury", "Phantom GT"
    };
    private static final int[] DEFAULT_SPEEDS = {6, 7, 5, 8, 6, 7};

    public static void main(String[] args) {
        // Keep ASCII digits (0-9) and avoid bidi reordering on Arabic Windows locales
        Locale.setDefault(Locale.US);

        if (args.length > 0) {
            String flag = args[0].trim().toLowerCase();
            switch (flag) {
                case "--test":
                case "--tests":
                    boolean allPassed = RaceTestSuite.runAllTests();
                    if (!allPassed) {
                        System.exit(1);
                    }
                    return;
                case "--console":
                    runDefaultConsoleDemo();
                    return;
                case "--gui":
                    runGuiModeOnMainThread();
                    return;
                default:
                    break;
            }
        }

        runInteractiveMenu();
    }

    private static void runInteractiveMenu() {
        Scanner scanner = new Scanner(System.in);
        System.out.println("================================================================================");
        System.out.println("        ALAMEIN INTERNATIONAL UNIVERSITY - CSE233 OPERATING SYSTEMS             ");
        System.out.println("                     PROJECT: ROUND-ROBIN RACING GAME                           ");
        System.out.println("================================================================================");
        System.out.println(" Select execution mode:");
        System.out.println("   [1] Launch Graphical UI + Live Console Trace (Includes Bonus Extensions)");
        System.out.println("   [2] Run Interactive Console Race (Custom Cars, Finish Line & Time Quantum)");
        System.out.println("   [3] Run Quick Default Console Race (4 Cars, Finish=100, Quantum=2 steps)");
        System.out.println("   [4] Run Automated Test Suite (6 Required Test Cases)");
        System.out.print(" Enter choice [1-4] (default = 1): ");

        String line = scanner.hasNextLine() ? scanner.nextLine().trim() : "1";
        if (line.isEmpty()) {
            line = "1";
        }

        switch (line) {
            case "1":
                runGuiModeOnMainThread();
                break;
            case "2":
                runConfiguredConsoleRace(scanner);
                break;
            case "3":
                runDefaultConsoleDemo();
                break;
            case "4":
                RaceTestSuite.runAllTests();
                break;
            default:
                System.out.println("Unrecognized option; launching default Console race...");
                runDefaultConsoleDemo();
                break;
        }
    }

    /**
     * Launches the Swing GUI window on the Event Dispatch Thread while keeping the
     * {@code main} thread dedicated to executing the Round-Robin Scheduler loop whenever
     * a race is started from the GUI.
     */
    private static void runGuiModeOnMainThread() {
        if (GraphicsEnvironment.isHeadless()) {
            System.out.println("Headless environment detected. Falling back to Console mode.");
            runDefaultConsoleDemo();
            return;
        }

        BlockingQueue<RaceGuiFrame.GuiCommand> commandQueue = new LinkedBlockingQueue<>();
        final RaceGuiFrame[] frameHolder = new RaceGuiFrame[1];

        try {
            SwingUtilities.invokeAndWait(() -> {
                RaceGuiFrame frame = new RaceGuiFrame(commandQueue);
                frame.setVisible(true);
                frameHolder[0] = frame;
            });
        } catch (Exception e) {
            System.err.println("Failed to launch GUI: " + e.getMessage());
            runDefaultConsoleDemo();
            return;
        }

        System.out.println("[Main Thread] GUI launched. Waiting for 'Start Race' command in GUI window...");

        // Main thread acts as the Round-Robin Scheduler whenever user clicks "Start Race"
        while (true) {
            try {
                RaceGuiFrame.GuiCommand cmd = commandQueue.take();
                if (cmd.exitRequested) {
                    System.out.println("[Main Thread] GUI closed. Exiting cleanly.");
                    break;
                }

                List<String> names = new ArrayList<>();
                List<Integer> speeds = new ArrayList<>();
                populateDefaultCars(cmd.carCount, names, speeds);

                RaceConfig config = new RaceConfig(
                        cmd.finishDistance,
                        cmd.timeQuantum,
                        cmd.stepDelayMs,
                        cmd.bonusEnabled
                );
                SharedRaceState state = new SharedRaceState(config, names, speeds);

                ConsoleRenderer consoleRenderer = new ConsoleRenderer(config, true);
                state.addObserver(consoleRenderer);
                state.addObserver(frameHolder[0]);

                frameHolder[0].bindToRace(state);
                consoleRenderer.printInitialConfiguration(state.getAllCarSnapshots());

                // Main thread directly executes Round-Robin scheduling
                RoundRobinScheduler scheduler = new RoundRobinScheduler(state);
                scheduler.runRace();

                frameHolder[0].markRaceIdle();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private static void runConfiguredConsoleRace(Scanner scanner) {
        int carCount = promptInt(scanner, "Enter number of cars (minimum 3, default = 4): ", 4, 3, 12);
        int finishDist = promptInt(scanner, "Enter finish-line distance in units (default = 100): ", 100, 20, 1000);
        int stepDelay = promptInt(scanner, "Enter simulation step duration in ms (default = 100): ", 100, 0, 1000);
        int quantum = promptInt(scanner,
                String.format("Enter Time Quantum in simulation steps (1 step = %d ms, default = 2): ", stepDelay),
                2, 1, 20);

        System.out.print("Enable Bonus Features (Weather Thread, Boost Zones, Obstacles)? [Y/n]: ");
        String bonusInput = scanner.hasNextLine() ? scanner.nextLine().trim().toLowerCase() : "y";
        boolean bonusEnabled = !bonusInput.startsWith("n");

        System.out.print("Customize individual car names and base speeds? [y/N]: ");
        String customCarsInput = scanner.hasNextLine() ? scanner.nextLine().trim().toLowerCase() : "n";
        boolean customCars = customCarsInput.startsWith("y");

        List<String> names = new ArrayList<>();
        List<Integer> speeds = new ArrayList<>();

        if (customCars) {
            for (int i = 0; i < carCount; i++) {
                String defaultName = DEFAULT_NAMES[i % DEFAULT_NAMES.length]
                        + (i >= DEFAULT_NAMES.length ? "-" + (i + 1) : "");
                System.out.printf("  Car #%d Name (default = %s): ", i + 1, defaultName);
                String name = scanner.hasNextLine() ? scanner.nextLine().trim() : "";
                if (name.isEmpty()) {
                    name = defaultName;
                }
                int defSpeed = DEFAULT_SPEEDS[i % DEFAULT_SPEEDS.length];
                int speed = promptInt(scanner,
                        String.format("  Car #%d Base Speed in units/step (default = %d): ", i + 1, defSpeed),
                        defSpeed, 1, 50);
                names.add(name);
                speeds.add(speed);
            }
        } else {
            populateDefaultCars(carCount, names, speeds);
        }

        RaceConfig config = new RaceConfig(finishDist, quantum, stepDelay, bonusEnabled);
        SharedRaceState state = new SharedRaceState(config, names, speeds);
        ConsoleRenderer renderer = new ConsoleRenderer(config, true);
        state.addObserver(renderer);

        renderer.printInitialConfiguration(state.getAllCarSnapshots());
        RoundRobinScheduler scheduler = new RoundRobinScheduler(state);
        scheduler.runRace();
    }

    private static void runDefaultConsoleDemo() {
        List<String> names = Arrays.asList("Red Falcon", "Blue Viper", "Apex Storm", "Solar Drift");
        List<Integer> speeds = Arrays.asList(7, 8, 6, 9);

        RaceConfig config = new RaceConfig(100, 2, 60, true);
        SharedRaceState state = new SharedRaceState(config, names, speeds);
        ConsoleRenderer renderer = new ConsoleRenderer(config, true);
        state.addObserver(renderer);

        renderer.printInitialConfiguration(state.getAllCarSnapshots());
        RoundRobinScheduler scheduler = new RoundRobinScheduler(state, 12345L);
        scheduler.runRace();
    }

    private static void populateDefaultCars(int count, List<String> names, List<Integer> speeds) {
        for (int i = 0; i < count; i++) {
            String name = DEFAULT_NAMES[i % DEFAULT_NAMES.length]
                    + (i >= DEFAULT_NAMES.length ? "-" + (i + 1) : "");
            names.add(name);
            speeds.add(DEFAULT_SPEEDS[i % DEFAULT_SPEEDS.length]);
        }
    }

    private static int promptInt(Scanner scanner, String prompt, int defaultVal, int min, int max) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            return defaultVal;
        }
        String raw = scanner.nextLine().trim();
        if (raw.isEmpty()) {
            return defaultVal;
        }
        try {
            int val = Integer.parseInt(raw);
            if (val < min || val > max) {
                System.out.printf("  Value out of range [%d..%d]; using default %d.%n", min, max, defaultVal);
                return defaultVal;
            }
            return val;
        } catch (NumberFormatException e) {
            System.out.printf("  Invalid integer; using default %d.%n", defaultVal);
            return defaultVal;
        }
    }
}
