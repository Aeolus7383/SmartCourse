# Dot-source this script to start a project-owned MySQL instance and set application variables.
param([int]$Port = 13308, [string]$Instance = 'demo')
$ErrorActionPreference = 'Stop'
if ($Instance -notmatch '^[a-zA-Z0-9-]+$' -or $Port -lt 1024 -or $Port -gt 65535) {
    throw 'Invalid instance name or port.'
}
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$work = Join-Path $project ".local\mysql-$Instance"
$bin = Split-Path (Get-Command mysqld.exe -ErrorAction Stop).Source
$base = Split-Path $bin
$datadir = Join-Path $work 'data'
$settingsFile = Join-Path $work 'settings.xml'
$channel = "SmartCourse_${Instance}_$Port"
function New-DemoSecret {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
}
$fresh = !(Test-Path -LiteralPath $work)
if ($fresh) {
    New-Item -ItemType Directory -Path $work | Out-Null
    $settings = @{ port=$Port; root=(New-DemoSecret); app=(New-DemoSecret); jwt=(New-DemoSecret) }
    $settings | Export-Clixml -LiteralPath $settingsFile
    & "$bin\mysqld.exe" --no-defaults --initialize-insecure "--basedir=$base" "--datadir=$datadir" "--log-error=$work\init.log"
    if ($LASTEXITCODE) { throw "MySQL initialization failed. See $work\init.log" }
} else {
    $settings = Import-Clixml -LiteralPath $settingsFile
    if ($settings.port -ne $Port) {
        throw 'Mismatched port. Use the original port for this instance.'
    }
}
$env:SMARTCOURSE_DB_USER = 'smartcourse_app'
$env:SMARTCOURSE_DB_PASSWORD = ([PSCredential]::new('app',$settings.app)).GetNetworkCredential().Password
$env:SMARTCOURSE_JWT_SECRET = ([PSCredential]::new('jwt',$settings.jwt)).GetNetworkCredential().Password
$env:SMARTCOURSE_DB_URL = "jdbc:mysql://127.0.0.1:$Port/smartcourse?connectionTimeZone=%2B08:00&forceConnectionTimeZoneToSession=true"
$rootpw = ([PSCredential]::new('root',$settings.root)).GetNetworkCredential().Password
$listener = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $Port
if (!$listener) {
    $launch = @('--no-defaults', ('--basedir="'+$base+'"'), ('--datadir="'+$datadir+'"'),
        ('--log-error="'+$work+'\server.log"'), '--bind-address=127.0.0.1', "--port=$Port", '--mysqlx=0',
        '--shared-memory', "--shared-memory-base-name=$channel", '--skip-name-resolve')
    $bootstrap = Join-Path $work 'first-start.sql'
    try {
        if ($fresh) {
            @("ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootpw';",
              "CREATE DATABASE smartcourse CHARACTER SET utf8mb4;",
              "CREATE USER 'smartcourse_app'@'127.0.0.1' IDENTIFIED BY '$env:SMARTCOURSE_DB_PASSWORD';",
              "GRANT SELECT,INSERT,UPDATE,DELETE ON smartcourse.* TO 'smartcourse_app'@'127.0.0.1';") |
                Set-Content -LiteralPath $bootstrap -Encoding Ascii
            $launch += ('--init-file="'+$bootstrap+'"')
        }
        $proc = Start-Process -FilePath "$bin\mysqld.exe" -ArgumentList $launch -WindowStyle Hidden -PassThru
        for ($i=0; $i -lt 120; $i++) {
            if ($proc.HasExited) { throw "Database stopped. See $work\server.log" }
            if ((Test-Path -LiteralPath "$work\server.log") -and
                (Get-Content -LiteralPath "$work\server.log" -Tail 1 | Select-String "ready for connections.*port: $Port")) { break }
            Start-Sleep -Milliseconds 500
        }
    } finally { if ($fresh -and (Test-Path -LiteralPath $bootstrap)) { Remove-Item -LiteralPath $bootstrap } }
}
$previousPassword = $env:MYSQL_PWD
$previousOutput = $OutputEncoding
try {
    $env:MYSQL_PWD = $rootpw
    $conn = @('--no-defaults','--protocol=MEMORY',"--shared-memory-base-name=$channel",'--user=root','--default-character-set=utf8mb4','smartcourse')
    $actualData = & "$bin\mysql.exe" @conn -N -B --execute='SELECT @@datadir'
    if ($LASTEXITCODE -or (Resolve-Path -LiteralPath $actualData.TrimEnd('\','/')).Path -ne $datadir) { throw 'Instance identity check failed.' }
    if (!(Test-Path -LiteralPath "$work\seeded")) {
        $count = & "$bin\mysql.exe" @conn -N -B --execute="SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()"
        if ($LASTEXITCODE -or "$count" -ne '0') { throw 'Unmarked non-empty database. Use a new instance; existing data is preserved.' }
        $OutputEncoding = [Text.UTF8Encoding]::new($false)
        foreach ($file in 'schema.sql','data.sql') {
            Get-Content -LiteralPath "$project\database\$file" -Raw -Encoding UTF8 | & "$bin\mysql.exe" @conn
            if ($LASTEXITCODE) { throw "Import failed for $file" }
        }
        New-Item -ItemType File -Path "$work\seeded" | Out-Null
    }
} finally {
    $env:MYSQL_PWD = $previousPassword
    $OutputEncoding = $previousOutput
    Remove-Variable rootpw
}
Write-Host "SmartCourse MySQL ready on 127.0.0.1:$Port ($Instance)."
