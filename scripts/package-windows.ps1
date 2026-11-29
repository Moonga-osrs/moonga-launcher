param(
    [string]$Version = "0.2.20",
    [Parameter(Mandatory=$true)][string]$JPackageHome,
    [Parameter(Mandatory=$true)][string]$RuntimeHome,
    [string]$WixHome,
    [string]$BuildOutput = 'build',
    [string]$CertificateThumbprint,
    [string]$TimestampServer = 'https://timestamp.digicert.com',
    [switch]$ImageOnly
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$distribution = Join-Path $projectRoot 'launcher\build\install\moonga-launcher'
$packager = Join-Path $JPackageHome 'bin\jpackage.exe'
if (!(Test-Path -LiteralPath $packager)) { throw 'jpackage.exe not found. Use a JDK 21+ packaging installation.' }
if (!(Test-Path -LiteralPath (Join-Path $RuntimeHome 'bin\javaw.exe'))) { throw 'A Windows Java 11 runtime with javaw.exe is required.' }
if (!(Test-Path -LiteralPath (Join-Path $distribution "lib\launcher-$Version.jar"))) { throw 'Build installDist for this release version first.' }
function Sign-WindowsFile([string]$Path) {
    if (!$CertificateThumbprint) { return }
    $certificate = Get-Item -LiteralPath "Cert:\CurrentUser\My\$CertificateThumbprint"
    if (!$certificate.HasPrivateKey -or $certificate.NotAfter -lt (Get-Date) -or $certificate.NotBefore -gt (Get-Date)) { throw 'A valid code-signing certificate with a private key is required.' }
    $signature = Set-AuthenticodeSignature -LiteralPath $Path -Certificate $certificate -HashAlgorithm SHA256 -TimestampServer $TimestampServer
    if ($signature.Status -ne 'Valid') { throw "Windows signing failed: $($signature.Status)" }
}
if ($WixHome) { $env:PATH = "$WixHome;$env:PATH" }
$imageOutput = Join-Path $projectRoot "$BuildOutput\package"
$installerOutput = Join-Path $projectRoot "$BuildOutput\installer"
# Never remove an existing output tree implicitly. Use a clean checkout/build folder for each release.
$image = Join-Path $imageOutput 'Moonga Launcher'
if (Test-Path -LiteralPath $image) { throw "Package image already exists: $image. Choose a clean build directory." }
New-Item -ItemType Directory -Force -Path $imageOutput,$installerOutput | Out-Null
$packageArgs = @('--type','app-image','--name','Moonga Launcher','--app-version',$Version,
    '--input',$distribution,'--main-jar',"lib/launcher-$Version.jar",'--main-class','tv.moonga.launcher.Main',
    '--dest',$imageOutput,'--runtime-image',$RuntimeHome,'--java-options','-ea:tv.moonga...','--java-options','-ea:net.runelite.client.externalplugins.ExternalPluginManager',
    '--vendor','Moonga','--description','Independent open-source RuneLite launcher with the Moonga Plugin Hub',
    '--icon',(Join-Path $projectRoot 'assets\moonga.ico'))
& $packager @packageArgs
if ($LASTEXITCODE -ne 0) { throw 'Application image packaging failed' }
Sign-WindowsFile (Join-Path $image 'Moonga Launcher.exe')
if (!$ImageOnly) {
    & $packager --type exe --name 'Moonga Launcher' --app-version $Version --app-image $image --dest $installerOutput `
        --vendor 'Moonga' --license-file (Join-Path $projectRoot 'LICENSE') --win-per-user-install --win-dir-chooser `
        --win-menu --win-menu-group 'Moonga' --win-shortcut --install-dir 'Moonga Launcher' `
        --win-upgrade-uuid '19d5d943-22cb-46bc-ad25-c10bd4cc3e6a'
    if ($LASTEXITCODE -ne 0) { throw 'Windows installer packaging failed. Ensure WiX tools are on PATH.' }
    Sign-WindowsFile (Join-Path $installerOutput "Moonga Launcher-$Version.exe")
    Write-Output "Installer created in $installerOutput"
}
Write-Output "Portable application image created in $image"
