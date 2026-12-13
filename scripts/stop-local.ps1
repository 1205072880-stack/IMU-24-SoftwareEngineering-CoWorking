$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (!(Test-Path "$root/.local/processes.json")) { Write-Output 'No recorded local processes.'; return }
$records = Get-Content "$root/.local/processes.json" -Raw | ConvertFrom-Json
foreach ($record in $records) {
    $process = Get-Process -Id $record.id -ErrorAction SilentlyContinue
    if ($process -and $process.StartTime.Ticks -eq $record.startTicks -and $process.Path -eq $record.executable) {
        Stop-Process -InputObject $process
        $null = $process.WaitForExit(5000)
        Write-Output "Stopped project process $($record.id)"
    } elseif ($process) { Write-Output "Skipped reused PID $($record.id)" }
}
