param([switch]$Offline)
$ErrorActionPreference = 'Stop'
$work = Join-Path $env:USERPROFILE ('ffbuild/JieTune-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $work, "$PSScriptRoot/dist" | Out-Null
Copy-Item "$PSScriptRoot/BUILD","$PSScriptRoot/VERSION" $work
$version = (Get-Content "$work/VERSION" -Raw).Trim()
$number = [int](Get-Content "$work/BUILD" -Raw)
$env:ANDROID_HOME = "$env:USERPROFILE/android-build/sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$tools = "$env:ANDROID_HOME/build-tools/37.0.0"
foreach ($target in 'legacy','modern') {
    $options = @('--console=plain','--max-workers=3')
    if ($Offline) { $options += '--offline' }
    if ($target -eq 'modern') {
        $gradle = "$env:USERPROFILE/scoop/apps/gradle/current"
        $env:GRADLE_USER_HOME = "$gradle/.gradle"
        $env:JAVA_HOME = "$env:USERPROFILE/android-build/jdk-21"
        if ($Offline) { $options += "-PffLocalRepo=$env:USERPROFILE/ffbuild/local-maven" }
        $file = 'JieTune.apk'
        $code = 2*$number+1
    } else {
        $gradle = "$env:USERPROFILE/android-build/gradle-8.11.1"
        if (!$env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME = "$env:USERPROFILE/.gradle" }
        $env:JAVA_HOME = "$env:USERPROFILE/android-build/jdk-17"
        $file = 'JieTune-legacy.apk'
        $code = 2*$number
    }
    Copy-Item "$PSScriptRoot/$target" $work -Recurse
    & "$gradle/bin/gradle.bat" -p "$work/$target" @options assembleRelease
    if ($LASTEXITCODE) { throw "Gradle failed for $target" }
    $apk = "$work/$target/app/build/outputs/apk/release/app-release.apk"
    & "$tools/apksigner.bat" verify $apk
    if ($LASTEXITCODE) { throw 'Invalid APK signature' }
    $info = & "$tools/aapt2.exe" dump badging $apk
    if (!$info[0].Contains("name='com.freqforge' versionCode='$code' versionName='$version'")) { throw 'Version mismatch' }
    Copy-Item $apk "$PSScriptRoot/dist/$file" -Force
}
