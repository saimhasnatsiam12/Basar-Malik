import asyncio
import json
import os
import random
import re
from datetime import datetime, timedelta, timezone
from enum import Enum
from typing import Dict, List, Optional, Set

from fastapi import Depends, FastAPI, HTTPException, WebSocket, WebSocketDisconnect, status
from fastapi.middleware.cors import CORSMiddleware
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from jose import JWTError, jwt
from passlib.context import CryptContext
from pydantic import BaseModel
from sqlalchemy import Boolean, DateTime, Enum as SAEnum, ForeignKey, Integer, String, create_engine, func, text
from sqlalchemy.orm import DeclarativeBase, Mapped, Session, mapped_column, sessionmaker

raw_db_url = os.getenv("DATABASE_URL", "postgresql+psycopg://postgres:postgres@db:5432/basar_malik")
if raw_db_url.startswith("postgres://"):
    DATABASE_URL = raw_db_url.replace("postgres://", "postgresql+psycopg://", 1)
elif raw_db_url.startswith("postgresql://") and "+psycopg" not in raw_db_url:
    DATABASE_URL = raw_db_url.replace("postgresql://", "postgresql+psycopg://", 1)
else:
    DATABASE_URL = raw_db_url

JWT_SECRET = os.getenv("JWT_SECRET", "change-me-in-production")
JWT_ALG = "HS256"

engine = create_engine(DATABASE_URL, pool_pre_ping=True)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False)
pwd_ctx = CryptContext(schemes=["bcrypt"], deprecated="auto")
bearer_scheme = HTTPBearer()


class Base(DeclarativeBase):
    pass


class UserRole(str, Enum):
    ADMIN = "ADMIN"
    MANAGER = "MANAGER"
    TENANT = "TENANT"


class PaymentMethod(str, Enum):
    CASH = "CASH"
    BKASH = "BKASH"
    NAGAD = "NAGAD"
    ROCKET = "ROCKET"
    BANK = "BANK"


class PaymentStatus(str, Enum):
    VERIFIED = "VERIFIED"
    PENDING = "PENDING"
    REJECTED = "REJECTED"


class ChatChannel(str, Enum):
    GROUP = "GROUP"
    PRIVATE = "PRIVATE"


class NoticeCategory(str, Enum):
    GENERAL = "GENERAL"
    WATER = "WATER"
    ELECTRICITY = "ELECTRICITY"
    MAINTENANCE = "MAINTENANCE"
    URGENT = "URGENT"


class Building(Base):
    __tablename__ = "buildings"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    name: Mapped[str] = mapped_column(String(120), default="Basar Malik")
    invite_code: Mapped[str] = mapped_column(String(20), unique=True, index=True)
    owner_user_id: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)
    bkash_number: Mapped[str] = mapped_column(String(30), default="")
    bkash_type: Mapped[str] = mapped_column(String(30), default="Personal")
    nagad_number: Mapped[str] = mapped_column(String(30), default="")
    nagad_type: Mapped[str] = mapped_column(String(30), default="Personal")
    rocket_number: Mapped[str] = mapped_column(String(30), default="")
    rocket_type: Mapped[str] = mapped_column(String(30), default="Personal")
    bank_details: Mapped[str] = mapped_column(String(300), default="")
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


class User(Base):
    __tablename__ = "users"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    building_id: Mapped[Optional[int]] = mapped_column(Integer, index=True, nullable=True)
    full_name: Mapped[str] = mapped_column(String(120))
    phone: Mapped[str] = mapped_column(String(20), unique=True, index=True)
    password_hash: Mapped[str] = mapped_column(String(255))
    role: Mapped[UserRole] = mapped_column(SAEnum(UserRole, name="user_role"))
    is_active: Mapped[bool] = mapped_column(Boolean, default=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


class Tenancy(Base):
    __tablename__ = "tenancies"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    building_id: Mapped[int] = mapped_column(Integer, ForeignKey("buildings.id"), index=True)
    user_id: Mapped[int] = mapped_column(Integer, ForeignKey("users.id"), index=True)
    flat_number: Mapped[str] = mapped_column(String(30))
    members_count: Mapped[int] = mapped_column(Integer, default=1)
    move_in_date: Mapped[str] = mapped_column(String(20))
    move_out_date: Mapped[Optional[str]] = mapped_column(String(20), nullable=True)
    monthly_rent: Mapped[int] = mapped_column(Integer, default=0)
    is_active: Mapped[bool] = mapped_column(Boolean, default=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


class RentInvoice(Base):
    __tablename__ = "rent_invoices"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    building_id: Mapped[int] = mapped_column(Integer, ForeignKey("buildings.id"), index=True)
    tenancy_id: Mapped[int] = mapped_column(Integer, ForeignKey("tenancies.id"), index=True)
    month: Mapped[str] = mapped_column(String(10), index=True)
    amount_due: Mapped[int] = mapped_column(Integer)
    due_date: Mapped[str] = mapped_column(String(20))
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


class RentLineItem(Base):
    __tablename__ = "rent_invoice_line_items"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    invoice_id: Mapped[int] = mapped_column(Integer, ForeignKey("rent_invoices.id", ondelete="CASCADE"), index=True)
    label: Mapped[str] = mapped_column(String(200))
    amount: Mapped[int] = mapped_column(Integer)


class RentPayment(Base):
    __tablename__ = "rent_payments"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    invoice_id: Mapped[int] = mapped_column(Integer, ForeignKey("rent_invoices.id"), index=True)
    amount: Mapped[int] = mapped_column(Integer)
    method: Mapped[PaymentMethod] = mapped_column(SAEnum(PaymentMethod, name="payment_method"))
    status: Mapped[PaymentStatus] = mapped_column(SAEnum(PaymentStatus, name="payment_status"), default=PaymentStatus.VERIFIED)
    sender_phone: Mapped[str] = mapped_column(String(30), default="")
    transaction_ref: Mapped[str] = mapped_column(String(120), default="")
    recorded_by_user_id: Mapped[int] = mapped_column(Integer)
    client_request_id: Mapped[Optional[str]] = mapped_column(String(80), nullable=True, index=True)
    reversed_payment_id: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)
    reversal_reason: Mapped[Optional[str]] = mapped_column(String(300), nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


class ChatMessage(Base):
    __tablename__ = "chat_messages"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    building_id: Mapped[int] = mapped_column(Integer, ForeignKey("buildings.id"), index=True)
    channel_type: Mapped[ChatChannel] = mapped_column(SAEnum(ChatChannel, name="chat_channel"))
    tenant_user_id: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)
    sender_user_id: Mapped[int] = mapped_column(Integer)
    sender_name: Mapped[str] = mapped_column(String(120))
    sender_flat: Mapped[Optional[str]] = mapped_column(String(30), nullable=True)
    sender_role: Mapped[UserRole] = mapped_column(SAEnum(UserRole, name="user_role", create_type=False))
    content: Mapped[str] = mapped_column(String(2000))
    is_pinned: Mapped[bool] = mapped_column(Boolean, default=False)
    is_read_by_admin: Mapped[bool] = mapped_column(Boolean, default=False)
    is_read_by_tenant: Mapped[bool] = mapped_column(Boolean, default=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


class Notice(Base):
    __tablename__ = "notices"
    id: Mapped[int] = mapped_column(Integer, primary_key=True)
    building_id: Mapped[Optional[int]] = mapped_column(Integer, index=True, nullable=True)
    title: Mapped[str] = mapped_column(String(200))
    body: Mapped[str] = mapped_column(String(2000))
    category: Mapped[str] = mapped_column(String(40), default="GENERAL")
    created_by_user_id: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)
    is_pinned: Mapped[bool] = mapped_column(Boolean, default=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=lambda: datetime.now(timezone.utc))


# --- Schemas ---

class SetupAdminIn(BaseModel):
    building_name: str = "Basar Malik"
    full_name: str
    phone: str
    password: str


class JoinBuildingIn(BaseModel):
    invite_code: str
    full_name: str
    phone: str
    password: str
    flat_number: str
    members_count: int = 1


class LoginIn(BaseModel):
    phone: str
    password: str


class PaymentAccountsIn(BaseModel):
    building_name: Optional[str] = None
    bkash_number: str = ""
    bkash_type: str = "Personal"
    nagad_number: str = ""
    nagad_type: str = "Personal"
    rocket_number: str = ""
    rocket_type: str = "Personal"
    bank_details: str = ""


class CreateTenantIn(BaseModel):
    full_name: str
    phone: str
    password: str
    flat_number: str
    members_count: int = 1
    move_in_date: str = ""
    monthly_rent: int = 0


class UpdateTenantIn(BaseModel):
    full_name: str
    phone: str
    flat_number: str
    members_count: int = 1
    move_in_date: str = ""
    monthly_rent: int = 0


class ResetPasswordIn(BaseModel):
    new_password: str


class GenerateInvoicesIn(BaseModel):
    month: str


class AddLineItemIn(BaseModel):
    label: str
    amount: int


class UpdateInvoiceIn(BaseModel):
    amount_due: int
    due_date: Optional[str] = None


class CreatePaymentIn(BaseModel):
    amount: int
    method: PaymentMethod
    transaction_ref: str = ""
    sender_phone: str = ""
    client_request_id: Optional[str] = None


class SelfPayIn(BaseModel):
    month: str = ""
    amount: int
    method: PaymentMethod
    transaction_ref: str = ""
    sender_phone: str = ""
    client_request_id: Optional[str] = None


class ReasonIn(BaseModel):
    reason: str = ""


class CreateMessageIn(BaseModel):
    channel_type: ChatChannel
    tenant_user_id: Optional[int] = None
    content: str


class PinMessageIn(BaseModel):
    pinned: bool


class CreateNoticeIn(BaseModel):
    title: str
    body: str
    category: NoticeCategory = NoticeCategory.GENERAL
    is_pinned: bool = False


# --- Helpers ---

BD_PHONE_RE = re.compile(r"^\+8801[3-9]\d{8}$")


def normalize_bd_phone(raw: str) -> str:
    cleaned = re.sub(r"[\s\-()]", "", raw.strip())
    if cleaned.startswith("+880"):
        return cleaned
    if cleaned.startswith("880"):
        return f"+{cleaned}"
    if cleaned.startswith("01") and len(cleaned) == 11:
        return f"+88{cleaned}"
    if cleaned.startswith("1") and len(cleaned) == 10:
        return f"+880{cleaned}"
    return cleaned


def is_valid_bd_phone(raw: str) -> bool:
    return bool(BD_PHONE_RE.match(normalize_bd_phone(raw)))


def today_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%d")


def current_month() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m")


def default_due_date(month: str) -> str:
    return f"{month}-05"


def generate_invite_code(db: Session) -> str:
    for _ in range(25):
        code = f"BM-{random.randint(1000, 9999)}"
        if not db.query(Building).filter(Building.invite_code == code).first():
            return code
    return f"BM-{random.randint(10000, 99999)}"


def to_millis(dt: Optional[datetime]) -> int:
    if dt is None:
        return int(datetime.now(timezone.utc).timestamp() * 1000)
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return int(dt.timestamp() * 1000)


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def create_token(user: User, minutes: int = 60 * 24 * 30) -> str:
    exp = datetime.now(timezone.utc).timestamp() + minutes * 60
    return jwt.encode({"sub": str(user.id), "role": user.role.value, "exp": exp}, JWT_SECRET, algorithm=JWT_ALG)


def get_current_user(
    creds: HTTPAuthorizationCredentials = Depends(bearer_scheme),
    db: Session = Depends(get_db),
) -> User:
    try:
        payload = jwt.decode(creds.credentials, JWT_SECRET, algorithms=[JWT_ALG])
        uid = int(payload["sub"])
    except (JWTError, KeyError, ValueError):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid token")
    user = db.get(User, uid)
    if not user or not user.is_active:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Inactive user")
    return user


def require_admin(user: User) -> User:
    if user.role != UserRole.ADMIN or not user.is_active:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Admin permission required")
    return user


def serialize_building(b: Building, admin_user: Optional[User]) -> dict:
    return {
        "id": b.id,
        "name": b.name,
        "invite_code": b.invite_code,
        "admin_name": admin_user.full_name if admin_user else "",
        "admin_phone": admin_user.phone if admin_user else "",
        "bkash_number": b.bkash_number or "",
        "bkash_type": b.bkash_type or "Personal",
        "nagad_number": b.nagad_number or "",
        "nagad_type": b.nagad_type or "Personal",
        "rocket_number": b.rocket_number or "",
        "rocket_type": b.rocket_type or "Personal",
        "bank_details": b.bank_details or "",
    }


def serialize_user(u: User) -> dict:
    return {
        "id": u.id,
        "full_name": u.full_name,
        "phone": u.phone,
        "role": u.role.value,
        "is_active": u.is_active,
        "created_at": to_millis(u.created_at),
    }


# --- Realtime WebSocket Broadcaster ---

class BuildingWsManager:
    def __init__(self) -> None:
        self.rooms: Dict[int, Set[WebSocket]] = {}

    async def connect(self, building_id: int, ws: WebSocket) -> None:
        await ws.accept()
        self.rooms.setdefault(building_id, set()).add(ws)

    def disconnect(self, building_id: int, ws: WebSocket) -> None:
        conns = self.rooms.get(building_id)
        if conns and ws in conns:
            conns.discard(ws)

    async def broadcast_sync(self, building_id: int, event_type: str = "sync") -> None:
        conns = list(self.rooms.get(building_id, set()))
        payload = json.dumps({"event": event_type})
        for ws in conns:
            try:
                await ws.send_text(payload)
            except Exception:
                self.disconnect(building_id, ws)


ws_manager = BuildingWsManager()


def trigger_ws_broadcast(building_id: Optional[int], event_type: str = "sync") -> None:
    if not building_id:
        return
    try:
        loop = asyncio.get_running_loop()
        loop.create_task(ws_manager.broadcast_sync(building_id, event_type))
    except RuntimeError:
        pass


app = FastAPI(title="Basar Malik API", version="2.0.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.on_event("startup")
def on_startup():
    Base.metadata.create_all(bind=engine)
    # Safe idempotent migrations for existing Render Postgres databases
    statements = [
        "DROP INDEX IF EXISTS ix_single_admin_role",
        "ALTER TYPE payment_method ADD VALUE IF NOT EXISTS 'ROCKET'",
        "DO $$ BEGIN CREATE TYPE payment_status AS ENUM ('VERIFIED', 'PENDING', 'REJECTED'); EXCEPTION WHEN duplicate_object THEN NULL; END $$",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS invite_code VARCHAR(20)",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS owner_user_id INTEGER",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS bkash_number VARCHAR(30) DEFAULT ''",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS bkash_type VARCHAR(30) DEFAULT 'Personal'",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS nagad_number VARCHAR(30) DEFAULT ''",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS nagad_type VARCHAR(30) DEFAULT 'Personal'",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS rocket_number VARCHAR(30) DEFAULT ''",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS rocket_type VARCHAR(30) DEFAULT 'Personal'",
        "ALTER TABLE buildings ADD COLUMN IF NOT EXISTS bank_details VARCHAR(300) DEFAULT ''",
        "ALTER TABLE users ADD COLUMN IF NOT EXISTS building_id INTEGER",
        "ALTER TABLE tenancies ADD COLUMN IF NOT EXISTS building_id INTEGER",
        "ALTER TABLE rent_invoices ADD COLUMN IF NOT EXISTS building_id INTEGER",
        "ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS building_id INTEGER",
        "ALTER TABLE notices ADD COLUMN IF NOT EXISTS building_id INTEGER",
        "ALTER TABLE notices ADD COLUMN IF NOT EXISTS created_by_user_id INTEGER",
        "ALTER TABLE notices ADD COLUMN IF NOT EXISTS is_pinned BOOLEAN DEFAULT FALSE",
        "ALTER TABLE rent_payments ADD COLUMN IF NOT EXISTS status payment_status DEFAULT 'VERIFIED'",
        "ALTER TABLE rent_payments ADD COLUMN IF NOT EXISTS sender_phone VARCHAR(30) DEFAULT ''",
        "ALTER TABLE rent_payments ADD COLUMN IF NOT EXISTS client_request_id VARCHAR(80)",
        "CREATE UNIQUE INDEX IF NOT EXISTS ix_rent_payments_client_req ON rent_payments (invoice_id, client_request_id) WHERE client_request_id IS NOT NULL",
    ]
    with engine.connect().execution_options(isolation_level="AUTOCOMMIT") as conn:
        for stmt in statements:
            try:
                conn.execute(text(stmt))
            except Exception:
                pass


@app.get("/")
@app.get("/health")
def health():
    return {"status": "ok", "app": "Basar Malik", "version": "2.0.0"}


def _ensure_user_building(db: Session, user: User) -> Building:
    if user.building_id:
        b = db.get(Building, user.building_id)
        if b:
            return b
    b = Building(
        name="Basar Malik",
        invite_code=generate_invite_code(db),
        owner_user_id=user.id if user.role == UserRole.ADMIN else None,
    )
    db.add(b)
    db.flush()
    user.building_id = b.id
    db.commit()
    db.refresh(b)
    return b


@app.post("/auth/setup-admin")
def setup_admin(body: SetupAdminIn, db: Session = Depends(get_db)):
    phone = normalize_bd_phone(body.phone)
    if not is_valid_bd_phone(phone):
        raise HTTPException(status_code=400, detail="INVALID_PHONE")
    if len(body.password) < 4:
        raise HTTPException(status_code=400, detail="SHORT_PASSWORD")
    if not body.full_name.strip():
        raise HTTPException(status_code=400, detail="Name is required")
    if db.query(User).filter(User.phone == phone).first():
        raise HTTPException(status_code=409, detail="Phone number already registered")

    building = Building(
        name=body.building_name.strip() or "Basar Malik",
        invite_code=generate_invite_code(db),
    )
    db.add(building)
    db.flush()

    admin = User(
        building_id=building.id,
        full_name=body.full_name.strip(),
        phone=phone,
        password_hash=pwd_ctx.hash(body.password),
        role=UserRole.ADMIN,
        is_active=True,
    )
    db.add(admin)
    db.flush()
    building.owner_user_id = admin.id
    db.commit()
    db.refresh(admin)
    db.refresh(building)

    return {
        "access_token": create_token(admin),
        "refresh_token": create_token(admin, 60 * 24 * 60),
        "token_type": "bearer",
        "user": serialize_user(admin),
        "building": serialize_building(building, admin),
    }


@app.post("/auth/join-building")
def join_building(body: JoinBuildingIn, db: Session = Depends(get_db)):
    code = body.invite_code.strip().upper()
    building = db.query(Building).filter(Building.invite_code == code).first()
    if not building:
        raise HTTPException(status_code=404, detail="INVALID_INVITE_CODE")

    phone = normalize_bd_phone(body.phone)
    if not is_valid_bd_phone(phone):
        raise HTTPException(status_code=400, detail="INVALID_PHONE")
    if len(body.password) < 4:
        raise HTTPException(status_code=400, detail="SHORT_PASSWORD")
    if not body.full_name.strip() or not body.flat_number.strip():
        raise HTTPException(status_code=400, detail="Name and flat number are required")
    if db.query(User).filter(User.phone == phone).first():
        raise HTTPException(status_code=409, detail="Phone number already registered")

    member = User(
        building_id=building.id,
        full_name=body.full_name.strip(),
        phone=phone,
        password_hash=pwd_ctx.hash(body.password),
        role=UserRole.TENANT,
        is_active=True,
    )
    db.add(member)
    db.flush()

    tenancy = Tenancy(
        building_id=building.id,
        user_id=member.id,
        flat_number=body.flat_number.strip().upper(),
        members_count=max(1, body.members_count),
        move_in_date=today_iso(),
        monthly_rent=0,
        is_active=True,
    )
    db.add(tenancy)
    db.commit()
    db.refresh(member)

    admin_user = db.get(User, building.owner_user_id) if building.owner_user_id else None
    trigger_ws_broadcast(building.id, "member_joined")

    return {
        "access_token": create_token(member),
        "refresh_token": create_token(member, 60 * 24 * 60),
        "token_type": "bearer",
        "user": serialize_user(member),
        "building": serialize_building(building, admin_user),
    }


@app.post("/auth/login")
def login(body: LoginIn, db: Session = Depends(get_db)):
    phone = normalize_bd_phone(body.phone)
    user = db.query(User).filter(User.phone == phone).first()
    if not user or not pwd_ctx.verify(body.password, user.password_hash):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="INVALID_CREDENTIALS")
    if not user.is_active:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="DEACTIVATED")

    building = _ensure_user_building(db, user)
    admin_user = (
        db.get(User, building.owner_user_id)
        if building.owner_user_id
        else db.query(User).filter(User.building_id == building.id, User.role == UserRole.ADMIN).first()
    )
    return {
        "access_token": create_token(user),
        "refresh_token": create_token(user, 60 * 24 * 60),
        "token_type": "bearer",
        "user": serialize_user(user),
        "building": serialize_building(building, admin_user),
    }


@app.get("/sync/state")
def sync_state(user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    building = _ensure_user_building(db, user)
    admin_user = (
        db.get(User, building.owner_user_id)
        if building.owner_user_id
        else db.query(User).filter(User.building_id == building.id, User.role == UserRole.ADMIN).first()
    )

    is_admin = user.role == UserRole.ADMIN
    building_users = db.query(User).filter(User.building_id == building.id).all()
    if not is_admin:
        # Tenant sees Admin + self in full, and active peers only minimally for group chat labels
        building_users = [
            u for u in building_users
            if u.id == user.id or u.role == UserRole.ADMIN or u.role == UserRole.TENANT
        ]

    tenancies_q = db.query(Tenancy).filter(Tenancy.building_id == building.id)
    if not is_admin:
        tenancies_q = tenancies_q.filter(Tenancy.user_id == user.id)
    tenancies = tenancies_q.all()
    tenancy_ids = [t.id for t in tenancies]

    invoices_q = db.query(RentInvoice).filter(RentInvoice.building_id == building.id)
    if not is_admin:
        if tenancy_ids:
            invoices_q = invoices_q.filter(RentInvoice.tenancy_id.in_(tenancy_ids))
        else:
            invoices_q = None
    invoices = invoices_q.all() if invoices_q is not None else []
    invoice_ids = [inv.id for inv in invoices]

    line_items = (
        db.query(RentLineItem).filter(RentLineItem.invoice_id.in_(invoice_ids)).all()
        if invoice_ids else []
    )
    payments = (
        db.query(RentPayment).filter(RentPayment.invoice_id.in_(invoice_ids)).order_by(RentPayment.created_at.desc()).all()
        if invoice_ids else []
    )

    msgs_q = db.query(ChatMessage).filter(ChatMessage.building_id == building.id)
    if not is_admin:
        msgs_q = msgs_q.filter(
            (ChatMessage.channel_type == ChatChannel.GROUP)
            | ((ChatMessage.channel_type == ChatChannel.PRIVATE) & (ChatMessage.tenant_user_id == user.id))
        )
    messages = msgs_q.order_by(ChatMessage.created_at.asc()).all()

    notices = (
        db.query(Notice)
        .filter((Notice.building_id == building.id) | (Notice.building_id.is_(None)))
        .order_by(Notice.is_pinned.desc(), Notice.created_at.desc())
        .all()
    )

    return {
        "current_user_id": user.id,
        "building": serialize_building(building, admin_user),
        "users": [serialize_user(u) for u in building_users],
        "tenancies": [
            {
                "id": t.id,
                "user_id": t.user_id,
                "flat_number": t.flat_number,
                "members_count": t.members_count,
                "move_in_date": t.move_in_date,
                "move_out_date": t.move_out_date,
                "monthly_rent": t.monthly_rent,
                "is_active": t.is_active,
                "created_at": to_millis(t.created_at),
            }
            for t in tenancies
        ],
        "invoices": [
            {
                "id": inv.id,
                "tenancy_id": inv.tenancy_id,
                "month": inv.month,
                "amount_due": inv.amount_due,
                "due_date": inv.due_date,
                "created_at": to_millis(inv.created_at),
            }
            for inv in invoices
        ],
        "line_items": [
            {
                "id": li.id,
                "invoice_id": li.invoice_id,
                "label": li.label,
                "amount": li.amount,
            }
            for li in line_items
        ],
        "payments": [
            {
                "id": p.id,
                "invoice_id": p.invoice_id,
                "amount": p.amount,
                "method": p.method.value,
                "status": p.status.value,
                "sender_phone": p.sender_phone or "",
                "transaction_ref": p.transaction_ref or "",
                "recorded_by_user_id": p.recorded_by_user_id,
                "reversed_payment_id": p.reversed_payment_id,
                "reversal_reason": p.reversal_reason,
                "created_at": to_millis(p.created_at),
            }
            for p in payments
        ],
        "messages": [
            {
                "id": m.id,
                "channel_type": m.channel_type.value,
                "tenant_user_id": m.tenant_user_id,
                "sender_user_id": m.sender_user_id,
                "sender_name": m.sender_name,
                "sender_flat": m.sender_flat,
                "sender_role": m.sender_role.value,
                "content": m.content,
                "is_pinned": m.is_pinned,
                "is_read_by_admin": m.is_read_by_admin,
                "is_read_by_tenant": m.is_read_by_tenant,
                "created_at": to_millis(m.created_at),
            }
            for m in messages
        ],
        "notices": [
            {
                "id": n.id,
                "title": n.title,
                "body": n.body,
                "category": n.category,
                "created_by_user_id": n.created_by_user_id or (admin_user.id if admin_user else user.id),
                "is_pinned": bool(n.is_pinned),
                "created_at": to_millis(n.created_at),
            }
            for n in notices
        ],
    }


@app.put("/building/payment-accounts")
def update_payment_accounts(
    body: PaymentAccountsIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    building = _ensure_user_building(db, user)
    if body.building_name is not None and body.building_name.strip():
        building.name = body.building_name.strip()
    building.bkash_number = body.bkash_number.strip()
    building.bkash_type = body.bkash_type.strip() or "Personal"
    building.nagad_number = body.nagad_number.strip()
    building.nagad_type = body.nagad_type.strip() or "Personal"
    building.rocket_number = body.rocket_number.strip()
    building.rocket_type = body.rocket_type.strip() or "Personal"
    building.bank_details = body.bank_details.strip()
    db.commit()
    db.refresh(building)
    trigger_ws_broadcast(building.id, "payment_accounts_updated")
    return serialize_building(building, user)


def _ensure_invoice(db: Session, building_id: int, tenancy: Tenancy, month: str) -> bool:
    existing = (
        db.query(RentInvoice)
        .filter(RentInvoice.tenancy_id == tenancy.id, RentInvoice.month == month)
        .first()
    )
    if existing:
        return False
    inv = RentInvoice(
        building_id=building_id,
        tenancy_id=tenancy.id,
        month=month,
        amount_due=tenancy.monthly_rent,
        due_date=default_due_date(month),
    )
    db.add(inv)
    db.flush()
    db.add(
        RentLineItem(
            invoice_id=inv.id,
            label=f"Base Monthly Rent (Flat {tenancy.flat_number})",
            amount=tenancy.monthly_rent,
        )
    )
    return True


@app.post("/tenants")
def create_tenant(body: CreateTenantIn, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    require_admin(user)
    building = _ensure_user_building(db, user)
    phone = normalize_bd_phone(body.phone)
    if not is_valid_bd_phone(phone):
        raise HTTPException(status_code=400, detail="INVALID_PHONE")
    if len(body.password) < 4:
        raise HTTPException(status_code=400, detail="SHORT_PASSWORD")
    if db.query(User).filter(User.phone == phone).first():
        raise HTTPException(status_code=409, detail="Phone number already registered")

    tenant = User(
        building_id=building.id,
        full_name=body.full_name.strip(),
        phone=phone,
        password_hash=pwd_ctx.hash(body.password),
        role=UserRole.TENANT,
        is_active=True,
    )
    db.add(tenant)
    db.flush()

    tenancy = Tenancy(
        building_id=building.id,
        user_id=tenant.id,
        flat_number=body.flat_number.strip().upper(),
        members_count=max(1, body.members_count),
        move_in_date=body.move_in_date.strip() or today_iso(),
        monthly_rent=max(0, body.monthly_rent),
        is_active=True,
    )
    db.add(tenancy)
    db.flush()
    _ensure_invoice(db, building.id, tenancy, current_month())
    db.commit()
    trigger_ws_broadcast(building.id, "tenant_created")
    return {"status": "ok", "user_id": tenant.id, "tenancy_id": tenancy.id}


@app.put("/tenants/{tenancy_id}")
def update_tenant(
    tenancy_id: int,
    body: UpdateTenantIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    tenancy = db.get(Tenancy, tenancy_id)
    if not tenancy or tenancy.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Tenancy not found")
    target = db.get(User, tenancy.user_id)
    if not target:
        raise HTTPException(status_code=404, detail="User not found")

    phone = normalize_bd_phone(body.phone)
    if not is_valid_bd_phone(phone):
        raise HTTPException(status_code=400, detail="INVALID_PHONE")
    existing = db.query(User).filter(User.phone == phone).first()
    if existing and existing.id != target.id:
        raise HTTPException(status_code=409, detail="Phone already belongs to another user")

    target.full_name = body.full_name.strip()
    target.phone = phone
    tenancy.flat_number = body.flat_number.strip().upper()
    tenancy.members_count = max(1, body.members_count)
    if body.move_in_date.strip():
        tenancy.move_in_date = body.move_in_date.strip()
    tenancy.monthly_rent = max(0, body.monthly_rent)
    db.commit()
    trigger_ws_broadcast(user.building_id, "tenant_updated")
    return {"status": "ok"}


@app.post("/tenants/{tenant_user_id}/reset-password")
def reset_tenant_password(
    tenant_user_id: int,
    body: ResetPasswordIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    if len(body.new_password) < 4:
        raise HTTPException(status_code=400, detail="SHORT_PASSWORD")
    target = db.get(User, tenant_user_id)
    if not target or target.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Tenant not found")
    target.password_hash = pwd_ctx.hash(body.new_password)
    db.commit()
    return {"status": "ok"}


@app.post("/tenants/{tenancy_id}/end")
def end_tenancy(tenancy_id: int, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    require_admin(user)
    tenancy = db.get(Tenancy, tenancy_id)
    if not tenancy or tenancy.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Tenancy not found")
    target = db.get(User, tenancy.user_id)
    tenancy.is_active = False
    tenancy.move_out_date = today_iso()
    if target:
        target.is_active = False
    db.commit()
    trigger_ws_broadcast(user.building_id, "tenancy_ended")
    return {"status": "ok"}


@app.post("/rent/generate")
def generate_invoices(
    body: GenerateInvoicesIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    building = _ensure_user_building(db, user)
    active = (
        db.query(Tenancy)
        .filter(Tenancy.building_id == building.id, Tenancy.is_active.is_(True))
        .all()
    )
    created = 0
    for t in active:
        if _ensure_invoice(db, building.id, t, body.month):
            created += 1
    db.commit()
    if created > 0:
        trigger_ws_broadcast(building.id, "invoices_generated")
    return {"created_count": created}


@app.post("/rent/invoices/{invoice_id}/line-items")
def add_line_item(
    invoice_id: int,
    body: AddLineItemIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    inv = db.get(RentInvoice, invoice_id)
    if not inv or inv.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Invoice not found")
    if not body.label.strip() or body.amount <= 0:
        raise HTTPException(status_code=400, detail="Invalid label or amount")
    db.add(RentLineItem(invoice_id=invoice_id, label=body.label.strip(), amount=body.amount))
    db.flush()
    items = db.query(RentLineItem).filter(RentLineItem.invoice_id == invoice_id).all()
    inv.amount_due = sum(i.amount for i in items)
    db.commit()
    trigger_ws_broadcast(user.building_id, "invoice_updated")
    return {"status": "ok"}


@app.put("/rent/invoices/{invoice_id}")
def update_invoice(
    invoice_id: int,
    body: UpdateInvoiceIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    inv = db.get(RentInvoice, invoice_id)
    if not inv or inv.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Invoice not found")
    if body.amount_due < 0:
        raise HTTPException(status_code=400, detail="Amount cannot be negative")

    items = db.query(RentLineItem).filter(RentLineItem.invoice_id == invoice_id).all()
    if len(items) == 1:
        items[0].amount = body.amount_due
    elif len(items) > 1:
        diff = body.amount_due - sum(i.amount for i in items)
        if diff != 0:
            adj = next((i for i in reversed(items) if i.label == "Manual Adjustment"), None)
            if adj:
                adj.amount += diff
            else:
                db.add(RentLineItem(invoice_id=invoice_id, label="Manual Adjustment", amount=diff))
    else:
        db.add(RentLineItem(invoice_id=invoice_id, label="Rent Amount", amount=body.amount_due))

    inv.amount_due = body.amount_due
    if body.due_date and body.due_date.strip():
        inv.due_date = body.due_date.strip()
    db.commit()
    trigger_ws_broadcast(user.building_id, "invoice_updated")
    return {"status": "ok"}


GENERIC_TRX_PLACEHOLDERS = {"CASH", "BKASH", "NAGAD", "ROCKET", "BANK"}


def _process_payment_submission(
    db: Session,
    inv: RentInvoice,
    user: User,
    amount: int,
    method: PaymentMethod,
    transaction_ref: str,
    sender_phone: str,
    client_request_id: Optional[str],
) -> dict:
    # Row-level lock on invoice serializes concurrent payment requests on Postgres
    locked_inv = db.query(RentInvoice).filter(RentInvoice.id == inv.id).with_for_update().first()
    if not locked_inv:
        raise HTTPException(status_code=404, detail="Invoice not found")
    if amount <= 0:
        raise HTTPException(status_code=400, detail="Amount must be positive")

    is_admin = user.role == UserRole.ADMIN
    if not is_admin:
        tenancy = db.get(Tenancy, locked_inv.tenancy_id)
        if not tenancy or tenancy.user_id != user.id:
            raise HTTPException(status_code=403, detail="Forbidden")

    req_id = client_request_id.strip() if client_request_id else None
    if req_id:
        existing_by_req = (
            db.query(RentPayment)
            .filter(
                RentPayment.invoice_id == locked_inv.id,
                RentPayment.client_request_id == req_id,
            )
            .first()
        )
        if existing_by_req:
            return {"status": "ok", "payment_status": existing_by_req.status.value, "deduplicated": True}

    clean_trx = transaction_ref.strip().upper()
    if not is_admin and method != PaymentMethod.CASH:
        if len(clean_trx) < 4 or clean_trx in GENERIC_TRX_PLACEHOLDERS:
            raise HTTPException(status_code=400, detail="TRX_REQUIRED")

    if clean_trx and clean_trx not in GENERIC_TRX_PLACEHOLDERS:
        duplicate_trx = (
            db.query(RentPayment)
            .join(RentInvoice, RentPayment.invoice_id == RentInvoice.id)
            .filter(
                RentInvoice.building_id == locked_inv.building_id,
                RentPayment.amount > 0,
                RentPayment.status != PaymentStatus.REJECTED,
                func.upper(func.trim(RentPayment.transaction_ref)) == clean_trx,
            )
            .first()
        )
        if duplicate_trx:
            raise HTTPException(status_code=409, detail="TRX_ALREADY_USED")

    # Deduplicate rapid repeat identical submissions within 30s (e.g. double-taps / retries)
    cutoff = datetime.now(timezone.utc) - timedelta(seconds=30)
    final_trx = clean_trx if clean_trx else method.value
    rapid_dup = (
        db.query(RentPayment)
        .filter(
            RentPayment.invoice_id == locked_inv.id,
            RentPayment.recorded_by_user_id == user.id,
            RentPayment.amount == amount,
            RentPayment.method == method,
            RentPayment.status != PaymentStatus.REJECTED,
            func.upper(func.trim(RentPayment.transaction_ref)) == final_trx,
            RentPayment.created_at >= cutoff,
        )
        .first()
    )
    if rapid_dup:
        return {"status": "ok", "payment_status": rapid_dup.status.value, "deduplicated": True}

    p = RentPayment(
        invoice_id=locked_inv.id,
        amount=amount,
        method=method,
        status=PaymentStatus.VERIFIED if is_admin else PaymentStatus.PENDING,
        sender_phone=sender_phone.strip(),
        transaction_ref=final_trx,
        recorded_by_user_id=user.id,
        client_request_id=req_id,
    )
    db.add(p)
    db.commit()
    trigger_ws_broadcast(user.building_id, "payment_updated")
    return {"status": "ok", "payment_status": p.status.value}


@app.post("/rent/invoices/{invoice_id}/payments")
def record_or_submit_payment(
    invoice_id: int,
    body: CreatePaymentIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    inv = db.get(RentInvoice, invoice_id)
    if not inv or inv.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Invoice not found")
    return _process_payment_submission(
        db=db,
        inv=inv,
        user=user,
        amount=body.amount,
        method=body.method,
        transaction_ref=body.transaction_ref,
        sender_phone=body.sender_phone,
        client_request_id=body.client_request_id,
    )


@app.post("/rent/self-pay")
def member_self_pay(
    body: SelfPayIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    building = _ensure_user_building(db, user)
    tenancy = (
        db.query(Tenancy)
        .filter(Tenancy.building_id == building.id, Tenancy.user_id == user.id)
        .order_by(Tenancy.is_active.desc(), Tenancy.created_at.desc())
        .with_for_update()
        .first()
    )
    if not tenancy:
        raise HTTPException(status_code=404, detail="Active tenancy not found")
    target_month = body.month.strip() or current_month()
    _ensure_invoice(db, building.id, tenancy, target_month)
    db.flush()
    inv = (
        db.query(RentInvoice)
        .filter(RentInvoice.tenancy_id == tenancy.id, RentInvoice.month == target_month)
        .first()
    )
    if not inv:
        raise HTTPException(status_code=500, detail="Could not prepare monthly invoice")
    return _process_payment_submission(
        db=db,
        inv=inv,
        user=user,
        amount=body.amount,
        method=body.method,
        transaction_ref=body.transaction_ref,
        sender_phone=body.sender_phone,
        client_request_id=body.client_request_id,
    )


@app.post("/rent/payments/{payment_id}/approve")
def approve_payment(payment_id: int, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    require_admin(user)
    p = db.get(RentPayment, payment_id)
    if not p:
        raise HTTPException(status_code=404, detail="Payment not found")
    inv = db.get(RentInvoice, p.invoice_id)
    if not inv or inv.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Payment not found")
    p.status = PaymentStatus.VERIFIED
    db.commit()
    trigger_ws_broadcast(user.building_id, "payment_approved")
    return {"status": "ok"}


@app.post("/rent/payments/{payment_id}/reject")
def reject_payment(
    payment_id: int,
    body: ReasonIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    p = db.get(RentPayment, payment_id)
    if not p:
        raise HTTPException(status_code=404, detail="Payment not found")
    inv = db.get(RentInvoice, p.invoice_id)
    if not inv or inv.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Payment not found")
    p.status = PaymentStatus.REJECTED
    p.reversal_reason = body.reason.strip() or "Rejected by Admin"
    db.commit()
    trigger_ws_broadcast(user.building_id, "payment_rejected")
    return {"status": "ok"}


@app.post("/rent/payments/{payment_id}/reverse")
def reverse_payment(
    payment_id: int,
    body: ReasonIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    if not body.reason.strip():
        raise HTTPException(status_code=400, detail="Reversal reason is required")
    orig = db.get(RentPayment, payment_id)
    if not orig:
        raise HTTPException(status_code=404, detail="Payment not found")
    inv = db.get(RentInvoice, orig.invoice_id)
    if not inv or inv.building_id != user.building_id:
        raise HTTPException(status_code=404, detail="Payment not found")
    if orig.amount <= 0 or orig.reversed_payment_id is not None:
        raise HTTPException(status_code=400, detail="Cannot reverse a reversal entry")
    if db.query(RentPayment).filter(RentPayment.reversed_payment_id == payment_id).count() > 0:
        raise HTTPException(status_code=400, detail="Already reversed")

    rev = RentPayment(
        invoice_id=orig.invoice_id,
        amount=-orig.amount,
        method=orig.method,
        status=PaymentStatus.VERIFIED,
        sender_phone=orig.sender_phone,
        transaction_ref=f"REV-{orig.transaction_ref}",
        recorded_by_user_id=user.id,
        reversed_payment_id=orig.id,
        reversal_reason=body.reason.strip(),
    )
    db.add(rev)
    db.commit()
    trigger_ws_broadcast(user.building_id, "payment_reversed")
    return {"status": "ok"}


@app.post("/chat/messages")
def send_message(body: CreateMessageIn, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    text_body = body.content.strip()
    if not text_body:
        raise HTTPException(status_code=400, detail="Empty message")
    building = _ensure_user_building(db, user)

    if body.channel_type == ChatChannel.GROUP:
        tenancy = (
            db.query(Tenancy)
            .filter(Tenancy.user_id == user.id)
            .order_by(Tenancy.is_active.desc(), Tenancy.created_at.desc())
            .first()
            if user.role == UserRole.TENANT else None
        )
        msg = ChatMessage(
            building_id=building.id,
            channel_type=ChatChannel.GROUP,
            tenant_user_id=None,
            sender_user_id=user.id,
            sender_name=user.full_name,
            sender_flat=tenancy.flat_number if tenancy else None,
            sender_role=user.role,
            content=text_body,
            is_read_by_admin=True,
            is_read_by_tenant=True,
        )
    else:
        target_tenant_id = user.id if user.role == UserRole.TENANT else body.tenant_user_id
        if not target_tenant_id:
            raise HTTPException(status_code=400, detail="Recipient required")
        if user.role == UserRole.TENANT and target_tenant_id != user.id:
            raise HTTPException(status_code=403, detail="Cannot message other tenants privately")
        target = db.get(User, target_tenant_id)
        if not target or target.building_id != building.id:
            raise HTTPException(status_code=404, detail="Recipient not found")
        tenancy = (
            db.query(Tenancy)
            .filter(Tenancy.user_id == target_tenant_id)
            .order_by(Tenancy.is_active.desc(), Tenancy.created_at.desc())
            .first()
        )
        msg = ChatMessage(
            building_id=building.id,
            channel_type=ChatChannel.PRIVATE,
            tenant_user_id=target_tenant_id,
            sender_user_id=user.id,
            sender_name=user.full_name,
            sender_flat=tenancy.flat_number if (tenancy and user.role == UserRole.TENANT) else None,
            sender_role=user.role,
            content=text_body,
            is_read_by_admin=(user.role == UserRole.ADMIN),
            is_read_by_tenant=(user.role == UserRole.TENANT),
        )
    db.add(msg)
    db.commit()
    trigger_ws_broadcast(building.id, "new_message")
    return {"status": "ok"}


@app.post("/chat/messages/{message_id}/pin")
def pin_message(
    message_id: int,
    body: PinMessageIn,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    require_admin(user)
    building = _ensure_user_building(db, user)
    db.query(ChatMessage).filter(
        ChatMessage.building_id == building.id,
        ChatMessage.channel_type == ChatChannel.GROUP,
    ).update({"is_pinned": False})
    if body.pinned:
        msg = db.get(ChatMessage, message_id)
        if msg and msg.building_id == building.id:
            msg.is_pinned = True
    db.commit()
    trigger_ws_broadcast(building.id, "message_pinned")
    return {"status": "ok"}


@app.post("/chat/private/{tenant_user_id}/read")
def mark_thread_read(
    tenant_user_id: int,
    user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
):
    building = _ensure_user_building(db, user)
    q = db.query(ChatMessage).filter(
        ChatMessage.building_id == building.id,
        ChatMessage.channel_type == ChatChannel.PRIVATE,
        ChatMessage.tenant_user_id == tenant_user_id,
    )
    if user.role == UserRole.ADMIN:
        q.update({"is_read_by_admin": True})
    elif user.id == tenant_user_id:
        q.update({"is_read_by_tenant": True})
    db.commit()
    return {"status": "ok"}


@app.post("/notices")
def create_notice(body: CreateNoticeIn, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    require_admin(user)
    building = _ensure_user_building(db, user)
    if not body.title.strip() or not body.body.strip():
        raise HTTPException(status_code=400, detail="Title and details are required")
    notice = Notice(
        building_id=building.id,
        title=body.title.strip(),
        body=body.body.strip(),
        category=body.category.value,
        created_by_user_id=user.id,
        is_pinned=body.is_pinned,
    )
    db.add(notice)
    db.commit()
    trigger_ws_broadcast(building.id, "notice_created")
    return {"status": "ok"}


@app.delete("/notices/{notice_id}")
def delete_notice(notice_id: int, user: User = Depends(get_current_user), db: Session = Depends(get_db)):
    require_admin(user)
    n = db.get(Notice, notice_id)
    if n and (n.building_id is None or n.building_id == user.building_id):
        db.delete(n)
        db.commit()
        trigger_ws_broadcast(user.building_id, "notice_deleted")
    return {"status": "ok"}


@app.websocket("/ws/chat")
async def chat_ws(ws: WebSocket, token: Optional[str] = None):
    if not token:
        await ws.close(code=1008)
        return
    try:
        payload = jwt.decode(token, JWT_SECRET, algorithms=[JWT_ALG])
        uid = int(payload["sub"])
    except (JWTError, KeyError, ValueError):
        await ws.close(code=1008)
        return
    with SessionLocal() as db:
        user = db.get(User, uid)
        if not user or not user.is_active:
            await ws.close(code=1008)
            return
        building = _ensure_user_building(db, user)
        building_id = building.id

    await ws_manager.connect(building_id, ws)
    try:
        while True:
            await ws.receive_text()
            await ws_manager.broadcast_sync(building_id, "sync")
    except WebSocketDisconnect:
        ws_manager.disconnect(building_id, ws)
