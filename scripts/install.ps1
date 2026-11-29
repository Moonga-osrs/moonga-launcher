param(
    [string]$InstallRoot = (Join-Path $env:LOCALAPPDATA 'Programs\Moonga Launcher'),
    [string]$DesktopDirectory = [Environment]::GetFolderPath('Desktop'),
    [string]$ProgramsDirectory = [Environment]::GetFolderPath('Programs')
)
$ErrorActionPreference = 'Stop'
try {
    if (-not [Environment]::Is64BitOperatingSystem -or $env:PROCESSOR_ARCHITECTURE -eq 'ARM64') { throw 'Use an Intel/AMD Windows 10 or 11 PC (64-bit).' }
    $package = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'package.json') -Raw | ConvertFrom-Json
    if ($package.version -notmatch '^\d+\.\d+\.\d+$') { throw 'Invalid package version.' }
    $InstallRoot = [IO.Path]::GetFullPath($InstallRoot).TrimEnd('\')
    $destination = Join-Path $InstallRoot $package.version
    $payload = Join-Path $PSScriptRoot 'payload'
    $manifest = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'files.json') -Raw | ConvertFrom-Json
    $shell = New-Object -ComObject WScript.Shell
    $directories = @($DesktopDirectory, $ProgramsDirectory) | Select-Object -Unique
    foreach ($directory in $directories) {
        $shortcutPath = Join-Path $directory 'Moonga Launcher.lnk'
        if (Test-Path -LiteralPath $shortcutPath) {
            $target = $shell.CreateShortcut($shortcutPath).TargetPath
            if (!$target.StartsWith($InstallRoot + '\', [StringComparison]::OrdinalIgnoreCase) -or [IO.Path]::GetFileName($target) -ne 'Moonga Launcher.exe') {
                throw "A shortcut points to another installation. Rename it before continuing: $shortcutPath"
            }
        }
    }
    Write-Host 'Checking installation files...'
    foreach ($file in $manifest) {
        $path = [IO.Path]::GetFullPath((Join-Path $payload $file.path))
        if (!$path.StartsWith($payload + '\', [StringComparison]::OrdinalIgnoreCase)) { throw 'Invalid package path.' }
        if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $file.sha256) { throw "Damaged package: $($file.path)" }
    }
    $existing = Test-Path -LiteralPath $destination
    if ($existing) {
        foreach ($file in $manifest) {
            $path = Join-Path $destination $file.path
            if (!(Test-Path -LiteralPath $path) -or (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $file.sha256) {
                throw "This version folder already exists with different files. Rename it before retrying: $destination"
            }
        }
    } else {
        New-Item -ItemType Directory -Path $destination -Force | Out-Null
        foreach ($file in $manifest) {
            $path = Join-Path $destination $file.path
            New-Item -ItemType Directory -Path (Split-Path -Parent $path) -Force | Out-Null
            Copy-Item -LiteralPath (Join-Path $payload $file.path) -Destination $path
            if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $file.sha256) { throw "Copy verification failed: $($file.path)" }
        }
    }
    foreach ($directory in $directories) {
        New-Item -ItemType Directory -Path $directory -Force | Out-Null
        $path = Join-Path $directory 'Moonga Launcher.lnk'
        if (Test-Path -LiteralPath $path) {
            $backup = Join-Path $destination 'previous-shortcuts'
            New-Item -ItemType Directory -Path $backup -Force | Out-Null
            Copy-Item -LiteralPath $path -Destination (Join-Path $backup (([Guid]::NewGuid().ToString()) + '.lnk'))
        }
        $shortcut = $shell.CreateShortcut($path)
        $shortcut.TargetPath = Join-Path $destination 'Moonga Launcher.exe'
        $shortcut.WorkingDirectory = $destination
        $shortcut.IconLocation = $shortcut.TargetPath + ',0'
        $shortcut.Save()
    }
    Write-Host ('Moonga ' + $package.version + ' installed. Open its desktop shortcut.')
    Write-Host 'Sign in in Jagex Launcher, then use Link Jagex Launcher in Moonga.'
} catch { Write-Host ('ERROR: ' + $_.Exception.Message) -ForegroundColor Red; exit 1 }
