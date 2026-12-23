param([string]$Tools,[string]$Platform,[string]$Jdk=$env:JAVA_HOME,[switch]$TestsOnly)
$ErrorActionPreference="Stop"
Set-Location -LiteralPath $PSScriptRoot
if (!$Jdk) { $Jdk=(Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-*'| Sort-Object Name -Descending|Select-Object -First 1).FullName }
$env:PATH="$Jdk\bin;$env:PATH"
function Invoke-BuildTool([string]$bin,[string[]]$paramsList){
  & $bin @paramsList
  if ($LASTEXITCODE -ne 0) {throw "Could not complete $bin (exit $LASTEXITCODE)"}
}
$src="app/src/main"
$pkg="$src/java/ir/varizban/app"
$work=Join-Path $env:TEMP ("VarizBuild-"+[guid]::NewGuid().ToString("N").Substring(0,8))
New-Item -ItemType Directory -Force -Path "$work\classes","$work\dex","$work\gen","$work\tests",".\artifacts" | Out-Null
Invoke-BuildTool javac @('--release','11','-encoding','UTF-8','-d',"$work\tests","$pkg/Deposit.java","$pkg/AlertTemplate.java","$pkg/Delivery.java","$pkg/ProxyNode.java","$pkg/ProxyTransport.java","tests/Checks.java")
Invoke-BuildTool java @('-cp',"$work\tests",'ir.varizban.app.Checks')
if ($TestsOnly) {return}
if (!$Tools -or !$Platform) {
  $sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{"$env:LOCALAPPDATA\Android\Sdk"}
  $Tools="$sdk\build-tools\35.0.0"
  $Platform="$sdk\platforms\android-35\android.jar"
  if (!(Test-Path "$Tools\aapt2.exe") -or !(Test-Path $Platform)) {
    $sdk="$env:LOCALAPPDATA\VarizbanBuild\SDK"
    New-Item -ItemType Directory -Force $sdk|Out-Null
    function Install-AndroidPart([string]$name,[string]$sha,[string]$testFile) {
      if(Test-Path "$sdk\$testFile"){return}
      Invoke-BuildTool curl.exe @('-fsSL','--retry','3','-o',"$sdk\$name","https://dl.google.com/android/repository/$name")
      if ((Get-FileHash "$sdk\$name" -Algorithm SHA1).Hash -ne $sha){throw "Check failed for $name"}
      Expand-Archive -LiteralPath "$sdk\$name" -DestinationPath $sdk -Force
    }
    Install-AndroidPart 'build-tools_r35_windows.zip' 'af059bb67cf7786f45ee0db85e2d24985df1b4b6' 'android-15\aapt2.exe'
    Install-AndroidPart 'platform-35_r02.zip' '0bb560a90a7a2cbd0dd8348224d518b638fe7949' 'android-35\android.jar'
    $Tools="$sdk\android-15"
    $Platform="$sdk\android-35\android.jar"
  }
}
Copy-Item -Recurse -LiteralPath "$src/res" -Destination "$work\res"
& "$PSScriptRoot\tools\pack-xray.ps1" -Work $work
Copy-Item -LiteralPath "$src/AndroidManifest.xml" -Destination "$work\AndroidManifest.xml"
Invoke-BuildTool "$Tools\aapt2.exe" @('compile','--dir',"$work\res",'-o',"$work\res.zip")
Invoke-BuildTool "$Tools\aapt2.exe" @('link','-o',"$work\unsigned.apk",'-I',$Platform,'--manifest',"$work\AndroidManifest.xml",'--java',"$work\gen","$work\res.zip")
Copy-Item -Recurse -LiteralPath "$src/java" -Destination "$work\java"
$files=(Get-ChildItem "$work/java","$work/gen" -Recurse -Filter '*.java').FullName
Invoke-BuildTool javac (@('--release','11','-Xlint:unchecked','-encoding','UTF-8','-classpath',$Platform,'-d',"$work\classes")+$files)
Invoke-BuildTool 'jar' @('cf',"$work\classes.jar",'-C',"$work\classes",'.')
Invoke-BuildTool 'java' @('-cp',"$Tools\lib\d8.jar",'com.android.tools.r8.D8','--release','--lib',$Platform,'--min-api','26','--output',"$work\dex","$work\classes.jar")
Invoke-BuildTool 'jar' @('uf',"$work\unsigned.apk",'-C',"$work\dex",'classes.dex')
Invoke-BuildTool 'jar' @('uf',"$work\unsigned.apk",'-C',"$work\native",'lib','-C',"$work\native",'assets')
Invoke-BuildTool "$Tools\zipalign.exe" @('-f','-P','16','4',"$work\unsigned.apk","$work\aligned.apk")
$keyDir="$env:LOCALAPPDATA\VarizbanBuild\Signing"
New-Item -ItemType Directory -Force $keyDir | Out-Null
$key="$keyDir\varizban.p12"
$cred="$keyDir\password.dpapi"
if(!(Test-Path $cred)){
  if(Test-Path $key){throw 'Missing password file'}
  $bytes=New-Object 'byte[]' 36
  $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
  $rng.GetBytes($bytes)
  ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -LiteralPath $cred
}
$secret=Get-Content -LiteralPath $cred | ConvertTo-SecureString
$env:VARIZ_SIGN=([System.Net.NetworkCredential]::new('', $secret)).Password
try{
  if(!(Test-Path $key)){
    Invoke-BuildTool 'keytool' @('-genkeypair','-alias','varizban','-storetype','PKCS12','-keystore',$key,'-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Varizban','-storepass:env','VARIZ_SIGN','-keypass:env','VARIZ_SIGN')
  }
  $out='artifacts\Varizban-1.0.0-rc11.apk'
  Invoke-BuildTool java @('-jar',"$Tools\lib\apksigner.jar",'sign','--ks',$key,'--ks-pass','env:VARIZ_SIGN','--ks-key-alias','varizban','--v4-signing-enabled','false','--out',$out,"$work\aligned.apk")
  Invoke-BuildTool java @('-jar',"$Tools\lib\apksigner.jar",'verify','--verbose',$out)
  Invoke-BuildTool "$Tools\zipalign.exe" @('-c','-P','16','4',$out)
  Get-FileHash $out -Algorithm SHA256|Format-List
} finally {
  Remove-Item Env:\VARIZ_SIGN -ErrorAction SilentlyContinue
}
