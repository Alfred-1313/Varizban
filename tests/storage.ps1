$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
$dir=Join-Path $env:TEMP ("VarizStorage-"+[guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Force $dir|Out-Null
$json="$env:TEMP\Variz-test-json.jar"
if(!(Test-Path $json)){
   & curl.exe -fsSL --retry 2 -o $json 'https://repo.maven.apache.org/maven2/org/json/json/20250517/json-20250517.jar'
}
if((Get-FileHash $json).Hash -ne "3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796"){throw 'test library checksum mismatch'}
Copy-Item -Recurse 'tests/fakes' "$dir\fakes"
$files=(Get-ChildItem "$dir\fakes" -Recurse -Filter '*.java').FullName
$pkg="app/src/main/java/ir/varizban/app"
& javac --release 11 -encoding UTF-8 -cp $json -d $dir "$pkg/Deposit.java" "$pkg/Rule.java" "$pkg/Store.java" "$pkg/AlertTemplate.java" "$pkg/AlertJob.java" 'tests/StoreChecks.java' 'tests/AlertChecks.java' @files
if($LASTEXITCODE){throw 'compile failed'}
& java -cp "$dir;$json" ir.varizban.app.StoreChecks
if($LASTEXITCODE){throw 'tests failed'}
& java -cp "$dir;$json" ir.varizban.app.AlertChecks
if($LASTEXITCODE){throw 'Telegram alert tests failed'}
