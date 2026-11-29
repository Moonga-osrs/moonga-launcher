$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$stage = Join-Path $root 'build/setup/Moonga-Launcher-Setup'
$package = Get-Content -LiteralPath (Join-Path $stage 'package.json') -Raw | ConvertFrom-Json
$test = Join-Path ([IO.Path]::GetTempPath()) ('moonga-install-test-' + [Guid]::NewGuid().ToString())
$installRoot = Join-Path $test 'Programs/Moonga Launcher'
$desktop = Join-Path $test 'Desktop'
$menu = Join-Path $test 'Start Menu'
foreach ($attempt in 1..2) {
    & "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File (Join-Path $stage 'Install.ps1') -InstallRoot $installRoot -DesktopDirectory $desktop -ProgramsDirectory $menu
    if ($LASTEXITCODE -ne 0) { throw 'Isolated Windows PowerShell 5.1 installation failed.' }
}
$installation = Join-Path $installRoot $package.version
$shell = New-Object -ComObject WScript.Shell
foreach ($directory in @($desktop,$menu)) {
    $shortcut = $shell.CreateShortcut((Join-Path $directory 'Moonga Launcher.lnk'))
    if ($shortcut.TargetPath -ne (Join-Path $installation 'Moonga Launcher.exe') -or $shortcut.WorkingDirectory -ne $installation) { throw 'Shortcut target/working directory is incorrect.' }
}
$java = Join-Path $installation 'runtime/bin/java.exe'
foreach ($check in @('--verify-install','--verify-runtime')) {
    & $java '-Djava.awt.headless=true' '-ea:tv.moonga...' '-ea:net.runelite.client.externalplugins.ExternalPluginManager' "-Duser.home=$test/home" "-Dmoonga.dataDir=$test/data" -cp "$installation/app/lib/*" tv.moonga.launcher.Main $check *> (Join-Path $test ($check.Substring(2) + '.log'))
    if ($LASTEXITCODE -ne 0) { throw "Installed payload failed $check" }
}
Write-Host 'Isolated install, repeat install, shortcut and native runtime checks passed.'
