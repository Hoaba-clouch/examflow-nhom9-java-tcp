$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$lib = Join-Path $root 'lib'
$native = Join-Path $lib 'native'
New-Item -ItemType Directory -Force -Path $lib,$native | Out-Null
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$release = Invoke-RestMethod -Uri 'https://api.github.com/repos/microsoft/mssql-jdbc/releases/tags/v13.2.0' -Headers @{ 'User-Agent'='ExamFlow-Setup' } -TimeoutSec 30
foreach ($assetName in @('mssql-jdbc-13.2.0.jre11.jar','mssql-jdbc_auth.zip')) {
    $asset = $release.assets | Where-Object { $_.name -eq $assetName } | Select-Object -First 1
    if (-not $asset) { throw "Official Microsoft release asset missing: $assetName" }
    $target = Join-Path $lib $assetName
    Invoke-WebRequest -UseBasicParsing -Uri $asset.browser_download_url -OutFile $target -TimeoutSec 120
    if ($asset.digest -and $asset.digest.StartsWith('sha256:')) {
        $actual = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($actual -ne $asset.digest.Substring(7)) { throw "Checksum mismatch: $assetName" }
    }
    Write-Output "Downloaded Microsoft release: $assetName"
}
$archive = Join-Path $lib 'mssql-jdbc_auth.zip'
$expanded = Join-Path $lib 'auth-extracted'
Expand-Archive -LiteralPath $archive -DestinationPath $expanded -Force
$dll = Get-ChildItem -LiteralPath $expanded -Recurse -Filter 'mssql-jdbc_auth-13.2.0.x64.dll' | Select-Object -First 1
if (-not $dll) { throw 'x64 Windows authentication library missing.' }
Copy-Item -LiteralPath $dll.FullName -Destination $native -Force
$license = Get-ChildItem -LiteralPath $expanded -Recurse -Filter 'license.txt' | Select-Object -First 1
if ($license) { Copy-Item -LiteralPath $license.FullName -Destination (Join-Path $lib 'Microsoft-JDBC-LICENSE.txt') -Force }
Remove-Item -LiteralPath $expanded,$archive -Recurse -Force -ErrorAction SilentlyContinue
Write-Output 'JDBC READY: SQL authentication and Windows native authentication (x64).'
