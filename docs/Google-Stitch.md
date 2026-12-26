# Wi-Fi AutoConnector · Android design exploration

Design three distinct, production-ready versions of the same native Kotlin and Jetpack Compose app. A user opens it in a busy public place to answer three questions in seconds. Am I online? Which adapter applies? What do I need to fix?

Use the compact operational style of TBS Flights. Carry over its color-coded states, square action buttons, thin separators and aligned numbers. Keep the content entirely about Wi-Fi.

## Compare three versions

Create three **412 × 892 dp** Status screens side by side using exactly the same sample data. Then create an Adapters screen and a Settings screen for each version. Label versions outside the phone frames.

- **A · Instrument panel** — A two-line network row with a right-aligned state badge. Use thin dividers and a single aligned value column. Place the auto-connect switch directly below the network. Show adapter and recent checks as compact rows.
- **B · Network first** — Make the network name and its matching adapter one compact group. Put the mode chips directly under the provider. Keep a persistent retry action beside the failure state. Use color only on icons, state badges and selected controls.
- **C · Event first** — Put the latest transition and its time above a short chronological log. Pin the connection state and auto-connect control above it. Use a slim colored line to connect events. Keep adapters one tap away.

Each version must change the layout and scan order. Preserve the same actions and terminology across all three.

## Shared controls

- Top bar with a small Wi-Fi symbol, Wi-Fi AutoConnector, compact version underneath, then **Updates immediately before Settings** at the right edge. Use download and gear icons with equal square backgrounds. Mark an available update with a small colored dot and an accessible description.
- Four compact destinations in this order — Status, Checks, Logs, Adapters. Use Wi-Fi, pulse, terminal and extension icons. Use a rail on wide screens.
- Settings and Updates open inside the app. Back returns to the dashboard. Only an explicit Android app settings link opens system settings.
- Keep icons 18–22 dp in square bounds with centered aspect fit. Use 48 dp interactive targets. Use the same badge height, baseline and padding everywhere. Add text or a symbol to every color-coded state.
- Use Inter or Roboto, 14–16 sp primary, 12–13 sp secondary, tabular numbers and JetBrains Mono for logs. Use 8–12 dp gutters, 4–8 dp gaps, 8 dp radii. Preserve Android safe areas.
- Dark background #0B1017, surface #121B26, tile #192433, divider #2B394B, text #EFF5FC, muted #9EADBF. Blue #56AEFF for actions, teal #42C8A4 online, amber #FFC857 pending, coral #FF7585 failure, violet #C5A4FF extensions.
- Avoid decorative hero panels, oversized icons, gradients, repeated headings, explanatory paragraphs, empty metrics and emoji. Never show an unknown value as successful.

## Sample data and interactions

1. **Status** — Tbilisi Loves You, open Wi-Fi, auto-connect on, Normal, sign-in required, Android validation pending. Show Retry when eligible. Provide alternate frames for disabled, waiting for supported Wi-Fi, missing location access, verifying, and validated online. Separate portal response from actual internet validation.
2. **Adapters** — Built-in Tbilisi Loves You enabled with Normal, Fast and Visible only choices. Sample private Guest Wi-Fi disabled with Visible only as its sole mode. Each adapter supplies its own mode list. Never show a global mode selector. Show source badges and independent switches. Provide Import private, invalid or duplicate file feedback, imported but disabled state and confirmation before removal. Built-in adapters cannot be removed. Private profiles live inside this app.
3. **Settings** — Background sign-in, Start on boot, Include pre-releases, Android app settings. Show the permission path when boot monitoring needs background location. Visible only takes precedence over background sign-in.
4. **Checks** — Relevant / All filter. Precise location allowed, location services on, Wi-Fi validation pending, Private DNS automatic, battery restricted. Show a chevron only when an action exists.
5. **Logs** — Live / Paused / History badge. Follow, Copy, Export, Snapshot, Clear with confirmation. Older, Newer, Latest for history. Example lines at 17:42:03 Wi-Fi detected, 17:42:05 Sign-in started, 17:42:10 Validation pending. Use sanitized examples.
6. **Updates** — Installed and available version, pre-release preference, release notes, check, download progress at 62%, verified install action, offline retry and failed verification. Installation requires Android confirmation.

## Output

After the comparison, develop the strongest version into a linked six-screen flow including the error and empty states. Include a component sheet for buttons, colored icons, badges, mode chips, log lines and switches. Show the winning Status and Adapters layouts at 320 dp, 360 dp, 412 dp and landscape. Test long SSIDs and 150% font size. Wrap chips and allow vertical scrolling before shrinking text or clipping actions. Use realistic UI text only inside frames.
