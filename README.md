# PocketDesk

## ডাউনলোড / Download
**[সর্বশেষ সংস্করণ ডাউনলোড করুন (latest release)](https://github.com/Hridoy75754/PocketDesk/releases/latest)**: `PocketDesk.apk` (ফোন) ও `PocketDesk-Setup.exe` (Windows 11 installer)।

Use an Android phone as a mouse, touchpad and keyboard for a Windows 11 PC over Wi-Fi or USB tethering.

**Status: first typing version. Automated tests only; nothing is verified on a real phone or PC.**

| Path | Contents |
|---|---|
| `android-app/` | Kotlin, Jetpack Compose, Material 3 client (not started) |
| `windows-receiver/` | C# / .NET receiver (not started) |
| `shared/` | Protocol definition used by both sides |
| `docs/` | Specification, architecture, roadmap, test checklist |
| `tests/` | Cross-platform test plan and tools |
| `.github/workflows/` | CI |

Read in this order: [PROJECT_SPEC](docs/PROJECT_SPEC.md), [ARCHITECTURE](docs/ARCHITECTURE.md), [ROADMAP](docs/ROADMAP.md).

Setup instructions will be added with the milestone that makes each component runnable.
