function Test-ExamFlowArtifactsCurrent {
    param([Parameter(Mandatory=$true)][string]$Root,
          [Parameter(Mandatory=$true)][string]$Version)
    $jars = @("dist\ExamFlow-client-$Version.jar", "dist\ExamFlow-server-$Version.jar")
    $oldest = [DateTime]::MaxValue
    foreach ($relative in $jars) {
        $path = Join-Path $Root $relative
        if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { return $false }
        $time = (Get-Item -LiteralPath $path).LastWriteTimeUtc
        if ($time -lt $oldest) { $oldest = $time }
    }
    $inputs = @((Join-Path $Root 'pom.xml'), (Join-Path $Root 'scripts\build.ps1'))
    foreach ($module in @('common','client','server')) {
        $inputs += Join-Path $Root "$module\pom.xml"
        foreach ($folder in @('src\main\java','src\main\resources')) {
            $path = Join-Path $Root "$module\$folder"
            if (Test-Path -LiteralPath $path) {
                foreach ($file in Get-ChildItem -LiteralPath $path -Recurse -File) {
                    if ($file.LastWriteTimeUtc -gt $oldest) { return $false }
                }
            }
        }
    }
    foreach ($path in $inputs) {
        if ((Get-Item -LiteralPath $path).LastWriteTimeUtc -gt $oldest) { return $false }
    }
    return $true
}
