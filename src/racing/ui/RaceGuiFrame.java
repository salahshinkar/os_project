package racing.ui;

import racing.model.CarSnapshot;
import racing.model.CarStatus;
import racing.model.RaceConfig;
import racing.model.TrackZone;
import racing.model.WeatherType;
import racing.sync.RaceObserver;
import racing.sync.SharedRaceState;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;

/**
 * Graphical User Interface (Bonus Extension) built with standard Java Swing.
 *
 * Keeps the Round-Robin scheduling behavior visually transparent:
 * - Displays the cyclic Round-Robin queue at the top, highlighting which car currently owns the turn
 *   and which cars are WAITING, BLOCKED, or FINISHED (skipped).
 * - Renders the live multi-lane track, boost zones, obstacle zones, dynamic weather badge,
 *   and a live scheduling log.
 * - Dispatches race start requests back to the {@code main} thread so the {@code main} thread
 *   itself always acts as the Round-Robin Scheduler.
 *
 * @author Rana Kamal (ID: 24100545)
 */
public class RaceGuiFrame extends JFrame implements RaceObserver {

    public static class GuiCommand {
        public final boolean exitRequested;
        public final int carCount;
        public final int finishDistance;
        public final int timeQuantum;
        public final long stepDelayMs;
        public final boolean bonusEnabled;

        private GuiCommand(boolean exitRequested, int carCount, int finishDistance,
                           int timeQuantum, long stepDelayMs, boolean bonusEnabled) {
            this.exitRequested = exitRequested;
            this.carCount = carCount;
            this.finishDistance = finishDistance;
            this.timeQuantum = timeQuantum;
            this.stepDelayMs = stepDelayMs;
            this.bonusEnabled = bonusEnabled;
        }

        public static GuiCommand startRace(int carCount, int finishDistance,
                                           int timeQuantum, long stepDelayMs, boolean bonusEnabled) {
            return new GuiCommand(false, carCount, finishDistance, timeQuantum, stepDelayMs, bonusEnabled);
        }

        public static GuiCommand exitApp() {
            return new GuiCommand(true, 0, 0, 0, 0, false);
        }
    }

    private static final Color[] CAR_COLORS = {
            new Color(239, 68, 68),   // Red
            new Color(59, 130, 246),  // Blue
            new Color(16, 185, 129),  // Emerald
            new Color(245, 158, 11),  // Amber
            new Color(168, 85, 247),  // Purple
            new Color(6, 182, 212)    // Cyan
    };

    private final BlockingQueue<GuiCommand> commandQueue;

    // Configuration controls
    private final JSpinner carsSpinner = new JSpinner(new SpinnerNumberModel(4, 3, 6, 1));
    private final JSpinner finishSpinner = new JSpinner(new SpinnerNumberModel(100, 40, 300, 10));
    private final JSpinner quantumSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 10, 1));
    private final JSpinner delaySpinner = new JSpinner(new SpinnerNumberModel(130, 20, 500, 10));
    private final JCheckBox bonusCheck = new JCheckBox("Bonus (Weather Thread + Zones + Events)", true);
    private final JButton startButton = new JButton("Start Race");
    private final JButton stopButton = new JButton("Stop Race");

    // Status dashboard labels
    private final JLabel cycleLabel = new JLabel("Cycle: -");
    private final JLabel turnLabel = new JLabel("Turn: -");
    private final JLabel activeCarLabel = new JLabel("Active Thread: Idle");
    private final JLabel quantumStepLabel = new JLabel("Quantum Slice: -");
    private final JLabel weatherLabel = new JLabel("Weather: Clear Sky (100%)");
    private final JLabel winnerBannerLabel = new JLabel("Configure parameters above and click 'Start Race'");

    // Custom visual panels
    private final TrackCanvasPanel trackCanvas = new TrackCanvasPanel();
    private final JTextArea eventLogArea = new JTextArea(8, 60);

    // Volatile references updated for GUI rendering
    private volatile SharedRaceState activeRaceState;
    private volatile RaceConfig currentConfig = new RaceConfig(100, 2, 130, true);
    private volatile List<CarSnapshot> latestCars = Collections.emptyList();
    private volatile int activeCarId = -1;
    private volatile int currentCycle = 0;
    private volatile int currentTurn = 0;
    private volatile WeatherType latestWeather = WeatherType.CLEAR;

    public RaceGuiFrame(BlockingQueue<GuiCommand> commandQueue) {
        super("CSE233 Operating Systems - Round-Robin Racing Game");
        this.commandQueue = commandQueue;

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(980, 700));
        setPreferredSize(new Dimension(1060, 740));
        setLayout(new BorderLayout(8, 8));

        add(buildTopControlAndStatusPanel(), BorderLayout.NORTH);

        eventLogArea.setEditable(false);
        eventLogArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        eventLogArea.setBackground(new Color(17, 24, 39));
        eventLogArea.setForeground(new Color(229, 231, 235));
        JScrollPane logScroll = new JScrollPane(eventLogArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Live Round-Robin Scheduler & Synchronization Log"));

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, trackCanvas, logScroll);
        splitPane.setResizeWeight(0.68);
        splitPane.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        add(splitPane, BorderLayout.CENTER);

        wireActions();
        pack();
        setLocationRelativeTo(null);
    }

    private JPanel buildTopControlAndStatusPanel() {
        JPanel container = new JPanel(new BorderLayout(6, 6));
        container.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));

        // Row 1: Race configuration inputs
        JPanel configPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        configPanel.setBorder(BorderFactory.createTitledBorder("Race Setup & Time Quantum Configuration"));
        configPanel.add(new JLabel("Cars:"));
        configPanel.add(carsSpinner);
        configPanel.add(new JLabel("Finish (units):"));
        configPanel.add(finishSpinner);
        configPanel.add(new JLabel("Time Quantum (steps):"));
        configPanel.add(quantumSpinner);
        configPanel.add(new JLabel("Step (ms):"));
        configPanel.add(delaySpinner);
        configPanel.add(bonusCheck);

        startButton.setBackground(new Color(22, 163, 74));
        startButton.setForeground(Color.WHITE);
        startButton.setFocusPainted(false);

        stopButton.setBackground(new Color(220, 38, 38));
        stopButton.setForeground(Color.WHITE);
        stopButton.setFocusPainted(false);
        stopButton.setEnabled(false);

        configPanel.add(startButton);
        configPanel.add(stopButton);

        // Row 2: Live Round-Robin metrics bar
        JPanel metricsPanel = new JPanel(new GridLayout(1, 5, 8, 4));
        metricsPanel.setBorder(BorderFactory.createTitledBorder("Round-Robin Scheduler Telemetry (Main Thread)"));
        Font metricFont = new Font(Font.SANS_SERIF, Font.BOLD, 13);
        for (JLabel lbl : new JLabel[]{cycleLabel, turnLabel, activeCarLabel, quantumStepLabel, weatherLabel}) {
            lbl.setFont(metricFont);
            lbl.setHorizontalAlignment(JLabel.CENTER);
            metricsPanel.add(lbl);
        }

        // Row 3: Winner / Status Banner
        JPanel bannerPanel = new JPanel(new BorderLayout());
        bannerPanel.setBackground(new Color(30, 41, 59));
        bannerPanel.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        winnerBannerLabel.setForeground(new Color(253, 224, 71));
        winnerBannerLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        bannerPanel.add(winnerBannerLabel, BorderLayout.CENTER);

        container.add(configPanel, BorderLayout.NORTH);
        container.add(metricsPanel, BorderLayout.CENTER);
        container.add(bannerPanel, BorderLayout.SOUTH);
        return container;
    }

    private void wireActions() {
        startButton.addActionListener(e -> {
            int cars = (Integer) carsSpinner.getValue();
            int finish = (Integer) finishSpinner.getValue();
            int quantum = (Integer) quantumSpinner.getValue();
            long delay = ((Integer) delaySpinner.getValue()).longValue();
            boolean bonus = bonusCheck.isSelected();

            setControlsRunningState(true);
            eventLogArea.setText("");
            appendLog(String.format(
                    "[Setup] Requesting race on main scheduler thread: %d cars, finish=%d units, quantum=%d step(s) (%d ms/step), bonus=%s",
                    cars, finish, quantum, delay, bonus));
            commandQueue.offer(GuiCommand.startRace(cars, finish, quantum, delay, bonus));
        });

        stopButton.addActionListener(e -> {
            SharedRaceState state = this.activeRaceState;
            if (state != null) {
                appendLog("[User Action] Stop signal sent to Round-Robin Scheduler. Waking blocked threads...");
                state.stopRace();
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                SharedRaceState state = activeRaceState;
                if (state != null) {
                    state.stopRace();
                }
                commandQueue.offer(GuiCommand.exitApp());
            }
        });
    }

    public void bindToRace(SharedRaceState state) {
        this.activeRaceState = state;
        this.currentConfig = state.getConfig();
        this.latestCars = state.getAllCarSnapshots();
        this.activeCarId = -1;
        this.currentCycle = 0;
        this.currentTurn = 0;
        this.latestWeather = state.getCurrentWeather();

        SwingUtilities.invokeLater(() -> {
            setControlsRunningState(true);
            winnerBannerLabel.setText("Race in progress! Observe cyclic Round-Robin turn allocation below.");
            updateTelemetryLabels(0, 0, "Starting...", "-", latestWeather);
            trackCanvas.repaint();
        });
    }

    public void markRaceIdle() {
        SwingUtilities.invokeLater(() -> {
            this.activeCarId = -1;
            setControlsRunningState(false);
            trackCanvas.repaint();
        });
    }

    private void setControlsRunningState(boolean running) {
        startButton.setEnabled(!running);
        stopButton.setEnabled(running);
        carsSpinner.setEnabled(!running);
        finishSpinner.setEnabled(!running);
        quantumSpinner.setEnabled(!running);
        delaySpinner.setEnabled(!running);
        bonusCheck.setEnabled(!running);
    }

    private void updateTelemetryLabels(int cycle, int turn, String activeThreadText,
                                       String quantumText, WeatherType weather) {
        cycleLabel.setText("RR Cycle: #" + (cycle > 0 ? cycle : "-"));
        turnLabel.setText("Turn: #" + (turn > 0 ? turn : "-"));
        activeCarLabel.setText("Active: " + activeThreadText);
        quantumStepLabel.setText("Quantum: " + quantumText);
        if (currentConfig.isBonusFeaturesEnabled()) {
            int pct = (int) Math.round(weather.getSpeedMultiplier() * 100);
            weatherLabel.setText("Weather: " + weather.getDisplayName() + " (" + pct + "%)");
        } else {
            weatherLabel.setText("Weather: N/A (Core Mode)");
        }
    }

    private void appendLog(String line) {
        SwingUtilities.invokeLater(() -> {
            eventLogArea.append(line + "\n");
            eventLogArea.setCaretPosition(eventLogArea.getDocument().getLength());
        });
    }

    @Override
    public void onCycleStarted(int cycleNumber) {
        this.currentCycle = cycleNumber;
        appendLog(String.format("----- Round-Robin Cycle #%d started -----", cycleNumber));
    }

    @Override
    public void onTurnGranted(int cycleNumber, int turnNumber, CarSnapshot activeCar,
                              List<CarSnapshot> allCars, WeatherType weather) {
        this.currentCycle = cycleNumber;
        this.currentTurn = turnNumber;
        this.activeCarId = activeCar.getId();
        this.latestCars = allCars;
        this.latestWeather = weather;

        appendLog(String.format("[Cycle %d | Turn #%d] Granted %d-step quantum to Car #%d (%s)",
                cycleNumber, turnNumber, currentConfig.getTimeQuantum(),
                activeCar.getId(), activeCar.getName()));

        SwingUtilities.invokeLater(() -> {
            updateTelemetryLabels(cycleNumber, turnNumber,
                    "Car #" + activeCar.getId() + " (" + activeCar.getName() + ")",
                    "0 / " + currentConfig.getTimeQuantum() + " steps",
                    weather);
            trackCanvas.repaint();
        });
    }

    @Override
    public void onCarSkipped(int cycleNumber, CarSnapshot finishedCar) {
        appendLog(String.format("[Cycle %d | SKIP] Car #%d (%s) is FINISHED (Rank #%d) -> skipped.",
                cycleNumber, finishedCar.getId(), finishedCar.getName(), finishedCar.getFinishRank()));
    }

    @Override
    public void onStepUpdated(int cycleNumber, int turnNumber, int stepInQuantum, int totalQuantumSteps,
                              CarSnapshot activeCar, List<CarSnapshot> allCars,
                              WeatherType weather, String eventNote) {
        this.latestCars = allCars;
        this.latestWeather = weather;
        appendLog(String.format("   Step %d/%d | Car #%d: %s",
                stepInQuantum, totalQuantumSteps, activeCar.getId(), eventNote));

        SwingUtilities.invokeLater(() -> {
            updateTelemetryLabels(cycleNumber, turnNumber,
                    "Car #" + activeCar.getId() + " (" + activeCar.getName() + ")",
                    stepInQuantum + " / " + totalQuantumSteps + " steps",
                    weather);
            trackCanvas.repaint();
        });
    }

    @Override
    public void onTurnCompleted(int cycleNumber, int turnNumber, CarSnapshot carAfterTurn,
                                List<CarSnapshot> allCars, WeatherType weather) {
        this.latestCars = allCars;
        this.latestWeather = weather;
        SwingUtilities.invokeLater(trackCanvas::repaint);
    }

    @Override
    public void onWeatherChanged(WeatherType oldWeather, WeatherType newWeather) {
        this.latestWeather = newWeather;
        appendLog(String.format("*** [WeatherUpdateThread] %s -> %s (%s) ***",
                oldWeather.getDisplayName(), newWeather.getDisplayName(), newWeather.getDescription()));
        SwingUtilities.invokeLater(() -> {
            updateTelemetryLabels(currentCycle, currentTurn, activeCarLabel.getText().replace("Active: ", ""),
                    quantumStepLabel.getText().replace("Quantum: ", ""), newWeather);
            trackCanvas.repaint();
        });
    }

    @Override
    public void onWinnerDeclared(CarSnapshot winner, int cycleNumber, int turnNumber) {
        String msg = String.format("WINNER: Car #%d (%s) finished 1st in Cycle #%d (Turn #%d)! Remaining cars finishing...",
                winner.getId(), winner.getName(), cycleNumber, turnNumber);
        appendLog(">>> " + msg);
        SwingUtilities.invokeLater(() -> winnerBannerLabel.setText(msg));
    }

    @Override
    public void onRaceFinished(List<CarSnapshot> finalOrder, int totalCycles, int totalTurns) {
        StringBuilder summary = new StringBuilder("FINAL ORDER: ");
        for (int i = 0; i < finalOrder.size(); i++) {
            CarSnapshot c = finalOrder.get(i);
            if (i > 0) summary.append("  |  ");
            summary.append("#").append(i + 1).append(": Car #").append(c.getId())
                    .append(" ").append(c.getName())
                    .append(" (").append(c.getPosition()).append("u, ").append(c.getTurnsTaken()).append(" turns)");
        }
        appendLog("=== RACE COMPLETE (" + totalCycles + " cycles, " + totalTurns + " turns) ===");
        appendLog(summary.toString());

        SwingUtilities.invokeLater(() -> {
            this.activeCarId = -1;
            winnerBannerLabel.setText(summary.toString());
            updateTelemetryLabels(totalCycles, totalTurns, "All Threads Joined", "Complete", latestWeather);
            trackCanvas.repaint();
        });
    }

    /**
     * Custom 2D canvas drawing the cyclic Round-Robin queue header and multi-lane race track.
     */
    private class TrackCanvasPanel extends JPanel {

        TrackCanvasPanel() {
            setBackground(new Color(15, 23, 42));
            setPreferredSize(new Dimension(960, 400));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            List<CarSnapshot> cars = latestCars;

            if (cars == null || cars.isEmpty()) {
                g2.setColor(new Color(148, 163, 184));
                g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
                String hint = "Click 'Start Race' to spawn Car Threads and begin Round-Robin Scheduling";
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(hint, Math.max(20, (width - fm.stringWidth(hint)) / 2), height / 2);
                g2.dispose();
                return;
            }

            // 1. Draw Round-Robin Cyclic Queue Strip at the top
            drawRoundRobinQueueStrip(g2, cars, width);

            // 2. Draw Multi-Lane Asphalt Track
            int trackTop = 64;
            int trackBottom = height - 24;
            int leftMargin = 165;
            int rightMargin = 95;
            int trackWidth = Math.max(200, width - leftMargin - rightMargin);
            int laneCount = cars.size();
            int laneHeight = Math.max(42, (trackBottom - trackTop) / laneCount);
            int finishDist = currentConfig.getFinishLineDistance();

            // Draw special track zones (Boost & Obstacles) across lanes if bonus enabled
            if (currentConfig.isBonusFeaturesEnabled()) {
                for (TrackZone zone : currentConfig.getTrackZones()) {
                    int zx1 = leftMargin + (int) Math.round(((double) zone.getStartPos() / finishDist) * trackWidth);
                    int zx2 = leftMargin + (int) Math.round(((double) zone.getEndPos() / finishDist) * trackWidth);
                    int zw = Math.max(8, zx2 - zx1);

                    if (zone.getType() == TrackZone.ZoneType.BOOST) {
                        g2.setColor(new Color(16, 185, 129, 55));
                        g2.fillRect(zx1, trackTop, zw, laneHeight * laneCount);
                        g2.setColor(new Color(52, 211, 153));
                        g2.drawString("BOOST", zx1, trackTop - 4);
                    } else {
                        g2.setColor(new Color(239, 68, 68, 55));
                        g2.fillRect(zx1, trackTop, zw, laneHeight * laneCount);
                        g2.setColor(new Color(248, 113, 113));
                        g2.drawString("HAZARD", zx1, trackTop - 4);
                    }
                }
            }

            // Draw start & finish lines
            g2.setColor(new Color(148, 163, 184));
            g2.setStroke(new BasicStroke(2f));
            g2.drawLine(leftMargin, trackTop, leftMargin, trackTop + laneHeight * laneCount);

            int finishX = leftMargin + trackWidth;
            drawCheckeredFinishLine(g2, finishX, trackTop, laneHeight * laneCount);

            // Draw each car lane
            for (int i = 0; i < laneCount; i++) {
                CarSnapshot car = cars.get(i);
                int y = trackTop + i * laneHeight;
                boolean isCurrentTurn = (car.getId() == activeCarId);

                // Highlight active lane granted the Round-Robin quantum
                if (isCurrentTurn) {
                    g2.setColor(new Color(30, 58, 138, 95));
                    g2.fillRect(10, y + 1, width - 20, laneHeight - 2);
                } else {
                    g2.setColor(new Color(30, 41, 59, 130));
                    g2.fillRect(leftMargin, y + 1, trackWidth, laneHeight - 2);
                }

                // Lane divider
                g2.setColor(new Color(71, 85, 105));
                g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                        10f, new float[]{6f, 6f}, 0f));
                g2.drawLine(leftMargin, y + laneHeight, finishX, y + laneHeight);
                g2.setStroke(new BasicStroke(1.5f));

                // Left label: Car name, base speed, and thread state badge
                Color carColor = CAR_COLORS[i % CAR_COLORS.length];
                g2.setColor(Color.WHITE);
                g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
                g2.drawString("#" + car.getId() + " " + car.getName(), 16, y + laneHeight / 2 - 4);

                g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
                g2.setColor(getStatusColor(car.getStatus(), isCurrentTurn));
                String stateText = car.getStatus().toString()
                        + " (" + car.getBaseSpeed() + "u/s)"
                        + (car.getFinishRank() > 0 ? " #" + car.getFinishRank() : "");
                g2.drawString(stateText, 16, y + laneHeight / 2 + 13);

                // Compute car X coordinate along track
                double progress = Math.min(1.0, (double) car.getPosition() / finishDist);
                int carWidth = 44;
                int carHeight = Math.min(24, laneHeight - 14);
                int carX = leftMargin + (int) Math.round(progress * (trackWidth - carWidth));
                int carY = y + (laneHeight - carHeight) / 2;

                // Draw progress trail
                g2.setColor(new Color(carColor.getRed(), carColor.getGreen(), carColor.getBlue(), 75));
                g2.fillRoundRect(leftMargin + 2, carY + carHeight / 3, Math.max(0, carX - leftMargin), carHeight / 3, 4, 4);

                // Draw car body
                g2.setColor(carColor);
                g2.fillRoundRect(carX, carY, carWidth, carHeight, 10, 10);
                if (isCurrentTurn) {
                    g2.setColor(new Color(250, 204, 21));
                    g2.setStroke(new BasicStroke(2.5f));
                    g2.drawRoundRect(carX - 2, carY - 2, carWidth + 4, carHeight + 4, 12, 12);
                }

                // Windshield & ID on car
                g2.setColor(new Color(15, 23, 42, 180));
                g2.fillRoundRect(carX + carWidth - 15, carY + 3, 10, carHeight - 6, 4, 4);
                g2.setColor(Color.WHITE);
                g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
                g2.drawString("C" + car.getId(), carX + 6, carY + carHeight / 2 + 4);

                // Right column: exact position & turns
                g2.setColor(new Color(226, 232, 240));
                g2.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
                g2.drawString(String.format("%3d/%d", car.getPosition(), finishDist), finishX + 12, y + laneHeight / 2 + 4);
            }

            g2.dispose();
        }

        private void drawRoundRobinQueueStrip(Graphics2D g2, List<CarSnapshot> cars, int panelWidth) {
            int y = 10;
            int h = 34;
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            g2.setColor(new Color(148, 163, 184));
            String label = "Cyclic RR Order:";
            g2.drawString(label, 16, y + 22);

            int x = 135;
            int boxW = Math.min(145, Math.max(95, (panelWidth - 170) / cars.size() - 18));
            for (int i = 0; i < cars.size(); i++) {
                CarSnapshot c = cars.get(i);
                boolean active = (c.getId() == activeCarId);

                Color fill;
                if (active) {
                    fill = new Color(22, 163, 74);
                } else if (c.getStatus() == CarStatus.FINISHED) {
                    fill = new Color(51, 65, 85);
                } else if (c.getStatus() == CarStatus.BLOCKED) {
                    fill = new Color(180, 83, 9);
                } else {
                    fill = new Color(30, 41, 59);
                }

                g2.setColor(fill);
                g2.fillRoundRect(x, y, boxW, h, 10, 10);
                g2.setColor(active ? new Color(250, 204, 21) : new Color(100, 116, 139));
                g2.setStroke(new BasicStroke(active ? 2.2f : 1f));
                g2.drawRoundRect(x, y, boxW, h, 10, 10);

                g2.setColor(c.getStatus() == CarStatus.FINISHED ? new Color(148, 163, 184) : Color.WHITE);
                String text = "C" + c.getId() + ": " + (c.getStatus() == CarStatus.FINISHED ? "SKIP(#" + c.getFinishRank() + ")" : c.getStatus());
                g2.drawString(text, x + 8, y + 21);

                x += boxW;
                if (i < cars.size() - 1) {
                    g2.setColor(new Color(148, 163, 184));
                    g2.drawString("->", x + 3, y + 21);
                    x += 20;
                }
            }
        }

        private void drawCheckeredFinishLine(Graphics2D g2, int x, int top, int totalHeight) {
            int cell = 8;
            for (int row = 0; row < totalHeight / cell; row++) {
                for (int col = 0; col < 2; col++) {
                    g2.setColor(((row + col) % 2 == 0) ? Color.WHITE : Color.DARK_GRAY);
                    g2.fillRect(x + col * cell, top + row * cell, cell, cell);
                }
            }
        }

        private Color getStatusColor(CarStatus status, boolean isCurrentTurn) {
            if (isCurrentTurn || status == CarStatus.RUNNING) {
                return new Color(74, 222, 128);
            }
            if (status == CarStatus.FINISHED) {
                return new Color(250, 204, 21);
            }
            if (status == CarStatus.BLOCKED) {
                return new Color(251, 146, 60);
            }
            return new Color(148, 163, 184);
        }
    }
}
