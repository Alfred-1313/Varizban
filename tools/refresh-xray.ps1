# Maintainer task only. Update the pins for the next signed release. Does not publish.
$ErrorActionPreference='Stop'
$path=Join-Path $PSScriptRoot 'xray-lock.json'
$old=Get-Content -LiteralPath $path -Raw -Encoding UTF8|ConvertFrom-Json
$response=& curl.exe -fsSL --proto '=https' --max-time 35 --retry 2 'https://api.github.com/repos/XTLS/Xray-core/releases/latest'
if($LASTEXITCODE){throw "GitHub API unavailable"}
$current=($response -join [Environment]::NewLine)|ConvertFrom-Json
$tag=$current.tag_name
if($current.prerelease -or $current.draft -or $tag -notmatch '^v\d+\.\d+\.\d+$'){throw 'Expected a stable tag'}
if($tag -eq $old.current.tag){Write-Host "Already pinned to $tag";return}
if([version]($tag.Substring(1)) -le [version]($old.current.tag.Substring(1))){throw 'Unexpected version order'}
$new=[ordered]@{tag=$tag}
foreach($arch in @("arm64-v8a","amd64")){
    $name="Xray-android-$arch.zip"
    $asset=@($current.assets|Where-Object {$_.name -eq $name})
    if($asset.Count -ne 1 -or $asset[0].browser_download_url -ne "https://github.com/XTLS/Xray-core/releases/download/$tag/$name" -or
        $asset[0].digest -notmatch '^sha256:[0-9a-f]{64}$'){throw "Invalid official metadata for $name"}
    $new[$arch]=$asset[0].digest.Substring(7)
}
$next=[ordered]@{current=$new;previous=$old.current}
[IO.File]::WriteAllText($path,($next|ConvertTo-Json -Depth 5),[Text.UTF8Encoding]::new($false))
Write-Host 'Review new pins, bump Android versionCode and versionName, refresh guide + tests, then build and sign with the original key.'
