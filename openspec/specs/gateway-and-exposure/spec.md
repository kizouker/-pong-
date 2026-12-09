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
The system SHALL support toggling `GatewayAuthFilter` (`gateway.auth.enabled` / `GATEWAY_AUTH_ENABLED`, default `false`). When enabled, the filter SHALL accept the configured shared secret via `Authorization: Bearer <secret>` or query parameter `?token=<secret>`, bypass `OPTIONS`, `/actuator/**` and `GET /api/v1/scoreboard/**`, block `/j/**`, `/play/**`, `/ws/game/**`, `/api/v1/matches/**`, `/api/v1/players/**` (and non-`GET` scoreboard writes) with HTTP `401` if the secret is missing or invalid, and forward `X-Player-Id` or `?playerId=` downstream as `X-Authenticated-Player-Id`. (Story: `PONG-US-007`)

#### Scenario: Auth disabled for zero-login demo
- **WHEN** `GATEWAY_AUTH_ENABLED` is `false`
- **THEN** requests to `/j/**`, `/play/**`, `/api/v1/**` and `/ws/game/**` pass through without requiring an auth header or token

#### Scenario: Auth enabled bypasses health and public scoreboard reads
- **WHEN** `GATEWAY_AUTH_ENABLED` is `true` and a client sends `OPTIONS`, `/actuator/**` or `GET /api/v1/scoreboard/**` without credentials
- **THEN** the gateway allows the request through without HTTP `401`

#### Scenario: Auth enabled blocks missing or invalid secret
- **WHEN** `GATEWAY_AUTH_ENABLED` is `true` and a request to `/j/**`, `/play/**`, `/ws/game/**`, `/api/v1/matches/**` or `/api/v1/players/**` lacks a valid `Authorization: Bearer <secret>` header or `?token=<secret>` query parameter
- **THEN** the gateway rejects the request with HTTP `401`

#### Scenario: Auth enabled forwards player identity header
- **WHEN** `GATEWAY_AUTH_ENABLED` is `true` and an authenticated request includes header `X-Player-Id` or query parameter `?playerId=`
- **THEN** the gateway forwards that value downstream in header `X-Authenticated-Player-Id`
