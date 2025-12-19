# VB100 System Maintenance Mode - Build Scripts

## Quick Start

**PowerShell (Recommended):**
```powershell
.\build-install-run.ps1
```

**Batch (Windows Classic):**
```cmd
build-install-run.bat
```

## What It Does

1. **Checks prerequisites** - ADB, Java, project structure
2. **Builds APK** - Debug or release version
3. **Installs to device** - Automatically detects connected devices
4. **Launches app** - Starts the System Maintenance Mode app

## Common Usage

```bash
# Full cycle (build + install + run)
.\build-install-run.ps1

# Build only
.\build-install-run.ps1 -Action build

# Release build
.\build-install-run.ps1 -BuildType release

# Debug session (includes debugger setup)
.\build-install-run.ps1 -Action debug

# Clean build artifacts
.\build-install-run.ps1 -Action clean

# List connected devices
.\build-install-run.ps1 -Action devices
```

## Prerequisites

- **Android SDK Platform Tools** (for ADB)
- **JDK 8+** (for Gradle builds)
- **Connected Android device** or running emulator
- **USB Debugging enabled** on target device

## Build Types

- **Debug**: Uses `debug.keystore`, includes debugging symbols
- **Release**: Uses `platform.keystore`, optimized for production

## Troubleshooting

**"ADB not found"**
- Install Android SDK Platform Tools
- Add to PATH: `%ANDROID_HOME%\platform-tools`

**"No devices connected"**
- Connect device via USB
- Enable USB Debugging in Developer Options
- Run `adb devices` to verify

**"Build failed"**
- Check Java version: `java -version`
- Clean build: `.\build-install-run.ps1 -Action clean`
- Check Gradle wrapper: `gradlew.bat --version`

**"Installation failed"**
- Uninstall existing app first
- Check device storage space
- Verify USB debugging permissions

## File Locations

- **APK Output**: `app/build/outputs/apk/[debug|release]/`
- **Build Logs**: Console output (use `-Verbose` for details)
- **Keystores**: `app/debug.keystore`, `app/platform.keystore`

## Advanced Options (PowerShell Only)

```powershell
# Specify target device
.\build-install-run.ps1 -DeviceId "emulator-5554"

# Verbose output
.\build-install-run.ps1 -Verbose

# Help
.\build-install-run.ps1 -Help
```

## Script Philosophy

> "Do one thing and do it well" - These scripts follow the Unix philosophy:
> - Single responsibility per action
> - Clear error messages
> - Fail fast on problems
> - No unnecessary complexity

---

**Note**: The PowerShell script provides more features and better error handling. Use the batch script only if PowerShell is not available.