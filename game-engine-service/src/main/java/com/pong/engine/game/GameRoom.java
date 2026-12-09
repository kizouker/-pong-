package com.pong.engine.game;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pong.engine.client.ScoreboardClient.MatchResultPayload;
import com.pong.engine.ws.dto.ClientInputMessage;
import com.pong.engine.ws.dto.GameStateMessage;
import com.pong.engine.ws.dto.GameStateMessage.MessageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Thread-safe, normalized (0.0..1.0) Vertical Gyro Pong simulation.
 * - BOTTOM player (player1) defends y = 0.96, moving horizontally via phone tilt/touch.
 * - TOP player (player2) defends y = 0.04, moving horizontally via phone tilt/touch.
 * - Ball bounces off left/right walls (x = 0.0 / 1.0) and scores past top/bottom edges.
 */
public class GameRoom {

    private static final Logger log = LoggerFactory.getLogger(GameRoom.class);

    private static final double PADDLE_HALF_WIDTH = 0.12;
    private static final double BUTTON_PADDLE_SPEED = 0.90;
    private static final double BOTTOM_PADDLE_Y = 0.96;
    private static final double TOP_PADDLE_Y = 0.04;
    private static final double BALL_RADIUS = 0.018;
    private static final double INITIAL_BALL_SPEED_Y = 0.55;
    private static final double MAX_BALL_SPEED_Y = 1.30;

    private final String matchId;
    private final int winningScore;
    private final int tickRateHz;
    private final ObjectMapper objectMapper;
    private final Consumer<MatchResultPayload> onMatchFinished;

    private final ScheduledExecutorService loopExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "pong-loop-" + Math.abs(System.nanoTime() % 10000));
        t.setDaemon(true);
        return t;
    });

    private volatile String status = "WAITING";
    private String player1Id; // BOTTOM
    private String player2Id; // TOP
    private WebSocketSession player1Session;
    private WebSocketSession player2Session;

    private double ballX = 0.5;
    private double ballY = 0.5;
    private double ballVx = 0.22;
    private double ballVy = INITIAL_BALL_SPEED_Y;

    private double bottomPaddleX = 0.5;
    private double topPaddleX = 0.5;
    private double bottomPaddleVx = 0.0;
    private double topPaddleVx = 0.0;

    private int bottomScore = 0;
    private int topScore = 0;
    private String winnerId;
    private Instant startedAt;
    private ScheduledFuture<?> loopFuture;
    private final AtomicBoolean resultReported = new AtomicBoolean(false);

    public GameRoom(
            String matchId,
            int winningScore,
            int tickRateHz,
            ObjectMapper objectMapper,
            Consumer<MatchResultPayload> onMatchFinished) {
        this.matchId = matchId;
        this.winningScore = winningScore;
        this.tickRateHz = tickRateHz;
        this.objectMapper = objectMapper;
        this.onMatchFinished = onMatchFinished;
    }

    public synchronized boolean joinPlayer(String playerId, WebSocketSession session) {
        if ("FINISHED".equals(status)) {
            return false;
        }
        if (player1Session == null || playerId.equals(player1Id)) {
            this.player1Id = playerId;
            this.player1Session = session;
            sendToSession(session, buildStateMessage(MessageType.WAITING, "BOTTOM", "Waiting for opponent"));
        } else if (player2Session == null || playerId.equals(player2Id)) {
            this.player2Id = playerId;
            this.player2Session = session;
        } else {
            return false;
        }

        if (player1Session != null && player2Session != null && "WAITING".equals(status)) {
            startMatch();
        }
        return true;
    }

    private void startMatch() {
        this.status = "ACTIVE";
        this.startedAt = Instant.now();
        resetBall(1);
        broadcast(MessageType.MATCH_START, "Match started!");

        long periodMs = Math.max(10L, 1000L / tickRateHz);
        this.loopFuture = loopExecutor.scheduleAtFixedRate(this::tickSafely, periodMs, periodMs, TimeUnit.MILLISECONDS);
        log.info("Vertical Gyro Pong match {} started: {} (BOTTOM) vs {} (TOP)", matchId, player1Id, player2Id);
    }

    public synchronized void handleInput(String playerId, ClientInputMessage input) {
        if (input == null || input.type() == null) {
            return;
        }
        if (input.type() == ClientInputMessage.InputType.PING) {
            WebSocketSession target = playerId.equals(player1Id) ? player1Session : player2Session;
            String side = playerId.equals(player1Id) ? "BOTTOM" : "TOP";
            sendToSession(target, buildStateMessage(MessageType.PONG, side, null));
            return;
        }
        if (!"ACTIVE".equals(status)) {
            return;
        }

        boolean isBottom = playerId.equals(player1Id);
        boolean isTop = playerId.equals(player2Id);
        if (!isBottom && !isTop) {
            return;
        }

        switch (input.type()) {
            case TILT -> {
                if (input.tilt() != null) {
                    // Top player's view is mirrored on their phone, so invert their tilt direction
                    double effectiveTilt = isTop ? -input.tilt() : input.tilt();
                    double vx = PongPhysicsTuning.tiltToHorizontalVelocity(effectiveTilt);
                    if (isBottom) bottomPaddleVx = vx;
                    else topPaddleVx = vx;
                }
            }
            case MOVE_LEFT -> {
                double vx = isTop ? BUTTON_PADDLE_SPEED : -BUTTON_PADDLE_SPEED;
                if (isBottom) bottomPaddleVx = vx;
                else topPaddleVx = vx;
            }
            case MOVE_RIGHT -> {
                double vx = isTop ? -BUTTON_PADDLE_SPEED : BUTTON_PADDLE_SPEED;
                if (isBottom) bottomPaddleVx = vx;
                else topPaddleVx = vx;
            }
            case STOP -> {
                if (isBottom) bottomPaddleVx = 0.0;
                else topPaddleVx = 0.0;
            }
            case SET_X -> {
                if (input.paddleX() != null) {
                    double normalizedX = isTop ? (1.0 - input.paddleX()) : input.paddleX();
                    double clamped = clampPaddle(normalizedX);
                    if (isBottom) {
                        bottomPaddleX = clamped;
                        bottomPaddleVx = 0.0;
                    } else {
                        topPaddleX = clamped;
                        topPaddleVx = 0.0;
                    }
                }
            }
            default -> {
            }
        }
    }

    private void tickSafely() {
        try {
            tick();
        } catch (Exception ex) {
            log.error("Error in game loop for match {}: {}", matchId, ex.getMessage(), ex);
        }
    }

    private synchronized void tick() {
        if (!"ACTIVE".equals(status)) {
            return;
        }
        double dt = 1.0 / tickRateHz;

        // 1. Update horizontal paddle positions
        bottomPaddleX = clampPaddle(bottomPaddleX + bottomPaddleVx * dt);
        topPaddleX = clampPaddle(topPaddleX + topPaddleVx * dt);

        // 2. Update ball position
        ballX += ballVx * dt;
        ballY += ballVy * dt;

        // 3. Left & right wall bounce
        if (ballX - BALL_RADIUS <= 0.0) {
            ballX = BALL_RADIUS;
            ballVx = Math.abs(ballVx);
        } else if (ballX + BALL_RADIUS >= 1.0) {
            ballX = 1.0 - BALL_RADIUS;
            ballVx = -Math.abs(ballVx);
        }

        // 4. Bottom paddle collision (ball moving down toward y = 0.96)
        if (ballVy > 0 && ballY + BALL_RADIUS >= BOTTOM_PADDLE_Y && ballY <= BOTTOM_PADDLE_Y + 0.03) {
            if (Math.abs(ballX - bottomPaddleX) <= PADDLE_HALF_WIDTH + BALL_RADIUS) {
                ballY = BOTTOM_PADDLE_Y - BALL_RADIUS;
                double hitOffset = (ballX - bottomPaddleX) / PADDLE_HALF_WIDTH;
                ballVy = -Math.min(MAX_BALL_SPEED_Y, Math.abs(ballVy) * 1.05);
                ballVx = PongPhysicsTuning.computeBounceVx(hitOffset);
            }
        }

        // 5. Top paddle collision (ball moving up toward y = 0.04)
        if (ballVy < 0 && ballY - BALL_RADIUS <= TOP_PADDLE_Y && ballY >= TOP_PADDLE_Y - 0.03) {
            if (Math.abs(ballX - topPaddleX) <= PADDLE_HALF_WIDTH + BALL_RADIUS) {
                ballY = TOP_PADDLE_Y + BALL_RADIUS;
                double hitOffset = (ballX - topPaddleX) / PADDLE_HALF_WIDTH;
                ballVy = Math.min(MAX_BALL_SPEED_Y, Math.abs(ballVy) * 1.05);
                ballVx = PongPhysicsTuning.computeBounceVx(hitOffset);
            }
        }

        // 6. Scoring check (past top or bottom edge)
        if (ballY < 0.0) {
            bottomScore++;
            if (bottomScore >= winningScore) {
                finishMatch(player1Id, "Bottom player reached " + winningScore + " points");
                return;
            }
            resetBall(1);
            broadcast(MessageType.GOAL, "Point for " + player1Id);
            return;
        } else if (ballY > 1.0) {
            topScore++;
            if (topScore >= winningScore) {
                finishMatch(player2Id, "Top player reached " + winningScore + " points");
                return;
            }
            resetBall(-1);
            broadcast(MessageType.GOAL, "Point for " + player2Id);
            return;
        }

        broadcast(MessageType.STATE_UPDATE, null);
    }

    public synchronized void handleDisconnect(String playerId) {
        if ("FINISHED".equals(status)) {
            return;
        }
        if ("WAITING".equals(status)) {
            status = "FINISHED";
            shutdownLoop();
            return;
        }
        String remainingWinner = playerId.equals(player1Id) ? player2Id : player1Id;
        broadcast(MessageType.OPPONENT_DISCONNECTED, playerId + " disconnected");
        finishMatch(remainingWinner, "Opponent disconnected");
    }

    private void finishMatch(String winnerId, String reason) {
        this.status = "FINISHED";
        this.winnerId = winnerId;
        shutdownLoop();
        broadcast(MessageType.GAME_OVER, reason);

        if (resultReported.compareAndSet(false, true) && player1Id != null && player2Id != null) {
            int durationSec = startedAt != null
                    ? (int) Math.max(1, Instant.now().getEpochSecond() - startedAt.getEpochSecond())
                    : 0;
            onMatchFinished.accept(new MatchResultPayload(
                    matchId,
                    player1Id,
                    player2Id,
                    bottomScore,
                    topScore,
                    winnerId,
                    durationSec,
                    OffsetDateTime.now(ZoneOffset.UTC)
            ));
        }
    }

    private void shutdownLoop() {
        if (loopFuture != null) {
            loopFuture.cancel(false);
        }
        loopExecutor.shutdown();
    }

    private void resetBall(int directionY) {
        this.ballX = 0.5;
        this.ballY = 0.5;
        this.ballVy = INITIAL_BALL_SPEED_Y * directionY;
        this.ballVx = (Math.random() - 0.5) * 0.45;
    }

    private double clampPaddle(double x) {
        return Math.max(PADDLE_HALF_WIDTH, Math.min(1.0 - PADDLE_HALF_WIDTH, x));
    }

    private void broadcast(MessageType type, String note) {
        sendToSession(player1Session, buildStateMessage(type, "BOTTOM", note));
        sendToSession(player2Session, buildStateMessage(type, "TOP", note));
    }

    private void sendToSession(WebSocketSession session, GameStateMessage msg) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(msg);
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json));
                }
            }
        } catch (IOException ex) {
            log.debug("Failed sending WebSocket message on match {}: {}", matchId, ex.getMessage());
        }
    }

    private GameStateMessage buildStateMessage(MessageType type, String side, String note) {
        return new GameStateMessage(
                type,
                matchId,
                status,
                side,
                player1Id,
                player2Id,
                ballX,
                ballY,
                ballVx,
                ballVy,
                bottomPaddleX,
                topPaddleX,
                bottomScore,
                topScore,
                winnerId,
                System.currentTimeMillis(),
                note
        );
    }

    public String getMatchId() {
        return matchId;
    }

    public String getStatus() {
        return status;
    }

    public String getPlayer1Id() {
        return player1Id;
    }

    public String getPlayer2Id() {
        return player2Id;
    }

    public int getLeftScore() {
        return bottomScore;
    }

    public int getRightScore() {
        return topScore;
    }

    public int getWinningScore() {
        return winningScore;
    }

    public String getWinnerId() {
        return winnerId;
    }
}
