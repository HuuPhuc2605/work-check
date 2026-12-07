from datetime import date, datetime, timedelta, timezone

from fastapi import APIRouter, HTTPException, status
from sqlalchemy import select

from app.auth.dependencies import AdminUser, CurrentUser, DbSession
from app.models.hourly_rate import HourlyRateHistory
from app.models.user import User
from app.profile.schemas import (
    AdminUserSummary,
    HourlyRateCreate,
    HourlyRateResponse,
    ProfileResponse,
)

router = APIRouter(tags=["profile"])


async def get_rates(session: DbSession, user_id: int) -> list[HourlyRateHistory]:
    result = await session.scalars(
        select(HourlyRateHistory)
        .where(HourlyRateHistory.user_id == user_id)
        .order_by(HourlyRateHistory.effective_from.desc())
    )
    return list(result)


def rate_for_date(rates: list[HourlyRateHistory], target: date) -> HourlyRateHistory | None:
    for rate in rates:
        if rate.effective_from <= target and (
            rate.effective_to is None or target <= rate.effective_to
        ):
            return rate
    return None


async def current_rate(session: DbSession, user_id: int) -> HourlyRateHistory | None:
    return rate_for_date(await get_rates(session, user_id), date.today())


@router.get("/profile/me", response_model=ProfileResponse)
async def get_my_profile(current_user: CurrentUser, session: DbSession) -> ProfileResponse:
    rate = await current_rate(session, current_user.id)
    return ProfileResponse(
        id=current_user.id,
        email=current_user.email,
        role=current_user.role,
        is_active=current_user.is_active,
        current_hourly_rate=rate.hourly_rate if rate else None,
    )


@router.get("/profile/me/hourly-rates", response_model=list[HourlyRateResponse])
async def get_my_rates(current_user: CurrentUser, session: DbSession) -> list[HourlyRateHistory]:
    return await get_rates(session, current_user.id)


async def create_rate(
    body: HourlyRateCreate,
    user_id: int,
    session: DbSession,
) -> HourlyRateHistory:
    rates = await get_rates(session, user_id)
    if rates and body.effective_from < min(rate.effective_from for rate in rates):
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Khong cho phep them muc luong truoc lich su hien tai",
        )

    same_day = next((rate for rate in rates if rate.effective_from == body.effective_from), None)
    previous = max(
        (rate for rate in rates if rate.effective_from < body.effective_from),
        key=lambda rate: rate.effective_from,
        default=None,
    )
    following = min(
        (rate for rate in rates if rate.effective_from > body.effective_from),
        key=lambda rate: rate.effective_from,
        default=None,
    )
    if same_day is not None:
        same_day.hourly_rate = body.hourly_rate
        same_day.effective_to = (
            following.effective_from - timedelta(days=1) if following is not None else None
        )
        target = same_day
    else:
        if previous is not None:
            previous.effective_to = body.effective_from - timedelta(days=1)
        target = HourlyRateHistory(
            user_id=user_id,
            hourly_rate=body.hourly_rate,
            effective_from=body.effective_from,
            effective_to=following.effective_from - timedelta(days=1) if following else None,
            created_at=datetime.now(timezone.utc),
        )
        session.add(target)
    await session.commit()
    await session.refresh(target)
    return target


@router.post(
    "/profile/me/hourly-rates",
    response_model=HourlyRateResponse,
    status_code=status.HTTP_201_CREATED,
)
async def set_my_rate(
    body: HourlyRateCreate,
    current_user: CurrentUser,
    session: DbSession,
) -> HourlyRateHistory:
    return await create_rate(body, current_user.id, session)


@router.get("/admin/users", response_model=list[AdminUserSummary])
async def list_users(_: AdminUser, session: DbSession) -> list[AdminUserSummary]:
    users = list((await session.scalars(select(User).order_by(User.email))).all())
    summaries = []
    for user in users:
        rate = await current_rate(session, user.id)
        summaries.append(
            AdminUserSummary(
                id=user.id,
                email=user.email,
                role=user.role,
                is_active=user.is_active,
                current_hourly_rate=rate.hourly_rate if rate else None,
            )
        )
    return summaries


@router.get("/admin/users/{user_id}/hourly-rates", response_model=list[HourlyRateResponse])
async def get_user_rates(user_id: int, _: AdminUser, session: DbSession) -> list[HourlyRateHistory]:
    user = await session.get(User, user_id)
    if user is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Khong tim thay nhan vien",
        )
    return await get_rates(session, user_id)


@router.post(
    "/admin/users/{user_id}/hourly-rates",
    response_model=HourlyRateResponse,
    status_code=status.HTTP_201_CREATED,
)
async def set_user_rate(
    user_id: int,
    body: HourlyRateCreate,
    _: AdminUser,
    session: DbSession,
) -> HourlyRateHistory:
    user = await session.get(User, user_id)
    if user is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Khong tim thay nhan vien",
        )
    return await create_rate(body, user_id, session)
