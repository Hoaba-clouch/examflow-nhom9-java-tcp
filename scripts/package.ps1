$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$version=([xml](Get-Content -LiteralPath (Join-Path $root 'pom.xml') -Raw)).project.version
. (Join-Path $PSScriptRoot 'artifacts.ps1')
if (-not (Test-ExamFlowArtifactsCurrent -Root $root -Version $version)) { & (Join-Path $PSScriptRoot 'build.ps1') }
$release=Join-Path $root 'release'
New-Item -ItemType Directory -Force -Path $release | Out-Null
$zipPath=Join-Path $release 'ExamFlow-Nhom9.zip'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$files=@()
foreach($folder in @('common','client','server','database','docs','scripts','tests','dist','lib')) {
    $path=Join-Path $root $folder
    if(Test-Path -LiteralPath $path) {
        $files+=@(Get-ChildItem -LiteralPath $path -File -Recurse | Where-Object { $_.FullName -notmatch '\\(\.build|target|auth-extracted)\\' -and $_.Name -ne 'mssql-jdbc_auth.zip' -and ($folder -ne 'dist' -or $_.Name -in @("ExamFlow-client-$version.jar","ExamFlow-server-$version.jar")) })
    }
}
foreach($name in @('pom.xml','README.md','NOTICE.md','AGENTS.md','KE_HOACH_DO_AN.md','CHAY_CLIENT.cmd','CHAY_SERVER.cmd','CHAY_DEMO.cmd','.gitignore')) { $files+=Get-Item -LiteralPath (Join-Path $root $name) }
$stream=[IO.File]::Open($zipPath,[IO.FileMode]::Create)
$zip=New-Object IO.Compression.ZipArchive($stream,[IO.Compression.ZipArchiveMode]::Create,$false)
try {
    foreach($file in $files) {
        $relative='ExamFlow/'+$file.FullName.Substring($root.Length+1).Replace('\','/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$file.FullName,$relative,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally { $zip.Dispose();$stream.Dispose() }
Write-Output "PACKAGE READY: $zipPath ($($files.Count) files)"
