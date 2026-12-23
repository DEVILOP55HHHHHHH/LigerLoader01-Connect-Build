# Liger Loader — Apple Cupertino Edition

Rebranded loader built from `FeaturesticLoader-V2`, connected to the FeaturesticBox virtual container engine (latest release AAR bundled in `app/libs/`).

## Branding
- App / package: `Liger Loader` / `com.liger.loader`
- Loader login: Featurestic Key Panel (`https://featurestic-key-panel.vercel.app/connect`), workspace slug `liger-loader`
- SDK activation: Featurestic Box panel with embedded XOR-obfuscated key `LIGERLOADER01`
- Plugin `.so`: GitHub release URL configured in the SDK key on the panel

## Security
`LigerSecurityGuard` (copied from RDX loader) adds:
- XOR-obfuscated SDK key and panel URL (no plain-text literals)
- Anti-debug / tracer check
- Anti-Frida / anti-hook artifact scan
- Anti-proxy / VPN sniffing check
- Background SDK engine activation with `.so` SHA-256 verification

## Build
GitHub Actions (`.github/workflows/build.yml`) builds a signed APK on every push and publishes it as a release asset when a `v*` tag is pushed.
