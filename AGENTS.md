# AGENTS.md — AzadiTunnel (Android)

Instructions and operational context for AI coding agents working on **AzadiTunnel (Android)** (`polamgh/shirokhorshid-android`).

## Paired Repositories & Store Metadata

| Platform | GitHub Repo | Local Default Path | App Identifier | Store Status (as of 2026-12-13) |
|---|---|---|---|---|
| **Android** (this repo) | `polamgh/shirokhorshid-android` (`master`) | `~/Documents/GitHub/shirokhorshid-android` | Package: `com.azaditunnel.vpn` | **2.6 (Version Code 14)** signed AAB built & ready; waiting on Google Play upload key reset cooldown until **2026-12-15 20:47 EST (`America/Toronto`)** |
| **iOS** (sibling) | `polamgh/AzadiTunnel` (`main`) | `~/Documents/GitHub/AzadiTunnel-main` | Bundle ID: `com.polamgh.ali.AzadiTunnel`<br>App Store Connect ID: `6776486891` | **1.7.0 (Build 1)** submitted (`Waiting for Review`) |

Keep Android and iOS features, localization (English + Persian/RTL), Psiphon core commit, and Shiro config in parity whenever updating either platform.

---

## Pending Google Play Release (ACTION REQUIRED AFTER 2026-12-15 20:47 EST)

- Current live Production release on Google Play: **2.5 (Version Code 13)**.
- Next release ready to upload: **2.6 (Version Code 14)** (`version.properties` already bumped).
- **Upload Key Reset Status:**
  - The old upload keystore password was lost; a new RSA-2048 upload key was generated on **2026-12-13** and a Play App Signing upload key reset request was submitted on Google Play Console.
  - Google Play activation timestamp: **December 15, 2026 at 8:47 PM EST (`America/Toronto`)**.
  - **Pre-built & signed AAB (ready to upload immediately after activation):**
    `app/build/outputs/bundle/release/app-release.aab` (signed with the new upload key below; verified `EmbeddedValues.java` propagation/sponsor/conduit IDs).
  - After **2026-12-15 20:47 EST**, open Google Play Console → **Production** → **Create new release**, upload `app/build/outputs/bundle/release/app-release.aab`, add EN (`en-US`) + FA (`fa-IR`) release notes, and roll out to Production.

---

## Signing & Local Secrets (PUBLIC REPOSITORY — NEVER COMMIT)

This repository is **public**. **NEVER** commit or push any signing keys, passwords, or `.env.secrets`.

### Local Upload Keystore (Play App Signing)
Stored locally outside the repo with `chmod 600`:
- Keystore: `~/StudioProjects/.signing/azaditunnel-upload-2026.jks`
- Alias: `azaditunnel`
- PEM certificate: `~/StudioProjects/.signing/azaditunnel-upload-2026.pem`
- Credentials backup: `~/StudioProjects/.signing/azaditunnel-upload-2026.properties`
- Active gitignored repo signing config: `signing.properties` (points to `azaditunnel-upload-2026.jks`)
- Public certificate fingerprints (safe to reference for verification):
  - `SHA-1`: `F2:FA:35:78:E0:FA:D3:B2:15:51:8E:54:C3:A0:5C:36:C9:55:55:9F`
  - `SHA-256`: `0E:1C:E9:FC:A0:7D:A9:C3:C6:FE:6B:1C:41:C5:A5:54:97:90:D7:53:A0:68:E4:54:71:DF:39:9C:E3:7B:F2:3D`

### Other Gitignored Local Artifacts
- `.env.secrets` — full Shiro `2026.10.14` Psiphon config (25+25 remote/OSL URLs, keys, compartment ID).
  - **Priority rule in `app/build.gradle`:** `System.getenv(name)` → `.env.secrets` → `gradle.properties` → fallback. Do NOT reverse `.env.secrets` vs `gradle.properties` priority, because `gradle.properties` holds legacy public fallback values.
- `app/libs/ca.psiphon.aar` — native Psiphon AAR built from `shirokhorshid/psiphon-tunnel-core` commit `520f37c980df6909830ad541b42c305e648ed60d` with **Go 1.26.8**, **NDK 25.2.9519653**, `arm64-v8a` + `armeabi-v7a`, `-androidapi 24`. If `app/libs/ca.psiphon.aar` exists, `app/build.gradle` uses it automatically instead of Maven `ca.psiphon:psiphontunnel`.
- `app/src/main/assets/GeoLite2-Country.mmdb` — MaxMind GeoLite2 country database used for outside-Iran detection.
- `app/src/main/java/com/psiphon3/psiphonlibrary/EmbeddedValues.java` — generated at build time by `generateEmbeddedValues`.

---

## Core Architecture & Critical Engineering Invariants

### 1. Android 9+ Opportunistic Private DNS Pitfall (DO NOT REGRESS)
- In `app/src/main/java/com/psiphon3/VpnManager.java`, `VpnService.Builder.addDnsServer(...)` **MUST** always point to the virtual TUN router (`mPrivateAddress.mRouter`, e.g., `169.254.1.2` / `10.0.0.2`), **NEVER** a public DNS IP like `8.8.8.8`.
- **Why:** Android 9+ `netd` auto-upgrades known public DNS IPs to DNS-over-TLS (`:853`), completely bypassing `tun2socks` `udpgw`, `LocalSocksDnsProxy`, DNS Ad Blocker, and Bypass Iran direct DNS.
- With `mRouter` + `udpgwTransparentDNS = true`, 100% of UDP/53 queries traverse `tun2socks` → `LocalSocksDnsProxy` → (Ad Blocker / Direct Iran DNS / Psiphon encrypted tunnel via `AlternateDNSServers`).

### 2. DNS-Level Ad Blocker
- Implemented in `AdBlockerEngine.kt`, `AdBlockerListService.kt`, `BundledAdBlockDomains.kt`, `DnsWire.kt`, `LocalSocksDnsProxy.kt`, and `AdBlockerScreen.kt`.
- Uses OISD Small (~64,600 rules) + curated global/Iranian ad & tracker list, live toggle without VPN reconnect, allowlist/custom blocklist, and live counters (EN + FA).

### 3. Bypass Iran Routing & Reconnect Mode (DO NOT REGRESS)
- Aggregated IPv4 CIDRs (`BypassRoutes.aggregate`, `app/src/main/assets/bypass-iran-cidr-bundled.txt`) + `IranBypassDomains.kt` + direct local Iranian UDP/53 resolution (`DirectLocalDnsResolver.kt` using `VpnService.protect`) + AAAA `NODATA` suppression.
- **Invariant:** Toggling Bypass Iran in `AzadiSubScreens.kt` (`BypassIranScreen`) **MUST** trigger `ReconnectMode.HARD` (not `SOFT`), because `SOFT` only restarts Psiphon and does NOT re-run `configureVpnBypassAndDns()` / `vpnEstablish()` to apply `VpnService.Builder.excludeRoute()`.

### 4. Java 64 KB Static Initializer Limit in `EmbeddedValues.java`
- `app/build.gradle` encodes long XOR-obfuscated byte arrays (such as 25+25 remote/OSL URL JSON lists) as Latin-1 string literals decoded via `com.psiphon3.psiphonlibrary.internal.Sd.b(...)` instead of `new byte[]{...}`. Do not revert this to inline byte array literals or `javac` will fail with `code too large for try statement` / `code too large`.

### 5. Outside-Iran Optional Donation Sheet
- `OutsideIranDonationPolicy.kt` + `OutsideIranDonationSheet.kt` (brand logo in rotating tricolor halo, `GrandHotel` script wordmark + animated `PeekingLion`, glass card, EN + FA).
- **Invariant:** Shown only when detected outside Iran and must **NEVER** block connecting (`Continue & Connect` proceeds immediately).

---

## Build & Test Commands

Use **JDK 21** (`JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-21.jdk/Contents/Home` on this Mac):

```bash
# Run JVM unit tests (AdBlockerEngineTest, IranBypassAndDnsWireTest, OutsideIranDonationPolicyTest)
JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-21.jdk/Contents/Home ./gradlew testDebugUnitTest --no-daemon

# Build signed release AAB (requires signing.properties + .env.secrets + app/libs/ca.psiphon.aar)
JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-21.jdk/Contents/Home ./gradlew bundleRelease --no-daemon

# Verify AAB signature matches the new upload key
/Library/Java/JavaVirtualMachines/zulu-21.jdk/Contents/Home/bin/keytool \
  -printcert -jarfile app/build/outputs/bundle/release/app-release.aab | grep -E "Owner:|SHA1:|SHA256:"
```
