from decimal import Decimal

from pydantic import BaseModel, Field, field_validator


class StoreUpsert(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    latitude: Decimal = Field(ge=Decimal("-90"), le=Decimal("90"))
    longitude: Decimal = Field(ge=Decimal("-180"), le=Decimal("180"))
    radius_m: int = Field(default=50, ge=10, le=1000)


class StoreResponse(StoreUpsert):
    id: int

    model_config = {"from_attributes": True}

    @field_validator("latitude", "longitude", mode="before")
    @classmethod
    def normalize_coordinate(cls, value: Decimal) -> Decimal:
        return Decimal(str(value))
