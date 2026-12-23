$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
$jdk=if($env:JAVA_HOME){$env:JAVA_HOME}else{(Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-*'| Sort-Object Name -Descending|Select-Object -First 1).FullName}
$env:PATH="$jdk\bin;$env:PATH"
$dir=Join-Path $env:TEMP ("VarizTests-"+[guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Force $dir|Out-Null
$pkg='app/src/main/java/ir/varizban/app'
$json="$env:TEMP\Variz-test-json.jar"
if(!(Test-Path $json)){
    & curl.exe -fsSL --retry 2 -o $json 'https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar'
}
if((Get-FileHash $json).Hash -ne "3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796"){throw 'test library checksum mismatch'}
$fakeFiles=Get-ChildItem -Recurse 'tests/routefakes' -Filter '*.java' | ForEach-Object {Resolve-Path -LiteralPath $_.FullName -Relative}
& javac --release 11 -encoding UTF-8 -cp $json -d $dir "$pkg/Deposit.java" "$pkg/Delivery.java" "$pkg/ProxyNode.java" "$pkg/ProxyTransport.java" "$pkg/XEngine.java" "$pkg/XProfile.java" "$pkg/XRelease.java" "$pkg/XRoutes.java" "$pkg/XTransfer.java" 'tests/WebhookChecks.java' 'tests/RouteChecks.java' 'tests/XChecks.java' 'tests/TransferChecks.java' 'tests/RouteStateChecks.java' 'tests/fakes/android/content/SharedPreferences.java' @fakeFiles
if($LASTEXITCODE){throw 'compile failed'}
& java -cp "$dir;$json" ir.varizban.app.TransferChecks
if($LASTEXITCODE){throw 'transfer tests failed'}
try {
    & keytool -genkeypair -alias localhost -keystore "$dir\loopback.p12" -storetype PKCS12 -keyalg RSA -keysize 2048 -validity 1 -storepass test-loopback-only -dname CN=localhost -ext SAN=ip:127.0.0.1
    if($LASTEXITCODE){throw 'keytool failed'}
    $extra=@()
    if($env:VARIZ_XRAY_TEST){$extra+=@($env:VARIZ_XRAY_TEST)}else{Write-Host 'Set VARIZ_XRAY_TEST to a verified xray.exe to include real-core tests.'}
    & java -cp "$dir;$json" ir.varizban.app.WebhookChecks "$dir\loopback.p12" @extra
    if($LASTEXITCODE){throw 'loopback tests failed'}
}finally{
    if(Test-Path "$dir\loopback.p12"){Remove-Item -LiteralPath "$dir\loopback.p12"}
}
