package racing.ui;

import racing.model.CarSnapshot;
import racing.model.CarStatus;
import racing.model.RaceConfig;
import racing.model.TrackZone;
import racing.model.WeatherType;
import racing.sync.RaceObserver;

import java.util.List;

/**
 * Formats and prints initial race configuration, live ASCII track visualizations,
 * Round-Robin cycle/turn headers, winner announcements, and final standings to the console.
 *
 * @author Rana Kamal (ID: 24100545)
 */
public class ConsoleRenderer implements RaceObserver {

    private static final int TRACK_BAR_WIDTH = 40;

    private final RaceConfig config;
    private final boolean printStepDetails;

    public ConsoleRenderer(RaceConfig config, boolean printStepDetails) {
        this.config = config;
        this.printStepDetails = printStepDetails;
    }

    public synchronized void printInitialConfiguration(List<CarSnapshot> cars) {
        System.out.println("================================================================================");
        System.out.println("                   ROUND-ROBIN RACING GAME - INITIAL SETUP                      ");
        System.out.println("================================================================================");
        System.out.printf(" Scheduler Thread      : %s (Main-Thread Cyclic Round-Robin)%n",
                Thread.currentThread().getName());
        System.out.printf(" Number of Cars        : %d (1 dedicated Thread per car)%n", cars.size());
        System.out.printf(" Finish-Line Distance  : %d units%n", config.getFinishLineDistance());
        System.out.printf(" Time Quantum          : %d simulation step(s) per turn (%d ms/step = %d ms slice)%n",
                config.getTimeQuantum(), config.getStepDelayMs(), config.getTotalQuantumMillis());
        System.out.printf(" Synchronization       : Fair ReentrantLock (Mutex) + Per-Car Condition Variables%n");
        System.out.printf(" Bonus Extensions      : %s%n",
                config.isBonusFeaturesEnabled()
                        ? "ENABLED (Weather Thread, Boost Zones, Obstacles, Random Events)"
                        : "DISABLED (Core Deterministic Mode)");

        if (config.isBonusFeaturesEnabled() && !config.getTrackZones().isEmpty()) {
            System.out.println(" Track Special Zones   :");
            for (TrackZone zone : config.getTrackZones()) {
                System.out.println("   - " + zone);
            }
        }

        System.out.println("--------------------------------------------------------------------------------");
        System.out.printf(" %-6s | %-18s | %-12s | %-12s | %-10s%n",
                "Car ID", "Car Name", "Initial Pos", "Base Speed", "Status");
        System.out.println("--------------------------------------------------------------------------------");
        for (CarSnapshot car : cars) {
            System.out.printf(" #%-5d | %-18s | %-12s | %-12s | %-10s%n",
                    car.getId(),
                    car.getName(),
                    car.getPosition() + " units",
                    car.getBaseSpeed() + " u/step",
                    car.getStatus());
        }
        System.out.println("================================================================================");
        System.out.println();
    }

    @Override
    public synchronized void onCycleStarted(int cycleNumber) {
        System.out.printf("%n==================== [ ROUND-ROBIN CYCLE #%d ] ====================%n", cycleNumber);
    }

    @Override
    public synchronized void onTurnGranted(int cycleNumber, int turnNumber, CarSnapshot activeCar,
                              List<CarSnapshot> allCars, WeatherType weather) {
        if (config.isBonusFeaturesEnabled()) {
            System.out.printf("[Cycle %d | Turn #%d] Scheduler grants %d-step quantum to Car #%d (%s) | Weather: %s%n",
                    cycleNumber, turnNumber, config.getTimeQuantum(),
                    activeCar.getId(), activeCar.getName(), weather.getDisplayName());
        } else {
            System.out.printf("[Cycle %d | Turn #%d] Scheduler grants %d-step quantum to Car #%d (%s)%n",
                    cycleNumber, turnNumber, config.getTimeQuantum(),
                    activeCar.getId(), activeCar.getName());
        }
    }

    @Override
    public synchronized void onCarSkipped(int cycleNumber, CarSnapshot finishedCar) {
        System.out.printf("[Cycle %d | SKIP] Car #%d (%s) already FINISHED (Rank #%d) -> skipped by scheduler.%n",
                cycleNumber, finishedCar.getId(), finishedCar.getName(), finishedCar.getFinishRank());
    }

    @Override
    public synchronized void onStepUpdated(int cycleNumber, int turnNumber, int stepInQuantum, int totalQuantumSteps,
                              CarSnapshot activeCar, List<CarSnapshot> allCars,
                              WeatherType weather, String eventNote) {
        if (printStepDetails) {
            System.out.printf("   -> Step %d/%d | Car #%d (%s): %s%n",
                    stepInQuantum, totalQuantumSteps, activeCar.getId(), activeCar.getName(), eventNote);
        }
    }

    @Override
    public synchronized void onTurnCompleted(int cycleNumber, int turnNumber, CarSnapshot carAfterTurn,
                                List<CarSnapshot> allCars, WeatherType weather) {
        printTrackSnapshot(cycleNumber, turnNumber, carAfterTurn.getId(), allCars, weather);
    }

    @Override
    public synchronized void onWeatherChanged(WeatherType oldWeather, WeatherType newWeather) {
        System.out.printf("   *** [WeatherUpdateThread] Weather changed: %s -> %s (%s) ***%n",
                oldWeather.getDisplayName(), newWeather.getDisplayName(), newWeather.getDescription());
    }

    @Override
    public synchronized void onWinnerDeclared(CarSnapshot winner, int cycleNumber, int turnNumber) {
        System.out.println();
        System.out.println("********************************************************************************");
        System.out.printf("  WINNER DECLARED! Car #%d (%s) crossed the finish line first!%n",
                winner.getId(), winner.getName());
        System.out.printf("  Achieved in Cycle #%d (Turn #%d) at position %d/%d units.%n",
                cycleNumber, turnNumber, winner.getPosition(), config.getFinishLineDistance());
        System.out.println("  Remaining cars will continue racing to complete the final standings.");
        System.out.println("********************************************************************************");
        System.out.println();
    }

    @Override
    public synchronized void onRaceFinished(List<CarSnapshot> finalOrder, int totalCycles, int totalTurns) {
        System.out.println();
        System.out.println("================================================================================");
        System.out.println("                         FINAL RACE RESULTS & STANDINGS                         ");
        System.out.println("================================================================================");
        System.out.printf(" Total Round-Robin Cycles : %d%n", totalCycles);
        System.out.printf(" Total Turns Executed     : %d%n", totalTurns);
        if (!finalOrder.isEmpty()) {
            CarSnapshot winner = finalOrder.get(0);
            System.out.printf(" Official Race Winner     : Car #%d - %s%n", winner.getId(), winner.getName());
        }
        System.out.println("--------------------------------------------------------------------------------");
        System.out.printf(" %-6s | %-6s | %-18s | %-14s | %-11s | %-10s%n",
                "Place", "Car ID", "Car Name", "Final Position", "Turns Taken", "Status");
        System.out.println("--------------------------------------------------------------------------------");
        for (int i = 0; i < finalOrder.size(); i++) {
            CarSnapshot car = finalOrder.get(i);
            String placeLabel = formatOrdinal(i + 1);
            System.out.printf(" %-6s | #%-5d | %-18s | %4d / %-7d | %-11d | %-10s%n",
                    placeLabel,
                    car.getId(),
                    car.getName(),
                    car.getPosition(),
                    config.getFinishLineDistance(),
                    car.getTurnsTaken(),
                    car.getStatus());
        }
        System.out.println("================================================================================");
    }

    public void printTrackSnapshot(int cycleNumber, int turnNumber, int lastActiveCarId,
                                   List<CarSnapshot> cars, WeatherType weather) {
        int finishDist = config.getFinishLineDistance();
        System.out.printf("   --- Track Snapshot (After Cycle %d, Turn #%d)%s ---%n",
                cycleNumber,
                turnNumber,
                config.isBonusFeaturesEnabled() ? " [Weather: " + weather.getDisplayName() + "]" : "");

        for (CarSnapshot car : cars) {
            String bar = buildTrackBar(car.getPosition(), finishDist, car.getStatus());
            String turnMarker = (car.getId() == lastActiveCarId) ? "*" : " ";
            String rankSuffix = car.getFinishRank() > 0 ? " (Rank #" + car.getFinishRank() + ")" : "";
            System.out.printf("   %s Car #%d %-14s |%s| %3d/%-3d [%-8s]%s%n",
                    turnMarker,
                    car.getId(),
                    truncate(car.getName(), 14),
                    bar,
                    car.getPosition(),
                    finishDist,
                    car.getStatus(),
                    rankSuffix);
        }
    }

    private String buildTrackBar(int position, int finishDistance, CarStatus status) {
        int clamped = Math.max(0, Math.min(position, finishDistance));
        int carCell = (int) Math.round(((double) clamped / finishDistance) * (TRACK_BAR_WIDTH - 1));
        char[] cells = new char[TRACK_BAR_WIDTH];
        for (int i = 0; i < TRACK_BAR_WIDTH; i++) {
            if (i < carCell) {
                cells[i] = '=';
            } else if (i == carCell) {
                cells[i] = (status == CarStatus.FINISHED) ? 'F'
                        : (status == CarStatus.BLOCKED) ? 'X' : '>';
            } else {
                cells[i] = '.';
            }
        }

        // Overlay boost (+) and obstacle (!) markers on unvisited cells if bonus is active
        if (config.isBonusFeaturesEnabled()) {
            for (TrackZone zone : config.getTrackZones()) {
                int markerIdx = (int) Math.round(((double) zone.getStartPos() / finishDistance) * (TRACK_BAR_WIDTH - 1));
                if (markerIdx > carCell && markerIdx < TRACK_BAR_WIDTH) {
                    cells[markerIdx] = (zone.getType() == TrackZone.ZoneType.BOOST) ? '+' : '!';
                }
            }
        }
        return new String(cells);
    }

    private static String truncate(String s, int maxLen) {
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen - 1) + ".";
    }

    private static String formatOrdinal(int rank) {
        if (rank == 1) return "1st";
        if (rank == 2) return "2nd";
        if (rank == 3) return "3rd";
        return rank + "th";
    }
}
