$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$config = Get-Content "$root/.local/runtime.json" -Raw -Encoding UTF8 | ConvertFrom-Json
foreach ($port in @(8080,3000,3001)) {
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
    foreach ($entry in @(@{role='admin';port=3000},@{role='merchant';port=3001})) {
        $role = $entry.role
        $started += Start-Process -FilePath (Get-Command node.exe).Source -ArgumentList 'node_modules/vite/bin/vite.js','--host','127.0.0.1','--port',"$($entry.port)",'--strictPort' -WorkingDirectory "$root/frontend/$role" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$root/.local/logs/$role.log" -RedirectStandardError "$root/.local/logs/$role-error.log"
    }
} finally {
    @($started | ForEach-Object { @{id=$_.Id;startTicks=$_.StartTime.Ticks;executable=$_.Path} }) | ConvertTo-Json | Set-Content "$root/.local/processes.json"
    Remove-Item Env:\DB_PASSWORD,Env:\JWT_SECRET -ErrorAction SilentlyContinue
}
Write-Output 'Processes launched. Verify backend.log and HTTP health before use. Admin :3000; merchant :3001; backend :8080.'
