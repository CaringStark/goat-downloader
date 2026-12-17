# Build Goat Downloader end to end: Rust core -> Android .so -> UniFFI Kotlin bindings -> Gradle APK.
# Use -Release for a signed, minified build (requires android\keystore.properties).
#
# Tool discovery (no machine-specific paths):
#   Android SDK  : -AndroidSdk / ANDROID_HOME, else %LOCALAPPDATA%\Android\Sdk
#   NDK          : -AndroidNdk / ANDROID_NDK_HOME, else newest under <SDK>\ndk
#   JDK          : -JavaHome / JAVA_HOME, else Android Studio's JBR
#   Gradle       : -GradlePath / SNAG_GRADLE, else `gradle` on PATH, else android\gradlew.bat
#   adb (-Install): -AdbPath / SNAG_ADB, else <SDK>\platform-tools\adb.exe, else adb on PATH
param(
    [string]$Task = "assembleDebug",
    [switch]$Release,
    [switch]$Install,
    [switch]$Launch,
    [string]$AndroidSdk = $env:ANDROID_HOME,
    [string]$AndroidNdk = $env:ANDROID_NDK_HOME,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$GradlePath = $env:SNAG_GRADLE,
    [string]$AdbPath = $env:SNAG_ADB
)
$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot

if ($Release) { $Task = "assembleRelease" }

if (-not $AndroidSdk -or -not (Test-Path $AndroidSdk)) {
    $candidates = @(
        (Join-Path $env:LOCALAPPDATA "Android\Sdk"),
        (Join-Path $env:USERPROFILE "AppData\Local\Android\Sdk")
    )
    $AndroidSdk = $candidates | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
}
if (-not $AndroidSdk -or -not (Test-Path $AndroidSdk)) {
    throw "Android SDK not found. Set ANDROID_HOME or pass -AndroidSdk."
}

if (-not $AndroidNdk -or -not (Test-Path $AndroidNdk)) {
    $ndkRoot = Join-Path $AndroidSdk "ndk"
    if (Test-Path $ndkRoot) {
        $AndroidNdk = (Get-ChildItem $ndkRoot -Directory | Sort-Object Name -Descending | Select-Object -First 1).FullName
    }
}
if (-not $AndroidNdk -or -not (Test-Path $AndroidNdk)) {
    throw "Android NDK not found. Set ANDROID_NDK_HOME or pass -AndroidNdk."
}

if (-not $JavaHome -or -not (Test-Path $JavaHome)) {
    $jbr = "C:\Program Files\Android\Android Studio\jbr"
    if (Test-Path $jbr) { $JavaHome = $jbr }
}

$env:ANDROID_HOME     = $AndroidSdk
$env:ANDROID_SDK_ROOT = $AndroidSdk
$env:ANDROID_NDK_HOME = $AndroidNdk
if ($JavaHome) { $env:JAVA_HOME = $JavaHome }

if (-not $GradlePath -or -not (Test-Path $GradlePath)) {
    $gradleCmd = Get-Command gradle -ErrorAction SilentlyContinue
    if ($gradleCmd) { $GradlePath = $gradleCmd.Source }
}
if (-not $GradlePath -or -not (Test-Path $GradlePath)) {
    $wrapper = Join-Path $root "android\gradlew.bat"
    if (Test-Path $wrapper) { $GradlePath = $wrapper }
}
if (-not $GradlePath -or -not (Test-Path $GradlePath)) {
    throw "Gradle not found. Put Gradle 9.9.4 on PATH, set SNAG_GRADLE, or use android\gradlew.bat."
}

$cargo = Join-Path $env:USERPROFILE ".cargo\bin\cargo.exe"
if (-not (Test-Path $cargo)) { $cargo = "cargo" }

Push-Location (Join-Path $root "rust")
try {
    # Host build without debug for ring C (see rust/Cargo.toml). The cdylib is only
    # used to read UniFFI metadata, since the Android .so is stripped.
    Write-Host "==> [0/3] host build (bindgen)" -ForegroundColor Cyan
    & $cargo build -p snag-core
    if ($LASTEXITCODE -ne 0) { throw "host cargo build failed" }

    Write-Host "==> [1/3] cargo ndk build (arm64-v8a)" -ForegroundColor Cyan
    & $cargo ndk -t arm64-v8a -o ..\android\app\src\main\jniLibs build --release -p snag-core
    if ($LASTEXITCODE -ne 0) { throw "cargo ndk failed" }

    Write-Host "==> [2/3] UniFFI Kotlin bindings" -ForegroundColor Cyan
    & "target\debug\uniffi-bindgen.exe" generate --library target\debug\snag_core.dll --language kotlin --out-dir ..\android\app\src\main\java
    if ($LASTEXITCODE -ne 0) { throw "uniffi-bindgen failed" }
} finally {
    Pop-Location
}

Push-Location (Join-Path $root "android")
try {
    Write-Host "==> [3/3] Gradle $Task (using $GradlePath)" -ForegroundColor Cyan
    & $GradlePath --console=plain --no-daemon $Task
    if ($LASTEXITCODE -ne 0) { throw "gradle failed" }

    if ($Install) {
        if (-not $AdbPath -or -not (Test-Path $AdbPath)) {
            $sdkAdb = Join-Path $AndroidSdk "platform-tools\adb.exe"
            if (Test-Path $sdkAdb) {
                $AdbPath = $sdkAdb
            } else {
                $adbCmd = Get-Command adb -ErrorAction SilentlyContinue
                if ($adbCmd) { $AdbPath = $adbCmd.Source }
            }
        }
        if (-not $AdbPath) { throw "adb not found. Set SNAG_ADB or add platform-tools to PATH." }
        $apk = if ($Release) { "app\build\outputs\apk\release\app-release.apk" } else { "app\build\outputs\apk\debug\app-debug.apk" }
        & $AdbPath install -r $apk
        if ($LASTEXITCODE -ne 0) { throw "adb install failed" }
        if ($Launch) { & $AdbPath shell am start -n dev.snag.app/.MainActivity }
    }
} finally {
    Pop-Location
}
Write-Host "Done." -ForegroundColor Green
