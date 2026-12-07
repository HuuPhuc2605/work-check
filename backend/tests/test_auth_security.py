import pytest

from app.auth.security import (
    generate_otp,
    hash_password,
    is_gmail_address,
    normalize_gmail,
    verify_password,
)


def test_gmail_validation() -> None:
    assert normalize_gmail("  User@gmail.com ") == "user@gmail.com"
    assert is_gmail_address("user@gmail.com")
    assert not is_gmail_address("user@example.com")


def test_password_hash_round_trip() -> None:
    password_hash = hash_password("StrongPass123!")

    assert password_hash != "StrongPass123!"
    assert verify_password("StrongPass123!", password_hash)
    assert not verify_password("WrongPass123!", password_hash)


def test_password_minimum_length() -> None:
    with pytest.raises(ValueError):
        hash_password("short")


def test_otp_is_six_digits() -> None:
    otp = generate_otp()

    assert len(otp) == 6
    assert otp.isdigit()
