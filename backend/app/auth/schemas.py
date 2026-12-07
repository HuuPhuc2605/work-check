from typing import Literal

from pydantic import BaseModel, EmailStr, Field, field_validator

from app.auth.security import is_gmail_address, normalize_gmail, validate_password


class OtpRequestBody(BaseModel):
    email: EmailStr
    purpose: Literal["register", "reset_password"]

    @field_validator("email")
    @classmethod
    def validate_gmail(cls, value: str) -> str:
        normalized = normalize_gmail(value)
        if not is_gmail_address(normalized):
            raise ValueError("Chỉ cho phép địa chỉ @gmail.com")
        return normalized


class OtpRequestResponse(BaseModel):
    message: str
    dev_otp: str | None = None


class PasswordActionBody(BaseModel):
    email: EmailStr
    otp: str = Field(min_length=6, max_length=6, pattern=r"^\d{6}$")
    password: str = Field(min_length=8, max_length=128)

    @field_validator("email")
    @classmethod
    def validate_gmail(cls, value: str) -> str:
        normalized = normalize_gmail(value)
        if not is_gmail_address(normalized):
            raise ValueError("Chỉ cho phép địa chỉ @gmail.com")
        return normalized

    @field_validator("password")
    @classmethod
    def validate_password_value(cls, value: str) -> str:
        validate_password(value)
        return value


class LoginBody(BaseModel):
    email: EmailStr
    password: str

    @field_validator("email")
    @classmethod
    def validate_gmail(cls, value: str) -> str:
        normalized = normalize_gmail(value)
        if not is_gmail_address(normalized):
            raise ValueError("Chỉ cho phép địa chỉ @gmail.com")
        return normalized


class TokenResponse(BaseModel):
    access_token: str
    token_type: Literal["bearer"] = "bearer"


class UserResponse(BaseModel):
    id: int
    email: str
    role: str
    is_active: bool
