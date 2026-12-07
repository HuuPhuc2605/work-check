import logging
from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select

from app.auth.dependencies import DbSession, get_current_user
from app.auth.email import send_otp_email
from app.auth.schemas import (
    LoginBody,
    OtpRequestBody,
    OtpRequestResponse,
    PasswordActionBody,
    TokenResponse,
    UserResponse,
)
from app.auth.security import (
    create_access_token,
    generate_otp,
    hash_otp,
    hash_password,
    normalize_gmail,
    verify_password,
)
from app.core.config import get_admin_email_set, get_settings
from app.models.otp_request import OtpRequest
from app.models.user import User

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/auth", tags=["auth"])


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


async def consume_otp(session: DbSession, email: str, purpose: str, code: str) -> bool:
    request = await session.scalar(
        select(OtpRequest)
        .where(
            OtpRequest.email == email,
            OtpRequest.purpose == purpose,
            OtpRequest.consumed_at.is_(None),
        )
        .order_by(OtpRequest.created_at.desc())
    )
    if request is None or request.expires_at <= utc_now() or request.attempts >= 5:
        return False

    request.attempts += 1
    if request.code_hash != hash_otp(code):
        await session.commit()
        return False

    request.consumed_at = utc_now()
    await session.commit()
    return True


@router.post("/request-otp", response_model=OtpRequestResponse)
async def request_otp(body: OtpRequestBody, session: DbSession) -> OtpRequestResponse:
    email = normalize_gmail(body.email)
    user = await session.scalar(select(User).where(User.email == email))

    if body.purpose == "register" and user is not None:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Tài khoản đã tồn tại")
    if body.purpose == "reset_password" and user is None:
        return OtpRequestResponse(message="Nếu tài khoản tồn tại, OTP đã được gửi")

    code = generate_otp()
    now = utc_now()
    otp_request = OtpRequest(
        email=email,
        purpose=body.purpose,
        code_hash=hash_otp(code),
        expires_at=now + timedelta(seconds=get_settings().otp_expiry_seconds),
        created_at=now,
    )
    session.add(otp_request)
    await session.commit()

    settings = get_settings()
    dev_otp = code if settings.expose_dev_otp and settings.app_env == "local" else None
    if dev_otp is None:
        try:
            await send_otp_email(email, code)
        except Exception as error:
            logger.exception("OTP delivery failed for %s", email)
            await session.delete(otp_request)
            await session.commit()
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="OTP delivery is temporarily unavailable",
            ) from error
    else:
        logger.info("Local OTP created for %s, purpose=%s", email, body.purpose)
    return OtpRequestResponse(message="OTP đã được gửi nếu email hợp lệ", dev_otp=dev_otp)


@router.post("/register", response_model=TokenResponse, status_code=status.HTTP_201_CREATED)
async def register(body: PasswordActionBody, session: DbSession) -> TokenResponse:
    email = normalize_gmail(body.email)
    if not await consume_otp(session, email, "register", body.otp):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="OTP không hợp lệ")

    existing_user = await session.scalar(select(User).where(User.email == email))
    if existing_user is not None:
        raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Tài khoản đã tồn tại")

    now = utc_now()
    user = User(
        email=email,
        password_hash=hash_password(body.password),
        role="admin" if email in get_admin_email_set() else "employee",
        created_at=now,
        updated_at=now,
    )
    session.add(user)
    await session.commit()
    await session.refresh(user)

    return TokenResponse(access_token=create_access_token(user.id, user.email, user.role))


@router.post("/reset-password")
async def reset_password(body: PasswordActionBody, session: DbSession) -> dict[str, str]:
    email = normalize_gmail(body.email)
    if not await consume_otp(session, email, "reset_password", body.otp):
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="OTP không hợp lệ")

    user = await session.scalar(select(User).where(User.email == email))
    if user is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Không tìm thấy tài khoản",
        )

    user.password_hash = hash_password(body.password)
    user.updated_at = utc_now()
    await session.commit()
    return {"message": "Đổi mật khẩu thành công"}


@router.post("/login", response_model=TokenResponse)
async def login(body: LoginBody, session: DbSession) -> TokenResponse:
    email = normalize_gmail(body.email)
    user = await session.scalar(select(User).where(User.email == email))
    if user is None or not user.is_active or not verify_password(body.password, user.password_hash):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Gmail hoặc mật khẩu không đúng",
        )

    return TokenResponse(access_token=create_access_token(user.id, user.email, user.role))


@router.get("/me", response_model=UserResponse)
async def me(current_user: User = Depends(get_current_user)) -> UserResponse:
    return UserResponse(
        id=current_user.id,
        email=current_user.email,
        role=current_user.role,
        is_active=current_user.is_active,
    )
