param(
    [Parameter(Mandatory=$true)]
    [ValidateSet("install","start","stop","restart","update","uninstall","health","backup","restore","logs")]
    [string]$Action,
    [string]$ComposeFile = "infrastructure\docker\docker-compose.demo.yml",
    [string]$EnvFile = "infrastructure\docker\.env",
    [string]$BackupDir = "backups",
    [switch]$PurgeData
)

$ErrorActionPreference = "Stop"

function Require-Docker {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        throw "Docker is not installed. Please install Docker Desktop first."
    }
}

switch ($Action) {
    "install" {
        Require-Docker
        if (-not (Test-Path $EnvFile)) {
            Copy-Item "installer\common\env_template.env" $EnvFile
            Write-Host "Created $EnvFile from template. Update secrets and activation code before production use."
        }
        docker compose -f $ComposeFile --env-file $EnvFile up -d --build
        Write-Host "SafeSphere AI installed. Run '.\installer\windows\safesphere.ps1 -Action health' to verify."
    }
    "start" {
        Require-Docker
        docker compose -f $ComposeFile --env-file $EnvFile up -d
    }
    "stop" {
        Require-Docker
        docker compose -f $ComposeFile --env-file $EnvFile stop
    }
    "restart" {
        Require-Docker
        docker compose -f $ComposeFile --env-file $EnvFile restart
    }
    "update" {
        Require-Docker
        Write-Host "Preserving configuration and persistent volumes during update..."
        docker compose -f $ComposeFile --env-file $EnvFile up -d --build
    }
    "uninstall" {
        Require-Docker
        if ($PurgeData) {
            Write-Warning "PurgeData specified: removing containers AND persistent volumes."
            docker compose -f $ComposeFile --env-file $EnvFile down -v
        } else {
            Write-Host "Removing containers while preserving all persistent customer data..."
            docker compose -f $ComposeFile --env-file $EnvFile down
        }
    }
    "health" {
        Require-Docker
        docker compose -f $ComposeFile --env-file $EnvFile ps
        try {
            $h = Invoke-RestMethod "http://localhost:8081/api/v1/health" -TimeoutSec 5
            Write-Host ("Backend health: " + ($h | ConvertTo-Json -Compress))
        } catch {
            Write-Warning "Backend health endpoint not reachable on http://localhost:8081/api/v1/health"
        }
    }
    "backup" {
        Require-Docker
        New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null
        $stamp = Get-Date -Format "yyyyMMdd-HHmmss"
        $out = Join-Path $BackupDir "safesphere-db-$stamp.sql"
        docker exec safesphere-postgres pg_dump -U safesphere_dev safesphere > $out
        Write-Host "Database backup written to $out"
    }
    "restore" {
        throw "Restore requires specifying the exact SQL backup file explicitly to avoid accidental overwrite."
    }
    "logs" {
        Require-Docker
        docker compose -f $ComposeFile --env-file $EnvFile logs --tail=100
    }
}
