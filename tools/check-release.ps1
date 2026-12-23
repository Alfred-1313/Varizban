param([string]$Apk)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
[xml]$manifest=Get-Content 'app/src/main/AndroidManifest.xml' -Raw -Encoding UTF8
$version=$manifest.manifest.versionName
if(!$Apk){$Apk="artifacts\Varizban-$version.apk"}
$guide=Get-Content 'guide/guide.html' -Raw -Encoding UTF8
$lock=Get-Content 'tools/xray-lock.json' -Raw -Encoding UTF8|ConvertFrom-Json
if(!$guide.Contains($lock.current.tag) -or !$guide.Contains($lock.previous.tag)){throw 'Refresh both core versions in PDF source first.'}
if(!$guide.Contains($version)){throw 'Update guide for this version first.'}
if(!(Test-Path $Apk)){throw 'Build the signed APK first.'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::OpenRead((Resolve-Path $Apk).Path)
try{
    foreach($abi in 'arm64-v8a','x86_64'){
        foreach($lib in 'libxray.so','libxray_previous.so'){
            if(!$zip.GetEntry("lib/$abi/$lib")){throw 'Missing core in APK'}
        }
    }
}finally{$zip.Dispose()}
& node guide/print.cjs
if($LASTEXITCODE){throw 'PDF generation failed'}
if(Get-Command uv -ErrorAction SilentlyContinue){
    & uv run --no-project --with 'pymupdf==1.26.5' python guide/check.py
}else{& python guide/check.py}
if($LASTEXITCODE){throw 'PDF validation failed'}
New-Item -ItemType Directory -Force -Path 'docs'|Out-Null
Copy-Item -LiteralPath 'artifacts/Varizban-Guide-FA.pdf' -Destination 'docs/Varizban-Guide-FA.pdf' -Force
Write-Host 'APK architecture and documentation checks passed.'
