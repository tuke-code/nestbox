# Build Nestbox on Windows: Rust runtime -> jniLibs -> debug APK.
#
# This is the local counterpart of `python tools/nb.py build`'s native-program
# step. It rebuilds the Rust workspace for both shipping ABIs with the same
# reproducible rustflags as nb.py, copies just the rebuilt binaries into
# app/src/main/jniLibs (keeping the prebuilt ANGLE, SwiftShader and nb-a32
# libraries that are not built here), then runs Gradle's assembleDebug.
#
#   .\build.ps1                 # Rust build + debug APK
#   .\build.ps1 -RustOnly       # only rebuild the Rust binaries into jniLibs
#   .\build.ps1 -ApkOnly        # only run Gradle (use the current jniLibs)
[CmdletBinding()]
param(
    [switch]$RustOnly,
    [switch]$ApkOnly
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

function Find-Jdk17 {
    $candidates = @(
        "$env:USERPROFILE\.jdks\corretto-17*",
        "$env:USERPROFILE\.jdks\ms-17*",
        'C:\Program Files\Java\jdk-17*',
        'C:\Program Files\Eclipse Adoptium\jdk-17*'
    )
    if ($env:JAVA_HOME -and (Split-Path -Leaf $env:JAVA_HOME) -match '17') {
        $candidates = @($env:JAVA_HOME) + $candidates
    }
    foreach ($c in $candidates) {
        $dirs = if ($c -match '\*') {
            Get-ChildItem -Path $c -Directory -ErrorAction SilentlyContinue | Select-Object -ExpandProperty FullName
        } else { @($c) }
        foreach ($dir in $dirs) {
            if (Test-Path (Join-Path $dir 'bin\javac.exe')) { return $dir }
        }
    }
    throw 'JDK 17 not found: install it and set JAVA_HOME.'
}

function Get-SdkDir {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT }
    $lp = Join-Path $root 'local.properties'
    if (Test-Path $lp) {
        foreach ($line in Get-Content $lp) {
            if ($line -match '^sdk\.dir=(.+)$') {
                return ($Matches[1] -replace '\\:', ':' -replace '\\\\', '\')
            }
        }
    }
    throw 'Android SDK not found: set ANDROID_HOME or sdk.dir in local.properties.'
}

function Get-NdkDir([string]$sdk) {
    if ($env:ANDROID_NDK_HOME -and (Test-Path $env:ANDROID_NDK_HOME)) { return $env:ANDROID_NDK_HOME }
    $preferred = Join-Path $sdk 'ndk\29.0.14206865'
    if (Test-Path $preferred) { return $preferred }
    $dirs = Get-ChildItem (Join-Path $sdk 'ndk') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } | Sort-Object Name
    if ($dirs) { return $dirs[-1].FullName }
    throw 'Android NDK not found under the SDK.'
}

function Test-IsElf([string]$path) {
    try {
        $fs = [System.IO.File]::OpenRead($path)
        try {
            $buf = New-Object byte[] 4
            [void]$fs.Read($buf, 0, 4)
            return ($buf[0] -eq 0x7f -and $buf[1] -eq 0x45 -and $buf[2] -eq 0x4c -and $buf[3] -eq 0x46)
        } finally { $fs.Dispose() }
    } catch { return $false }
}

$sdk = Get-SdkDir
$ndk = Get-NdkDir $sdk
$jdk = Find-Jdk17

$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$env:ANDROID_NDK_HOME = $ndk
$env:Path = "$env:USERPROFILE\.cargo\bin;$jdk\bin;$env:Path"

Write-Host "JDK        $jdk"
Write-Host "SDK        $sdk"
Write-Host "NDK        $ndk"

if (-not $ApkOnly) {
    $sep = [char]0x1F
    $cargoHome = Join-Path $env:USERPROFILE '.cargo'
    # The same flags tools/nb.py's rust_flags() uses for reproducible builds.
    $env:CARGO_ENCODED_RUSTFLAGS = @(
        '-C',
        'link-arg=-Wl,-z,max-page-size=16384',
        "--remap-path-prefix=$root=/nestbox",
        "--remap-path-prefix=$cargoHome=/cargo"
    ) -join $sep

    Write-Host '== Rust runtime (cargo ndk, arm64 + arm32)'
    Push-Location (Join-Path $root 'runtime')
    try {
        & cargo ndk -t arm64-v8a -t armeabi-v7a --platform 29 build --release
        if ($LASTEXITCODE -ne 0) { throw "cargo ndk failed with exit code $LASTEXITCODE" }
    } finally { Pop-Location }

    $jni = Join-Path $root 'app\src\main\jniLibs\arm64-v8a'
    New-Item -ItemType Directory -Force -Path $jni | Out-Null
    $targets = @(
        @{ Triple = 'aarch64-linux-android'; Suffix = '' },
        @{ Triple = 'armv7-linux-androideabi'; Suffix = '_32' }
    )
    foreach ($t in $targets) {
        $out = Join-Path $root "runtime\target\$($t.Triple)\release"
        if (-not (Test-Path $out)) { continue }
        Get-ChildItem $out -File |
            Where-Object { $_.Extension -eq '' -and (Test-IsElf $_.FullName) } |
            ForEach-Object {
                $name = 'lib' + ($_.Name -replace '-', '_') + $t.Suffix + '.so'
                Copy-Item -LiteralPath $_.FullName -Destination (Join-Path $jni $name) -Force
                Write-Host "  $($_.Name) -> $name"
            }
    }
}

if (-not $RustOnly) {
    Write-Host '== Gradle :app:assembleDebug'
    Push-Location $root
    try {
        & (Join-Path $root 'gradlew.bat') :app:assembleDebug --console=plain
        if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
    } finally { Pop-Location }
    Write-Host "apk: $(Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk')"
}
