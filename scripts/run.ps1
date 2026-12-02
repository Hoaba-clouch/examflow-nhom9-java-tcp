param([ValidateSet('Client','Server','Demo')][string]$Mode='Client',[int]$Port=5000)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$version=([xml](Get-Content -LiteralPath (Join-Path $root 'pom.xml') -Raw)).project.version
. (Join-Path $PSScriptRoot 'artifacts.ps1')
if (-not (Test-ExamFlowArtifactsCurrent -Root $root -Version $version)) { & (Join-Path $PSScriptRoot 'build.ps1') }
$java=(Get-Command java).Source
$javaw=Join-Path (Split-Path $java -Parent) 'javaw.exe'
if (-not (Test-Path -LiteralPath $javaw)) { $javaw=$java }
$classes=(Join-Path $root "dist\ExamFlow-server-$version.jar")+';'+(Join-Path $root 'lib\*')
$native=Join-Path $root 'lib\native'
if ($Mode -eq 'Demo' -or $Mode -eq 'Server') {
    $demoFlag=if ($Mode -eq 'Demo') { ' --demo' } else { '' }
    Start-Process -FilePath $javaw -WorkingDirectory $root -WindowStyle Normal -ArgumentList "-Dfile.encoding=UTF-8 `"-Djava.library.path=$native`" -cp `"$classes`" vn.nhom9.quiz.server.ServerMain --port $Port$demoFlag"
}
if ($Mode -eq 'Client' -or $Mode -eq 'Demo') {
    $client=Join-Path $root "dist\ExamFlow-client-$version.jar"
    Start-Process -FilePath $javaw -WorkingDirectory $root -WindowStyle Normal -ArgumentList "-Dfile.encoding=UTF-8 -jar `"$client`" --port $Port"
}
