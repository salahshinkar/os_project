package racing.sync;

import racing.model.CarSnapshot;
import racing.model.WeatherType;

import java.util.List;

/**
 * Observer interface for rendering race progress to the console and/or Swing GUI.
 *
 * @author Ahmed Elsayed Elsayed (ID: 24100483)
 */
public interface RaceObserver {

    default void onCycleStarted(int cycleNumber) {}

    default void onTurnGranted(int cycleNumber, int turnNumber, CarSnapshot activeCar, List<CarSnapshot> allCars, WeatherType weather) {}

    default void onCarSkipped(int cycleNumber, CarSnapshot finishedCar) {}

    default void onStepUpdated(int cycleNumber, int turnNumber, int stepInQuantum, int totalQuantumSteps,
                               CarSnapshot activeCar, List<CarSnapshot> allCars, WeatherType weather, String eventNote) {}

    default void onTurnCompleted(int cycleNumber, int turnNumber, CarSnapshot carAfterTurn, List<CarSnapshot> allCars, WeatherType weather) {}

    default void onWeatherChanged(WeatherType oldWeather, WeatherType newWeather) {}

    default void onWinnerDeclared(CarSnapshot winner, int cycleNumber, int turnNumber) {}

    default void onRaceFinished(List<CarSnapshot> finalOrder, int totalCycles, int totalTurns) {}
}
