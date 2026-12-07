param(
    [Parameter(Mandatory = $true)]
    [string]$ProjectId,

    [Parameter(Mandatory = $true)]
    [string]$Region,

    [Parameter(Mandatory = $true)]
    [string]$CloudSqlConnectionName,

    [Parameter(Mandatory = $true)]
    [string]$AdminEmails,

    [Parameter(Mandatory = $true)]
    [string]$SmtpUsername,

    [Parameter(Mandatory = $true)]
    [string]$SmtpFromEmail,

    [string]$ServiceName = "work-check-api",
    [string]$MigrationJobName = "work-check-migrate",
    [string]$Repository = "work-check",
    [string]$DbName = "workcheck",
    [string]$DbUser = "workcheck",
    [string]$ServiceAccount = "",
    [string]$JwtSecretName = "work-check-jwt-secret",
    [string]$DbPasswordSecretName = "work-check-db-password",
    [string]$SmtpPasswordSecretName = "work-check-smtp-password",
    [switch]$SkipMigration
)

$ErrorActionPreference = "Stop"

function Invoke-Gcloud {
    param([string[]]$Arguments)
    & gcloud @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "gcloud command failed with exit code $LASTEXITCODE"
    }
}

if (-not (Get-Command gcloud -ErrorAction SilentlyContinue)) {
    throw "Google Cloud CLI (gcloud) is not installed or is not on PATH."
}

Invoke-Gcloud @("config", "set", "project", $ProjectId)

if ([string]::IsNullOrWhiteSpace($ServiceAccount)) {
    $projectNumber = (& gcloud projects describe $ProjectId --format="value(projectNumber)").Trim()
    if (-not $projectNumber) {
        throw "Cannot determine the project number. Pass -ServiceAccount explicitly."
    }
    $ServiceAccount = "$projectNumber-compute@developer.gserviceaccount.com"
}

$tag = Get-Date -Format "yyyyMMdd-HHmmss"
$image = "$Region-docker.pkg.dev/$ProjectId/$Repository/$ServiceName`:$tag"
$runtimeEnv = "^|^" + (@(
    "APP_ENV=production",
    "APP_NAME=Work Check API",
    "LOG_LEVEL=INFO",
    "EXPOSE_DEV_OTP=false",
    "DB_NAME=$DbName",
    "DB_USER=$DbUser",
    "CLOUD_SQL_CONNECTION_NAME=$CloudSqlConnectionName",
    "ADMIN_EMAILS=$AdminEmails",
    "SMTP_HOST=smtp.gmail.com",
    "SMTP_PORT=587",
    "SMTP_USERNAME=$SmtpUsername",
    "SMTP_FROM_EMAIL=$SmtpFromEmail",
    "SMTP_USE_TLS=true"
) -join "|")
$secrets = "JWT_SECRET=${JwtSecretName}:latest,DB_PASSWORD=${DbPasswordSecretName}:latest,SMTP_PASSWORD=${SmtpPasswordSecretName}:latest"

Write-Host "Building image: $image"
Invoke-Gcloud @("builds", "submit", ".\backend", "--project=$ProjectId", "--tag=$image")

Write-Host "Deploying migration job: $MigrationJobName"
$jobArgs = @(
    "run", "jobs", "deploy", $MigrationJobName,
    "--image=$image",
    "--region=$Region",
    "--set-cloudsql-instances=$CloudSqlConnectionName",
    "--set-env-vars=$runtimeEnv",
    "--update-secrets=$secrets",
    "--command=alembic",
    "--args=upgrade,head",
    "--tasks=1",
    "--max-retries=1",
    "--task-timeout=10m",
    "--memory=512Mi",
    "--cpu=1",
    "--service-account=$ServiceAccount"
)
Invoke-Gcloud $jobArgs

if (-not $SkipMigration) {
    Write-Host "Running database migrations"
    Invoke-Gcloud @("run", "jobs", "execute", $MigrationJobName, "--region=$Region", "--wait")
}

Write-Host "Deploying Cloud Run service: $ServiceName"
$serviceArgs = @(
    "run", "deploy", $ServiceName,
    "--image=$image",
    "--region=$Region",
    "--platform=managed",
    "--allow-unauthenticated",
    "--execution-environment=gen2",
    "--port=8080",
    "--memory=512Mi",
    "--cpu=1",
    "--concurrency=8",
    "--min-instances=0",
    "--max-instances=10",
    "--timeout=60s",
    "--cpu-boost",
    "--add-cloudsql-instances=$CloudSqlConnectionName",
    "--set-env-vars=$runtimeEnv",
    "--update-secrets=$secrets",
    "--service-account=$ServiceAccount"
)
Invoke-Gcloud $serviceArgs

$url = (& gcloud run services describe $ServiceName --region=$Region --format="value(status.url)").Trim()
Write-Host "Deployment completed: $url"
Write-Host "Verify: $url/health"
