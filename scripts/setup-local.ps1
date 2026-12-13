param(
    [ValidatePattern('^campus_repair_[0-9]{8}$')]
    [string]$Database,
    [string]$DatabaseUser = 'root',
    [string]$MysqlExecutable,
    [securestring]$DatabasePassword
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $root '.local'
$configPath = Join-Path $runtime 'runtime.json'
$dbScript = Join-Path $PSScriptRoot 'prepare-local-db.py'

function Invoke-Step {
    param([string]$Label, [string]$File, [string[]]$Arguments)
    Write-Output "`n$Label"
    & $File @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Label failed (exit $LASTEXITCODE). Correct the error above and run setup-local.bat again."
    }
}

$node = (Get-Command node.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
$npm = (Get-Command npm.cmd -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
$maven = (Get-Command mvn.cmd -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
$python = (Get-Command python.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (!$node -or !$npm) { throw 'Install Node.js 22.12+ or 24 with npm and reopen PowerShell.' }
if (!$maven) { throw 'Add the Maven bin directory to PATH and reopen PowerShell.' }
if (!$python) { throw 'Install Python 3.8+ and add python.exe to PATH.' }

$nodeVersion = [version]((& $node --version).TrimStart('v'))
if (!(($nodeVersion.Major -eq 20 -and $nodeVersion -ge [version]'20.19.0') -or $nodeVersion -ge [version]'22.12.0')) {
    throw 'The student frontend needs Node.js 20.19+ (20.x) or 22.12+.'
}
$pythonVersion = & $python --version
if ($LASTEXITCODE -ne 0 -or $pythonVersion -notmatch '^Python (\d+\.\d+)' -or [version]$Matches[1] -lt [version]'3.8') {
    throw 'Install Python 3.8+ and ensure python.exe is the installed interpreter.'
}
& (Join-Path $PSScriptRoot 'start-local.ps1') -CheckEnvironment

New-Item -ItemType Directory -Path $runtime -Force | Out-Null
try {
    $setupLock = [IO.File]::Open((Join-Path $runtime 'setup.lock'), 'OpenOrCreate', 'Write', 'None')
} catch [IO.IOException] {
    throw 'Setup is already running in this checkout, or .local/setup.lock is in use.'
}

Push-Location -LiteralPath $root
try {
    if (Test-Path -LiteralPath $configPath) {
        if ($PSBoundParameters.Count -gt 0) {
            throw 'This checkout already has .local/runtime.json. Rerun setup without initialization options, or correct the local config.'
        }
        Write-Output 'Using existing .local/runtime.json.'
    } else {
        if (!$Database) { $Database = 'campus_repair_' + (Get-Random -Minimum 10000000 -Maximum 100000000) }
        if (!$DatabasePassword) { $DatabasePassword = Read-Host "MySQL password for $DatabaseUser" -AsSecureString }
        if ($null -eq $DatabasePassword) { $DatabasePassword = New-Object System.Security.SecureString }

        $config = @{
            database = $Database
            username = $DatabaseUser
            password = [System.Net.NetworkCredential]::new('', $DatabasePassword).Password
            jwtSecret = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
        }
        if ($MysqlExecutable) { $config.mysqlExecutable = $MysqlExecutable }

        $pending = Join-Path $runtime 'runtime.pending.json'
        try {
            [IO.File]::WriteAllText($pending, ($config | ConvertTo-Json), (New-Object System.Text.UTF8Encoding($false)))
            Invoke-Step 'Checking MySQL login and database name' $python @($dbScript, '--check-new-config', $pending)
            [IO.File]::Move($pending, $configPath)
        } finally {
            $config.Remove('password')
            Remove-Item -LiteralPath $pending -Force -ErrorAction SilentlyContinue
        }
    }

    Invoke-Step 'Preparing the isolated database' $python @($dbScript)
    foreach ($role in @('student', 'merchant', 'admin')) {
        Invoke-Step "Installing $role dependencies" $npm @('--prefix', "frontend/$role", 'ci', '--no-audit', '--no-fund')
    }
    Invoke-Step 'Building and testing the backend' $maven @('-f', 'backend/pom.xml', 'clean', 'verify')
    & (Join-Path $PSScriptRoot 'start-local.ps1')
    try {
        Invoke-Step 'Preparing demo data and accounts' $python @((Join-Path $PSScriptRoot 'prepare-defense-demo.py'))
    } catch {
        & (Join-Path $PSScriptRoot 'stop-local.ps1')
        throw
    }
    Write-Output "`nSetup complete. Open the Web addresses above and find sign-in details in .local."
} finally {
    Pop-Location
    $setupLock.Dispose()
}
