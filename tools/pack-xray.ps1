param([Parameter(Mandatory)] [string]$Work)
$ErrorActionPreference="Stop"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$lock=Get-Content "$PSScriptRoot\xray-lock.json" -Raw -Encoding UTF8 | ConvertFrom-Json
$native="$Work\native"
New-Item -ItemType Directory -Force -Path "$native\assets" | Out-Null
$info=@{}
foreach($slot in @("current","previous")){
    $tag=$lock.$slot.tag
    if($tag -notmatch '^v\d+\.\d+\.\d+$'){throw 'Invalid pinned tag'}
    $cache="$env:LOCALAPPDATA\VarizbanBuild\Xray\$tag"
    New-Item -ItemType Directory -Force -Path $cache|Out-Null
    $info[$slot]=@{tag=$tag}
    foreach($arch in @("arm64-v8a","amd64")){
        $name="Xray-android-$arch.zip"
        $file="$cache\$name"
        $hash=$lock.$slot.$arch
        if($hash -notmatch '^[0-9a-f]{64}$'){throw 'Missing pinned checksum'}
        if(!(Test-Path -LiteralPath $file) -or (Get-FileHash $file).Hash -ne $hash){
            & curl.exe -fsSL --proto '=https' --proto-redir '=https' --retry 3 --retry-all-errors --max-time 180 -o "$file.part" "https://github.com/XTLS/Xray-core/releases/download/$tag/$name"
            if($LASTEXITCODE -or (Get-FileHash "$file.part").Hash -ne $hash){throw 'Core download or checksum failed'}
            Move-Item -LiteralPath "$file.part" -Destination $file -Force
        }
        $abi=if($arch -eq "amd64"){"x86_64"}else{$arch}
        $lib=if($slot -eq "current"){"libxray.so"}else{"libxray_previous.so"}
        $dir="$native\lib\$abi"
        New-Item -ItemType Directory -Force -Path $dir|Out-Null
        $zip=[IO.Compression.ZipFile]::OpenRead($file)
        try{
            [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry("xray"),"$dir\$lib",$true)
            [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry("LICENSE"),"$native\assets\Xray-$slot-LICENSE.txt",$true)
        }finally{$zip.Dispose()}
        $info[$slot][$abi]=(Get-FileHash "$dir\$lib").Hash.ToLowerInvariant()
    }
}
[IO.File]::WriteAllText("$native\assets\xray.json",($info|ConvertTo-Json -Depth 4),[Text.UTF8Encoding]::new($false))
Write-Host "Pinned Xray $($info.current.tag) and rollback $($info.previous.tag) verified for arm64-v8a and x86_64."
