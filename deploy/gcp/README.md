# Google Cloud deployment

The production target is:

- Cloud Run for the FastAPI container;
- Cloud SQL for PostgreSQL;
- Artifact Registry for the container image;
- Secret Manager for JWT, database and Gmail SMTP secrets;
- a separate Cloud Run Job for Alembic migrations.

The service uses the Cloud SQL Unix socket at `/cloudsql/INSTANCE_CONNECTION_NAME`. Cloud Run's built-in Cloud SQL connection is configured by `--add-cloudsql-instances`; the migration job uses `--set-cloudsql-instances`.

## One-time setup

Run these commands after installing and authenticating the Google Cloud CLI:

```powershell
gcloud auth login
gcloud config set project YOUR_PROJECT_ID

gcloud services enable run.googleapis.com sqladmin.googleapis.com artifactregistry.googleapis.com secretmanager.googleapis.com cloudbuild.googleapis.com

gcloud artifacts repositories create work-check `
  --repository-format=docker `
  --location=YOUR_REGION `
  --description="Work Check containers"
```

Create a Cloud SQL PostgreSQL instance and database/user in the Google Cloud Console or with `gcloud sql`. Record its connection name in the form `PROJECT_ID:REGION:INSTANCE`.

Create the three secrets. Do not commit their values:

```powershell
gcloud secrets create work-check-jwt-secret --replication-policy=automatic
gcloud secrets create work-check-db-password --replication-policy=automatic
gcloud secrets create work-check-smtp-password --replication-policy=automatic

Get-Content .\jwt-secret.txt -Raw | gcloud secrets versions add work-check-jwt-secret --data-file=-
Get-Content .\db-password.txt -Raw | gcloud secrets versions add work-check-db-password --data-file=-
Get-Content .\smtp-app-password.txt -Raw | gcloud secrets versions add work-check-smtp-password --data-file=-
```

The Cloud Run runtime service account needs `Cloud SQL Client` and `Secret Manager Secret Accessor`. The deployment script uses the project Compute Engine default service account unless `-ServiceAccount` is supplied. Grant roles to that account before deployment:

```powershell
$PROJECT_ID = "YOUR_PROJECT_ID"
$PROJECT_NUMBER = (gcloud projects describe $PROJECT_ID --format="value(projectNumber)").Trim()
$RUNTIME_SA = "$PROJECT_NUMBER-compute@developer.gserviceaccount.com"

gcloud projects add-iam-policy-binding $PROJECT_ID `
  --member="serviceAccount:$RUNTIME_SA" `
  --role="roles/cloudsql.client"
gcloud projects add-iam-policy-binding $PROJECT_ID `
  --member="serviceAccount:$RUNTIME_SA" `
  --role="roles/secretmanager.secretAccessor"
```

For Gmail SMTP, use a Gmail App Password for `smtp-app-password.txt`; never use or store the normal Gmail password.

## Deploy

From the repository root:

```powershell
.\deploy\gcp\deploy.ps1 `
  -ProjectId "YOUR_PROJECT_ID" `
  -Region "asia-southeast1" `
  -CloudSqlConnectionName "YOUR_PROJECT_ID:asia-southeast1:YOUR_INSTANCE" `
  -AdminEmails "admin@gmail.com" `
  -SmtpUsername "your-account@gmail.com" `
  -SmtpFromEmail "your-account@gmail.com"
```

The script builds the backend image, updates the migration job, runs `alembic upgrade head`, deploys the Cloud Run service, and prints the HTTPS URL. To only prepare the job without running migrations, add `-SkipMigration`.

After deployment, verify:

```powershell
curl.exe https://YOUR_CLOUD_RUN_URL/health
curl.exe https://YOUR_CLOUD_RUN_URL/health/db
```

The Android release APK must then be rebuilt with `-PapiBaseUrl=https://YOUR_CLOUD_RUN_URL`. Do not use the current local `192.168.1.11` URL in production.
