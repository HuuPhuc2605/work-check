from fastapi import FastAPI

from app.attendance.router import router as attendance_router
from app.auth.router import router as auth_router
from app.core.config import get_settings
from app.db.session import check_database_connection
from app.profile.router import router as profile_router
from app.store.router import router as store_router

settings = get_settings()
app = FastAPI(title=settings.app_name, version="0.1.0")
app.include_router(auth_router)
app.include_router(attendance_router)
app.include_router(store_router)
app.include_router(profile_router)


@app.get("/health", tags=["system"])
async def health() -> dict[str, str]:
    return {"status": "ok", "environment": settings.app_env}


@app.get("/health/db", tags=["system"])
async def database_health() -> dict[str, str]:
    is_connected = await check_database_connection()
    return {"status": "ok" if is_connected else "error"}
