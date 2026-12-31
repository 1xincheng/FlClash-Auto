param(
 [string]$Jdk=$env:JAVA_HOME,
 [string]$Tools=(Join-Path $PSScriptRoot 'toolchain\build-tools\android-16'),
 [string]$Platform=(Join-Path $PSScriptRoot 'toolchain\platform\android-36\android.jar')
)
$ErrorActionPreference='Stop'
Set-StrictMode -Version Latest
if(-not $Jdk) { throw 'Set JAVA_HOME, or supply -Jdk for Java 21.' }
$root=$PSScriptRoot
$java=Join-Path $Jdk 'bin\java.exe'
$javac=Join-Path $Jdk 'bin\javac.exe'
$keytool=Join-Path $Jdk 'bin\keytool.exe'
$aapt=Join-Path $Tools 'aapt2.exe'
$zipalign=Join-Path $Tools 'zipalign.exe'
$signer=Join-Path $Tools 'lib\apksigner.jar'
$d8=Join-Path $Tools 'lib\d8.jar'
foreach ($p in @($aapt,$zipalign,$signer,$d8,$Platform,$java,$javac,$keytool)) {
 if(-not (Test-Path -LiteralPath $p -PathType Leaf)){throw "Missing component: $p"}
}
function Confirm-BuildProcess([string]$step) {
 if ($LASTEXITCODE -ne 0) {throw "Build stopped during $step (code $LASTEXITCODE)"}
}
$out=Join-Path $root ('out\build-'+[Guid]::NewGuid().ToString('N').Substring(0,10))
$release=Join-Path $root 'dist'
$keys=Join-Path $root '.private'
foreach($dir in @($out,$release,$keys,"$out\jvm","$out\classes","$out\dex","$out\gen")){[void][IO.Directory]::CreateDirectory($dir)}
Push-Location -LiteralPath $root
try {
# On Windows, aapt2 and zipalign may misread non-ASCII parent directories.
$nativeOut=Resolve-Path -LiteralPath $out -Relative
$nativePlatform=Resolve-Path -LiteralPath $Platform -Relative
$jc=@('-J-Duser.language=en','-J-Duser.country=US','--release','8','-Xlint:-options','-encoding','UTF-8')
& $javac @jc -d "$out\jvm" "$root\app\src\Rules.java" "$root\app\src\Foreground.java" "$root\app\src\Macro.java" "$root\app\src\MacroBackup.java" "$root\tests\RuleTest.java" "$root\tests\MacroTest.java"
Confirm-BuildProcess 'test compilation'
& $java -ea -cp "$out\jvm" local.suixing.flhelper.RuleTest
Confirm-BuildProcess 'unit tests'
& $java -ea -cp "$out\jvm" local.suixing.flhelper.MacroTest
Confirm-BuildProcess 'automation tests'
& $aapt compile --dir 'app\res' -o "$nativeOut\resources.zip"
Confirm-BuildProcess 'resource compilation'
& $aapt link -o "$nativeOut\unsigned.apk" -I $nativePlatform --manifest 'app\AndroidManifest.xml' --java "$nativeOut\gen" "$nativeOut\resources.zip"
Confirm-BuildProcess 'resource link'
$sources=@(Get-ChildItem -LiteralPath "$root\app\src","$out\gen" -Filter '*.java' -Recurse -File | Select-Object -ExpandProperty FullName)
& $javac @jc -g:none -cp $Platform -d "$out\classes" $sources
Confirm-BuildProcess 'application compilation'
$classes=@(Get-ChildItem -LiteralPath "$out\classes" -Filter '*.class' -Recurse -File | Select-Object -ExpandProperty FullName)
& $java -cp $d8 com.android.tools.r8.D8 --release --min-api 30 --lib $Platform --output "$out\dex" $classes
Confirm-BuildProcess 'DEX'
$zip=[IO.Compression.ZipFile]::Open("$out\unsigned.apk",[IO.Compression.ZipArchiveMode]::Update)
try {
 [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,"$out\dex\classes.dex",'classes.dex',[IO.Compression.CompressionLevel]::NoCompression)
} finally {$zip.Dispose()}
& $zipalign -f -p 4 "$nativeOut\unsigned.apk" "$nativeOut\aligned.apk"
Confirm-BuildProcess 'alignment'
$ks="$keys\suixing.p12"
$locked="$keys\local-protected.txt"
if((Test-Path -LiteralPath $ks) -and !(Test-Path -LiteralPath $locked)){throw 'Signing credential unavailable'}
if(!(Test-Path -LiteralPath $locked)) {
 $buf=[byte[]]::new(32)
 [Security.Cryptography.RandomNumberGenerator]::Fill($buf)
 $secret=ConvertTo-SecureString -String ([Convert]::ToBase64String($buf)) -AsPlainText -Force
 $sealed=ConvertFrom-SecureString -SecureString $secret
 [IO.File]::WriteAllText($locked,$sealed)
}
$credential=ConvertTo-SecureString -String ([IO.File]::ReadAllText($locked))
try {
 $env:SUIXING_STORE=([System.Net.NetworkCredential]::new('',$credential)).Password
 if(!(Test-Path -LiteralPath $ks)) {
  & $keytool -genkeypair -keystore $ks -storetype PKCS12 -storepass:env SUIXING_STORE -keypass:env SUIXING_STORE -alias suixing -dname 'CN=SuiXing Local Android Build' -keyalg RSA -keysize 3072 -validity 10000 -noprompt
  Confirm-BuildProcess 'local signing identity'
 }
 & $java -jar $signer sign --ks $ks --ks-key-alias suixing --ks-pass env:SUIXING_STORE --key-pass env:SUIXING_STORE --v4-signing-enabled false --out "$out\checked.apk" "$out\aligned.apk"
 Confirm-BuildProcess 'signing'
} finally {
 [Environment]::SetEnvironmentVariable('SUIXING_STORE',$null,'Process')
 $credential.Dispose()
}
& $java -jar $signer verify --verbose --print-certs "$out\checked.apk"
Confirm-BuildProcess 'signature verification'
& $zipalign -c -p 4 "$nativeOut\checked.apk"
Confirm-BuildProcess 'check alignment'
$perm=& $aapt dump permissions "$nativeOut\checked.apk"
Confirm-BuildProcess 'manifest check'
$perm
if (($perm -join ' ') -match 'permission\.(PACKAGE_USAGE_STATS|SYSTEM_ALERT_WINDOW|FOREGROUND_SERVICE|INTERNET|BIND_ACCESSIBILITY_SERVICE|QUERY_ALL_PACKAGES|READ_EXTERNAL_STORAGE|READ_SMS|READ_CONTACTS|RECORD_AUDIO)'){throw 'Unexpected permission'}
$old=Join-Path $release 'SuiXing-FlClash-1.1.2.apk'
if(Test-Path -LiteralPath $old -PathType Leaf) {
 $prev=@(& $java -jar $signer verify --print-certs $old | Select-String 'certificate SHA-256 digest:' | ForEach-Object { $_.Line })
 Confirm-BuildProcess 'previous signer'
 $next=@(& $java -jar $signer verify --print-certs "$out\checked.apk" | Select-String 'certificate SHA-256 digest:' | ForEach-Object { $_.Line })
 Confirm-BuildProcess 'current signer'
 if($prev.Count -ne 1 -or $next.Count -ne 1 -or $prev[0] -ne $next[0]){throw 'Update signer mismatch'}
 Write-Output 'PASS: upgrade signer matches 1.1.2'
}
$apk=Join-Path $release 'SuiXing-Automation-2.0.0.apk'
[IO.File]::Copy("$out\checked.apk",$apk,$true)
Get-FileHash -Algorithm SHA256 -LiteralPath $apk | Format-List
} finally {
 Pop-Location
}
