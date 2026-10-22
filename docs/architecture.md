# Loca Platform Architecture

## Overview
Loca is an intelligent personal and family safety platform designed around real-time location telemetry, circle-based member tracking, driving analytics, and emergency accident response.

```text
┌─────────────────────────────────────────────────────────────┐
│                       LOCA PLATFORM                         │
└─────────────────────────────────────────────────────────────┘
                               │
       ┌───────────────────────┼───────────────────────┐
       ▼                       ▼                       ▼
┌──────────────┐       ┌──────────────┐       ┌──────────────┐
│   FRONTEND   │       │   BACKEND    │       │   DATABASE   │
│  (Android)   │       │  (Node/API)  │       │ (PostgreSQL) │
│              │       │              │       │              │
│ Kotlin       │◄─────►│ REST APIs    │◄─────►│ Relational   │
│ Compose      │       │ WebSockets   │       │ Schemas      │
│ Google Maps  │       │ Heuristics   │       │ Migrations   │
│ Material 3   │       │ Auth / State │       │ Seeds        │
└──────────────┘       └──────────────┘       └──────────────┘
```

## Layer Separation

1. **Frontend (`frontend/android`)**:
   - 100% Native Kotlin + Jetpack Compose + Material 3.
   - Built around a **persistent full-screen Google Map foundation**.
   - Reactive ViewModels, StateFlow, Coroutines, and repository abstraction interfaces.

2. **Backend (`backend/`)**:
   - Express REST API & WebSocket server for live telemetry broadcasting.
   - Accident Heuristic Engine analyzing deceleration delta-V and G-forces.
   - Circle management and notification dispatch.

3. **Database (`database/`)**:
   - Clean SQL schemas for users, circles, locations, trips, driving events, geofences, and emergency incidents.
