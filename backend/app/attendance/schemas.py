from datetime import datetime
from decimal import Decimal
from typing import Literal

from pydantic import BaseModel, Field, field_validator


class AttendanceEventCreate(BaseModel):
    event_id: str = Field(min_length=8, max_length=80)
    event_type: Literal["ENTER", "EXIT"]
    occurred_at: datetime
    latitude: Decimal | None = Field(default=None, ge=Decimal("-90"), le=Decimal("90"))
    longitude: Decimal | None = Field(default=None, ge=Decimal("-180"), le=Decimal("180"))
    accuracy_m: Decimal | None = Field(default=None, ge=0, le=10000)
    network_available: bool = True
    location_permission: bool = True
    is_mock_location: bool = False

    @field_validator("occurred_at")
    @classmethod
    def require_timezone(cls, value: datetime) -> datetime:
        if value.tzinfo is None:
            raise ValueError("occurred_at phai co timezone")
        return value


class AttendanceErrorCreate(BaseModel):
    event_id: str = Field(min_length=8, max_length=80)
    error_code: str = Field(min_length=2, max_length=64)
    error_message: str | None = Field(default=None, max_length=500)
    occurred_at: datetime
    network_available: bool = True
    location_permission: bool = False

    @field_validator("occurred_at")
    @classmethod
    def require_timezone(cls, value: datetime) -> datetime:
        if value.tzinfo is None:
            raise ValueError("occurred_at phai co timezone")
        return value


class AttendanceEventResponse(BaseModel):
    event_id: str
    event_type: str
    result_status: str
    error_code: str | None
    session_id: int | None


class AttendanceCurrentResponse(BaseModel):
    session_id: int | None
    status: str
    started_at: datetime | None
    ended_at: datetime | None


class AttendanceErrorResponse(BaseModel):
    id: int
    event_id: str
    email: str
    event_type: str
    occurred_at: datetime
    error_code: str | None
    error_message: str | None
    result_status: str
