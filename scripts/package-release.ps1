param([Parameter(Mandatory=$true)][string]$JPackageHome, [string]$RuntimeHome)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$properties = @{}
Get-Content -LiteralPath (Join-Path $root 'gradle.properties') | ForEach-Object { if ($_ -match '^([^#=]+)=(.*)$') { $properties[$Matches[1]] = $Matches[2] } }
$version = $properties['releaseVersion']
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw 'Invalid release version.' }
if (!$RuntimeHome) {
    $runtime = Get-Content -LiteralPath (Join-Path $root 'config/runtime-windows.json') -Raw | ConvertFrom-Json
    $runtimeOutput = Join-Path $root 'build/runtime'
    New-Item -ItemType Directory -Path $runtimeOutput -Force | Out-Null
    $archive = Join-Path $runtimeOutput 'runtime.zip'
    if (!(Test-Path -LiteralPath $archive)) { Invoke-WebRequest -Uri $runtime.url -OutFile $archive }
    if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant() -ne $runtime.sha256) { throw 'Runtime checksum mismatch.' }
    $expanded = Join-Path $runtimeOutput 'expanded'
    if (!(Test-Path -LiteralPath $expanded)) { Expand-Archive -LiteralPath $archive -DestinationPath $expanded }
    $candidates = @(Get-ChildItem -LiteralPath $expanded -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin/javaw.exe') })
    if ($candidates.Count -ne 1) { throw 'Unexpected Java runtime layout.' }
    $RuntimeHome = $candidates[0].FullName
}
& (Join-Path $PSScriptRoot 'package-windows.ps1') -Version $version -JPackageHome $JPackageHome -RuntimeHome $RuntimeHome -BuildOutput 'build/public' -ImageOnly
if ($LASTEXITCODE -ne 0) { throw 'App-image packaging failed.' }
$stage = Join-Path $root 'build/setup/Moonga-Launcher-Setup'
New-Item -ItemType Directory -Path $stage -Force | Out-Null
Copy-Item -LiteralPath (Join-Path $root 'build/public/package/Moonga Launcher') -Destination (Join-Path $stage 'payload') -Recurse
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'install.ps1') -Destination (Join-Path $stage 'Install.ps1')
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'Install.cmd') -Destination $stage
Copy-Item -LiteralPath (Join-Path $root 'docs/INSTALL.txt') -Destination (Join-Path $stage 'README.txt')
@{version=$version} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $stage 'package.json') -Encoding UTF8
$payload = Join-Path $stage 'payload'
$manifest = @(Get-ChildItem -LiteralPath $payload -File -Recurse | Sort-Object FullName | ForEach-Object {
    [PSCustomObject]@{path=$_.FullName.Substring($payload.Length+1);sha256=(Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()}
})
ConvertTo-Json -InputObject $manifest | Set-Content -LiteralPath (Join-Path $stage 'files.json') -Encoding UTF8
$release = Join-Path $root 'build/release'; New-Item -ItemType Directory -Path $release -Force | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
[IO.Compression.ZipFile]::CreateFromDirectory($stage,(Join-Path $release 'Moonga-Launcher-Windows-x64.zip'),[IO.Compression.CompressionLevel]::Optimal,$true)
Copy-Item -LiteralPath (Join-Path $root "launcher/build/distributions/moonga-launcher-$version.zip") -Destination $release
Write-Host "Windows setup and update payload prepared for $version"
