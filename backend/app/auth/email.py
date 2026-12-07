import asyncio
import smtplib
from email.message import EmailMessage

from app.core.config import get_settings


def _send_otp_email_sync(recipient: str, code: str) -> None:
    settings = get_settings()
    if not all(
        [
            settings.smtp_host,
            settings.smtp_username,
            settings.smtp_password,
            settings.smtp_from_email,
        ]
    ):
        raise RuntimeError("SMTP is not configured for production OTP delivery")

    message = EmailMessage()
    message["Subject"] = "Work Check verification code"
    message["From"] = settings.smtp_from_email
    message["To"] = recipient
    message.set_content(
        "Your Work Check verification code is: "
        f"{code}\n\nThis code expires in {settings.otp_expiry_seconds // 60} minutes."
    )

    if settings.smtp_use_tls:
        with smtplib.SMTP(settings.smtp_host, settings.smtp_port, timeout=20) as server:
            server.starttls()
            server.login(settings.smtp_username, settings.smtp_password)
            server.send_message(message)
    else:
        with smtplib.SMTP_SSL(settings.smtp_host, settings.smtp_port, timeout=20) as server:
            server.login(settings.smtp_username, settings.smtp_password)
            server.send_message(message)


async def send_otp_email(recipient: str, code: str) -> None:
    await asyncio.to_thread(_send_otp_email_sync, recipient, code)
