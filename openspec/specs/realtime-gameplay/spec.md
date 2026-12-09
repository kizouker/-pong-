# Real-Time Vertical Gyro Gameplay Specification

## Purpose
Hanterar realtidsspel mellan två anslutna spelare i ett spelrum med normaliserad vertikal arena (`0.0..1.0`), gyrostyrning, bollfysik, poängräkning och frånkoppling. Bygger på `Microservices.puml`, `README.md` och `GameRoom.java`.

## User stories
- `PONG-US-003`: As a player in a match, I want to control my paddle by tilting my phone (or using touch/buttons) and see smooth real-time ball physics, so that the game feels responsive and fair. (Must)
- `PONG-US-004`: As a player in an active match, I want the match to handle disconnects and keep-alive pings cleanly, so that I am never stuck in a dead game room. (Must)

## Requirements

### Requirement: PONG-REQ-004 Match room pairing and start
The system SHALL assign the first connecting player to the `BOTTOM` side (`y = 0.96`) and the second connecting player to the `TOP` side (`y = 0.04`) over WebSocket `/ws/game/{matchId}`, starting the match automatically once both players are connected and rejecting a third player. (Story: `PONG-US-003`)

#### Scenario: First player waits for opponent
- **WHEN** Player 1 connects to `/ws/game/{matchId}`
- **THEN** the system assigns Player 1 to `BOTTOM` and sends a `WAITING` state message

#### Scenario: Second player triggers match start
- **WHEN** Player 2 connects to `/ws/game/{matchId}` while Player 1 is waiting
- **THEN** the system assigns Player 2 to `TOP`, sets match status to `ACTIVE`, sends `MATCH_START` to both players and starts the simulation loop

#### Scenario: Third player rejected
- **WHEN** a third distinct player attempts to join an already full room
- **THEN** the system rejects the join attempt

### Requirement: PONG-REQ-005 Normalized gyro, touch and button paddle control
The system SHALL translate player inputs (`TILT`, `SET_X`, `MOVE_LEFT`, `MOVE_RIGHT`, `STOP`) into horizontal paddle movement clamped within `[0.12, 0.88]`, mirroring horizontal direction for the `TOP` player so both players experience intuitive left/right control on their own phone. The bundled mobile client (`play.html`) sends gyro (`TILT`) and touch-drag (`SET_X`) inputs, while backend `GameRoom` also accepts button inputs (`MOVE_LEFT`, `MOVE_RIGHT`, `STOP`) and `PING`. (Story: `PONG-US-003`)

#### Scenario: Gyro tilt with strict deadzone and non-linear response
- **WHEN** a player sends a `TILT` input strictly inside the deadzone `(-0.05, +0.05)` (`Math.abs(tilt) < 0.05`)
- **THEN** the system sets paddle velocity to `0.0` (deadzone)
- **WHEN** a player sends a `TILT` input at or outside the deadzone boundary (`Math.abs(tilt) >= 0.05`, clamped to `[-1.0, +1.0]`)
- **THEN** the system applies the non-linear tuning curve (`PongPhysicsTuning`) to compute horizontal velocity

#### Scenario: Direct touch positioning
- **WHEN** the `TOP` player sends `SET_X` with `paddleX: 0.2`
- **THEN** the system mirrors the coordinate to `0.8`, clamps it within arena bounds and updates the `TOP` paddle position

### Requirement: PONG-REQ-006 Server-authoritative 60 Hz physics, scoring and game over
The system SHALL step ball and paddle physics at 60 Hz, bounce the ball off left/right walls (`x = 0.0` / `1.0`) and paddles (with spin based on hit offset and 5% speed increase up to max speed), award points when the ball passes `y < 0.0` or `y > 1.0`, broadcast `STATE_UPDATE`/`GOAL` (using `bottomScore`/`topScore` in WebSocket `GameStateMessage`, exposed as `leftScore`/`rightScore` in REST `MatchSummary`), and end the match with `GAME_OVER` when a player reaches `winningScore`. (Story: `PONG-US-003`)

#### Scenario: Ball hits paddle and gains spin
- **WHEN** the ball collides with a paddle off-center (`hitOffset` in `[-1.0, +1.0]`)
- **THEN** the system reverses vertical velocity (`ballVy`), scales it by `1.05` (capped at `1.30`) and sets `ballVx` using `PongPhysicsTuning.computeBounceVx(hitOffset)`

#### Scenario: Player scores winning point
- **WHEN** `bottomScore` reaches `winningScore`
- **THEN** the system transitions match status to `FINISHED`, stops the simulation loop, broadcasts `GAME_OVER` with `winnerId = player1Id` and emits a match completion payload once

### Requirement: PONG-REQ-007 Keep-alive ping and disconnect handling
The system SHALL respond to `PING` messages with a `PONG` message and, if a player disconnects during an `ACTIVE` match, notify the remaining player with `OPPONENT_DISCONNECTED` and award them the win. (Story: `PONG-US-004`)

#### Scenario: Client sends keep-alive ping
- **WHEN** a connected player sends input type `PING`
- **THEN** the system replies immediately to that player with a `PONG` message

#### Scenario: Opponent disconnects mid-match
- **WHEN** Player 1 disconnects while match status is `ACTIVE`
- **THEN** the system sends `OPPONENT_DISCONNECTED` and `GAME_OVER` to Player 2 with `winnerId = player2Id` and reports the match result
