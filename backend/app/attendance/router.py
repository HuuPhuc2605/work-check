import math
from datetime import datetime, timezone
from decimal import Decimal

from fastapi import APIRouter, HTTPException, status
from sqlalchemy import select

from app.attendance.schemas import (
    AttendanceCurrentResponse,
    AttendanceErrorCreate,
    AttendanceErrorResponse,
    AttendanceEventCreate,
    AttendanceEventResponse,
)
from app.auth.dependencies import AdminUser, CurrentUser, DbSession
from app.models.attendance import AttendanceEvent, AttendanceSession
from app.models.store import Store
from app.models.user import User

router = APIRouter(tags=["attendance"])
MAX_EVENT_DELAY_SECONDS = 5 * 60


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def distance_meters(
    latitude: Decimal,
    longitude: Decimal,
    store_latitude: Decimal,
    store_longitude: Decimal,
) -> float:
    earth_radius_m = 6_371_000
    lat1, lat2 = math.radians(float(latitude)), math.radians(float(store_latitude))
    delta_lat = math.radians(float(store_latitude - latitude))
    delta_lon = math.radians(float(store_longitude - longitude))
    haversine = (
        math.sin(delta_lat / 2) ** 2
        + math.cos(lat1) * math.cos(lat2) * math.sin(delta_lon / 2) ** 2
    )
    return earth_radius_m * 2 * math.asin(math.sqrt(haversine))


async def find_event(session: DbSession, event_id: str) -> AttendanceEvent | None:
    return await session.scalar(select(AttendanceEvent).where(AttendanceEvent.event_id == event_id))


def event_response(event: AttendanceEvent) -> AttendanceEventResponse:
    return AttendanceEventResponse(
        event_id=event.event_id,
        event_type=event.event_type,
        result_status=event.result_status,
        error_code=event.error_code,
        session_id=event.session_id,
    )


async def get_store(session: DbSession) -> Store:
    store = await session.scalar(select(Store).order_by(Store.id).limit(1))
    if store is None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Chua cau hinh cua hang",
        )
    return store


def time_is_acceptable(occurred_at: datetime, now: datetime) -> bool:
    return abs((now - occurred_at).total_seconds()) <= MAX_EVENT_DELAY_SECONDS


@router.post("/attendance/events", response_model=AttendanceEventResponse)
async def receive_event(
    body: AttendanceEventCreate,
    current_user: CurrentUser,
    session: DbSession,
) -> AttendanceEventResponse:
    duplicate = await find_event(session, body.event_id)
    if duplicate is not None:
        return event_response(duplicate)

    now = utc_now()
    store = await get_store(session)
    event = AttendanceEvent(
        event_id=body.event_id,
        user_id=current_user.id,
        store_id=store.id,
        event_type=body.event_type,
        occurred_at=body.occurred_at,
        received_at=now,
        latitude=body.latitude,
        longitude=body.longitude,
        accuracy_m=body.accuracy_m,
        network_available=body.network_available,
        location_permission=body.location_permission,
        is_mock_location=body.is_mock_location,
        result_status="REJECTED",
        created_at=now,
    )
    session.add(event)

    if not body.network_available:
        event.error_code = "NETWORK_OFFLINE"
    elif not body.location_permission:
        event.error_code = "LOCATION_PERMISSION_DENIED"
    elif body.is_mock_location:
        event.error_code = "MOCK_LOCATION"
    elif body.latitude is None or body.longitude is None:
        event.error_code = "LOCATION_MISSING"
    elif not time_is_acceptable(body.occurred_at, now):
        event.result_status = "NEEDS_REVIEW"
        event.error_code = "EVENT_DELAY_OVER_5_MIN"
    elif (
        distance_meters(body.latitude, body.longitude, store.latitude, store.longitude)
        > store.radius_m
    ):
        event.error_code = "OUTSIDE_GEOFENCE"
    else:
        open_session = await session.scalar(
            select(AttendanceSession)
            .where(
                AttendanceSession.user_id == current_user.id,
                AttendanceSession.status == "OPEN",
            )
            .order_by(AttendanceSession.started_at.desc())
        )
        if body.event_type == "ENTER":
            if open_session is not None:
                event.error_code = "SESSION_ALREADY_OPEN"
            else:
                attendance = AttendanceSession(
                    user_id=current_user.id,
                    store_id=store.id,
                    started_at=body.occurred_at,
                    status="OPEN",
                    created_at=now,
                    updated_at=now,
                )
                session.add(attendance)
                await session.flush()
                event.session_id = attendance.id
                event.result_status = "ACCEPTED"
        elif open_session is None:
            event.result_status = "NEEDS_REVIEW"
            event.error_code = "NO_OPEN_SESSION"
        else:
            open_session.ended_at = body.occurred_at
            open_session.status = "COMPLETED"
            open_session.updated_at = now
            event.session_id = open_session.id
            event.result_status = "ACCEPTED"

    await session.commit()
    await session.refresh(event)
    return event_response(event)


@router.post("/attendance/errors", response_model=AttendanceEventResponse)
async def receive_error(
    body: AttendanceErrorCreate,
    current_user: CurrentUser,
    session: DbSession,
) -> AttendanceEventResponse:
    duplicate = await find_event(session, body.event_id)
    if duplicate is not None:
        return event_response(duplicate)

    now = utc_now()
    event = AttendanceEvent(
        event_id=body.event_id,
        user_id=current_user.id,
        event_type="ERROR",
        occurred_at=body.occurred_at,
        received_at=now,
        network_available=body.network_available,
        location_permission=body.location_permission,
        is_mock_location=False,
        result_status="ERROR_RECORDED",
        error_code=body.error_code,
        error_message=body.error_message,
        created_at=now,
    )
    session.add(event)
    await session.commit()
    await session.refresh(event)
    return event_response(event)


@router.get("/attendance/me/current", response_model=AttendanceCurrentResponse)
async def current_attendance(
    current_user: CurrentUser,
    session: DbSession,
) -> AttendanceCurrentResponse:
    current = await session.scalar(
        select(AttendanceSession)
        .where(
            AttendanceSession.user_id == current_user.id,
            AttendanceSession.status == "OPEN",
        )
        .order_by(AttendanceSession.started_at.desc())
    )
    if current is None:
        return AttendanceCurrentResponse(
            session_id=None,
            status="OFF_DUTY",
            started_at=None,
            ended_at=None,
        )
    return AttendanceCurrentResponse(
        session_id=current.id,
        status=current.status,
        started_at=current.started_at,
        ended_at=current.ended_at,
    )


@router.get("/admin/attendance/errors", response_model=list[AttendanceErrorResponse])
async def attendance_errors(_: AdminUser, session: DbSession) -> list[AttendanceErrorResponse]:
    rows = await session.execute(
        select(AttendanceEvent, User.email)
        .join(User, User.id == AttendanceEvent.user_id)
        .where(
            AttendanceEvent.result_status.in_(
                ["REJECTED", "NEEDS_REVIEW", "ERROR_RECORDED"]
            )
        )
        .order_by(AttendanceEvent.created_at.desc())
        .limit(200)
    )
    return [
        AttendanceErrorResponse(
            id=event.id,
            event_id=event.event_id,
            email=email,
            event_type=event.event_type,
            occurred_at=event.occurred_at,
            error_code=event.error_code,
            error_message=event.error_message,
            result_status=event.result_status,
        )
        for event, email in rows.all()
    ]
