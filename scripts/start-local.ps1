param([switch]$CheckEnvironment)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $root '.local'
$frontends = [ordered]@{ admin = 3000; merchant = 3001; student = 3002 }
$ports = @(8080) + @($frontends.Values)
$listeners = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
foreach ($port in $ports) {
    if ($listeners.Port -contains $port) {
        throw "Port $port is occupied. Use stop-local.bat for this checkout, or free the port before continuing."
    }
}
if (!$env:JAVA_HOME) { throw 'Set JAVA_HOME to the JDK 8 installation directory, then reopen PowerShell.' }
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
$javac = Join-Path $env:JAVA_HOME 'bin/javac.exe'
$release = Join-Path $env:JAVA_HOME 'release'
if (!(Test-Path -LiteralPath $java) -or !(Test-Path -LiteralPath $javac) -or
    !(Test-Path -LiteralPath $release) -or !(Select-String -LiteralPath $release -Pattern '^JAVA_VERSION="1\.8\.' -Quiet)) {
    throw 'JAVA_HOME must point to the JDK 8 installation directory, with bin/java.exe and bin/javac.exe.'
}
$node = (Get-Command node.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (!$node) { throw 'Install Node.js and reopen PowerShell.' }
if ($CheckEnvironment) { return }

$configPath = Join-Path $runtime 'runtime.json'
if (!(Test-Path -LiteralPath $configPath)) { throw 'Run setup-local.bat first to create .local/runtime.json.' }
$config = Get-Content -LiteralPath $configPath -Raw -Encoding UTF8 | ConvertFrom-Json
if ($config.database -notmatch '^campus_repair_[0-9]{8}$' -or !$config.username -or
    $null -eq $config.password -or [Text.Encoding]::UTF8.GetByteCount([string]$config.jwtSecret) -lt 32) {
    throw 'Invalid .local/runtime.json. Check the database, username, password and 32-byte JWT secret.'
}
if (!(Test-Path -LiteralPath "$root/backend/target/reggie-1.0-SNAPSHOT.jar")) {
    throw 'Build the backend first with setup-local.bat or mvn.cmd -f backend/pom.xml verify.'
}
foreach ($role in $frontends.Keys) {
    if (!(Test-Path -LiteralPath "$root/frontend/$role/node_modules/vite/bin/vite.js")) {
        throw "Install the $role dependencies first with setup-local.bat or npm.cmd --prefix frontend/$role ci."
    }
}

$logs = Join-Path $runtime 'logs'
$uploads = Join-Path $runtime 'uploads'
New-Item -ItemType Directory -Path $logs,$uploads -Force | Out-Null
$backendEnvironment = @{
    DB_URL = "jdbc:mysql://127.0.0.1:3306/$($config.database)?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true"
    DB_USER = $config.username
    DB_PASSWORD = $config.password
    JWT_SECRET = $config.jwtSecret
    SERVER_ADDRESS = '127.0.0.1'
    SERVER_PORT = '8080'
    UPLOAD_PATH = $uploads
}
$processFile = Join-Path $runtime 'processes.json'
$started = @()
try {
    $previous = @{}
    try {
        foreach ($name in $backendEnvironment.Keys) {
            $previous[$name] = [Environment]::GetEnvironmentVariable($name)
            [Environment]::SetEnvironmentVariable($name, $backendEnvironment[$name])
        }
        $started += Start-Process -FilePath $java -ArgumentList '-Dfile.encoding=UTF-8','-jar','target/reggie-1.0-SNAPSHOT.jar' -WorkingDirectory "$root/backend" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs/backend.log" -RedirectStandardError "$logs/backend-error.log"
    } finally {
        foreach ($name in $previous.Keys) {
            [Environment]::SetEnvironmentVariable($name, $previous[$name])
        }
    }
    foreach ($role in $frontends.Keys) {
        $started += Start-Process -FilePath $node -ArgumentList 'node_modules/vite/bin/vite.js','--host','127.0.0.1','--port',"$($frontends[$role])",'--strictPort' -WorkingDirectory "$root/frontend/$role" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$logs/$role.log" -RedirectStandardError "$logs/$role-error.log"
    }

    $ready = $false
    $deadline = (Get-Date).AddSeconds(90)
    while ((Get-Date) -lt $deadline) {
        if ($started | Where-Object HasExited) { throw 'A project process exited during startup.' }
        try {
            $catalog = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/canteen/list' -TimeoutSec 2
            if ($catalog.code -eq 1) {
                foreach ($port in $frontends.Values) {
                    $null = Invoke-WebRequest -Uri "http://127.0.0.1:$port/" -Headers @{Accept='text/html'} -UseBasicParsing -TimeoutSec 2
                    $proxy = Invoke-RestMethod -Uri "http://127.0.0.1:$port/api/canteen/list" -TimeoutSec 2
                    if ($proxy.code -ne 1) { throw "Vite could not reach the backend on port $port." }
                }
                $ready = $true
                break
            }
        } catch {
            # A process may be listening before it is ready to handle requests.
        }
        Start-Sleep -Milliseconds 500
    }
    if (!$ready) { throw 'The backend and all three Web pages did not become ready in time.' }

    @($started | ForEach-Object { @{id=$_.Id;startTicks=$_.StartTime.Ticks;executable=$_.Path} }) |
        ConvertTo-Json | Set-Content -LiteralPath $processFile
} catch {
    foreach ($process in $started) {
        if (!$process.HasExited) { Stop-Process -InputObject $process -ErrorAction SilentlyContinue }
    }
    throw "$($_.Exception.Message) Check .local/logs."
}
Write-Output 'Ready. Admin http://127.0.0.1:3000 | Merchant http://127.0.0.1:3001 | Student http://127.0.0.1:3002'
