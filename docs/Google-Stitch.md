# Kavshiri · Android design brief

Design three variants of a native Kotlin and Jetpack Compose Wi-Fi dashboard. A user should see their network, internet state and next action at a glance. Take inspiration from TBS Flights for dense rows, square controls, aligned time columns, thin separators and colored status badges. Keep all content specific to Wi-Fi.

## Visual system

- Primary frame 412 × 892 dp. Also show 360 dp, 320 dp, landscape and enlarged text. Support true AMOLED black and dark charcoal #0B1017.
- Use #121B26 for surfaces, #2B394B for dividers and #EFF5FC for text. Secondary values use #9EADBF. Actions use blue #56AEFF, success teal #42C8A4, pending amber #FFC857, error coral #FF6174, extensions violet #B69AFF and Wi-Fi cyan #69D4FF.
- Pair each status with a recognizable icon and a short word. Keep the icon square and centered at 18–22 dp inside a 48 dp touch target. Use consistent badges, 10 dp gutters, 4–8 dp gaps and small corner radii. Inter or Roboto for labels, tabular figures for time, JetBrains Mono for log details.
- Use one header with the Wi-Fi mark, Kavshiri, Start or a power badge labeled Auto on when available, then **Updates immediately before Settings**. Use a phone download icon followed by sliders. Avoid repeated navigation, giant cards, gradients, decorative illustrations, unlabeled empty rows and large explanatory blocks.

## Required states

1. **First run** has zero installed extensions. Show network state, Browse, Import APK, actionable device checks and Portal capture. Hide Start and mode selectors. Do not preinstall or suggest a default network.
2. **Extensions** shows installed private APKs, version, host, switch, mode choices and removal. Browse shows the remote catalog. Trust review shows Wi-Fi name, host, package, signer SHA-256 and a concise explanation of code access. Every installation starts disabled.
3. **Connected** assumes the user installed Tbilisi Loves You. Show Online, 5 GHz, −57 dBm, 866 Mbps and 192.168.1.42. Show delta-comm.connect with a Background badge. The example extension offers Normal, Fast and Visible only. Another extension can supply completely different modes. Keep these controls extension-specific.
4. **Activity** uses a sticky row of filter counts for All, Wi-Fi, Sign-in and Issues. Align times, event messages, short details and right-side badges. Show 13:51:08 Internet validated, 13:51:07 HTTPS 204 with 5.76 s after Continue, and 13:51:02 Sign-in started. Put search and shortcuts to Checks, Logs and Extensions within thumb reach.
5. **Checks and Logs** include actionable permission and battery status, network validation, follow, history, copy, export, snapshots and clear. **Portal capture** opens inside Kavshiri with a recording badge, live portal, Finish, Save JSONL and Copy log. No separate tester or capture app.
6. **Settings** is an in-app sheet with activity density, AMOLED black, background sign-in, start on boot and pre-releases. **Updates** is an adjacent sheet with installed version, changelog, check, download, verification, install and retry.

## Compare versions

Present three 412 dp dashboards side by side using the same data. In A, put connectivity and measurements first. In B, prioritize the event history with a collapsible network summary. In C, put the most useful action next to the current problem. Develop the strongest version into a linked flow from empty through private installation, activation, waiting, sign-in, retry and validation. Give errors a recovery action. Show compact, balanced and comfortable row spacing and a long SSID at 150% font size.
