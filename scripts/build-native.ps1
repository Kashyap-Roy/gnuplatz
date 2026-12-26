# Rebuild the hardened gnuplot executables from the pinned upstream tarball.
# Requires: Python 3, Android NDK (ANDROID_NDK_HOME / ANDROID_SDK_ROOT), git.
# Optional: curl.exe (only when third_party\gnuplot-6.0.5.tar.gz is missing).
$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

$Version = "6.0.5"
$Url = "https://sourceforge.net/projects/gnuplot/files/gnuplot/$Version/gnuplot-$Version.tar.gz/download"
$Tarball = "third_party\gnuplot-$Version.tar.gz"
$SourceDir = "third_party\gnuplot-$Version"
$Patch = "native\gnuplot\patches\gnuplatz-sandbox.patch"
$ExpectedSha256 = "73237F37F03306D68BFAE133A9A50D5E9341384E198D5AB37EECA9AB534DEED8"

New-Item -ItemType Directory -Path third_party -Force | Out-Null
if (-not (Test-Path $Tarball)) {
    Write-Host "Downloading gnuplot $Version..."
    if (Get-Command curl.exe -ErrorAction SilentlyContinue) {
        & curl.exe -L --fail --retry 3 -o $Tarball $Url
        if ($LASTEXITCODE -ne 0) { throw "Download failed" }
    } else {
        Invoke-WebRequest -Uri $Url -OutFile $Tarball
    }
}

$ActualSha256 = (Get-FileHash -Path $Tarball -Algorithm SHA256).Hash
if ($ActualSha256 -ne $ExpectedSha256) {
    throw "SHA-256 mismatch for ${Tarball}: expected $ExpectedSha256, got $ActualSha256"
}
Write-Host "Tarball SHA-256 OK: $ActualSha256"

if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
    throw "git is required to apply $Patch. Install Git for Windows or run scripts/build-native.sh in Git Bash."
}

if (Test-Path $SourceDir) { Remove-Item -Recurse -Force $SourceDir }
& tar.exe -xzf $Tarball -C third_party
if ($LASTEXITCODE -ne 0) { throw "tar extraction failed" }

$AbsolutePatch = (Resolve-Path $Patch).Path
# Make the extracted tree its own Git repository. Otherwise, when this project
# is itself a Git checkout, `git apply` run in the nested directory resolves
# paths against the outer repository and silently skips all of them.
& git -C $SourceDir init -q
if ($LASTEXITCODE -ne 0) { throw "git init failed in $SourceDir" }
& git -C $SourceDir apply --check $AbsolutePatch
if ($LASTEXITCODE -ne 0) { throw "Patch does not apply cleanly" }
& git -C $SourceDir apply $AbsolutePatch
if ($LASTEXITCODE -ne 0) { throw "git apply failed" }
Write-Host "Applied $Patch"

$Python = "python"
if (Get-Command python -ErrorAction SilentlyContinue) {
    $Python = "python"
} elseif (Get-Command py -ErrorAction SilentlyContinue) {
    $Python = "py"
} else {
    throw "Python 3 was not found on PATH"
}

$Jobs = if ($env:JOBS) { [int]$env:JOBS } else { [Math]::Max(2, [Environment]::ProcessorCount) }
& $Python native\build-gnuplot.py --source $SourceDir --abi arm64-v8a --abi x86_64 --jobs $Jobs
if ($LASTEXITCODE -ne 0) { throw "gnuplot build failed" }
& $Python native\verify-elf.py
if ($LASTEXITCODE -ne 0) { throw "ELF verification failed" }
