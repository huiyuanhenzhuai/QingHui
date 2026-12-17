param([string]$Sdk="$PSScriptRoot\..\work\sdk",[string]$Jdk,[string]$Api,[string]$Store,[string]$BuildTools="android-15")
if(!$Jdk){$Jdk="$Sdk\jdk17.0.21_1"}
if(!$Api){$Api="$Sdk\api102.jar"}
if(!$Store){$Store="$Sdk\signing\island.p12"}
$ErrorActionPreference="Stop"
$previousTemp=$env:TEMP
$previousTmp=$env:TMP
$previousHome=$env:JAVA_HOME
Push-Location -LiteralPath $PSScriptRoot
try {
$env:JAVA_HOME=(Resolve-Path -LiteralPath $Jdk).Path
$bin="$env:JAVA_HOME\bin"
if ((Get-FileHash -LiteralPath $Api -Algorithm SHA256).Hash -ne "A515DD7A53CD7A47C05E101DFF77D61ACB3091A97B20A885B9EA3494412DB985") {throw "Use classes.jar from io.github.libxposed:api:102.0.0"}
$android="$Sdk\android-35\android.jar"
$bt="$Sdk\$BuildTools"
if(!(Test-Path -LiteralPath $android)){$android="$Sdk\platforms\android-35\android.jar";$bt="$Sdk\build-tools\$BuildTools"}
function Confirm-BuildStep { if ($LASTEXITCODE -ne 0){throw "Build step failed, code $LASTEXITCODE"} }
$dir=Join-Path $PSScriptRoot ("build\"+[Guid]::NewGuid().ToString("N").Substring(0,8))
New-Item -ItemType Directory -Force -Path "$dir\gen","$dir\classes","$dir\dex","$dir\temp" | Out-Null
$env:TEMP="$dir\temp"
$env:TMP=$env:TEMP
$flags=@("-Dfile.encoding=UTF-8","-Djava.io.tmpdir=$env:TEMP","-Duser.home=$dir")
& "$bt\aapt2.exe" compile --dir res -o "$dir\res.zip"
Confirm-BuildStep
& "$bt\aapt2.exe" link -I $android --manifest AndroidManifest.xml --java "$dir\gen" -0 zip -0 png -o "$dir\base.apk" "$dir\res.zip"
Confirm-BuildStep
$sources=Get-ChildItem -LiteralPath 'src',"$dir\gen" -Recurse -Filter '*.java' -File | Select-Object -ExpandProperty FullName
$deps=$Api
$boot="$android;$bt\core-lambda-stubs.jar"
if (Test-Path -LiteralPath "$Sdk\ecj.jar"){
 & "$bin\java.exe" @flags "-Duser.language=en" -jar "$Sdk\ecj.jar" -8 -proc:none -nowarn -g:none -encoding UTF-8 -bootclasspath $boot -cp $deps -d "$dir\classes" $sources
} else {
 & "$bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -g:none -bootclasspath $boot -cp $deps -d "$dir\classes" $sources
}
Confirm-BuildStep
& "$bin\jar.exe" cf "$dir\code.jar" -C "$dir\classes" .
Confirm-BuildStep
& "$bin\java.exe" @flags -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 33 --release --lib $android --classpath $Api --output "$dir\dex" "$dir\code.jar"
Confirm-BuildStep
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apk=[System.IO.Compression.ZipFile]::Open("$dir\base.apk",[System.IO.Compression.ZipArchiveMode]::Update)
try {
 [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($apk,"$dir\dex\classes.dex","classes.dex",[System.IO.Compression.CompressionLevel]::NoCompression)|Out-Null
 foreach($entry in 'module.prop','java_init.list','scope.list'){
  $p="META-INF/xposed/$entry"
  [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($apk,(Resolve-Path -LiteralPath $p).Path,$p,[System.IO.Compression.CompressionLevel]::NoCompression)|Out-Null
 }
 if($null -ne $apk.GetEntry("assets/xposed_init")) {throw "Unexpected legacy Xposed entry"}
} finally{$apk.Dispose()}
& "$bt\zipalign.exe" -f -p 4 "$dir\base.apk" "$dir\aligned.apk"
Confirm-BuildStep
if (-not $env:YIN_SIGN) {throw "Set YIN_SIGN first."}
if (!(Test-Path -LiteralPath $Store)) {
 & "$bin\keytool.exe" -genkeypair -alias island -keyalg RSA -keysize 3072 -dname "CN=YinIsland Local" -validity 12000 -storetype PKCS12 -keystore $Store -storepass:env YIN_SIGN
 Confirm-BuildStep
}
& "$bin\java.exe" @flags -jar "$bt\lib\apksigner.jar" sign --ks $Store --ks-pass env:YIN_SIGN --ks-key-alias island --out "$dir\YinIsland.apk" "$dir\aligned.apk"
Confirm-BuildStep
& "$bin\java.exe" @flags -jar "$bt\lib\apksigner.jar" verify --verbose --print-certs "$dir\YinIsland.apk"
Confirm-BuildStep
& "$bt\zipalign.exe" -c -p 4 "$dir\YinIsland.apk"
Confirm-BuildStep
Copy-Item -LiteralPath "$dir\YinIsland.apk" -Destination "build\YinIsland.apk"
Set-Content -LiteralPath 'build\latest.txt' -Value $dir -Encoding utf8NoBOM
Write-Output "Built $dir\YinIsland.apk"
} finally {
 Pop-Location
 $env:TEMP=$previousTemp
 $env:TMP=$previousTmp
 $env:JAVA_HOME=$previousHome
}
