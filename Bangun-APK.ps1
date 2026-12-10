$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not $env:JAVA_HOME -and (Test-Path "$env:ProgramFiles\Android\Android Studio\jbr")) {
    $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
}
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
if (!(Test-Path $env:ANDROID_HOME)) { throw 'Pasang Android SDK melalui Android Studio terlebih dahulu.' }
$base = Join-Path $env:LOCALAPPDATA 'RanuBuild'
$gradle = Join-Path $base 'gradle-8.13\bin\gradle.bat'
if (!(Test-Path $gradle)) {
    New-Item -Force -ItemType Directory $base | Out-Null
    $url = 'https://services.gradle.org/distributions/gradle-8.13-bin.zip'
    $zip = Join-Path $base 'gradle.zip'
    Invoke-WebRequest $url -OutFile $zip -UseBasicParsing
    $expected = (Invoke-RestMethod "$url.sha256").Trim()
    if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $expected) { throw 'Checksum Gradle tidak cocok.' }
    Expand-Archive $zip -DestinationPath $base -Force
    Remove-Item $zip
}
& $gradle assembleDebug
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Output "APK: $PSScriptRoot\app\build\outputs\apk\debug\app-debug.apk"
