param([string]$Maven = 'mvn.cmd')
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $project
. "$PSScriptRoot\Use-LocalDemo.ps1" -Instance integration -Port 13309
if (!(Get-Command $Maven -ErrorAction SilentlyContinue)) {
    $Maven = 'E:\IntelliJ IDEA 2026.2.3\plugins\maven-plugin\lib\maven3\bin\mvn.cmd'
}
$env:SMARTCOURSE_DEMO_TEST='true'
try { & $Maven "-Dmaven.repo.local=$project\.local\m2" -f backend/pom.xml verify }
finally { Remove-Item Env:SMARTCOURSE_DEMO_TEST -ErrorAction SilentlyContinue }
exit $LASTEXITCODE
