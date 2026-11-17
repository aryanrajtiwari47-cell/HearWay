# HearWay Design System & Visual Identity Direction

> **Domain**: Automotive Cockpit, Highway Spatial Co-Pilot, and Crowd-Verified Road Safety  
> **Audience**: Highway drivers, commuters, and fleet vehicles operating under dynamic daylight, night glare, and high-speed highway conditions  
> **Visual Language**: High-Contrast Automotive Telemetry & Tactical Glass Cockpit  
> **Dial**: ENERGY 2 / RHYTHM 2 / MOTION 2  

---

## 1. Core Principles (Anti-Slop Craftsmanship)

1. **Glanceable at 90 km/h (The 100ms Rule)**: Every visual element must be decipherable in a single glance without cognitive friction. Information hierarchy prioritizes road survival (maneuvers, critical potholes, sudden slowdowns) over background telemetry.
2. **Zero Decorative Fluff (No AI Slop)**: No emoji in UI text, no generic blue-purple gradients, no uniform pill shapes, and no decorative glow. Every indicator, color, and line of copy marks a physical or algorithmic state.
3. **Tactile Hierarchy & Physical Radii**: UI components mimic high-end vehicle instrumentation:
   - Primary Cockpit HUD: `16.dp` aerodynamic corner radius
   - Interactive Buttons & Controls: `10.dp` tactile radius with distinct press states and high WCAG AA contrast (minimum 4.5:1)
   - Status & Telemetry Indicators: `6.dp` precision technical badges
4. **Restraint in Palette**: Exactly 3 core colors + 1 functional accent:
   - **Tarmac Obsidian / Night Navy** (`#0B132B`, `#0F172A`): Non-glare backdrop
   - **Signal Phosphor White** (`#F8FAFC`): Legible high-contrast typography
   - **Highway Cobalt** (`#0284C7`): Primary navigation route and guidance
   - **Alert Accent Triad**: Emergency Crimson (`#DC2626`), Warning Amber (`#D97706`), Consensus Emerald (`#059669`)

---

## 2. Typography Scale

- **Speedometer Display**: 38sp ExtraBold tabular numerals (`FontWeight.Black`), immediate optical recognition
- **Primary Maneuver Distance**: 24sp ExtraBold (`FontWeight.ExtraBold`), high contrast
- **Highway Code & Maneuver Text**: 14sp SemiBold (`FontWeight.SemiBold`), clean uppercase tracking
- **Telemetry & Sensor Labels**: 11sp Bold (`FontWeight.Bold`), uppercase technical telemetry format
- **Secondary Body & Timestamps**: 12sp Medium (`FontWeight.Medium`), subdued steel tone (`#94A3B8`)

---

## 3. Screen Compositions

- **Stage 1 (Route Corridor Preview)**:
  - Top Card: High-contrast destination search panel with quick-action corridor chips (Weather advisory, Learner beacon, Android Auto DHU) using dedicated vector icons.
  - Bottom Card: OSRM route statistics (ETA, distance, congestion tier), pre-cache readiness bar, and prominent "Start Navigation" button.
- **Stage 2 (Active Driving Cockpit)**:
  - Aerodynamic Navigation Banner: Directional maneuver icon, distance countdown, road instruction, and embedded IMU / DMS / V2V telemetry pill row.
  - Floating Control Rail: Recenter location, layer mode switcher (Vector vs. Satellite), and quick hazard report trigger.
  - Cockpit Telemetry Cluster: High-contrast speedometer with dynamic speed-geofence radar ring, trip progress summary, and hands-free voice tagging trigger.
- **Stage 3 (Alerts, Settings & Modals)**:
  - Zero-Glare Critical Hazard Alert: Full-width dark alert card with high-visibility warning glyph, hazard type, distance countdown, and voice verification ("Confirm").
  - Clean Settings Screen: Structured into Audio, Network, V2V Mesh, Camera DMS, and ML Logger sections with clean toggles and no decorative noise.
