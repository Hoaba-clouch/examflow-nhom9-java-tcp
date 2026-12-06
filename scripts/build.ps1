param([switch]$Test)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$classes = Join-Path $root '.build\classes'
$dist = Join-Path $root 'dist'
$version = ([xml](Get-Content -LiteralPath (Join-Path $root 'pom.xml') -Raw)).project.version
New-Item -ItemType Directory -Force -Path $classes,$dist | Out-Null
if (-not (Get-Command javac -ErrorAction SilentlyContinue)) { throw 'Install JDK 17 or later and add its bin directory to PATH.' }
$sources = @('common','server','client') | ForEach-Object { Get-ChildItem -LiteralPath (Join-Path $root "$_\src\main\java") -Filter '*.java' -Recurse }
$sourceList = Join-Path $root '.build\sources.txt'
[IO.File]::WriteAllLines($sourceList, @($sources | ForEach-Object { '"' + $_.FullName.Replace('\','/') + '"' }), (New-Object Text.UTF8Encoding($false)))
& javac --release 17 -encoding UTF-8 -d $classes "@$sourceList"
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
$resources = Join-Path $root 'common\src\main\resources'
if (Test-Path -LiteralPath $resources) { Copy-Item -Path (Join-Path $resources '*') -Destination $classes -Recurse -Force }
& jar --create --file (Join-Path $dist "ExamFlow-client-$version.jar") --main-class vn.nhom9.quiz.client.ClientMain -C $classes vn/nhom9/quiz/common -C $classes vn/nhom9/quiz/ui -C $classes vn/nhom9/quiz/client
if ($LASTEXITCODE -ne 0) { throw 'Client packaging failed.' }
& jar --create --file (Join-Path $dist "ExamFlow-server-$version.jar") --main-class vn.nhom9.quiz.server.ServerMain -C $classes vn/nhom9/quiz/common -C $classes vn/nhom9/quiz/ui -C $classes vn/nhom9/quiz/server
if ($LASTEXITCODE -ne 0) { throw 'Server packaging failed.' }
Write-Output "BUILD PASS: dist/ExamFlow-client-$version.jar and dist/ExamFlow-server-$version.jar"
if ($Test) {
    $testClasses = Join-Path $root '.build\tests'
    New-Item -ItemType Directory -Force -Path $testClasses | Out-Null
    $testList = Join-Path $root '.build\test-sources.txt'
    $testSources = @(Get-ChildItem -LiteralPath (Join-Path $root 'tests\src\main\java') -Recurse -Filter '*.java') + @(Get-ChildItem -LiteralPath (Join-Path $root 'client\src\test\java') -Recurse -Filter '*.java')
    [IO.File]::WriteAllLines($testList, @($testSources | ForEach-Object { '"' + $_.FullName.Replace('\','/') + '"' }), (New-Object Text.UTF8Encoding($false)))
    & javac --release 17 -encoding UTF-8 -cp $classes -d $testClasses "@$testList"
    if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.IntegrationTest
    if ($LASTEXITCODE -ne 0) { throw 'Integration tests failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.server.BankCatalogChecks
    if ($LASTEXITCODE -ne 0) { throw 'Question bank and topic checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.UpgradeNetworkChecks
    if ($LASTEXITCODE -ne 0) { throw 'Broadcast and attempt recovery checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.TransportAdmissionChecks
    if ($LASTEXITCODE -ne 0) { throw 'Transport admission and bounded queue checks failed.' }
    & java '-Dfile.encoding=UTF-8' '-Djava.awt.headless=true' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.UpgradeUiChecks
    if ($LASTEXITCODE -ne 0) { throw 'Result filtering and CSV checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.client.ClientConnectionChecks
    if ($LASTEXITCODE -ne 0) { throw 'Client connection lifecycle checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.client.ClientFlowChecks
    if ($LASTEXITCODE -ne 0) { throw 'Swing client flow checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.client.ClientUpgradeChecks
    if ($LASTEXITCODE -ne 0) { throw 'Client notice, topic and recovery checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.MotionChecks
    if ($LASTEXITCODE -ne 0) { throw 'Motion checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.QuestionTransitionChecks
    if ($LASTEXITCODE -ne 0) { throw 'Question-only transition checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.NavRailChecks
    if ($LASTEXITCODE -ne 0) { throw 'Navigation animation checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.ThemeRevealChecks
    if ($LASTEXITCODE -ne 0) { throw 'Theme reveal checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.RenderQualityChecks
    if ($LASTEXITCODE -ne 0) { throw 'Animated text quality checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.ButtonContrastChecks
    if ($LASTEXITCODE -ne 0) { throw 'Disabled button contrast checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.ServerMotionPaintChecks
    if ($LASTEXITCODE -ne 0) { throw 'Native buffered server painting checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.ServerControlStyleChecks
    if ($LASTEXITCODE -ne 0) { throw 'Server table and source selector checks failed.' }
    & java '-Dfile.encoding=UTF-8' -cp "$classes;$testClasses" vn.nhom9.quiz.tests.ModalChecks
    if ($LASTEXITCODE -ne 0) { throw 'Animated native modal checks failed.' }
}
