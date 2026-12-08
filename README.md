# Smart Civic Issue Resolution Platform

A modern, full-stack spatial web application designed to empower citizens to report local civic issues (such as potholes, streetlight outages, water leaks, or illegal dumping) and enable municipal officers to manage and resolve them efficiently within designated service zones.

---

## 🏗️ System Architecture

```mermaid
flowchart LR
    User["Citizen / Officer / Admin Browser"]
    FE["Frontend SPA (React + Vite + Nginx :3000)"]
    KC["Keycloak OIDC Server (:8180 / realm: civic)"]
    BE["Spring Boot 3 Resource Server (:8080)"]
    DB["PostgreSQL + PostGIS (:5432)"]

    User -->|"1. Opens App"| FE
    FE -->|"2. Authorization Code + PKCE"| KC
    KC -->|"3. Access & Refresh JWTs"| FE
    FE -->|"4. REST (Bearer JWT) & STOMP WS (CONNECT Header)"| BE
    BE -.->|"5. Fetches JWKS & validates iss / roles"| KC
    BE -->|"6. Spatial Queries (ST_Contains, ST_DWithin)"| DB
```

### 🔐 OAuth2 / OIDC Authentication Flow
1. **Authorization Code + PKCE**: The React SPA (`civic-frontend` public client) uses `keycloak-js` with `S256` PKCE to redirect unauthenticated users to Keycloak's `civic` realm.
2. **Token Issuance & Refresh**: Keycloak issues short-lived signed JWT access tokens containing `sub` and `realm_access.roles` (`USER`, `OFFICER`, `ADMIN`). The frontend proactively refreshes tokens before expiry and attaches `Authorization: Bearer <token>` to every REST call and STOMP `CONNECT` frame.
3. **Stateless Resource Server Validation**: Spring Security validates the JWT signature against Keycloak's JWKS endpoint, maps `realm_access.roles` to `ROLE_*` authorities via `KeycloakJwtAuthenticationConverter`, enforces RBAC via `SecurityFilterChain` + `@PreAuthorize`, and syncs issue ownership to the token's `sub` claim.

---

## 🚀 Key Features

### 1. Citizen Dashboard
*   **Interactive Spatial Mapping**: Reusable Leaflet map component (`IssueMap.tsx`) for inspecting incidents and selecting coordinates.
*   **Incident Reports**: Report issues with titles, categories, detailed descriptions, and image uploads.
*   **Upvoting & Ownership**: Community upvoting and `sub`-verified delete permissions for issue reporters.

### 2. Municipal Officer & Admin Workspace
*   **Automatic Zone-Based Assignment**: Routes reported incidents to officers using PostGIS `ST_Contains` spatial polygon queries.
*   **Incident Lifecycle Management**: Transitions incident status through `REPORTED` ➔ `ACKNOWLEDGED` ➔ `IN_PROGRESS` ➔ `RESOLVED` with audit logs and resolution photo evidence.
*   **Manual Reassignment & Analytics**: Admins can assign/reassign any issue and view SLA compliance and resolution metrics.

### 3. Core Automation & Real-Time Services
*   **SLA Deadline Tracking**: `@Scheduled` cron worker flags overdue issues, escalates priority to `CRITICAL`, and writes audit logs.
*   **Authenticated STOMP WebSockets**: Validates JWTs on STOMP `CONNECT` frames before broadcasting real-time ticket updates and SLA escalation alerts.

---

## 🛠️ Technology Stack

*   **Backend**: Java 17, Spring Boot 3.3, Spring Security OAuth2 Resource Server, Spring WebSocket (STOMP + SockJS), Hibernate Spatial + JTS, Springdoc OpenAPI
*   **Database**: PostgreSQL 15 + PostGIS 3.3
*   **Identity Provider**: Keycloak (realm `civic`, Authorization Code + PKCE)
*   **Frontend**: React 19, TypeScript, Vite, `keycloak-js`, `@stomp/stompjs`, Leaflet, Nginx
*   **Containers**: Multi-stage Dockerfiles + Docker Compose

---

## 🐳 Quick Start with Docker Compose

### 1. Configure Environment Variables
Copy the example environment file and replace placeholder passwords before running:
```bash
cp .env.example .env
```

### 2. Build & Launch the Entire Stack
```bash
docker compose up --build
```
*(Wait until all service healthchecks pass: `postgres` → `keycloak` → `backend` → `frontend`.)*

### 3. Service URLs & Ports

| Service | URL / Port | Notes |
| :--- | :--- | :--- |
| **Frontend (React + Nginx)** | [http://localhost:3000](http://localhost:3000) | Main application UI |
| **Backend API** | [http://localhost:8080/api/issues](http://localhost:8080/api/issues) | Spring Boot OAuth2 Resource Server |
| **Backend Healthcheck** | [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health) | Actuator health endpoint |
| **Swagger UI** | [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html) | OpenAPI documentation |
| **Keycloak** | [http://localhost:8180](http://localhost:8180) | OIDC provider (Realm: `civic`, Client: `civic-frontend`) |
| **PostgreSQL + PostGIS** | `localhost:5432` | Spatial database (`smart_civic`) |

---

## 👥 Demo Users (Keycloak `civic` Realm)

Seeded automatically on startup via [`keycloak/realm-export.json`](keycloak/realm-export.json):

| Role | Username | Password | Capabilities |
| :--- | :--- | :--- | :--- |
| **`USER`** | `citizen_test` | `citizen123` | Report issues, upvote, delete own reported issues |
| **`OFFICER`** | `officer_sanitation` | `officer123` | Access Officer Portal & Analytics, update issue statuses |
| **`ADMIN`** | `admin` | `admin123` | Full access: assign/reassign officers, delete any issue, view Analytics |

---

## 💻 Local Development (Without Docker)

1. Start PostgreSQL + PostGIS (`smart_civic`) and Keycloak (importing `keycloak/realm-export.json` on port `8180`).
2. **Backend**:
   ```bash
   cd backend
   ./maven/bin/mvn.cmd test
   ./maven/bin/mvn.cmd spring-boot:run
   ```
3. **Frontend**:
   ```bash
   cd frontend
   cp .env.example .env
   npm install
   npm run dev
   ```
   Open [http://localhost:5173](http://localhost:5173).
