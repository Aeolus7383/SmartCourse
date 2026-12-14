param([string]$Maven = 'mvn.cmd', [switch]$LocalDemo, [switch]$SkipBuild,
      [string]$Instance = 'demo', [int]$DatabasePort = 13308)
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $project
if ($LocalDemo) { . "$PSScriptRoot\Use-LocalDemo.ps1" -Instance $Instance -Port $DatabasePort }
foreach ($setting in 'SMARTCOURSE_DB_USER','SMARTCOURSE_DB_PASSWORD','SMARTCOURSE_JWT_SECRET') {
    if (![Environment]::GetEnvironmentVariable($setting)) { throw "Missing environment variable $setting" }
}
if (!(Get-Command $Maven -ErrorAction SilentlyContinue)) {
    $bundled = 'E:\IntelliJ IDEA 2026.2.3\plugins\maven-plugin\lib\maven3\bin\mvn.cmd'
    if (Test-Path -LiteralPath $bundled) { $Maven = $bundled } else { throw 'Set -Maven to your mvn.cmd path.' }
}
if (!$SkipBuild) {
    & $Maven "-Dmaven.repo.local=$project\.local\m2" -f backend/pom.xml package
    if ($LASTEXITCODE) { exit $LASTEXITCODE }
}
# Run a copy so later builds can replace target artifacts on Windows.
$runtime = Join-Path $project '.local\run'
New-Item -ItemType Directory -Path $runtime -Force | Out-Null
$jar = Join-Path $runtime ("smartcourse-" + [guid]::NewGuid().ToString('N') + '.jar')
Copy-Item -LiteralPath "$project\backend\target\smartcourse-1.0.0.jar" -Destination $jar
& java -jar $jar
exit $LASTEXITCODE
