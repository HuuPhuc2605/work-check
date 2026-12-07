from datetime import datetime, timezone

from fastapi import APIRouter, HTTPException, status
from sqlalchemy import select

from app.auth.dependencies import AdminUser, CurrentUser, DbSession
from app.models.store import Store
from app.store.schemas import StoreResponse, StoreUpsert

router = APIRouter(prefix="/store", tags=["store"])


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


@router.get("", response_model=StoreResponse)
async def get_store(_: CurrentUser, session: DbSession) -> StoreResponse:
    store = await session.scalar(select(Store).order_by(Store.id).limit(1))
    if store is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Chua cau hinh cua hang")
    return StoreResponse.model_validate(store)


@router.put("", response_model=StoreResponse)
async def upsert_store(body: StoreUpsert, _: AdminUser, session: DbSession) -> StoreResponse:
    store = await session.scalar(select(Store).order_by(Store.id).limit(1))
    now = utc_now()
    if store is None:
        store = Store(created_at=now, updated_at=now, **body.model_dump())
        session.add(store)
    else:
        for field, value in body.model_dump().items():
            setattr(store, field, value)
        store.updated_at = now
    await session.commit()
    await session.refresh(store)
    return StoreResponse.model_validate(store)
