# Adapter API v2

A Kotlin PortalAdaptor declares an ID, display name, supported modes, network matcher, origin check and session factory. Register bundled providers in AdaptorRegistry. Each PortalSession owns its controller allowlist and page classification. LoginEngine handles Android network binding, WebView lifetime and HTTPS verification.

## Private extensions

Import a UTF-8 JSON file under **Adapters → Import private**. The app stores the profile in its private preferences. Review the Wi-Fi name and mode before enabling it. Removal clears that profile and its settings. Replace a profile by removing it and importing the revised file.

```json
{
  "schema": 1,
  "provider": "delta-comm-cambium",
  "ssid": "Example Guest",
  "modes": ["normal", "visible"]
}
```

The example only works on a compatible open network using the built-in delta-comm.connect Cambium flow. The profile supplies an exact SSID and an ordered subset of normal and visible. The first choice is the default. Visible requires the app in the foreground. No external code, arbitrary hosts, credentials or scripts are accepted. Limits are 4 KiB per file, 32 profiles and 32 UTF-8 bytes per unique SSID.

The Tbilisi Loves You adapter supports the observed Cambium variants. Cisco-style WebAuth requires manual sign-in. Treat each redirect as new and validate it before starting a session. Add sanitized positive and negative regression tests when extending the API.
