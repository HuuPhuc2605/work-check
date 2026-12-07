from datetime import date, datetime
from decimal import Decimal

from pydantic import BaseModel, Field


class HourlyRateCreate(BaseModel):
    hourly_rate: Decimal = Field(gt=0, max_digits=12, decimal_places=2)
    effective_from: date


class HourlyRateResponse(HourlyRateCreate):
    id: int
    effective_to: date | None
    created_at: datetime

    model_config = {"from_attributes": True}


class ProfileResponse(BaseModel):
    id: int
    email: str
    role: str
    is_active: bool
    current_hourly_rate: Decimal | None


class AdminUserSummary(BaseModel):
    id: int
    email: str
    role: str
    is_active: bool
    current_hourly_rate: Decimal | None
