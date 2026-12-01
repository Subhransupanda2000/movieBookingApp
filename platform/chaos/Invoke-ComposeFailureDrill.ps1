[CmdletBinding(SupportsShouldProcess = $true, ConfirmImpact = 'High')]
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('gateway-outage', 'search-outage', 'kafka-outage', 'redis-outage', 'booking-database-outage', 'notification-consumer-pause')]
    [string]$Scenario,

    [ValidateRange(5, 300)]
    [int]$DurationSeconds = 30
)

$serviceByScenario = @{
    'gateway-outage' = 'api-gateway'
    'search-outage' = 'search-service'
    'kafka-outage' = 'kafka'
    'redis-outage' = 'redis'
    'booking-database-outage' = 'booking-postgres'
    'notification-consumer-pause' = 'notification-service'
}
$service = $serviceByScenario[$Scenario]
$platformDirectory = Split-Path -Path $PSScriptRoot -Parent

Push-Location $platformDirectory
try {
    $runningServices = @(docker compose ps --services --status running)
    if ($LASTEXITCODE -ne 0) {
        throw 'Could not query Docker Compose. Start from a working Docker environment.'
    }
    if ($runningServices -notcontains $service) {
        throw "Compose service '$service' is not running. Start the disposable test stack first."
    }

    $action = "stop for $DurationSeconds seconds, then restore"
    if (-not $PSCmdlet.ShouldProcess("Docker Compose service '$service'", $action)) {
        return
    }

    docker compose stop $service
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to stop '$service'."
    }

    try {
        Start-Sleep -Seconds $DurationSeconds
    }
    finally {
        docker compose start $service
        if ($LASTEXITCODE -ne 0) {
            throw "Automatic recovery failed for '$service'; run 'docker compose start $service' from platform/."
        }
    }
}
finally {
    Pop-Location
}
