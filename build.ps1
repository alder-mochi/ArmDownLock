$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
# Requires an installed Android SDK (API 35) and JDK 17 or 21.
if (-not $env:ANDROID_HOME) {
    if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_HOME = $env:ANDROID_SDK_ROOT }
    elseif (Test-Path "$env:LOCALAPPDATA\Android\Sdk") { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
}
if (-not $env:ANDROID_HOME -or -not (Test-Path "$env:ANDROID_HOME\platforms\android-35\android.jar")) {
    throw "Install Android SDK Platform 35 and Build Tools 35 using Android Studio SDK Manager first."
}
if (-not $env:JAVA_HOME -and (Test-Path "$env:ProgramFiles\Android\Android Studio\jbr\bin\java.exe")) {
    $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
}
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    & "$env:JAVA_HOME\bin\java.exe" -version
} elseif (Get-Command java -ErrorAction SilentlyContinue) {
    & java -version
} else { throw "Install JDK 17 or 21, or Android Studio." }

$cache = Join-Path $env:LOCALAPPDATA "ArmDownLockBuild"
$gradle = Join-Path $cache "gradle-8.9\bin\gradle.bat"
if (-not (Test-Path $gradle)) {
    New-Item -ItemType Directory -Force -Path $cache | Out-Null
    $url = "https://services.gradle.org/distributions/gradle-8.9-bin.zip"
    $zip = Join-Path $cache "gradle-8.9-bin.zip"
    Write-Host "Downloading Gradle 8.9 from the official Gradle site..."
    Invoke-WebRequest -UseBasicParsing $url -OutFile $zip
    $sha = (Invoke-WebRequest -UseBasicParsing "$url.sha256").Content.Trim().Split(' ')[0]
    if ($sha -notmatch '^[a-fA-F0-9]{64}$' -or (Get-FileHash $zip -Algorithm SHA256).Hash -ne $sha) {
        Remove-Item $zip -Force
        throw "Gradle download checksum verification failed."
    }
    Expand-Archive -Path $zip -DestinationPath $cache -Force
}
& $gradle --no-daemon :app:assembleDebug
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed; see error output." }
$apk = Join-Path $PSScriptRoot "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apk)) { throw "APK not found." }
Copy-Item $apk (Join-Path $PSScriptRoot "ArmDownLock-0.1.0-debug.apk") -Force
Write-Host "APK ready: $PSScriptRoot\ArmDownLock-0.1.0-debug.apk"
