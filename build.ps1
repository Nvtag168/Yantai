# Build an unsigned release and sign it using files outside the repository.
param([string]$SigningDir = $env:ANDROID_SIGNING_DIR, [switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
if (!$SigningDir) { throw 'Set ANDROID_SIGNING_DIR to the private signing directory.' }
$env:ANDROID_SIGNING_DIR = $SigningDir
$key = Join-Path $SigningDir 'yantai.p12'
$pass = Join-Path $SigningDir 'yantai.pass'
if (!(Test-Path $key) -or !(Test-Path $pass)) { throw 'Missing local signing files.' }
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }
$signer = Join-Path $sdk 'build-tools\36.0.0\apksigner.bat'
Push-Location $PSScriptRoot
try {
    if (!$SkipBuild) {
        & .\gradlew.bat :app:assembleRelease
        if ($LASTEXITCODE) { throw 'Release build failed' }
    }
    $apk = 'app\build\outputs\apk\release\app-release-unsigned.apk'
    $env:ANDROID_HOME = $sdk
    $ver = (Select-String 'app\build.gradle.kts' -Pattern 'versionName\s*=\s*"([^"]+)"').Matches[0].Groups[1].Value
    New-Item -ItemType Directory -Force -Path release | Out-Null
    $dest = "release\yantai-$ver.apk"
    & $signer sign --ks $key --ks-key-alias release --ks-pass "file:$pass" --out $dest $apk
    if ($LASTEXITCODE) { throw 'Signing failed' }
    & $signer verify --verbose --print-certs $dest
    if ($LASTEXITCODE) { throw 'Verification failed' }
    (Get-FileHash $dest -Algorithm SHA256).Hash | Set-Content "$dest.sha256" -Encoding ascii
    Write-Host $dest
} finally { Pop-Location }
