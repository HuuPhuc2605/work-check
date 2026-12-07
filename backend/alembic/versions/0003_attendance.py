"""create attendance sessions and events

Revision ID: 0003_attendance
Revises: 0002_store_and_rates
Create Date: 2026-12-07
"""

from typing import Sequence, Union

import sqlalchemy as sa

from alembic import op

revision: str = "0003_attendance"
down_revision: Union[str, None] = "0002_store_and_rates"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "attendance_sessions",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("user_id", sa.Integer(), nullable=False),
        sa.Column("store_id", sa.Integer(), nullable=False),
        sa.Column("started_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("ended_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("status", sa.String(length=32), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(["store_id"], ["stores.id"]),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(
        "ix_attendance_sessions_user_id",
        "attendance_sessions",
        ["user_id"],
        unique=False,
    )

    op.create_table(
        "attendance_events",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("event_id", sa.String(length=80), nullable=False),
        sa.Column("user_id", sa.Integer(), nullable=False),
        sa.Column("store_id", sa.Integer(), nullable=True),
        sa.Column("session_id", sa.Integer(), nullable=True),
        sa.Column("event_type", sa.String(length=16), nullable=False),
        sa.Column("occurred_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("received_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("latitude", sa.Numeric(10, 7), nullable=True),
        sa.Column("longitude", sa.Numeric(10, 7), nullable=True),
        sa.Column("accuracy_m", sa.Numeric(10, 2), nullable=True),
        sa.Column("network_available", sa.Boolean(), nullable=False),
        sa.Column("location_permission", sa.Boolean(), nullable=False),
        sa.Column("is_mock_location", sa.Boolean(), nullable=False),
        sa.Column("result_status", sa.String(length=32), nullable=False),
        sa.Column("error_code", sa.String(length=64), nullable=True),
        sa.Column("error_message", sa.Text(), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(["session_id"], ["attendance_sessions.id"]),
        sa.ForeignKeyConstraint(["store_id"], ["stores.id"]),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("event_id"),
    )
    op.create_index(
        "ix_attendance_events_event_id",
        "attendance_events",
        ["event_id"],
        unique=False,
    )
    op.create_index(
        "ix_attendance_events_user_id",
        "attendance_events",
        ["user_id"],
        unique=False,
    )


def downgrade() -> None:
    op.drop_index("ix_attendance_events_user_id", table_name="attendance_events")
    op.drop_index("ix_attendance_events_event_id", table_name="attendance_events")
    op.drop_table("attendance_events")
    op.drop_index("ix_attendance_sessions_user_id", table_name="attendance_sessions")
    op.drop_table("attendance_sessions")
