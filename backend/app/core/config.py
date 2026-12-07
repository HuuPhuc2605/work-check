from functools import lru_cache
from urllib.parse import quote_plus

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    app_env: str = "local"
    app_name: str = "Work Check API"
    log_level: str = "INFO"
    database_url: str = ""
    db_name: str = "workcheck"
    db_user: str = "workcheck"
    db_password: str = "workcheck_dev"
    cloud_sql_connection_name: str = ""
    jwt_secret: str = "replace-me-local-only"
    otp_expiry_seconds: int = 300
    admin_emails: str = ""
    expose_dev_otp: bool = False
    smtp_host: str = ""
    smtp_port: int = 587
    smtp_username: str = ""
    smtp_password: str = ""
    smtp_from_email: str = ""
    smtp_use_tls: bool = True

    model_config = SettingsConfigDict(env_file=".env", case_sensitive=False, extra="ignore")


@lru_cache
def get_settings() -> Settings:
    return Settings()


def get_database_url() -> str:
    settings = get_settings()
    if settings.database_url.strip():
        return settings.database_url
    if settings.cloud_sql_connection_name.strip():
        user = quote_plus(settings.db_user)
        password = quote_plus(settings.db_password)
        database = quote_plus(settings.db_name)
        socket_path = f"/cloudsql/{settings.cloud_sql_connection_name.strip()}"
        return f"postgresql+asyncpg://{user}:{password}@/{database}?host={socket_path}"
    return (
        f"postgresql+asyncpg://{quote_plus(settings.db_user)}:{quote_plus(settings.db_password)}"
        f"@localhost:5432/{quote_plus(settings.db_name)}"
    )


def get_admin_email_set() -> set[str]:
    return {
        email.strip().lower()
        for email in get_settings().admin_emails.split(",")
        if email.strip()
    }
