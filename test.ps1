param([string]$Sdk="$PSScriptRoot\..\work\sdk")
$ErrorActionPreference='Stop'
$root=$PSScriptRoot
$d="$sdk\ui-test"
$java="$d\jdk21.0.13_1\bin\java.exe"
$latest=(Get-Content -LiteralPath "$root\build\latest.txt" -Raw).Trim()
New-Item -ItemType Directory -Force -Path "$latest\check\com\android\tools" | Out-Null
# Read the font resources from disk so the test runtime doesn't need a writable ZipFS.
if (!(Test-Path -LiteralPath "$latest\check\fonts")) {
    $dist=Get-ChildItem "$d\lib\nativeruntime-dist-compat-*.jar" | Select-Object -First 1
    [IO.Compression.ZipFile]::ExtractToDirectory($dist.FullName,"$latest\check",$true)
}
$classes="$latest\classes"
$env:TEMP="$latest\temp";$env:TMP=$env:TEMP
$flags=@("-Dfile.encoding=UTF-8","-Duser.language=en","-Djava.io.tmpdir=$env:TEMP","-Duser.home=$d")
$cp=(@("$latest\check","$classes","$sdk\api102.jar","$sdk\android-35\android.jar")+(Get-ChildItem "$d\lib\*.jar").FullName+(Get-ChildItem "$d\runtime\*.jar").FullName) -join ';'
$props=@("android_resource_apk=$latest\YinIsland.apk","android_merged_manifest=$root\AndroidManifest.xml","android_custom_package=cn.yin.island","android_merged_resources=$root\res")
($props -join "`n").Replace('\','/')|Set-Content -Encoding ascii -LiteralPath "$latest\check\com\android\tools\test_config.properties"
& $java @flags -jar "$sdk\ecj.jar" -8 -proc:none -nowarn -encoding UTF-8 -cp $cp -d "$latest\check" "$root\tests\IslandTest.java"
if ($LASTEXITCODE -ne 0){throw "test compile"}
& $java @flags "-Disland.file=$latest\YinIsland.apk" '-Drobolectric.offline=true' "-Drobolectric.dependency.dir=$d\runtime" '-Drobolectric.graphicsMode=LEGACY' -cp $cp org.junit.runner.JUnitCore cn.yin.island.IslandTest
if ($LASTEXITCODE -ne 0){throw "test failed"}
