# Gateway Routing & Exposure Specification

## Purpose
Tillhandahåller en enda yttre ingångspunkt (`api-gateway`) som routar HTTP och full-duplex WebSocket-trafik till rätt mikrotjänst, hanterar CORS och erbjuder valfri autentisering. Bygger på `README.md`, `api-gateway/src/main/resources/application.yml` och `docs/SAD-Kubernetes.md`.

## User stories
- `PONG-US-007`: As an operator or frontend client, I want all HTTP APIs, invite pages and WebSocket streams to be reachable through one gateway URL, so that mobile clients work cleanly over TLS/Tailscale Funnel without CORS or multi-port issues. (Must)

## Requirements

### Requirement: PONG-REQ-011 Unified HTTP and WebSocket routing
The system SHALL route `/api/v1/scoreboard/**` and `/api/v1/players/**` to `scoreboard-service`, `/api/v1/matches/**`, `/j/**` and `/play/**` to `game-engine-service` (HTTP), and `/ws/game/**` to `game-engine-service` (full-duplex WebSocket upgrade), with global CORS headers enabled. (Story: `PONG-US-007`)

#### Scenario: Route scoreboard API request
- **WHEN** a client sends `GET /api/v1/scoreboard/rankings` to the API Gateway on port `8080`
- **THEN** the gateway forwards the request to `scoreboard-service` (`8082`) and returns the response with CORS headers

#### Scenario: Proxy WebSocket upgrade
- **WHEN** a mobile browser opens `wss://<host>/ws/game/{matchId}` through the API Gateway
- **THEN** the gateway upgrades the connection and proxies full-duplex WebSocket frames to `game-engine-service` (`8081`)

### Requirement: PONG-REQ-012 Optional gateway shared-secret filter
The system SHALL support toggling an authentication filter (`gateway.auth.enabled`, default `false`) that checks a configured shared secret when enabled while leaving health/demo flows configurable. (Story: `PONG-US-007`)

#### Scenario: Auth disabled for zero-login demo
- **WHEN** `GATEWAY_AUTH_ENABLED` is `false`
- **THEN** requests to `/j/**`, `/api/v1/**` and `/ws/game/**` pass through without requiring an auth header

#### Scenario: Auth enabled blocks missing secret
- **WHEN** `GATEWAY_AUTH_ENABLED` is `true` and a protected API request lacks the configured shared secret
- **THEN** the gateway rejects the request with HTTP `401`
