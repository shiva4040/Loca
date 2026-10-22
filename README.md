# Loca — Real-Time Family Safety & Location Platform

> **Stay connected. Know where they are. Know when something changes. Get help when it matters.**

---

## 🏛 Clean 3-Tier Architecture

The Loca codebase is structured into three cleanly separated tiers:

```text
Loca/
│
├── android-app/         # 100% Native Kotlin + Jetpack Compose Android Studio App
│   ├── app/
│   ├── build.gradle.kts
│   └── settings.gradle.kts
│
├── backend/             # Node.js REST API + WebSocket Server + Heuristic Engine
│   ├── src/
│   ├── package.json
│   └── .env.example
│
├── database/            # SQL Schemas, Migrations & Seed Data
│   ├── schema/
│   ├── migrations/
│   └── seeds/
│
├── docs/                # Architecture Diagrams & API Specifications
│   ├── architecture.md
│   └── api_spec.md
│
└── README.md
```

---

## 📱 1. Frontend (Native Android Kotlin)

- **Technology**: Kotlin, Jetpack Compose, Material 3, Google Maps Android SDK (`maps-compose`), Navigation Compose, Coroutines, StateFlow.
- **Design Language**: **Premium Glassmorphism + Modern Minimalism**.
- **Home Screen**: **100% Full-Screen Google Map foundation** with custom member avatar markers, circle selector, live telemetry sheets, map controls, quick actions (Check-In, SOS), and accident countdown with "I'M SAFE".
- **Location**: `android-app/`

### Running the Android App:
1. Open **Android Studio**.
2. Select **Open** -> `Loca` (or `android-app/`).
3. Let Gradle sync dependencies.
4. Run on an Android Emulator (API 26+) or connected physical device.

---

## ⚡ 2. Backend (API & WebSockets)

- **Technology**: Node.js, Express, `ws` (WebSockets), JWT, bcrypt.
- **Capabilities**: Circle management, GPS telemetry processing, Accident Heuristic Engine, real-time broadcasting.
- **Location**: `backend/`

### Running the Backend:
```bash
cd backend
npm install
npm run dev
```

---

## 🗄 3. Database (Schema & Seeds)

- **Technology**: PostgreSQL / SQLite relational schemas.
- **Tables**: `users`, `circles`, `circle_members`, `location_history`, `places`, `trips`, `driving_events`, `emergency_events`, `notifications`.
- **Location**: `database/`

---

## 🔒 Security & Code Standards

- **Zero Obsolete Files**: Pure native Kotlin frontend with no HTML/CSS/WebView/JS inside the Android application.
- **Separation of Concerns**: Clean repository interfaces allow the Android app to operate seamlessly with mock repositories or switch to real backend APIs.
- **All Buttons Functional**: Zero dead buttons across the application.
