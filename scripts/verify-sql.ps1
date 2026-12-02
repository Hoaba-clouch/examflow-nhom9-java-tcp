$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$classes=Join-Path $root '.build\classes'
$tests=Join-Path $root '.build\tests'
if (-not (Test-Path -LiteralPath (Join-Path $tests 'vn\nhom9\quiz\tests\SqlIntegrationTest.class'))) { & (Join-Path $PSScriptRoot 'build.ps1') -Test }
$driver=Join-Path $root 'lib\mssql-jdbc-13.2.0.jre11.jar'
if (-not (Test-Path -LiteralPath $driver)) { throw 'Run scripts/setup-jdbc.ps1 first.' }
$native=Join-Path $root 'lib\native'
Write-Output 'This creates three QA_SQL_* test students and attempts in QuizTcpNhom9 using Windows authentication. Existing records are retained.'
& java '-Dfile.encoding=UTF-8' "-Djava.library.path=$native" -cp "$classes;$tests;$driver" vn.nhom9.quiz.tests.SqlIntegrationTest
if ($LASTEXITCODE -ne 0) { throw 'Real SQL Server integration checks failed.' }
