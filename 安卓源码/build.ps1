$ErrorActionPreference="Stop"
if (!$env:ANDROID_HOME -or !$env:JAVA_HOME) { throw "Set ANDROID_HOME and JAVA_HOME first" }
$src=$PSScriptRoot
$build=Join-Path $src "..\build"
$sdk=Join-Path $env:ANDROID_HOME ("build-tools\"+$(if($env:BUILD_TOOLS){$env:BUILD_TOOLS}else{"35.0.0"}))
$jar=Join-Path $env:ANDROID_HOME ("platforms\"+$(if($env:PLATFORM){$env:PLATFORM}else{"android-35"})+"\android.jar")
$bin=Join-Path $env:JAVA_HOME 'bin'
function Invoke-BuildStep([string]$exe) {
    & $exe @args
    if ($LASTEXITCODE -ne 0) { throw "Build failed: $exe" }
}
New-Item -ItemType Directory -Force "$build\gen","$build\classes","$build\dex" | Out-Null
Invoke-BuildStep "$sdk\aapt2.exe" compile --dir "$src\res" -o "$build\res.zip"
Invoke-BuildStep "$sdk\aapt2.exe" link -o "$build\base.apk" -I $jar --manifest "$src\AndroidManifest.xml" --java "$build\gen" "$build\res.zip"
$files=(Get-ChildItem "$src\src","$build\gen" -Filter *.java -Recurse).FullName
Invoke-BuildStep "$bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$sdk\core-lambda-stubs.jar;$jar" -d "$build\classes" @files
Invoke-BuildStep "$bin\jar.exe" cf "$build\code.jar" -C "$build\classes" .
Invoke-BuildStep "$bin\java.exe" -cp "$sdk\lib\d8.jar" com.android.tools.r8.D8 --min-api 27 --lib $jar --output "$build\dex" "$build\code.jar"
Invoke-BuildStep "$bin\jar.exe" uf "$build\base.apk" -C "$build\dex" classes.dex
Invoke-BuildStep "$sdk\zipalign.exe" -f 4 "$build\base.apk" "$build\aligned.apk"
if (!(Test-Path "$build\key.p12")) {
    $env:NINEBELL_PASS=[guid]::NewGuid().ToString("N")
    Set-Content "$build\localpass.txt" -Value $env:NINEBELL_PASS -Encoding ascii
    Invoke-BuildStep "$bin\keytool.exe" -genkeypair -keystore "$build\key.p12" "-storepass:env" NINEBELL_PASS -keyalg RSA -keysize 3072 -validity 10000 -alias ninebell -dname "CN=NineBell Local"
}
Invoke-BuildStep "$bin\java.exe" -jar "$sdk\lib\apksigner.jar" sign --ks "$build\key.p12" --ks-pass "file:$build\localpass.txt" --out "$build\NineBell.apk" "$build\aligned.apk"
Invoke-BuildStep "$bin\java.exe" -jar "$sdk\lib\apksigner.jar" verify --verbose "$build\NineBell.apk"


