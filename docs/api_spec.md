# Loca REST API & WebSocket Specification

## Base URL
`http://localhost:4000/api/v1`

## Endpoints

### 1. Authentication
- `POST /auth/register` — Create account (`name`, `email`, `password`)
- `POST /auth/login` — Login & receive JWT token
- `GET /auth/profile` — Get current user profile (Authenticated)

### 2. Circles & Members
- `GET /circles` — Get all circles for user
- `GET /circles/:id` — Get circle details and member locations
- `POST /circles` — Create new circle
- `POST /circles/join` — Join circle using invite code (`LOC-XXXXX`)

### 3. Location & Check-In
- `POST /locations/update` — Transmit GPS telemetry (`latitude`, `longitude`, `speed`, `battery`)
- `POST /locations/checkin` — Check in and notify circle members

### 4. Emergency & SOS
- `GET /emergency/status` — Get active emergency state
- `POST /emergency/sos` — Trigger emergency SOS broadcast
- `POST /emergency/evaluate-accident` — Submit accelerometer & speed drop metrics for heuristic evaluation
- `POST /emergency/cancel` — Cancel countdown ("I'M SAFE")
- `POST /emergency/resolve` — Mark emergency as resolved

### 5. Trips & Driving
- `GET /trips` — Get trip history
- `GET /trips/active` — Get active in-progress trip
- `GET /trips/:id` — Get trip details with route waypoints and driving events

### 6. Places & Geofencing
- `GET /places` — Get saved places and geofence radii
- `POST /places` — Add new saved place with radius
- `PATCH /places/:id/geofence` — Toggle geofence monitoring

---

## WebSocket Events

### Client -> Server:
- `SUBSCRIBE_CIRCLE` — `{ type: "SUBSCRIBE_CIRCLE", circleId: "circle-home" }`
- `LOCATION_UPDATE` — `{ type: "LOCATION_UPDATE", circleId, latitude, longitude, speed, battery }`

### Server -> Client:
- `LOCATION_UPDATE` — Broadcast live member position
- `EMERGENCY_ALERT` — High-priority broadcast when SOS/Accident triggered
- `PLACE_ALERT` — Geofence arrival / departure event
