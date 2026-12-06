# CityMove: UI/UX Implementation Handoff

Version 1.0. Visual reference: the four approved 1440 x 900 prototypes at https://claude.ai/artifact/6rgi3si8v5K3QQwapQFcRA (Control Center, Administration, Passenger, Simulator).

## 0. How to use this document

- CityMove has four separate Swing applications in `citymove-clients`. They share one UI kit and one visual identity but have different layouts, users and navigation.
- Match the prototypes. All sample values (bus IDs B-101 to B-302, station names, coordinates, speeds, ETAs, alerts, host and port) are placeholders.
- Data tags: **\[DATA\]** a value that must come from the existing backend (CORBA, TCP telemetry, JMS). **\[LOCAL\]** a value from the application's own state. **\[STATIC\]** fixed text.
- Do not add backend operations, IDL methods, message types or entities. If a needed value is not available from what already exists, show the placeholder dash and report it to the project owner.
- Items marked (derived) are not drawn in the prototypes. They are built from the same tokens and components and must follow the rules here.
- Only these roles and features exist. Out of scope: drivers, employees, maintenance, payments, tickets, accounts or login, real GPS or maps, passenger boarding simulation, traffic, AI.

## 1. Design tokens

### 1.1 Colors

| Token | HEX | Use |
| --- | --- | --- |
| navy | #0F1E33 | Sidebar, headings, primary text, selected pill |
| navy-hover / active | #16314F | Active sidebar item background |
| navy-border | #1F3A5A | Divider inside sidebar |
| nav-text | #B6C4D6 | Sidebar item text |
| nav-muted | #8FA3BA | Role label, sidebar section label |
| nav-body | #D5DEE9 | Sidebar footer rows |
| page | #F3F5F9 | Window background |
| surface | #FFFFFF | Cards, header |
| subtle | #F8FAFC | Table header, map background |
| border | #E1E6EE | Card and header border |
| row-line | #EEF1F6 | Table row separators |
| input-border | #C9D2DE | Buttons, fields, map controls |
| text-secondary | #5B6B7F | Labels, helper text |
| text-body-2 | #475569 | Secondary text on light |
| accent | #0E7C86 | Primary button, ETA text, progress |
| accent-bright | #14B8C4 | Logo, selected markers, sidebar active bar |
| accent-tint | #E3F6F8 | Selected row and tab background |
| accent-text | #0E5F68 | Text on accent-tint |
| accent-light | #CFF3F6 | Text on the teal ETA card |
| grid | #E6EBF2 | Map grid lines |

Status colors (each has a dot, a text color and a tint background):

| Status (operator wording) | Passenger wording | Dot | Text | Tint | Map marker fill |
| --- | --- | --- | --- | --- | --- |
| Active | On time | #16A34A | #166534 | #DCFCE7 | #16A34A |
| Delayed | Delayed | #F59E0B | #92400E (badge) or #B45309 (stat value) | #FEF3C7 | #B45309 |
| Broken down | Out of service | #DC2626 | #991B1B | #FEE2E2 | #DC2626 |
| Offline | Offline (hidden or faded) | #64748B | #475569 | #E2E8F0 | #64748B |

Other: critical red for badges and counters #DC2626 (white text). Danger button text #B91C1C, danger border #F3B4B4. Disabled elements use 45 percent opacity.

Line colors: Line 1 #2F6FED (chip tint #DBE7FD, text #1E40AF), Line 2 #8B5CF6 (tint #EDE5FD, text #5B21B6), Line 3 #E0559A (tint #FCE4EF, text #9D174D). Line colors never double as status colors.

### 1.2 Typography (font: Inter, fallback system sans)

| Role | Size / weight | Color |
| --- | --- | --- |
| Brand name | 18 / 700 | white (sidebar), navy (Passenger) |
| Page title | 20 / 700 | navy |
| Page subtitle | 13 / 400 | #5B6B7F |
| Stat value | 28 / 700 | navy or status text color |
| Passenger ETA hero | 36 / 700 | white |
| Selected bus ID | 22 / 700 | navy |
| Value (key-value) | 15 / 600 | navy |
| Body, table cell, nav item | 14 / 500 (nav) or 13 (table) | navy |
| Passenger nav tab, station row | 15 / 500, 14 / 500 | #475569, navy |
| Card label | 12 / 600, uppercase, letter-spacing 0.04em | #5B6B7F |
| Badge, chip | 12 / 600 | status or line text color |
| Table header | 11 / 600, uppercase, letter-spacing 0.04em | #5B6B7F |
| Map station label | 12 to 14 / 600 to 700 | navy |
| Map bus ID | 11 to 12 / 700 | white |

### 1.3 Spacing and shape

- Spacing scale: 4, 8, 12, 16, 24. Gap between cards 16. Window content padding: 20 top, 24 left, 24 right, 24 bottom. Card header padding 12 16. Card body padding 16.
- Radii: controls 6, cards 8, badges and chips 11 (full pill), checkbox 4, bus marker 5 to 6, Passenger line pills 20.
- Card: white, 1px #E1E6EE border, radius 8, no shadow.
- Target window 1440 x 900. Sidebar 232 fixed, header 64 fixed. Right-hand panels have a fixed width, everything else flexes.

### 1.4 Icons

One outline set, 24 x 24 grid, 2px stroke, rounded caps and joins, drawn in the text color (18px in navigation, 14 to 16px in buttons and controls). Provide as SVG. Needed: bus, route/line, map pin, grid/overview, alert triangle, bell, list, play, pause, stop (filled square), plus, minus, recenter (crosshair), chevron-down, check, search is NOT needed. Never use emoji or text glyphs as icons.

## 2. Reusable components

| Component | Specification |
| --- | --- |
| AppSidebar | 232 wide, #0F1E33, padding 20 12. Top: logo (32x32, radius 8, #14B8C4, navy bus icon) plus brand 18/700, 10px gap. Below it the role label (12/600 uppercase, #8FA3BA, indented 50) with 24 bottom margin. Items 40 high, radius 6, 12px padding, 12 gap, 18px icon, 14/500 #B6C4D6, 4px vertical gap. Active: #16314F, white text, inset 3px #14B8C4 bar on the left. Optional count pill: #DC2626, white 12/700, radius 10. |
| AppHeader | 64 high, white, bottom border #E1E6EE, padding 0 24. Left: title 20/700 and subtitle 13. Right: ConnectionBadge and optional actions. |
| StatusBadge | 22 high, padding 0 9, full pill, 8px dot plus 12/600 text, 6 gap, tint background. |
| ConnectionBadge | Same shape. Connected: green tint, text Server connected. Reconnecting: orange tint. Disconnected: red tint (derived). |
| LineChip | 22 high, padding 0 8, pill, line tint and text. Text Line 1. Compact version shows only the number. |
| Card | See 1.3. Header row: card label left, optional action or hint right. |
| StatCard | Card, padding 14 16, label (12 uppercase) above value (28/700), 6 gap. Control Center adds a 3px top accent in the status color. |
| Buttons | Primary: #0E7C86 fill, white text. Secondary: white, 1px #C9D2DE, navy text. Danger: white, 1px #F3B4B4, #B91C1C text. All 13/600, radius 6. Heights: 32 standard, 28 small (table actions), 44 large (Simulator controls). Disabled: 45 percent opacity, no hover. |
| DataTable | Header row 30 high, #F8FAFC, 11/600 uppercase. Rows have 1px #EEF1F6 top border, padding 0 16, 13px text. Row heights: 40 (Administration), 34 (Simulator buses), 38 (stations), 30 (log), 28 (Control Center fleet). Selected row: #E3F6F8 plus inset 3px #14B8C4 left bar. No vertical lines. Numeric and ID columns left aligned. |
| Field and ComboBox | 36 high (26 inside tables), 1px #C9D2DE, radius 6, padding 0 12, 14/500, chevron on the right. Label above, 13/600, 6 gap. Helper text 12 #5B6B7F below. Error text 12 #B91C1C. |
| Checkbox | 16 square, radius 4, 1.5px #94A3B8. Checked: #0E7C86 fill with white check. |
| Segmented tabs | 13/600 text tabs, padding 5 10, radius 6. Active #E3F6F8 with #0E5F68 text. Inactive #5B6B7F. |
| MapControls | 32x32 buttons, white, 1px #C9D2DE, radius 6, stacked with 6 gap at top right, 16 from edges: zoom in, zoom out, recenter. |
| Dialog (derived) | Modal, 440 wide, white, radius 8, padding 24. Title 18/600. Fields stacked with 16 gap. Footer right aligned: secondary Cancel, then primary action, 8 gap, 24 above. Delete confirmation uses a danger Delete button. |
| InlineMessage (derived) | Error: #FEE2E2 background, #991B1B text, 13px, radius 6, padding 8 12. Info: #E3F6F8 and #0E5F68. |
| EmptyState (derived) | Centered in the panel, 13px #5B6B7F text, optional 24px gray icon above. One sentence. |

### 2.1 NetworkMapPanel (Control Center and Passenger)

A custom Java2D panel. It is NOT a geographic map: stations are placed by their shared (x, y) coordinates.

- Background #F8FAFC with a 40-unit grid of 1px #E6EBF2 lines. Fit all stations into the panel with at least 40px margin.
- Lines: polyline through the line's stations in order, stroke 9 (10 when highlighted), round caps and joins, line color. Draw lines first, stations on top, buses last.
- Stations: white fill, 3px navy outline, radius 7. Interchange stations (on two lines) radius 10 to 11 with a 4px outline. Label 12 to 14 / 600 to 700 navy, placed to the upper right of the marker.
- Buses: rounded rectangle 40 x 20 (selected 44 x 22, Passenger 48 x 24), radius 5 to 6, status fill (section 1.1), 2px white outline, bus ID centered 11 to 12 / 700 white. Selected bus: 2.5px navy outline plus a circle halo (radius 28, #14B8C4 at 22 percent). Buses and stations must be visually distinct: buses are rectangles with text, stations are circles.
- Interaction: click a bus to select it (hit tolerance 4px), mouse wheel zooms around the cursor, drag pans, recenter button fits the whole network. Suggested zoom limits 0.5x to 4x.
- Legend (bottom left box, white, border, radius 8, padding 8 12): Active, Delayed, Broken down, Offline, Station. Passenger uses Passenger wording. Control Center also shows a top-left line legend (Line 1 to 3 with color bars).
- Data: station coordinates and line station order **\[DATA\]** (CORBA). Bus position, speed and status **\[DATA\]** (server-validated telemetry). Do not move a bus on the client except to redraw smoothly between received positions (optional).

## 3. Global behavior

- **Threading:** all backend calls and message listeners run off the Event Dispatch Thread. UI updates are posted back to the EDT.
- **Missing values:** show an em dash (—) in gray (#94A3B8 or #5B6B7F). Never show 0 or invented numbers.
- **Connection lost:** the ConnectionBadge turns red (Server disconnected) or orange (Reconnecting). Keep the last known data on screen. Show a 40px InlineMessage error bar at the top of the content: Live data unavailable. Showing last known information. Management buttons that call the server are disabled while disconnected (derived).
- **Operation failure:** show an InlineMessage error inside the panel that triggered the action. Use the backend's own error text when available. Do not use blocking alert dialogs for routine errors.
- **Loading:** first load shows the empty state text in gray (for example Loading...). No spinners are drawn in the prototypes.
- **Navigation:** the sidebar (or the Passenger top bar) switches the center content, for example with a card layout. The active item is highlighted. Window size changes keep the sidebar and header fixed and stretch the content.

## 4. Control Center (operator)

**Window:** sidebar 232, header 64, content padding 20 24 24 24, gap 16. Sidebar label Control Center. Sidebar items: Network Map (default), Fleet, Incidents (open-incident count pill), Lines. Footer (top border #1F3A5A, padding 14 8): label Services plus one row per connection with an 8px dot, 13px #D5DEE9 text. Show only connections this client actually uses (for example CORBA server, JMS broker). Add a TCP row only if this client uses TCP. Dot green, orange or gray from **\[LOCAL\]** connection state.

**Header:** title Network Map (follows the active page), subtitle summarizing lines and buses (**\[DATA\]** counts), ConnectionBadge, bell button (36x36, 1px border, red count badge top right). The bell shows the open-incident count **\[DATA\]** and opens the Incidents page.

**Content (Network Map page):**

1. **Stat row** (5 cards, equal width, about 76 high, flex): Total fleet, Active, Delayed, Broken down, Offline. Values 28/700 (status colors except total). Top accent 3px in the status color. **\[DATA\]** counts from bus status.
2. **Left column (flex):** NetworkMapPanel (flexible, minimum 320 high) with line legend, map controls and status legend; below it the Fleet overview card (header Fleet overview, hint Positions validated by server). Table columns: Bus (90), Line (80, text), Status (150, dot plus text), Speed (100, km/h), Next station (flex), ETA (90, bold; selected row ETA in #0E7C86). Row 28. Click a row to select the bus, which also highlights it on the map. **\[DATA\]** all columns.
3. **Right column (352 fixed):**
   - **Selected bus card** (padding 16, 14 gap): label SELECTED BUS plus StatusBadge; bus ID 22/700 plus LineChip; 2x2 key-value grid (14 / 16 gap): Position (x, y), Speed (km/h), Next station, ETA (15/600, ETA in #0E7C86). **\[DATA\]**. Empty state: Select a bus on the map or in the fleet table.
   - **Alerts and incidents card** (fills the remaining height, list scrolls): label ALERTS & INCIDENTS and hint via JMS. Segmented tabs: Open (n), Acknowledged (n), Resolved. Each item (padding 12 16, 8 gap, top border): a type badge (Breakdown red, Delay orange, Offline gray) with relative time on the right (12px gray), a title line 14/600 (bus ID, line, short description), and buttons Acknowledge (secondary) and Resolve (primary), 32 high, 8 gap. In Acknowledged only Resolve is shown. In Resolved no buttons. **\[DATA\]** incident list, type, bus, time and state via JMS. Acknowledge and Resolve call the existing incident operations only. After success the item moves to the matching tab. On failure show an InlineMessage under the item buttons. Empty state: No open incidents.

**Other pages (derived):** Fleet is the same fleet table at full height. Incidents is the same alert list at full height with the same tabs. Lines is a read-only list of the three lines with their station order (same row layout as Administration line rows, no Edit or Delete).

**Empty and error states:** no buses: fleet table shows No buses registered. and the map still draws lines and stations. Offline buses are drawn gray. A bus without a position is omitted from the map and shows dashes in the table.

## 5. Administration Dashboard (administrator)

**Window:** same shell as Control Center. Sidebar label Administration, items: Overview (default), Bus Management, Line Management, Station Management. No footer. Header: title Administration, subtitle Network configuration: buses, lines and stations, ConnectionBadge. There is no map, no incident management and no passenger content.

**Overview page (as drawn):**

1. **Stat row** (3 cards): Total buses, Total lines, Total stations. Neutral cards, no accent bar. **\[DATA\]** counts.
2. **Row 1:** Bus management card (flex) plus Bus assignment card (352 fixed).
   - Bus management: label BUS MANAGEMENT, primary button + Add bus (32 high). Columns: Bus ID (100, bold), Assigned line (flex, LineChip or gray text Unassigned), Status (150, dot plus text), Actions (130, small Edit secondary and small Delete danger, 6 gap). Row 40. Clicking a row selects it and loads it into the assignment card. **\[DATA\]** buses with line and status.
   - Bus assignment: label BUS ASSIGNMENT. Field Bus (combo of all buses) with helper Current line: Line N or Current line: — . Field Assign to line (combo with a 16x6 color bar before the line name) with helper Buses on Line N: a → b (computed client-side from current data). Footer right: Cancel (clears the form) and Assign bus (primary, disabled when the chosen line equals the current line or nothing is chosen). **\[DATA\]** buses and lines. Assign calls the existing assignment operation only. After success both tables and the counts refresh. On failure show an InlineMessage in the card.
3. **Row 2 (two cards, equal width):**
   - Line management: label LINE MANAGEMENT, secondary + Add line. One row per line (padding 10 16): color bar 6x36 in the line color, title Line N plus gray details (n stations, n buses) at 14/600 and 500, station chain (names joined with a middle dot) in 12px gray on one line with ellipsis, small Edit and Delete. **\[DATA\]** lines, station order, bus count.
   - Station management: label STATION MANAGEMENT, secondary + Add station. Columns: Station (1.3 flex, bold), Coordinates (1 flex, (x, y)), Lines (1 flex, compact LineChips with the number), Actions (130). Row 38. **\[DATA\]** stations, coordinates, associated lines (derived from line membership).

**Dialogs (derived, built from the existing entities in `citymove-common`; show only fields that exist in the model):**

- Add or Edit bus: Bus ID (text; read-only when editing if the ID is the key), Assigned line (combo, with a No line option only if the model allows it). Primary button Save.
- Add or Edit station: Station name, X, Y (numeric fields).
- Add or Edit line: Line name, ordered list of stations (list with Add station and Remove; reorder controls only if the line model is ordered and supports it).
- Delete confirmation for each type: title Delete bus (or line, station), one sentence naming the item, secondary Cancel, danger Delete. If the backend refuses (for example the item is in use), show its message as an InlineMessage in the dialog. Do not invent dependency rules in the UI.
- Validation: required fields show an error under the field. Duplicate IDs are reported using the backend's response.

**Other pages (derived):** Bus Management, Line Management and Station Management are full-height versions of the matching cards (same columns, same actions). Overview keeps the assignment card; Bus Management also shows it on the right.

**Empty states:** No buses yet., No lines yet., No stations yet. Each table shows its sentence and the Add button stays active.

## 6. Passenger Dashboard (public)

**Window:** no sidebar. Top bar 64 high, white, bottom border #E1E6EE, padding 0 24: brand block (232 wide, logo plus CityMove in navy), tabs, ConnectionBadge on the right with text Live data (green) or the disconnected variants. Tabs: Home (default), Bus Lines, Stations, Network Map. Tab 64 high, padding 0 18, 15/500 #475569, active #0E5F68 600 with a 3px #14B8C4 bottom border. No admin tools, no incident controls, no acknowledge actions.

**Home (as drawn):** content padding 20 24 24, gap 16.

1. **Line selector row:** text Choose a line (15/600) and three pills (40 high, radius 20, padding 0 18, 1px #C9D2DE, 18x6 line color bar, 14/600). Selected pill: navy fill, white text. Exactly one line is selected. Default: Line 1. Choosing a line updates everything below. **\[DATA\]** lines.
2. **Left column (flex):** NetworkMapPanel with the selected line highlighted (stroke 10), other lines and their stations and buses faded (lines 28 percent, stations 35 percent, labels 55 percent, buses 35 percent), selected-line labels bold. Passenger status legend and map controls. Below it the **Public alerts** card: label PUBLIC ALERTS, one row per alert (padding 8 16): type badge (Delay orange, Disruption red) plus a sentence with the line name in bold, 13px. **\[DATA\]** alerts via JMS. Show passenger-friendly text built from the alert type and line (for example Delays expected near the affected stations, A bus is temporarily out of service). Do not show bus IDs or any acknowledge or resolve state to passengers. Empty state: No service alerts.
3. **Right column (400 fixed):**
   - **Next bus card:** #0E7C86 fill, white text, radius 8, padding 16 20. Left: label NEXT BUS · LINE N (12/600 uppercase, #CFF3F6) and B-xxx → station name (16/600). Right: ETA 36/700 (for example 1 min) and caption Estimated by server (12, #CFF3F6). It shows the bus with the smallest ETA on the selected line. **\[DATA\]** ETA calculated by the server. If no ETA is available show — and the caption No bus expected.
   - **Stations card:** label STATIONS · LINE N left, NEXT ARRIVAL right. Vertical timeline: a 3px line in the selected line color at x = 21, rows 38 high, padding 0 16, 14 gap, a 12px marker (white fill, 3px line-color outline), station name 14/500, ETA 14/700 right (min 60 wide; soonest ETA in #0E7C86; no bus shows a gray dash). A row can be highlighted (#E3F6F8) when selected; clicking a row highlights that station on the map (UI only). **\[DATA\]** station order, per-station next-arrival ETA from the server. Do not compute ETA on the client.
   - **Available buses card:** label AVAILABLE BUSES · LINE N. Rows (padding 10 16, 12 gap, top border): bus ID 15/700 (52 wide), Next: station 13px #475569, StatusBadge (passenger wording), ETA 14/700 (50 wide, right). **\[DATA\]** buses on the line, status, next station, ETA.

**Other tabs (derived):** Bus Lines lists the three lines with their ordered stations (same row layout as Administration, no buttons). Stations lists all stations with LineChips and next arrival. Network Map shows the map at full size with the line selector row above it, plus the legend.

**Empty and error states:** no buses on the line: the buses card shows No buses are currently running on this line., the next bus card shows —. Offline buses are not listed (they stay faded on the map only if the server reports them). Server unreachable: error bar plus Live data badge turns red with text Not connected. Keep last known values.

## 7. Bus Simulator Dashboard (developer / simulation operator)

**Window:** same shell as Control Center. Sidebar label Bus Simulator, items: Simulation Overview (default), Bus Configuration, Simulation Controls, Event Log. Header: title Simulation Overview, subtitle Virtual buses · telemetry sent to the server over TCP, two badges: simulation state (Simulation running / paused / stopped) and TCP status (TCP connected / disconnected).

**Overview page (as drawn), content padding 20 24 24, gap 16:**

1. **Row 1:** Bus selection card (flex) plus Simulation controls card (380 fixed).
   - Bus selection: label BUS SELECTION, hint n of 6 selected · min 1, max 6. Columns: checkbox (36), Bus ID (90, bold), Assigned route (flex, a 26-high combo 104 wide showing the line), Status (150, dot plus text). Row 34. Unchecked buses show gray text. Select 1 to 6 buses. If more than 6 exist, the extra checkboxes are disabled. Clicking a row (not the checkbox) makes it the focused bus (highlight #E3F6F8 with left bar), used by the Bus movement and Simulation events cards. Route list **\[DATA\]** (existing lines). Recommended: selection and route are editable only while the simulation is stopped.
   - Simulation controls: label SIMULATION CONTROLS plus a state badge. A 2 x 2 grid of 44-high buttons (10 gap): Start (primary), Pause (secondary), Resume (secondary), Stop (danger), each with a 14px icon and text. Helper text 12px gray. State rules below.
2. **Row 2:** three cards.
   - **Bus movement** (flex 1.15): label BUS MOVEMENT · B-xxx and a LineChip. Route strip 440 x 74: a 6px line in the route color, a 6-radius station circle for each station (white fill, 2.5px navy outline), station names 11/600 #334155 below (the next station in #0E7C86), the bus marker (44x22) above the line at its current segment position. Below: 2 x 2 key-value grid: Position (x, y), Speed (km/h), Next station, Segment progress (8px bar, #E1E6EE track, #0E7C86 fill, percentage 13/700). These values come from the simulator's own state **\[LOCAL\]**; route stations come from **\[DATA\]**. Empty state: Select a bus to see its route.
   - **Simulation events** (flex 1): label SIMULATION EVENTS · B-xxx. Four rows (46 high, top border): a 78px label (13/600) plus controls. Speed: a slider (6px track, #0E7C86 fill, 16px thumb with a 3px #0E7C86 outline), a value (13/700, 56 wide, for example 38 km/h) and Apply (secondary, 28 high). Delay: Simulate delay (secondary). Breakdown: Breakdown (danger) and Restart (secondary). Telemetry: Suspend TCP and Resume TCP (secondary). Speed range is whatever the simulator already supports; the 0 to 100 km/h scale in the prototype is a placeholder. The Delay action has no parameters in the design; if the simulator needs a duration, use its existing default.
   - **Connection** (296 fixed): label CONNECTION. Rows (padding 9 16, 13px, label gray left, value right bold): TCP status (badge Connected or Disconnected), Telemetry (Transmitting in green, Suspended in orange, Not transmitting in gray), Server (host:port), Last position sent (for example 0.4 s ago), Messages sent (count). All **\[LOCAL\]** from the simulator's socket and send loop. Use only values the simulator already tracks.
3. **Event log card (flex, fills the rest, scrolls):** label EVENT LOG and hint Most recent first. Columns: Time (100, HH:mm:ss), Bus (70, bold, or All), Event (220, dot plus bold text), Details (flex). Row 30. Event colors: simulation started and information #0E5F68 with a #14B8C4 dot, speed changed green, delay orange, breakdown red, telemetry suspended or offline gray. **\[LOCAL\]** entries created when the operator acts or when the simulator changes state. Keep a bounded buffer (suggest 200 entries). Empty state: No events yet.

**State rules for the controls**

| Simulation state | Start | Pause | Resume | Stop |
| --- | --- | --- | --- | --- |
| Stopped | enabled if 1 to 6 buses selected | off | off | off |
| Running | off | on | off | on |
| Paused | off | off | on | on |

- Event controls are enabled only while the simulation is running and a bus is focused.
- Breakdown is on only if the bus is not broken down. Restart is on only if it is broken down.
- Suspend TCP is on only while telemetry is transmitting. Resume TCP is on only while it is suspended.
- Apply is on only when the slider differs from the current speed.
- If the TCP connection fails: the TCP badge turns red (TCP disconnected), Telemetry shows Not transmitting, a red log entry is added, and an InlineMessage appears in the Connection card. The simulation controls remain usable.
- Selection error: Start with no bus selected is disabled, with helper text Select at least one bus.

**Other pages (derived):** Bus Configuration is the Bus selection card full height. Simulation Controls shows the controls and events cards. Event Log is the log full height.

## 8. Data dependency summary

| UI element | Source | Notes |
| --- | --- | --- |
| Bus list (ID, line, status) | CORBA, server | Existing bus operations |
| Lines, station order, station (x, y), bus counts | CORBA, server | Existing line and station operations |
| Bus position, speed, status | TCP telemetry validated by the server, then exposed to clients | Use the existing client-side access path |
| Next station, ETA (all screens) | Calculated by the server | Never compute on the client |
| Incidents and alerts, their state | JMS (ActiveMQ via JNDI) | Acknowledge and Resolve use the existing incident operations |
| Passenger alert text | JMS alert type and line | Client-side wording only |
| Add, edit, delete, assign (Administration) | CORBA, server | Existing operations only |
| Simulator state, route progress, event log, connection monitor | Simulator process | Local state, no server round trip for display |
| Server connection badges, Services footer | Application connection state | Per client, local |

If any entry above has no matching existing operation, message or field, keep the placeholder dash, leave the control disabled, and report it. Do not create new backend operations to fill the UI.

## 9. Swing and FlatLaf recommendations

- **Look and feel:** use FlatLightLaf. Set the accent color to #0E7C86 (`@accentColor` or `UIManager`). Load Inter with `flatlaf-fonts-inter` and set the default font to 14. Suggested UIManager keys: Button.arc 6, Component.arc 6, TextComponent.arc 6, Table.rowHeight 40, Table.showHorizontalLines true, Table.showVerticalLines false, Table.intercellSpacing 0,1, ScrollBar.thumbArc 999.
- **Structure:** one launcher and one main frame per interface (four apps). Put the design tokens (colors, fonts, spacing constants), icons and reusable components in a shared UI package that all four use. No component should hardcode a hex color.
- **Layout:** `BorderLayout` for shell (sidebar west, header north, content center), `GridBagLayout` or `BoxLayout` with fixed gaps from the spacing scale for cards, `CardLayout` for page switching. Fixed widths (232, 352, 380, 400, 296) are preferred sizes of the right-hand panels. Let the center area flex and test at 1280 x 720 as well.
- **Sidebar and header:** custom `JPanel`s painting their own background. Nav items are custom toggle buttons (one active at a time) with painted left bar. Do not use `JTabbedPane`.
- **Cards:** a rounded `JPanel` subclass with an 8px arc, 1px #E1E6EE border, white fill. Do not rely on `TitledBorder`.
- **Badges, chips, count pills:** small custom `JComponent`s painting a rounded rectangle, dot and text. They are also used as table cell renderers.
- **Tables:** `JTable` with custom `TableCellRenderer`s for status, line chip, bus ID and an actions column (use a renderer plus an editor for the Edit and Delete buttons, or a mouse listener). Header renderer for 11px uppercase labels. Selected row painted with #E3F6F8 and the left bar. Disable column dragging. Use row sorting only if needed.
- **Map:** one `JPanel` overriding `paintComponent`, antialiasing and stroke normalization on, one transform (translate and scale) for zoom and pan, drawing order lines, stations, labels, buses, selected halo. Keep the model (stations, lines, buses) separate from painting. Handle mouse events for click (bus hit test), drag (pan) and wheel (zoom). Repaint only when data changes or the view moves.
- **Updates:** model objects hold the latest data. Listeners (JMS, telemetry callbacks, timers) update the model and call a single refresh method on the EDT. Do not poll faster than the existing refresh mechanism provides data.
- **Icons:** `FlatSVGIcon` with the shared outline icon set; recolor to text color through the icon's color filter.
- **Dialogs:** `JDialog` modal, centered on the parent, Enter triggers the primary button and Escape cancels.
- **Accessibility:** set accessible names on icon-only buttons (bell, zoom, recenter). Keep text at least 4.5:1 contrast on its background using the tokens above. Never rely on color alone: status always has text next to its dot.
- **Testing:** check each screen at 1440 x 900, and with empty data, with one bus, with six buses and with the server disconnected.

## 10. Out of scope (do not add)

Driver or employee management, maintenance scheduling, financial features, ticketing, accounts or login, real GPS or Google Maps, traffic data, passenger boarding analytics or stochastic simulation, emergency braking, and any AI feature. Do not add navigation items, buttons or panels that are not listed in this document.
