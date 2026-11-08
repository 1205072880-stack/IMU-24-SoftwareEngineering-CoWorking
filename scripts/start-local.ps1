$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$config = Get-Content "$root/.local/runtime.json" -Raw -Encoding UTF8 | ConvertFrom-Json
foreach ($port in @(8080,3000,3001,3002)) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) { throw "Port $port is occupied; no process was stopped." }
}
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/$($config.database)?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true"
$env:DB_USER = $config.username
$env:DB_PASSWORD = $config.password
$env:JWT_SECRET = $config.jwtSecret
$env:SERVER_ADDRESS = '127.0.0.1'
$env:UPLOAD_PATH = "$root/.local/uploads"
$java = "$env:JAVA_HOME/bin/java.exe"
if (!(Test-Path -LiteralPath $java)) { throw 'JAVA_HOME must point to the existing JDK 8.' }
if (!(Test-Path -LiteralPath "$root/backend/target/reggie-1.0-SNAPSHOT.jar")) { throw 'Build backend first: mvn -f backend/pom.xml verify' }
New-Item -ItemType Directory -Force "$root/.local/logs" | Out-Null
$started = @()
try {
    $started += Start-Process -FilePath $java -ArgumentList '-Dfile.encoding=UTF-8','-jar','target/reggie-1.0-SNAPSHOT.jar','--debug=false' -WorkingDirectory "$root/backend" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$root/.local/logs/backend.log" -RedirectStandardError "$root/.local/logs/backend-error.log"
    foreach ($entry in @(@{role='admin';port=3000},@{role='merchant';port=3001},@{role='student';port=3002})) {
        $role = $entry.role
        $started += Start-Process -FilePath (Get-Command node.exe).Source -ArgumentList 'node_modules/vite/bin/vite.js','--host','127.0.0.1','--port',"$($entry.port)",'--strictPort' -WorkingDirectory "$root/frontend/$role" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$root/.local/logs/$role.log" -RedirectStandardError "$root/.local/logs/$role-error.log"
    }
} finally {
    @($started | ForEach-Object { @{id=$_.Id;startTicks=$_.StartTime.Ticks;executable=$_.Path} }) | ConvertTo-Json | Set-Content "$root/.local/processes.json"
    Remove-Item Env:\DB_PASSWORD,Env:\JWT_SECRET -ErrorAction SilentlyContinue
}
$ready = $false
$deadline = (Get-Date).AddSeconds(40)
while ((Get-Date) -lt $deadline) {
    try {
        $catalog = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/canteen/list' -TimeoutSec 2
        if ($catalog.code -eq 1) {
            foreach ($port in @(3000,3001,3002)) {
                $null = Invoke-WebRequest -Uri "http://127.0.0.1:$port/" -Headers @{Accept='text/html'} -UseBasicParsing -TimeoutSec 2
            }
            $ready = $true
            break
        }
    } catch { }
    Start-Sleep -Milliseconds 500
}
if (!$ready) { throw 'Services did not become ready. Check .local/logs; recorded processes can be stopped with stop-local.bat.' }
Write-Output 'Ready. Admin http://127.0.0.1:3000; merchant http://127.0.0.1:3001; student http://127.0.0.1:3002'
