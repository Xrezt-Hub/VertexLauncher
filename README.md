# Vertex Launcher

**Vertex Launcher** is a modular Android launcher for **Minecraft: Java Edition**, engineered with Kotlin, Jetpack Compose (Material 3), Hilt DI, Room, WorkManager, and a native C++ JNI/GLFW/Renderer bridge.

## Architecture Overview

| Module | Responsibility |
| :--- | :--- |
| `:core` | Room database (`InstanceEntity`, `ServerEntity`, `ControlLayoutEntity`), domain models, device RAM/ABI detection, global preferences (DataStore), shared error handling. |
| `:auth` | Microsoft OAuth 2.0 Device Code + Browser PKCE flow -> Xbox Live (XBL) -> XSTS -> Minecraft Services token chain, game ownership verification, secure Android Keystore (`EncryptedSharedPreferences`) storage, token refresh, profile & skin/cape API. |
| `:downloader` | Mojang Version Manifest v2 client, parallel SHA-1 verified & HTTP Range resumable downloader, Fabric / Quilt / Forge / NeoForge profile installers, Modrinth & CurseForge mod/resourcepack/shaderpack clients with dependency resolution, ARM64/ARMv7 Java 8/17/21 runtime manager, WorkManager background downloads. |
| `:launcher` | Native C++ JNI bridge (`libvertex_bridge.so`) for in-process JVM launch (`libjli.so` / `JNI_CreateJavaVM`), Pojav-compatible GLFW/LWJGL native symbol bridge, GL4ES / Zink (Vulkan) / MobileGlues renderer loader, live stdout/stderr pipe, `GameLaunchService`, Minecraft Server List Ping (SLP) TCP client, crash analyzer. |
| `:controls` | Customizable on-screen touch control overlay (drag, resize, opacity, per-instance layouts, JSON import/export), gyroscope aiming (`SensorManager`), virtual mouse emulation, physical keyboard/mouse/gamepad mapping to GLFW keycodes. |
| `:ui` | Jetpack Compose Material 3 landscape-first UI with portrait support, dark theme + dynamic accent picker, 3D rotatable skin preview canvas, Splash, Home, Instances, Servers, Mods Browser, Accounts, Settings, and Logs screens. |
| `:app` | Application entry point (`@HiltAndroidApp`), `MainActivity`, `GameActivity` (SurfaceView + touch/input bridge + FPS overlay), adaptive icons, splash icon, ProGuard rules. |

## Build Instructions

### Prerequisites
- Android Studio Ladybug / Meerkat (or newer)
- JDK 17
- Android SDK 35 (`compileSdk = 35`, `minSdk = 26`)
- Android NDK `27.2.12479018` & CMake `3.31.1`

### Local Build
```bash
./gradlew :app:assembleDebug
```
For a release APK:
```bash
./gradlew :app:assembleRelease
```

### GitHub Actions CI
Copy `ci/android-ci.yml` to `.github/workflows/android-ci.yml` (GitHub OAuth apps without the `workflow` scope cannot push directly into `.github/workflows/`), then push or trigger **Actions -> Android CI - Build Vertex Launcher APK** to compile and download Debug and Release APKs.

## Legal & Compliance
- Respects the Minecraft EULA and Microsoft Account authentication terms.
- Online multiplayer requires a verified Microsoft account owning Minecraft: Java Edition. No authentication bypass or cracked account support is included.
- "Minecraft" is a trademark of Mojang Synergies AB. Vertex Launcher is an independent project and is not affiliated with or endorsed by Mojang or Microsoft.
