param([int]$Port = 13308, [string]$Instance = 'full')
$ErrorActionPreference = 'Stop'
if ($Instance -notmatch '^[a-zA-Z0-9-]+$' -or $Port -lt 1024 -or $Port -gt 65535) {
    throw '演示实例名称或端口无效。'
}
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$work = Join-Path $project ".local\mysql-$Instance"
$settingsFile = Join-Path $work 'settings.xml'
if (!(Test-Path -LiteralPath $settingsFile)) {
    Write-Host '没有找到本机演示数据库配置。'
    exit 0
}
$settings = Import-Clixml -LiteralPath $settingsFile
if ($settings.port -ne $Port) {
    throw '端口与该演示实例不匹配，已停止操作。'
}
$bin = Split-Path (Get-Command mysqld.exe -ErrorAction Stop).Source
$channel = "SmartCourse_${Instance}_$Port"
$rootpw = ([PSCredential]::new('root', $settings.root)).GetNetworkCredential().Password
$previousPassword = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = $rootpw
    $connection = @(
        '--no-defaults', '--protocol=MEMORY', "--shared-memory-base-name=$channel",
        '--user=root', '--default-character-set=utf8mb4', 'smartcourse'
    )
    $actualData = & "$bin\mysql.exe" @connection -N -B --execute='SELECT @@datadir'
    if ($LASTEXITCODE) {
        Write-Host '演示数据库已经停止。'
        exit 0
    }
    $expectedData = (Resolve-Path -LiteralPath (Join-Path $work 'data')).Path
    $reportedData = (Resolve-Path -LiteralPath $actualData.TrimEnd('\','/')).Path
    if ($reportedData -ne $expectedData) {
        throw 'MySQL 数据目录与本机演示实例不一致，已停止操作。'
    }
    & "$bin\mysqladmin.exe" --no-defaults --protocol=MEMORY "--shared-memory-base-name=$channel" --user=root shutdown
    if ($LASTEXITCODE) { throw '停止数据库失败，请查看 MySQL 日志。' }
    Write-Host "SmartCourse 演示数据库已停止，$work 中的数据已保留。"
} finally {
    $env:MYSQL_PWD = $previousPassword
    Remove-Variable rootpw
}
