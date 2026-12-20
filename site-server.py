#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
GZL 官网 + GZL 账号 / 钢铁战役在线数据服务
单文件、仅依赖 Python 3 标准库（http.server + sqlite3 + smtplib）。
默认监听 0.0.0.0:25565，同时提供静态网站与 /api/* 接口。

用法：
    python3 server.py --config config.json
依赖：Python 3.9+；无需 pip 安装第三方库。
"""
from __future__ import annotations

import argparse
import hashlib
import hmac
import json
import mimetypes
import os
import re
import secrets
import smtplib
import sqlite3
import sys
import threading
import time
import traceback
import urllib.parse
from email.message import EmailMessage
from email.utils import formataddr
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

VERSION = "1.0.0"
SERVER_DIR = os.path.dirname(os.path.abspath(__file__))
EMAIL_RE = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")
# 用户名：2–20 位中文 / 字母 / 数字 / 下划线 / 短横线（大小写不敏感唯一）
USERNAME_RE = re.compile(r"^[A-Za-z0-9_\-\u4e00-\u9fff]{2,20}$")
PURPOSES = {"register", "reset", "change_email", "change_password"}

# 常见邮箱的 SMTP 发信配置（provider=auto 时按发件邮箱域名自动识别；收件人邮箱不受限制）
SMTP_PROVIDERS = {
    "qq":      {"host": "smtp.qq.com",            "port": 465, "ssl": True,  "starttls": False},
    "163":     {"host": "smtp.163.com",           "port": 465, "ssl": True,  "starttls": False},
    "126":     {"host": "smtp.126.com",           "port": 465, "ssl": True,  "starttls": False},
    "yeah":    {"host": "smtp.yeah.net",          "port": 465, "ssl": True,  "starttls": False},
    "188":     {"host": "smtp.188.com",           "port": 465, "ssl": True,  "starttls": False},
    "gmail":   {"host": "smtp.gmail.com",         "port": 587, "ssl": False, "starttls": True},
    "outlook": {"host": "smtp-mail.outlook.com",  "port": 587, "ssl": False, "starttls": True},
    "icloud":  {"host": "smtp.mail.me.com",       "port": 587, "ssl": False, "starttls": True},
    "yahoo":   {"host": "smtp.mail.yahoo.com",    "port": 465, "ssl": True,  "starttls": False},
}
SMTP_DOMAIN_MAP = {
    "qq.com": "qq", "foxmail.com": "qq", "vip.qq.com": "qq",
    "163.com": "163", "126.com": "126", "yeah.net": "yeah", "188.com": "188",
    "gmail.com": "gmail", "googlemail.com": "gmail",
    "outlook.com": "outlook", "hotmail.com": "outlook", "live.com": "outlook", "msn.com": "outlook",
    "icloud.com": "icloud", "me.com": "icloud", "mac.com": "icloud",
    "yahoo.com": "yahoo", "ymail.com": "yahoo",
}


def resolve_smtp(cfg):
    """把 config.smtp 解析成实际可连接的 SMTP 参数；支持任意邮箱/自定义 SMTP。"""
    out = dict(cfg or {})
    username = str(out.get("username") or "").strip()
    domain = username.rsplit("@", 1)[-1].lower() if "@" in username else ""
    provider = str(out.get("provider") or "auto").strip().lower()
    host = str(out.get("host") or "").strip()
    if provider == "auto":
        provider = SMTP_DOMAIN_MAP.get(domain, "custom")
    if provider in SMTP_PROVIDERS and (not host or host == "auto"):
        preset = SMTP_PROVIDERS[provider]
        out["host"] = preset["host"]
        out["port"] = preset["port"]
        out["ssl"] = preset["ssl"]
        out["starttls"] = preset["starttls"]
    if not out.get("from"):
        out["from"] = username
    return out
CODE_TTL = 600
SESSION_DAYS_DEFAULT = 30
PBKDF2_ITER = 200_000

CONFIG = {}
SITE_DIR = ""
DATA_DIR = ""
DB_PATH = ""
SECRET = b""
DB_LOCK = threading.Lock()
RATE_LOCK = threading.Lock()
RATE = {}  # key -> [timestamps]
LOGIN_FAIL = {}  # key -> [timestamps]

DEFAULT_CONFIG = {
    "bind": "0.0.0.0",
    "port": 25565,
    "site_dir": "..",
    "data_dir": "data",
    "base_url": "",
    "dev_mode": False,
    "cookie_secure": False,
    "session_days": SESSION_DAYS_DEFAULT,
    "game_api_key": "CHANGE-ME-GAME-KEY",
    "smtp": {
        "provider": "auto",
        "host": "",
        "port": 465,
        "ssl": True,
        "starttls": False,
        "username": "",
        "password": "",
        "from": ""
    },
    "gateway": {
        "enabled": True,
        "client_attest_secret": "CHANGE-ME-GZL-ATTEST-SECRET",
        "allowed_build_hashes": [],
        "session_minutes": 180,
        "max_kills_per_battle": 80,
        # 旧版接口（客户端直接写资产 / 用 game_api_key 登录）：默认关闭，只允许走签名网关
        "legacy_game_api": False
    }
}


def log(*a):
    print(time.strftime("[%Y-%m-%d %H:%M:%S]"), *a, flush=True)


def load_config(path):
    global CONFIG, SITE_DIR, DATA_DIR, DB_PATH, SECRET
    cfg = json.loads(json.dumps(DEFAULT_CONFIG))
    if path and os.path.exists(path):
        with open(path, "r", encoding="utf-8") as f:
            user = json.load(f)
        for k, v in user.items():
            if k in ("smtp", "gateway") and isinstance(v, dict):
                cfg[k].update(v)
            elif k == "gateway" and not isinstance(v, dict):
                continue
            else:
                cfg[k] = v
    elif path:
        log("提示：未找到配置文件", path, "，使用默认配置（建议复制 config.example.json 为 config.json）")
    CONFIG = cfg
    base = os.path.dirname(os.path.abspath(path)) if path else SERVER_DIR
    SITE_DIR = os.path.realpath(os.path.join(base, cfg.get("site_dir", "..")))
    DATA_DIR = os.path.realpath(os.path.join(base, cfg.get("data_dir", "data")))
    os.makedirs(DATA_DIR, exist_ok=True)
    DB_PATH = os.path.join(DATA_DIR, "gzl.db")
    secret_file = os.path.join(DATA_DIR, "secret.key")
    if os.path.exists(secret_file):
        SECRET = open(secret_file, "rb").read().strip()
    else:
        SECRET = secrets.token_bytes(32)
        with open(secret_file, "wb") as f:
            f.write(SECRET)
        try:
            os.chmod(secret_file, 0o600)
        except OSError:
            pass
    load_catalog()
    return cfg


# ---------------- 数据库 ----------------
def db():
    conn = sqlite3.connect(DB_PATH, timeout=15)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    conn.execute("PRAGMA busy_timeout=15000")
    return conn


def init_db():
    with DB_LOCK, db() as conn:
        conn.executescript(
            """
            CREATE TABLE IF NOT EXISTS users (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              email TEXT NOT NULL UNIQUE COLLATE NOCASE,
              username TEXT COLLATE NOCASE,
              password_hash TEXT NOT NULL,
              created_at INTEGER NOT NULL,
              last_login_at INTEGER,
              email_updated_at INTEGER
            );
            CREATE TABLE IF NOT EXISTS sessions (
              token_hash TEXT PRIMARY KEY,
              user_id INTEGER NOT NULL,
              created_at INTEGER NOT NULL,
              expires_at INTEGER NOT NULL,
              ip TEXT,
              user_agent TEXT,
              FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
            );
            CREATE TABLE IF NOT EXISTS email_codes (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              email TEXT NOT NULL COLLATE NOCASE,
              purpose TEXT NOT NULL,
              salt TEXT NOT NULL,
              code_hash TEXT NOT NULL,
              expires_at INTEGER NOT NULL,
              used INTEGER NOT NULL DEFAULT 0,
              attempts INTEGER NOT NULL DEFAULT 0,
              created_at INTEGER NOT NULL,
              ip TEXT
            );
            CREATE INDEX IF NOT EXISTS idx_codes_email ON email_codes(email, purpose, created_at DESC);
            CREATE TABLE IF NOT EXISTS game_online (
              server_id TEXT PRIMARY KEY,
              payload TEXT NOT NULL,
              count INTEGER NOT NULL,
              updated_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS player_presence (
              account TEXT PRIMARY KEY COLLATE NOCASE,
              name TEXT,
              server_id TEXT,
              online INTEGER NOT NULL DEFAULT 0,
              updated_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS user_assets (
              user_id INTEGER PRIMARY KEY,
              rp INTEGER NOT NULL DEFAULT 0,
              sl INTEGER NOT NULL DEFAULT 0,
              unlocked TEXT NOT NULL DEFAULT '[]',
              battles INTEGER NOT NULL DEFAULT 0,
              wins INTEGER NOT NULL DEFAULT 0,
              team_kills INTEGER NOT NULL DEFAULT 0,
              deaths INTEGER NOT NULL DEFAULT 0,
              updated_at INTEGER NOT NULL
            );
            """
        )
        migrate_usernames(conn)


def migrate_usernames(conn):
    """老库迁移：补 username 列；老账号用邮箱前缀生成唯一用户名；建立大小写不敏感唯一索引。"""
    cols = [r["name"] for r in conn.execute("PRAGMA table_info(users)").fetchall()]
    if "username" not in cols:
        conn.execute("ALTER TABLE users ADD COLUMN username TEXT")
        cols.append("username")
    rows = conn.execute("SELECT id,email,username FROM users ORDER BY id").fetchall()
    used = set()
    for r in rows:
        u = (r["username"] or "").strip()
        if u:
            used.add(u.lower())
    for r in rows:
        u = (r["username"] or "").strip()
        if u and valid_username(u):
            continue
        base = re.sub(r"[^A-Za-z0-9_\-\u4e00-\u9fff]", "_", (r["email"] or "user").split("@")[0])[:16].strip("_")
        if len(base) < 2:
            base = "user" + (base or "")
        cand = base
        n = 1
        while cand.lower() in used:
            n += 1
            suffix = str(n)
            cand = (base[:max(1, 16 - len(suffix))] + suffix)
        used.add(cand.lower())
        conn.execute("UPDATE users SET username=? WHERE id=?", (cand, r["id"]))
    try:
        conn.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_users_username ON users(username COLLATE NOCASE)")
    except Exception as e:
        log("警告：创建用户名唯一索引失败：", repr(e))


# ---------------- 密码 / 验证码 ----------------
def hash_password(password, salt=None, iterations=PBKDF2_ITER):
    salt = salt or secrets.token_hex(16)
    h = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), bytes.fromhex(salt), iterations).hex()
    return f"pbkdf2_sha256${iterations}${salt}${h}"


def verify_password(password, stored):
    try:
        algo, iters, salt, h = stored.split("$")
        if algo != "pbkdf2_sha256":
            return False
        calc = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), bytes.fromhex(salt), int(iters)).hex()
        return hmac.compare_digest(calc, h)
    except Exception:
        return False


def norm_email(s):
    return (s or "").strip().lower()


def valid_email(s):
    return bool(s) and len(s) <= 254 and EMAIL_RE.match(s) is not None


def norm_username(s):
    return (s or "").strip() if isinstance(s, str) else ""


def valid_username(s):
    return isinstance(s, str) and USERNAME_RE.match(s.strip()) is not None


def find_user_by_ident(conn, ident):
    """按邮箱或用户名查账号（用户名大小写不敏感）；返回 id/username/email 或 None。"""
    ident = str(ident or "").strip()
    if not ident:
        return None
    if "@" in ident:
        return conn.execute("SELECT id,username,email FROM users WHERE email=?", (norm_email(ident),)).fetchone()
    return conn.execute("SELECT id,username,email FROM users WHERE username=? COLLATE NOCASE", (ident,)).fetchone()


def valid_password(s):
    return isinstance(s, str) and 8 <= len(s) <= 72


def code_hash(salt, email, purpose, code):
    return hashlib.sha256(f"{salt}|{email}|{purpose}|{code}".encode("utf-8")).hexdigest()


def rate_allow(key, limit, window):
    now = time.time()
    with RATE_LOCK:
        arr = [t for t in RATE.get(key, []) if now - t < window]
        if len(arr) >= limit:
            RATE[key] = arr
            return False
        arr.append(now)
        RATE[key] = arr
        return True


def login_blocked(key):
    now = time.time()
    with RATE_LOCK:
        arr = [t for t in LOGIN_FAIL.get(key, []) if now - t < 600]
        LOGIN_FAIL[key] = arr
        return len(arr) >= 12


def login_failed(key):
    with RATE_LOCK:
        LOGIN_FAIL.setdefault(key, []).append(time.time())


def login_success(key):
    with RATE_LOCK:
        LOGIN_FAIL.pop(key, None)


def issue_code(email, purpose, ip):
    now = int(time.time())
    with DB_LOCK, db() as conn:
        row = conn.execute(
            "SELECT created_at FROM email_codes WHERE email=? AND purpose=? ORDER BY id DESC LIMIT 1",
            (email, purpose),
        ).fetchone()
        if row and now - row["created_at"] < 60:
            return None, 60 - (now - row["created_at"])
        code = f"{secrets.randbelow(1000000):06d}"
        salt = secrets.token_hex(8)
        conn.execute(
            "INSERT INTO email_codes(email,purpose,salt,code_hash,expires_at,used,attempts,created_at,ip) VALUES(?,?,?,?,?,0,0,?,?)",
            (email, purpose, salt, code_hash(salt, email, purpose, code), now + CODE_TTL, now, ip),
        )
    return code, 0


def check_code(email, purpose, code, consume=True):
    """校验验证码；成功返回 (True, None)，失败返回 (False, 错误文案)。"""
    if not re.fullmatch(r"\d{6}", str(code or "")):
        return False, "验证码格式不正确"
    now = int(time.time())
    with DB_LOCK, db() as conn:
        row = conn.execute(
            "SELECT * FROM email_codes WHERE email=? AND purpose=? AND used=0 ORDER BY id DESC LIMIT 1",
            (email, purpose),
        ).fetchone()
        if not row:
            return False, "验证码不存在或已失效，请重新获取"
        if row["expires_at"] < now:
            conn.execute("UPDATE email_codes SET used=1 WHERE id=?", (row["id"],))
            return False, "验证码已过期，请重新获取"
        if row["attempts"] >= 6:
            conn.execute("UPDATE email_codes SET used=1 WHERE id=?", (row["id"],))
            return False, "尝试次数过多，请重新获取验证码"
        if not hmac.compare_digest(row["code_hash"], code_hash(row["salt"], email, purpose, str(code))):
            conn.execute("UPDATE email_codes SET attempts=attempts+1 WHERE id=?", (row["id"],))
            return False, "验证码错误"
        if consume:
            conn.execute("UPDATE email_codes SET used=1 WHERE id=?", (row["id"],))
    return True, None


PURPOSE_TEXT = {
    "register": ("注册 GZL 账号", "你的 GZL 账号注册验证码是：{code}（10 分钟内有效）。"),
    "reset": ("重置 GZL 账号密码", "你的 GZL 账号密码重置验证码是：{code}（10 分钟内有效）。"),
    "change_email": ("更换绑定邮箱", "你正在把 GZL 账号绑定邮箱更换为新邮箱，验证码是：{code}（10 分钟内有效）。"),
    "change_password": ("更换 GZL 账号密码", "你正在更换 GZL 账号密码，验证码是：{code}（10 分钟内有效）。"),
}


def send_mail(email, purpose, code):
    title, tpl = PURPOSE_TEXT[purpose]
    body = tpl.format(code=code) + "\n\n如果这不是你本人的操作，请忽略本邮件并尽快检查账号安全。\n—— GZL"
    smtp = resolve_smtp(CONFIG.get("smtp", {}))
    if not smtp.get("host") or not smtp.get("username") or not smtp.get("password"):
        # 注意：验证码只应发送到邮箱。dev_mode 仅用于本地离线调试，且只把验证码写进服务器日志，
        # 绝不通过接口/页面返回验证码。
        if CONFIG.get("dev_mode", False):
            log(f"[DEV-ONLY] 验证码 {email} / {purpose}: {code}（仅写入服务器日志，未发邮件）")
            try:
                with open(os.path.join(DATA_DIR, "dev_codes.log"), "a", encoding="utf-8") as f:
                    f.write(f"{time.strftime('%Y-%m-%d %H:%M:%S')}\t{purpose}\t{email}\t{code}\n")
            except OSError:
                pass
            return {"dev": True}
        raise RuntimeError("邮件服务尚未配置：请在 server/config.json 的 smtp 填入发件邮箱与 SMTP 授权码后重启服务（验证码会发送到用户邮箱）")
    msg = EmailMessage()
    msg["Subject"] = f"[GZL] {title}验证码 {code}"
    msg["From"] = smtp.get("from") or smtp.get("username")
    msg["To"] = email
    msg.set_content(body)
    try:
        if smtp.get("ssl", True):
            s = smtplib.SMTP_SSL(smtp["host"], int(smtp.get("port", 465)), timeout=20)
        else:
            s = smtplib.SMTP(smtp["host"], int(smtp.get("port", 587)), timeout=20)
            if smtp.get("starttls", True):
                s.starttls()
        try:
            s.login(smtp["username"], smtp["password"])
            s.send_message(msg)
        finally:
            try:
                s.quit()
            except Exception:
                pass
    except Exception as e:
        log("[mail error]", repr(e))
        raise RuntimeError("验证码发送失败：请检查 SMTP 配置（发件邮箱、授权码/应用密码、服务器地址），详情见服务器日志")
    return {"dev": False}


# ---------------- 会话 ----------------
def hash_token(token):
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def create_session(user_id, ip, ua):
    token = secrets.token_urlsafe(32)
    now = int(time.time())
    exp = now + int(CONFIG.get("session_days", SESSION_DAYS_DEFAULT)) * 86400
    with DB_LOCK, db() as conn:
        conn.execute(
            "INSERT INTO sessions(token_hash,user_id,created_at,expires_at,ip,user_agent) VALUES(?,?,?,?,?,?)",
            (hash_token(token), user_id, now, exp, ip, (ua or "")[:256]),
        )
    return token, exp


def get_session_user(handler):
    token = None
    raw = handler.headers.get("Cookie")
    if raw:
        try:
            c = SimpleCookie()
            c.load(raw)
            if "gzl_session" in c:
                token = c["gzl_session"].value
        except Exception:
            token = None
    if not token:
        return None, None
    now = int(time.time())
    with DB_LOCK, db() as conn:
        row = conn.execute(
            "SELECT s.token_hash, s.expires_at, u.id, u.username, u.email, u.created_at, u.last_login_at, u.email_updated_at "
            "FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=?",
            (hash_token(token),),
        ).fetchone()
        if not row:
            return None, None
        if row["expires_at"] < now:
            conn.execute("DELETE FROM sessions WHERE token_hash=?", (row["token_hash"],))
            return None, None
    return {"id": row["id"], "username": row["username"], "email": row["email"], "createdAt": row["created_at"],
            "lastLoginAt": row["last_login_at"], "emailUpdatedAt": row["email_updated_at"]}, token


def cookie_header(token, exp, clear=False):
    max_age = 0 if clear else max(0, exp - int(time.time()))
    val = "" if clear else token
    parts = [f"gzl_session={val}", "Path=/", "HttpOnly", "SameSite=Lax", f"Max-Age={max_age}"]
    if CONFIG.get("cookie_secure"):
        parts.append("Secure")
    return "; ".join(parts)


def user_public(u):
    return {
        "id": u["id"],
        "username": u.get("username"),
        "email": u["email"],
        "createdAt": u["createdAt"],
        "lastLoginAt": u.get("lastLoginAt"),
        "emailUpdatedAt": u.get("emailUpdatedAt"),
    }


def mask_email(email):
    try:
        name, dom = email.split("@", 1)
        if len(name) <= 2:
            n = name[0] + "*"
        else:
            n = name[0] + "*" * (len(name) - 2) + name[-1]
        return f"{n}@{dom}"
    except Exception:
        return "***"


# ---------------- 游戏在线数据 ----------------
STALE_ONLINE = 120

# 钢铁战役账号资产默认值（GZL 账号首次读取资产时）：研发点 / 银币 / 每条线的第一辆开线载具
STARTER_UNLOCKED = [
    "dragonrise_reforge_ywzj:m3stuart",   # 主战坦克线第一辆：M3斯图亚特
    "dragonrise_reforge_ywzj:wlhgzu23",   # 防空线第一辆：五菱宏光ZU-23
    "dragonrise_reforge_ywzj:fav_a",      # 支援线第一辆：FAV-A
    "dragonrise_reforge_ywzj:camel",      # 战机线第一辆：Camel
    # 直升机线不送开线载具（第一辆 AH-1Z 需要自己研发）
]
DEFAULT_ASSETS = {
    "rp": 2000, "sl": 6000, "unlocked": STARTER_UNLOCKED,
    "battles": 0, "wins": 0, "teamKills": 0, "deaths": 0,
}


def game_report_online(body):
    server_id = str(body.get("server") or "steel-battle")[:64]
    players = body.get("players")
    if players is None:
        players = []
    if not isinstance(players, list):
        raise ValueError("players 必须是数组")
    clean = []
    seen = set()
    for p in players[:500]:
        if not isinstance(p, dict):
            continue
        email = norm_email(p.get("email") or p.get("account") or "")
        name = str(p.get("name") or (email.split("@")[0] if email else "player"))[:64]
        uuid = str(p.get("uuid") or "")[:64] or None
        key = (email or name).lower()
        if key in seen:
            continue
        seen.add(key)
        clean.append({"email": email or None, "name": name, "uuid": uuid})
    now = int(time.time())
    with DB_LOCK, db() as conn:
        conn.execute(
            "INSERT INTO game_online(server_id,payload,count,updated_at) VALUES(?,?,?,?) "
            "ON CONFLICT(server_id) DO UPDATE SET payload=excluded.payload,count=excluded.count,updated_at=excluded.updated_at",
            (server_id, json.dumps(clean, ensure_ascii=False), len(clean), now),
        )
        conn.execute("UPDATE player_presence SET online=0, updated_at=? WHERE server_id=?", (now, server_id))
        for p in clean:
            if not p["email"] and not p["name"]:
                continue
            acct = p["email"] or p["name"]
            conn.execute(
                "INSERT INTO player_presence(account,name,server_id,online,updated_at) VALUES(?,?,?,1,?) "
                "ON CONFLICT(account) DO UPDATE SET name=excluded.name,server_id=excluded.server_id,online=1,updated_at=excluded.updated_at",
                (acct, p["name"], server_id, now),
            )
        # 清理过旧快照
        conn.execute("DELETE FROM game_online WHERE updated_at < ?", (now - STALE_ONLINE * 4,))
    return {"ok": True, "count": len(clean), "updatedAt": now, "server": server_id}


def clamp_int(v, default=0):
    try:
        n = int(v)
    except Exception:
        return default
    return max(0, min(999_999_999, n))


def assets_public(row):
    if not row:
        return {"rp": DEFAULT_ASSETS["rp"], "sl": DEFAULT_ASSETS["sl"],
                "unlocked": list(DEFAULT_ASSETS["unlocked"]), "battles": 0, "wins": 0,
                "teamKills": 0, "deaths": 0, "updatedAt": None, "isNew": True}
    try:
        unlocked = json.loads(row["unlocked"]) if row["unlocked"] else []
    except Exception:
        unlocked = []
    if not isinstance(unlocked, list):
        unlocked = []
    return {"rp": int(row["rp"] or 0), "sl": int(row["sl"] or 0), "unlocked": unlocked,
            "battles": int(row["battles"] or 0), "wins": int(row["wins"] or 0),
            "teamKills": int(row["team_kills"] or 0), "deaths": int(row["deaths"] or 0),
            "updatedAt": row["updated_at"], "isNew": False}


def get_assets(conn, user_id):
    row = conn.execute("SELECT * FROM user_assets WHERE user_id=?", (user_id,)).fetchone()
    return assets_public(row)


def save_assets(conn, user_id, body, current=None):
    cur = current or get_assets(conn, user_id)
    rp = clamp_int(body.get("rp"), cur["rp"])
    sl = clamp_int(body.get("sl"), cur["sl"])
    raw_unlocked = body.get("unlocked")
    if isinstance(raw_unlocked, list):
        unlocked = []
        seen = set()
        for x in raw_unlocked:
            if isinstance(x, str):
                x = x.strip()[:120]
                if x and x not in seen:
                    seen.add(x)
                    unlocked.append(x)
        unlocked = unlocked[:500]
    else:
        unlocked = cur["unlocked"]
    battles = clamp_int(body.get("battles"), cur["battles"])
    wins = clamp_int(body.get("wins"), cur["wins"])
    team_kills = clamp_int(body.get("teamKills"), cur["teamKills"])
    deaths = clamp_int(body.get("deaths"), cur["deaths"])
    now = int(time.time())
    conn.execute(
        "INSERT INTO user_assets(user_id,rp,sl,unlocked,battles,wins,team_kills,deaths,updated_at) "
        "VALUES(?,?,?,?,?,?,?,?,?) "
        "ON CONFLICT(user_id) DO UPDATE SET rp=excluded.rp, sl=excluded.sl, unlocked=excluded.unlocked, "
        "battles=excluded.battles, wins=excluded.wins, team_kills=excluded.team_kills, deaths=excluded.deaths, updated_at=excluded.updated_at",
        (user_id, rp, sl, json.dumps(unlocked, ensure_ascii=False), battles, wins, team_kills, deaths, now),
    )
    return {"rp": rp, "sl": sl, "unlocked": unlocked, "battles": battles, "wins": wins,
            "teamKills": team_kills, "deaths": deaths, "updatedAt": now, "isNew": False}


def game_online_public():
    now = int(time.time())
    with DB_LOCK, db() as conn:
        rows = conn.execute(
            "SELECT server_id,payload,count,updated_at FROM game_online WHERE updated_at>=? ORDER BY updated_at DESC",
            (now - STALE_ONLINE,),
        ).fetchall()
    players = []
    seen = set()
    servers = []
    latest = 0
    for r in rows:
        servers.append({"server": r["server_id"], "count": r["count"], "updatedAt": r["updated_at"]})
        latest = max(latest, r["updated_at"])
        try:
            arr = json.loads(r["payload"])
        except Exception:
            arr = []
        for p in arr:
            email = p.get("email") or ""
            key = (email or p.get("name") or "").lower()
            if key in seen:
                continue
            seen.add(key)
            players.append({"name": p.get("name") or "player", "account": mask_email(email) if email else None})
    # 在线单机：网关登录/心跳会写 player_presence（server_id=gzl-gateway），这里合并进在线列表
    try:
        with DB_LOCK, db() as conn:
            pres = conn.execute(
                "SELECT account,name,updated_at FROM player_presence WHERE online=1 AND updated_at>=? ORDER BY updated_at DESC",
                (now - STALE_ONLINE,),
            ).fetchall()
        gw_count = 0
        gw_latest = 0
        for p in pres:
            email = p["account"] or ""
            key = email.lower()
            if not key or key in seen:
                continue
            seen.add(key)
            gw_count += 1
            gw_latest = max(gw_latest, p["updated_at"] or 0)
            players.append({"name": p["name"] or "player", "account": mask_email(email) if email else None})
        if gw_count:
            servers.insert(0, {"server": "gzl-gateway", "count": gw_count, "updatedAt": gw_latest})
            latest = max(latest, gw_latest)
    except Exception:
        pass
    return {"ok": True, "count": len(players), "players": players[:200], "servers": servers, "updatedAt": latest or None}



# ---------------- GZL 网关（在线单机 · 挑战-响应 + 请求签名） ----------------
# 设计目标：
#  1) 客户端不持有 game_api_key；登录用「密码派生密钥 + 挑战-响应」，密码不裸传；
#  2) 所有请求带 seq/nonce/ts + HMAC 签名，服务端防重放、严格顺序；响应同样签名；
#  3) 客户端只能发「动作」（击杀/误伤/研发/对局开始/结束），收益、扣款、研发校验、
#     资产变更全部由服务端计算并返回，旧版「客户端直接写 rp/sl/unlocked」接口默认关闭；
#  4) 客户端需带构建哈希 + 客户端证明（attest），脚本/普通 HTTP 客户端无法直接冒充。
GW_CTX_LOGIN = "gzl-login|"
GW_CTX_SESSION = "gzl-session|"
GW_CTX_LOGIN_OK = "gzl-login-ok|"
GW_CTX_ACTION = "gzl-action|"
GW_CTX_RESPONSE = "gzl-response|"
GW_CTX_ATTEST = "gzl-attest|"
GATEWAY = {"sessions": {}, "challenges": {}, "lock": threading.Lock()}
CATALOG = {"branches": [], "by_id": {}, "starters": []}
KILL_RP = 90
KILL_SL = 300
TEAMKILL_PENALTY = 600
END_BASE_RP, END_BASE_SL = 200, 800
END_WIN_RP, END_WIN_SL = 400, 1500
END_LOSE_RP, END_LOSE_SL = 100, 400
END_NODEATH_RP, END_NODEATH_SL = 100, 400


class GatewayError(Exception):
    def __init__(self, code, msg):
        super().__init__(msg)
        self.code = code


def gw_canon(obj):
    return json.dumps(obj, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def gw_sha_hex(data):
    return hashlib.sha256(data).hexdigest()


def gw_mac_hex(key, msg):
    if isinstance(msg, str):
        msg = msg.encode("utf-8")
    return hmac.new(key, msg, hashlib.sha256).hexdigest()


def gw_eq(a, b):
    try:
        return hmac.compare_digest(str(a or ""), str(b or ""))
    except Exception:
        return False


def gw_config():
    return CONFIG.get("gateway") or {}


def gw_parse_password_hash(stored):
    try:
        algo, iters, salt, h = str(stored).split("$")
        if algo != "pbkdf2_sha256":
            return None
        return int(iters), salt, bytes.fromhex(h)
    except Exception:
        return None


def load_catalog():
    """加载服务端载具目录（server/vehicles.json）；用于研发前置/价格校验与服务端开线载具。"""
    global CATALOG, KILL_RP, KILL_SL, TEAMKILL_PENALTY
    global END_BASE_RP, END_BASE_SL, END_WIN_RP, END_WIN_SL, END_LOSE_RP, END_LOSE_SL, END_NODEATH_RP, END_NODEATH_SL
    path = os.path.join(SERVER_DIR, "vehicles.json")
    try:
        data = json.load(open(path, "r", encoding="utf-8"))
        by_id = {}
        branches = []
        for b in data.get("branches", []):
            vs = b.get("vehicles") or []
            nb = {"key": b.get("key"), "mode": b.get("mode"), "name": b.get("name"),
                  "starter": bool(b.get("starter", True)), "vehicles": vs}
            for i, v in enumerate(vs):
                v["branchKey"] = nb["key"]
                v["branchName"] = nb["name"]
                v["mode"] = nb["mode"]
                v["row"] = i
                by_id[v["id"]] = v
            branches.append(nb)
        CATALOG = {"branches": branches, "by_id": by_id,
                   "starters": [b["vehicles"][0]["id"] for b in branches
                                if b.get("vehicles") and bool(b.get("starter", True))]}
        kills = data.get("kills") or {}
        KILL_RP = int(kills.get("rp", KILL_RP))
        KILL_SL = int(kills.get("sl", KILL_SL))
        TEAMKILL_PENALTY = int(kills.get("teamkillPenalty", TEAMKILL_PENALTY))
        end = data.get("endReward") or {}
        END_BASE_RP = int(end.get("baseRp", END_BASE_RP)); END_BASE_SL = int(end.get("baseSl", END_BASE_SL))
        END_WIN_RP = int(end.get("winRp", END_WIN_RP)); END_WIN_SL = int(end.get("winSl", END_WIN_SL))
        END_LOSE_RP = int(end.get("loseRp", END_LOSE_RP)); END_LOSE_SL = int(end.get("loseSl", END_LOSE_SL))
        END_NODEATH_RP = int(end.get("noDeathRp", END_NODEATH_RP)); END_NODEATH_SL = int(end.get("noDeathSl", END_NODEATH_SL))
        if CATALOG["starters"]:
            STARTER_UNLOCKED[:] = list(CATALOG["starters"])
            DEFAULT_ASSETS["unlocked"] = list(STARTER_UNLOCKED)
        log(f"载具目录已加载：{len(branches)} 条线 / {len(by_id)} 辆载具；开线载具 {len(CATALOG['starters'])} 辆")
    except Exception as e:
        CATALOG = {"branches": [], "by_id": {}, "starters": []}
        log("警告：载具目录 server/vehicles.json 加载失败，研发校验不可用：", repr(e))


def gw_cleanup_locked():
    now = int(time.time())
    for cid in list(GATEWAY["challenges"].keys()):
        if GATEWAY["challenges"][cid].get("expires_at", 0) < now:
            GATEWAY["challenges"].pop(cid, None)
    for sid in list(GATEWAY["sessions"].keys()):
        if GATEWAY["sessions"][sid].get("expires_at", 0) < now:
            GATEWAY["sessions"].pop(sid, None)


def gw_starter_list():
    return list(CATALOG.get("starters") or STARTER_UNLOCKED)


def gw_presence(conn, user_id, online):
    try:
        row = conn.execute("SELECT email, username FROM users WHERE id=?", (user_id,)).fetchone()
        if not row:
            return
        now = int(time.time())
        conn.execute(
            "INSERT INTO player_presence(account,name,server_id,online,updated_at) VALUES(?,?,?,?,?) "
            "ON CONFLICT(account) DO UPDATE SET name=excluded.name, server_id=excluded.server_id, online=excluded.online, updated_at=excluded.updated_at",
            (row["email"], row["username"] or row["email"].split("@")[0], "gzl-gateway", 1 if online else 0, now),
        )
    except Exception:
        pass


def gw_client_release():
    """当前客户端发布信息（server/client_version.json）；修改后无需重启服务即可生效。"""
    for pth in (os.path.join(SERVER_DIR, "client_version.json"), os.path.join(DATA_DIR, "client_version.json")):
        try:
            if os.path.isfile(pth):
                rel = json.load(open(pth, "r", encoding="utf-8"))
                if isinstance(rel, dict):
                    return rel
        except Exception:
            continue
    return {}


def gw_check_config():
    secret = str(gw_config().get("client_attest_secret") or "")
    allowed = [str(x).lower() for x in (gw_config().get("allowed_build_hashes") or [])]
    rel = gw_client_release()
    for x in [rel.get("buildHash")] + list(rel.get("allowedBuildHashes") or []):
        lx = str(x or "").strip().lower()
        if lx and lx not in allowed:
            allowed.append(lx)
    if not secret or secret.startswith("CHANGE-ME"):
        raise GatewayError(503, "服务端未配置 gateway.client_attest_secret")
    if not allowed:
        raise GatewayError(503, "服务端未配置 gateway.allowed_build_hashes")
    return secret.encode("utf-8"), allowed


def gw_account_row(conn, account):
    account = str(account or "").strip()
    if not account:
        return None
    return conn.execute(
        "SELECT * FROM users WHERE email=? OR username=? COLLATE NOCASE",
        (norm_email(account), account),
    ).fetchone()


def gateway_challenge(ip, body):
    secret, allowed = gw_check_config()  # 只校验配置存在，具体哈希在登录时校验
    account = str(body.get("account") or body.get("email") or body.get("username") or "").strip()
    client_nonce = str(body.get("clientNonce") or "").strip()
    build_hash = str(body.get("buildHash") or "").strip().lower()
    if not account or len(client_nonce) < 16 or not re.fullmatch(r"[0-9a-f]{64}", build_hash):
        raise GatewayError(400, "网关请求参数不正确")
    if not rate_allow("gw_challenge:" + ip, 60, 600):
        raise GatewayError(429, "请求过于频繁，请稍后再试")
    with DB_LOCK, db() as conn:
        row = gw_account_row(conn, account)
    if row:
        ph = gw_parse_password_hash(row["password_hash"])
        if ph:
            iters, salt, _key = ph
        else:
            iters, salt = PBKDF2_ITER, secrets.token_hex(16)
    else:
        iters, salt = PBKDF2_ITER, secrets.token_hex(16)
    cid = secrets.token_urlsafe(18)
    server_nonce = secrets.token_hex(16)
    now = int(time.time())
    with GATEWAY["lock"]:
        gw_cleanup_locked()
        GATEWAY["challenges"][cid] = {
            "user_id": row["id"] if row else None,
            "account": account,
            "client_nonce": client_nonce,
            "server_nonce": server_nonce,
            "build_hash": build_hash,
            "created_at": now,
            "expires_at": now + 120,
        }
    return {"ok": True, "challengeId": cid, "salt": salt, "iterations": iters,
            "serverNonce": server_nonce, "expiresAt": now + 120, "serverTime": now}


def gateway_login(ip, body):
    secret, allowed = gw_check_config()
    cid = str(body.get("challengeId") or "")
    account = str(body.get("account") or "").strip()
    build_hash = str(body.get("buildHash") or "").strip().lower()
    login_proof = str(body.get("loginProof") or "").strip().lower()
    attest = str(body.get("attest") or "").strip().lower()
    if not cid or not build_hash or len(login_proof) != 64 or len(attest) != 64:
        raise GatewayError(400, "登录参数不完整")
    if build_hash not in allowed:
        raise GatewayError(403, "客户端版本不被允许（构建哈希不在白名单），请更新客户端")
    with GATEWAY["lock"]:
        gw_cleanup_locked()
        ch = GATEWAY["challenges"].pop(cid, None)
    if not ch:
        raise GatewayError(400, "登录挑战已失效，请重试")
    now = int(time.time())
    if ch["expires_at"] < now:
        raise GatewayError(400, "登录挑战已过期，请重试")
    if account and account.lower() != str(ch["account"]).lower():
        raise GatewayError(400, "登录挑战与账号不匹配")
    if not gw_eq(ch["build_hash"], build_hash):
        raise GatewayError(400, "登录挑战与客户端版本不匹配")
    expect_attest = gw_mac_hex(secret, f"{GW_CTX_ATTEST}{cid}|{ch['client_nonce']}|{ch['server_nonce']}|{build_hash}")
    if not gw_eq(expect_attest, attest):
        raise GatewayError(403, "客户端证明校验失败")
    key = ip + "|gw:" + str(ch["account"]).lower()
    if login_blocked(key):
        raise GatewayError(429, "登录尝试过多，请 10 分钟后再试")
    if ch["user_id"] is None:
        login_failed(key)
        raise GatewayError(401, "账号或密码错误")
    with DB_LOCK, db() as conn:
        row = conn.execute("SELECT * FROM users WHERE id=?", (ch["user_id"],)).fetchone()
        if not row:
            raise GatewayError(401, "账号或密码错误")
        ph = gw_parse_password_hash(row["password_hash"])
        if not ph:
            raise GatewayError(401, "账号或密码错误")
        _iters, _salt, key_bytes = ph
        expect_proof = gw_mac_hex(key_bytes, f"{GW_CTX_LOGIN}{cid}|{ch['client_nonce']}|{ch['server_nonce']}|{build_hash}")
        if not gw_eq(expect_proof, login_proof):
            login_failed(key)
            raise GatewayError(401, "账号或密码错误")
        assets = get_assets(conn, row["id"])
        account_pub = user_public({"id": row["id"], "username": row["username"], "email": row["email"],
                                   "createdAt": row["created_at"], "lastLoginAt": row["last_login_at"],
                                   "emailUpdatedAt": row["email_updated_at"]})
        conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (now, row["id"]))
        gw_presence(conn, row["id"], True)
    login_success(key)
    sid = secrets.token_urlsafe(18)
    session_key = bytes.fromhex(gw_mac_hex(key_bytes, f"{GW_CTX_SESSION}{sid}|{ch['client_nonce']}|{ch['server_nonce']}|{build_hash}"))
    minutes = int(gw_config().get("session_minutes", 180))
    expires = now + max(15, minutes) * 60
    session = {
        "session_id": sid,
        "user_id": row["id"],
        "email": row["email"],
        "username": row["username"],
        "key": session_key,
        "key_hex": session_key.hex(),
        "build_hash": build_hash,
        "client_nonce": ch["client_nonce"],
        "server_nonce": ch["server_nonce"],
        "created_at": now,
        "expires_at": expires,
        "last_seq": 0,
        "last_nonce": None,
        "last_resp": None,
        "battle": None,
    }
    with GATEWAY["lock"]:
        GATEWAY["sessions"][sid] = session
    assets_sha = gw_sha_hex(gw_canon(assets).encode("utf-8"))
    server_proof = gw_mac_hex(session_key, f"{GW_CTX_LOGIN_OK}{sid}|{ch['client_nonce']}|{ch['server_nonce']}|{build_hash}|{expires}|{assets_sha}")
    return {"ok": True, "sessionId": sid, "clientNonce": ch["client_nonce"], "serverNonce": ch["server_nonce"],
            "buildHash": build_hash, "expiresAt": expires, "serverTime": now,
            "serverProof": server_proof, "account": account_pub, "assets": assets}


def gateway_launcher_login(ip, body):
    """启动器已用官网密码登录后，用 launcher session token 换取游戏网关会话，免去游戏内再次输入密码。
    仅接受 HTTPS；token 由 /api/auth/launcher/login 颁发，服务端校验会话有效性与构建哈希白名单。"""
    secret, allowed = gw_check_config()
    token = str(body.get("token") or "").strip()
    build_hash = str(body.get("buildHash") or "").strip().lower()
    client_nonce = str(body.get("clientNonce") or "").strip()
    if not token or len(token) < 16 or not re.fullmatch(r"[0-9a-f]{64}", build_hash):
        raise GatewayError(400, "启动器登录参数不完整")
    if not client_nonce:
        client_nonce = secrets.token_hex(16)
    if build_hash not in allowed:
        raise GatewayError(403, "客户端版本不被允许（构建哈希不在白名单），请更新客户端")
    if not rate_allow("gw_launcher:" + ip, 60, 600):
        raise GatewayError(429, "请求过于频繁，请稍后再试")
    now = int(time.time())
    with DB_LOCK, db() as conn:
        row = conn.execute(
            "SELECT s.expires_at AS sess_exp, u.* FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=?",
            (hash_token(token),),
        ).fetchone()
        if not row or row["sess_exp"] < now:
            raise GatewayError(401, "启动器登录已过期，请在启动器中重新登录")
        assets = get_assets(conn, row["id"])
        account_pub = user_public({"id": row["id"], "username": row["username"], "email": row["email"],
                                   "createdAt": row["created_at"], "lastLoginAt": now,
                                   "emailUpdatedAt": row["email_updated_at"]})
        conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (now, row["id"]))
        gw_presence(conn, row["id"], True)
    sid = secrets.token_urlsafe(18)
    session_key = secrets.token_bytes(32)
    minutes = int(gw_config().get("session_minutes", 180))
    expires = now + max(15, minutes) * 60
    server_nonce = secrets.token_hex(16)
    session = {
        "session_id": sid,
        "user_id": row["id"],
        "email": row["email"],
        "username": row["username"],
        "key": session_key,
        "key_hex": session_key.hex(),
        "build_hash": build_hash,
        "client_nonce": client_nonce,
        "server_nonce": server_nonce,
        "created_at": now,
        "expires_at": expires,
        "last_seq": 0,
        "last_nonce": None,
        "last_resp": None,
        "battle": None,
    }
    with GATEWAY["lock"]:
        gw_cleanup_locked()
        GATEWAY["sessions"][sid] = session
    return {"ok": True, "sessionId": sid, "sessionKey": session_key.hex(), "clientNonce": client_nonce,
            "serverNonce": server_nonce, "buildHash": build_hash, "expiresAt": expires, "serverTime": now,
            "account": account_pub, "assets": assets}


def gw_signed_response(session, seq, nonce, result, assets, now):
    body = {"ok": True, "seq": seq, "nonce": nonce, "serverTime": now, "result": result, "assets": assets}
    sig = gw_mac_hex(session["key"], f"{GW_CTX_RESPONSE}{session['session_id']}|{gw_sha_hex(gw_canon(body).encode('utf-8'))}")
    out = dict(body)
    out["sig"] = sig
    return out


def gw_action(ip, body):
    sid = str(body.get("sessionId") or "")
    action = str(body.get("action") or "")
    payload = body.get("payload") if isinstance(body.get("payload"), dict) else {}
    nonce = str(body.get("nonce") or "").strip().lower()
    sig = str(body.get("sig") or "").strip().lower()
    try:
        seq = int(body.get("seq"))
        ts = int(body.get("ts"))
    except Exception:
        raise GatewayError(400, "网关请求参数不正确")
    if not sid or not action or len(nonce) < 16 or len(sig) != 64:
        raise GatewayError(400, "网关请求参数不正确")
    now = int(time.time())
    if abs(now - ts) > 180:
        raise GatewayError(401, "请求时间戳超出允许范围（请检查系统时间）")
    with GATEWAY["lock"]:
        gw_cleanup_locked()
        session = GATEWAY["sessions"].get(sid)
        if not session:
            raise GatewayError(401, "登录会话不存在或已失效，请重新登录")
        if session["expires_at"] < now:
            GATEWAY["sessions"].pop(sid, None)
            raise GatewayError(401, "登录会话已过期，请重新登录")
        if not rate_allow("gw:" + sid, 180, 60):
            raise GatewayError(429, "操作过于频繁，请稍后再试")
        expect_sig = gw_mac_hex(session["key"], f"{GW_CTX_ACTION}{sid}|{seq}|{nonce}|{ts}|{action}|{gw_sha_hex(gw_canon(payload).encode('utf-8'))}")
        if not gw_eq(expect_sig, sig):
            raise GatewayError(403, "请求签名校验失败")
        # 重试幂等：同一 seq+nonce 返回缓存响应
        if seq == session["last_seq"] and nonce == session["last_nonce"] and session.get("last_resp") is not None:
            return session["last_resp"]
        if seq != session["last_seq"] + 1:
            raise GatewayError(409, "请求序号不同步，请重新同步")
        with DB_LOCK, db() as conn:
            result, assets = gw_action_impl(conn, session, action, payload)
            gw_presence(conn, session["user_id"], True)
        resp = gw_signed_response(session, seq, nonce, result, assets, now)
        session["last_seq"] = seq
        session["last_nonce"] = nonce
        session["last_resp"] = resp
        if action == "logout":
            GATEWAY["sessions"].pop(sid, None)
            with DB_LOCK, db() as conn:
                gw_presence(conn, session["user_id"], False)
    return resp


# ---------- 收益规则（服务端唯一结算） ----------
# 研发点/银币基础值随出击载具权重（BR）线性提高；
# 胜负增益对「击杀 + 参战 + 零阵亡」基础收益整体相乘（胜利 ×2.0，战败/平局 ×1.2）；
# 友军误伤扣款在增益后单独扣除；未结束逃离/替换/超时则撤销本局全部击杀收益（保留误伤扣款）。
REWARD_KILL_RP_BASE = 150
REWARD_KILL_RP_PER_BR = 60
REWARD_KILL_SL_BASE = 400
REWARD_KILL_SL_PER_BR = 100
REWARD_BASE_RP = 300
REWARD_BASE_RP_PER_BR = 50
REWARD_BASE_SL = 1000
REWARD_BASE_SL_PER_BR = 100
REWARD_ZERO_RP = 100
REWARD_ZERO_RP_PER_BR = 25
REWARD_ZERO_SL = 300
REWARD_ZERO_SL_PER_BR = 50
REWARD_WIN_MULT = 2.0
REWARD_LOSE_MULT = 1.2
REWARD_TEAMKILL_PENALTY = 600
BATTLE_STALE_SEC = 900


def gw_br_scale(br):
    try:
        return max(1.0, min(20.0, float(br)))
    except Exception:
        return 1.0


def gw_reward_kill(br):
    k = gw_br_scale(br)
    return (int(round(REWARD_KILL_RP_BASE + (k - 1.0) * REWARD_KILL_RP_PER_BR)),
            int(round(REWARD_KILL_SL_BASE + (k - 1.0) * REWARD_KILL_SL_PER_BR)))


def gw_reward_base(br):
    k = gw_br_scale(br)
    return (int(round(REWARD_BASE_RP + (k - 1.0) * REWARD_BASE_RP_PER_BR)),
            int(round(REWARD_BASE_SL + (k - 1.0) * REWARD_BASE_SL_PER_BR)))


def gw_reward_zero(br):
    k = gw_br_scale(br)
    return (int(round(REWARD_ZERO_RP + (k - 1.0) * REWARD_ZERO_RP_PER_BR)),
            int(round(REWARD_ZERO_SL + (k - 1.0) * REWARD_ZERO_SL_PER_BR)))


def gw_rollback_battle(conn, uid, battle):
    """撤销一局未结算战斗的击杀即时奖励；友军误伤扣款不退还。"""
    if not battle:
        return {"rolledBackRp": 0, "rolledBackSl": 0, "penaltySl": 0, "kills": 0, "teamkills": 0, "vehicleId": None}
    a = get_assets(conn, uid)
    kr = int(battle.get("killRp", 0)); ks = int(battle.get("killSl", 0)); kk = int(battle.get("kills", 0))
    a["rp"] = max(0, int(a.get("rp", 0)) - kr)
    a["sl"] = max(0, int(a.get("sl", 0)) - ks)
    a["teamKills"] = max(0, int(a.get("teamKills", 0)) - kk)
    save_assets(conn, uid, a, a)
    return {"rolledBackRp": kr, "rolledBackSl": ks, "penaltySl": int(battle.get("penaltySl", 0)),
            "kills": kk, "teamkills": int(battle.get("teamkills", 0)), "vehicleId": battle.get("vehicleId")}


def gw_cleanup_user_battles(conn, uid, keep_session_id, now):
    """清理该账号其它会话中未结束的对局（顶号/强退重登）及超过 15 分钟的陈旧对局：撤销击杀收益。"""
    out = []
    try:
        items = list(GATEWAY["sessions"].items())
    except Exception:
        return out
    for sid, s in items:
        try:
            if not s or s.get("user_id") != uid:
                continue
            b = s.get("battle")
            if not b:
                continue
            if sid == keep_session_id and now - int(b.get("startedAt", now)) <= BATTLE_STALE_SEC:
                continue
            s["battle"] = None
            out.append(gw_rollback_battle(conn, uid, b))
        except Exception:
            continue
    return out


def gw_action_impl(conn, session, action, payload):
    uid = session["user_id"]
    now = int(time.time())
    sid = session.get("session_id")
    cleanup = gw_cleanup_user_battles(conn, uid, sid, now)
    assets = get_assets(conn, uid)
    battle = session.get("battle")

    def save(a):
        return save_assets(conn, uid, a, a)

    if action == "sync":
        b = None
        if battle:
            b = {"battleId": battle["id"], "startedAt": battle["startedAt"], "vehicleId": battle.get("vehicleId"),
                 "vehicleName": battle.get("vehicleName"), "br": battle.get("br", 1.0),
                 "kills": battle["kills"], "killRp": battle.get("killRp", 0), "killSl": battle.get("killSl", 0),
                 "teamkills": battle["teamkills"], "penaltySl": battle["penaltySl"]}
        return {"ok": True, "username": session.get("username"), "battle": b, "rollbacks": cleanup}, assets

    if action == "battle_start":
        vid = str(payload.get("vehicleId") or "").strip()
        v = CATALOG["by_id"].get(vid)
        if not v:
            return {"ok": False, "error": "未知载具，无法开始战斗", "rollbacks": cleanup}, assets
        if vid not in assets["unlocked"]:
            return {"ok": False, "error": "该载具尚未解锁，无法出击", "rollbacks": cleanup}, assets
        old = battle
        if old:
            rb = gw_rollback_battle(conn, uid, old)
            cleanup = cleanup + [rb]
            assets = get_assets(conn, uid)
        br = gw_br_scale(v.get("br", 11.0))
        battle = {"id": secrets.token_hex(8), "startedAt": now, "vehicleId": vid,
                  "vehicleName": v.get("name"), "br": br, "kills": 0, "killRp": 0, "killSl": 0,
                  "teamkills": 0, "penaltySl": 0}
        session["battle"] = battle
        return {"ok": True, "battleId": battle["id"], "startedAt": now, "vehicleId": vid,
                "vehicleName": v.get("name"), "br": br, "replaced": bool(old), "rollbacks": cleanup}, assets

    if action == "kill_enemy":
        if not battle:
            return {"ok": False, "error": "没有进行中的对局", "rollbacks": cleanup}, assets
        maxk = int(gw_config().get("max_kills_per_battle", 80))
        if battle["kills"] >= maxk:
            return {"ok": False, "error": "本局击毁数已达上限", "rollbacks": cleanup}, assets
        br = battle.get("br", 1.0)
        krp, ksl = gw_reward_kill(br)
        assets["rp"] += krp
        assets["sl"] += ksl
        assets["teamKills"] += 1
        battle["kills"] += 1
        battle["killRp"] = int(battle.get("killRp", 0)) + krp
        battle["killSl"] = int(battle.get("killSl", 0)) + ksl
        assets = save(assets)
        return {"ok": True, "reward": {"rp": krp, "sl": ksl}, "kills": battle["kills"], "br": br,
                "totalKillRp": battle["killRp"], "totalKillSl": battle["killSl"],
                "multPreview": {"win": REWARD_WIN_MULT, "lose": REWARD_LOSE_MULT}, "rollbacks": cleanup}, assets

    if action == "teamkill":
        if not battle:
            return {"ok": False, "error": "没有进行中的对局", "rollbacks": cleanup}, assets
        pen = min(assets["sl"], REWARD_TEAMKILL_PENALTY)
        assets["sl"] -= pen
        battle["teamkills"] += 1
        battle["penaltySl"] = int(battle.get("penaltySl", 0)) + pen
        assets = save(assets)
        return {"ok": True, "penalty": pen, "teamkills": battle["teamkills"], "rollbacks": cleanup}, assets

    if action == "research":
        vid = str(payload.get("vehicleId") or "")
        v = CATALOG["by_id"].get(vid)
        if not v:
            return {"ok": False, "error": "未知载具（服务端目录没有该载具）"}, assets
        if vid in assets["unlocked"]:
            return {"ok": False, "error": "该载具已解锁"}, assets
        branch = next((b for b in CATALOG["branches"] if b["key"] == v.get("branchKey")), None)
        if not branch:
            return {"ok": False, "error": "载具分支数据异常"}, assets
        for prev in branch["vehicles"][:v["row"]]:
            if prev["id"] not in assets["unlocked"]:
                return {"ok": False, "error": "需按顺序研发：先解锁 " + prev["name"]}, assets
        cost = v.get("cost") or {}
        crp = int(cost.get("rp", 0)); csl = int(cost.get("sl", 0))
        if assets["rp"] < crp:
            return {"ok": False, "error": "研发点不足：需要 " + str(crp) + "，当前 " + str(assets["rp"])}, assets
        if assets["sl"] < csl:
            return {"ok": False, "error": "银币不足：需要 " + str(csl) + "，当前 " + str(assets["sl"])}, assets
        assets["rp"] -= crp
        assets["sl"] -= csl
        assets["unlocked"].append(vid)
        assets = save(assets)
        return {"ok": True, "vehicleId": vid, "name": v.get("name"), "cost": {"rp": crp, "sl": csl}}, assets

    if action == "battle_end":
        if not battle:
            return {"ok": False, "error": "没有进行中的对局", "rollbacks": cleanup}, assets
        win = bool(payload.get("win"))
        deaths = max(0, min(99, clamp_int(payload.get("deaths"), 0)))
        br = gw_br_scale(battle.get("br", 1.0))
        base_rp, base_sl = gw_reward_base(br)
        zero_rp, zero_sl = gw_reward_zero(br) if deaths == 0 else (0, 0)
        kills = int(battle["kills"]); tks = int(battle["teamkills"]); pen_sl = int(battle["penaltySl"])
        kill_rp = int(battle.get("killRp", 0)); kill_sl = int(battle.get("killSl", 0))
        sub_rp = kill_rp + base_rp + zero_rp
        sub_sl = kill_sl + base_sl + zero_sl
        mult = REWARD_WIN_MULT if win else REWARD_LOSE_MULT
        gain_rp = int(round(sub_rp * mult)); gain_sl = int(round(sub_sl * mult))
        total_rp = gain_rp; total_sl = gain_sl - pen_sl
        already_rp = kill_rp; already_sl = kill_sl - pen_sl
        delta_rp = total_rp - already_rp; delta_sl = total_sl - already_sl
        assets["rp"] += delta_rp
        assets["sl"] += delta_sl
        if assets["sl"] < 0:
            assets["sl"] = 0
        assets["battles"] += 1
        if win:
            assets["wins"] += 1
        assets["deaths"] += deaths
        assets = save(assets)
        session["battle"] = None
        result = {"ok": True, "win": win, "mult": mult, "br": br,
                  "vehicleId": battle.get("vehicleId"), "vehicleName": battle.get("vehicleName"),
                  "deaths": deaths, "kills": kills, "teamkills": tks, "penaltySl": pen_sl,
                  "killRp": kill_rp, "killSl": kill_sl, "baseRp": base_rp, "baseSl": base_sl,
                  "zeroRp": zero_rp, "zeroSl": zero_sl, "subtotalRp": sub_rp, "subtotalSl": sub_sl,
                  "gainRp": gain_rp, "gainSl": gain_sl, "totalRp": total_rp, "totalSl": total_sl,
                  "deltaRp": delta_rp, "deltaSl": delta_sl, "battleId": battle["id"],
                  "rollbacks": cleanup}
        return result, assets

    if action == "battle_abandon":
        if battle:
            rb = gw_rollback_battle(conn, uid, battle)
            session["battle"] = None
            assets = get_assets(conn, uid)
            return {"ok": True, "abandoned": True, "rolledBackRp": rb["rolledBackRp"],
                    "rolledBackSl": rb["rolledBackSl"], "penaltySl": rb["penaltySl"],
                    "kills": rb["kills"], "teamkills": rb["teamkills"], "rollbacks": cleanup}, assets
        return {"ok": True, "abandoned": False, "rolledBackRp": 0, "rolledBackSl": 0, "penaltySl": 0,
                "kills": 0, "teamkills": 0, "rollbacks": cleanup}, assets

    if action == "logout":
        out = {"ok": True}
        if battle:
            rb = gw_rollback_battle(conn, uid, battle)
            session["battle"] = None
            assets = get_assets(conn, uid)
            out.update({"abandoned": True, "rolledBackRp": rb["rolledBackRp"], "rolledBackSl": rb["rolledBackSl"],
                        "penaltySl": rb["penaltySl"]})
        return out, assets

    return {"ok": False, "error": "未知动作"}, assets


# ---------------- HTTP ----------------
class Handler(BaseHTTPRequestHandler):
    server_version = "GZLServer/" + VERSION
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        # 精简日志：只记录 API 与错误；请求在解析阶段失败时 self.path 可能尚未设置，必须容错
        try:
            path = getattr(self, "path", "") or ""
            msg = fmt % args
            if str(path).startswith("/api/") or str(args[0] if args else "").startswith(("4", "5")):
                log("%s %s" % (self.address_string(), msg))
        except Exception:
            pass

    # ---- 响应工具 ----
    def _send(self, code, body=b"", ctype="text/plain; charset=utf-8", headers=None):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "same-origin")
        if headers:
            for k, v in headers:
                self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD":
            try:
                self.wfile.write(body)
            except (BrokenPipeError, ConnectionResetError):
                pass

    def json(self, code, obj, headers=None):
        data = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self._send(code, data, "application/json; charset=utf-8", headers=headers)

    def err(self, code, msg, headers=None):
        self.json(code, {"ok": False, "error": msg}, headers=headers)

    def read_json(self):
        try:
            n = int(self.headers.get("Content-Length") or "0")
        except ValueError:
            n = 0
        if n <= 0:
            return {}
        if n > 65536:
            raise ValueError("请求体过大")
        raw = self.rfile.read(n)
        try:
            obj = json.loads(raw.decode("utf-8"))
        except Exception:
            raise ValueError("请求格式错误")
        if not isinstance(obj, dict):
            raise ValueError("请求格式错误")
        return obj

    def client_ip(self):
        xff = self.headers.get("X-Forwarded-For")
        if xff:
            return xff.split(",")[0].strip()[:64]
        return self.client_address[0] if self.client_address else "-"

    def same_origin(self):
        origin = self.headers.get("Origin")
        if not origin:
            return True
        try:
            o = urllib.parse.urlparse(origin)
            host = self.headers.get("Host") or ""
            if o.hostname and o.hostname in ("localhost", "127.0.0.1"):
                return True
            return (o.netloc or "").lower() == host.lower()
        except Exception:
            return False

    def game_key_ok(self):
        want = str(CONFIG.get("game_api_key") or "")
        got = self.headers.get("X-GZL-Key") or ""
        return bool(want) and hmac.compare_digest(want, got)

    def legacy_game_api(self):
        return bool(gw_config().get("legacy_game_api", False))

    # ---- 路由 ----
    def do_GET(self):
        self.route("GET")

    def do_HEAD(self):
        self.route("HEAD")

    def do_POST(self):
        self.route("POST")

    def route(self, method):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        qs = urllib.parse.parse_qs(parsed.query)
        try:
            if path.startswith("/api/"):
                return self.api(method, path, qs)
            if method not in ("GET", "HEAD"):
                return self.err(405, "不支持的请求方法")
            return self.static(path)
        except ValueError as e:
            self.err(400, str(e))
        except Exception as e:
            log("[ERROR]", method, path, repr(e))
            traceback.print_exc()
            self.err(500, "服务器内部错误，请稍后再试")

    def require_user(self):
        user, token = get_session_user(self)
        if not user:
            self.err(401, "请先登录 GZL 账号")
            return None, None
        return user, token

    def api(self, method, path, qs):
        if method == "POST" and not self.same_origin():
            return self.err(403, "请求来源不允许")
        ip = self.client_ip()
        ua = self.headers.get("User-Agent", "")
        if path == "/api/health" and method == "GET":
            return self.json(200, {"ok": True, "service": "gzl-site", "version": VERSION, "time": int(time.time())})

        if path == "/api/game/client/version" and method == "GET":
            rel = gw_client_release()
            allowed = []
            try:
                allowed = [str(x).lower() for x in (gw_config().get("allowed_build_hashes") or [])]
            except Exception:
                allowed = []
            for x in [rel.get("buildHash")] + list(rel.get("allowedBuildHashes") or []):
                lx = str(x or "").strip().lower()
                if lx and lx not in allowed:
                    allowed.append(lx)
            base = str(CONFIG.get("base_url") or "").rstrip("/")
            return self.json(200, {
                "ok": True,
                "version": str(rel.get("version") or "1.0.0"),
                "buildHash": str(rel.get("buildHash") or "").strip().lower(),
                "allowedBuildHashes": allowed,
                "downloadUrl": str(rel.get("downloadUrl") or (base + "/battle-of-steel.html#download" if base else "battle-of-steel.html#download")),
                "notes": str(rel.get("notes") or ""),
                "mandatory": bool(rel.get("mandatory", True)),
                "serverTime": int(time.time()),
            })

        # ---- GZL 网关（官方客户端专用：挑战-响应登录 + 签名动作） ----
        if path.startswith("/api/game/gateway/"):
            if not bool(gw_config().get("enabled", True)):
                return self.err(403, "GZL 网关已关闭")
            if method != "POST":
                return self.err(405, "网关只接受 POST")
            try:
                body = self.read_json()
                if path == "/api/game/gateway/challenge":
                    return self.json(200, gateway_challenge(ip, body))
                if path == "/api/game/gateway/login":
                    return self.json(200, gateway_login(ip, body))
                if path == "/api/game/gateway/launcher_login":
                    return self.json(200, gateway_launcher_login(ip, body))
                if path == "/api/game/gateway/action":
                    return self.json(200, gw_action(ip, body))
                return self.err(404, "网关接口不存在")
            except GatewayError as e:
                return self.err(e.code, str(e))
            except ValueError as e:
                return self.err(400, str(e))

        # ---- 认证 ----
        if path == "/api/auth/me" and method == "GET":
            user, _ = get_session_user(self)
            if not user:
                return self.json(200, {"ok": True, "loggedIn": False, "user": None})
            return self.json(200, {"ok": True, "loggedIn": True, "user": user_public(user)})

        if path == "/api/auth/register/send-code" and method == "POST":
            body = self.read_json()
            email = norm_email(body.get("email"))
            username = norm_username(body.get("username"))
            if not valid_email(email):
                return self.err(400, "请输入正确的邮箱地址")
            if not valid_username(username):
                return self.err(400, "用户名需为 2–20 位中文、字母、数字、下划线或短横线")
            if not rate_allow("code:" + ip, 20, 600):
                return self.err(429, "请求过于频繁，请稍后再试")
            with DB_LOCK, db() as conn:
                email_exists = conn.execute("SELECT 1 FROM users WHERE email=?", (email,)).fetchone()
                name_exists = conn.execute("SELECT 1 FROM users WHERE username=? COLLATE NOCASE", (username,)).fetchone()
            if email_exists:
                return self.err(409, "该邮箱已被占用（已注册），请直接登录或重置密码")
            if name_exists:
                return self.err(409, "用户名已被占用，请换一个")
            code, wait = issue_code(email, "register", ip)
            if not code:
                return self.err(429, f"验证码发送过于频繁，请 {max(1, wait)} 秒后再试")
            try:
                res = send_mail(email, "register", code)
            except RuntimeError as e:
                return self.err(503, str(e))
            out = {"ok": True, "message": "验证码已发送，请查收邮箱（含垃圾箱）" if not res.get("dev") else "验证码已生成（开发调试模式：未发邮件，仅写入服务器日志）"}
            return self.json(200, out)

        if path == "/api/auth/register" and method == "POST":
            body = self.read_json()
            email = norm_email(body.get("email"))
            username = norm_username(body.get("username"))
            code = body.get("code")
            password = body.get("password")
            if not valid_email(email):
                return self.err(400, "请输入正确的邮箱地址")
            if not valid_username(username):
                return self.err(400, "用户名需为 2–20 位中文、字母、数字、下划线或短横线")
            if not valid_password(password):
                return self.err(400, "密码长度需为 8–72 位")
            # 先检查占用，再消耗验证码（避免用户名/邮箱被占用时白白作废验证码）
            with DB_LOCK, db() as conn:
                if conn.execute("SELECT 1 FROM users WHERE email=?", (email,)).fetchone():
                    return self.err(409, "该邮箱已被占用（已注册），请直接登录或重置密码")
                if conn.execute("SELECT 1 FROM users WHERE username=? COLLATE NOCASE", (username,)).fetchone():
                    return self.err(409, "用户名已被占用，请换一个")
            ok, msg = check_code(email, "register", code)
            if not ok:
                return self.err(400, msg)
            now = int(time.time())
            with DB_LOCK, db() as conn:
                if conn.execute("SELECT 1 FROM users WHERE email=?", (email,)).fetchone():
                    return self.err(409, "该邮箱已被占用（已注册），请直接登录或重置密码")
                if conn.execute("SELECT 1 FROM users WHERE username=? COLLATE NOCASE", (username,)).fetchone():
                    return self.err(409, "用户名已被占用，请换一个")
                try:
                    cur = conn.execute(
                        "INSERT INTO users(email,username,password_hash,created_at,last_login_at) VALUES(?,?,?,?,?)",
                        (email, username, hash_password(password), now, now),
                    )
                    uid = cur.lastrowid
                except sqlite3.IntegrityError:
                    return self.err(409, "用户名或邮箱已被占用，请换一个")
            token, exp = create_session(uid, ip, ua)
            user = {"id": uid, "username": username, "email": email, "createdAt": now, "lastLoginAt": now, "emailUpdatedAt": None}
            return self.json(200, {"ok": True, "user": user_public(user)},
                             headers=[("Set-Cookie", cookie_header(token, exp))])

        if path == "/api/auth/launcher/login" and method == "POST":
            body = self.read_json()
            raw_ident = body.get("account")
            if raw_ident is None or raw_ident == "":
                raw_ident = body.get("email")
            if raw_ident is None or raw_ident == "":
                raw_ident = body.get("username")
            ident = str(raw_ident or "").strip()
            password = body.get("password") or ""
            if not ident or not password:
                return self.err(400, "请输入邮箱/用户名和密码")
            if "@" in ident:
                ident = norm_email(ident)
                if not valid_email(ident):
                    return self.err(400, "请输入正确的邮箱地址或用户名")
            elif not valid_username(ident):
                return self.err(400, "请输入正确的邮箱地址或用户名")
            key = ip + "|" + ident.lower()
            if login_blocked(key):
                return self.err(429, "登录尝试过多，请 10 分钟后再试")
            with DB_LOCK, db() as conn:
                row = conn.execute("SELECT * FROM users WHERE email=? OR username=? COLLATE NOCASE", (ident, ident)).fetchone()
            if not row or not verify_password(password, row["password_hash"]):
                login_failed(key)
                return self.err(401, "邮箱/用户名或密码错误")
            login_success(key)
            now = int(time.time())
            with DB_LOCK, db() as conn:
                conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (now, row["id"]))
            token, exp = create_session(row["id"], ip, "GZL-Launcher/" + (ua or "")[:120])
            user = {"id": row["id"], "username": row["username"], "email": row["email"], "createdAt": row["created_at"],
                    "lastLoginAt": now, "emailUpdatedAt": row["email_updated_at"]}
            return self.json(200, {"ok": True, "token": token, "expiresAt": exp, "account": user_public(user)})

        if path == "/api/auth/login" and method == "POST":
            body = self.read_json()
            raw_ident = body.get("email")
            if raw_ident is None or raw_ident == "":
                raw_ident = body.get("username")
            if raw_ident is None or raw_ident == "":
                raw_ident = body.get("account")
            ident = str(raw_ident or "").strip()
            password = body.get("password") or ""
            if not ident or not password:
                return self.err(400, "请输入邮箱/用户名和密码")
            if "@" in ident:
                ident = norm_email(ident)
                if not valid_email(ident):
                    return self.err(400, "请输入正确的邮箱地址或用户名")
            elif not valid_username(ident):
                return self.err(400, "请输入正确的邮箱地址或用户名")
            key = ip + "|" + ident.lower()
            if login_blocked(key):
                return self.err(429, "登录尝试过多，请 10 分钟后再试")
            with DB_LOCK, db() as conn:
                row = conn.execute("SELECT * FROM users WHERE email=? OR username=? COLLATE NOCASE", (ident, ident)).fetchone()
            if not row or not verify_password(password, row["password_hash"]):
                login_failed(key)
                return self.err(401, "邮箱/用户名或密码错误")
            login_success(key)
            now = int(time.time())
            with DB_LOCK, db() as conn:
                conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (now, row["id"]))
            token, exp = create_session(row["id"], ip, ua)
            user = {"id": row["id"], "username": row["username"], "email": row["email"], "createdAt": row["created_at"],
                    "lastLoginAt": now, "emailUpdatedAt": row["email_updated_at"]}
            return self.json(200, {"ok": True, "user": user_public(user)},
                             headers=[("Set-Cookie", cookie_header(token, exp))])

        if path == "/api/auth/logout" and method == "POST":
            user, token = get_session_user(self)
            if token:
                with DB_LOCK, db() as conn:
                    conn.execute("DELETE FROM sessions WHERE token_hash=?", (hash_token(token),))
            return self.json(200, {"ok": True}, headers=[("Set-Cookie", cookie_header("", 0, clear=True))])

        if path == "/api/auth/reset/send-code" and method == "POST":
            body = self.read_json()
            email = norm_email(body.get("email"))
            if not valid_email(email):
                return self.err(400, "请输入正确的邮箱地址")
            if not rate_allow("code:" + ip, 20, 600):
                return self.err(429, "请求过于频繁，请稍后再试")
            with DB_LOCK, db() as conn:
                exists = conn.execute("SELECT 1 FROM users WHERE email=?", (email,)).fetchone()
            # 防枚举：无论邮箱是否存在都返回相同提示
            out = {"ok": True, "message": "如果该邮箱已注册，验证码已发送，请查收邮箱（含垃圾箱）"}
            if not exists:
                return self.json(200, out)
            code, wait = issue_code(email, "reset", ip)
            if not code:
                return self.err(429, f"验证码发送过于频繁，请 {max(1, wait)} 秒后再试")
            try:
                res = send_mail(email, "reset", code)
            except RuntimeError as e:
                return self.err(503, str(e))
            if res.get("dev"):
                out["message"] = "验证码已生成（开发调试模式：未发邮件，仅写入服务器日志）"
            return self.json(200, out)

        if path == "/api/auth/reset" and method == "POST":
            body = self.read_json()
            email = norm_email(body.get("email"))
            code = body.get("code")
            password = body.get("password")
            if not valid_email(email):
                return self.err(400, "请输入正确的邮箱地址")
            if not valid_password(password):
                return self.err(400, "密码长度需为 8–72 位")
            with DB_LOCK, db() as conn:
                row = conn.execute("SELECT id FROM users WHERE email=?", (email,)).fetchone()
            if not row:
                return self.err(400, "验证码错误或已失效")
            ok, msg = check_code(email, "reset", code)
            if not ok:
                return self.err(400, msg)
            with DB_LOCK, db() as conn:
                conn.execute("UPDATE users SET password_hash=? WHERE id=?", (hash_password(password), row["id"]))
                conn.execute("DELETE FROM sessions WHERE user_id=?", (row["id"],))
            return self.json(200, {"ok": True, "message": "密码已重置，请使用新密码登录"})

        if path == "/api/auth/change-email/send-code" and method == "POST":
            user, _ = self.require_user()
            if not user:
                return
            body = self.read_json()
            new_email = norm_email(body.get("newEmail"))
            if not valid_email(new_email):
                return self.err(400, "请输入正确的新邮箱地址")
            if new_email == user["email"]:
                return self.err(400, "新邮箱与当前绑定邮箱相同")
            if not rate_allow("code:" + ip, 20, 600):
                return self.err(429, "请求过于频繁，请稍后再试")
            with DB_LOCK, db() as conn:
                if conn.execute("SELECT 1 FROM users WHERE email=?", (new_email,)).fetchone():
                    return self.err(409, "该邮箱已被占用（其他账号已使用）")
            code, wait = issue_code(new_email, "change_email", ip)
            if not code:
                return self.err(429, f"验证码发送过于频繁，请 {max(1, wait)} 秒后再试")
            try:
                res = send_mail(new_email, "change_email", code)
            except RuntimeError as e:
                return self.err(503, str(e))
            out = {"ok": True, "message": "验证码已发送到新邮箱，请查收"}
            if res.get("dev"):
                out["message"] = "验证码已生成（开发调试模式：未发邮件，仅写入服务器日志）"
            return self.json(200, out)

        if path == "/api/auth/change-email" and method == "POST":
            user, _ = self.require_user()
            if not user:
                return
            body = self.read_json()
            password = body.get("password") or ""
            new_email = norm_email(body.get("newEmail"))
            code = body.get("code")
            if not valid_email(new_email):
                return self.err(400, "请输入正确的新邮箱地址")
            with DB_LOCK, db() as conn:
                row = conn.execute("SELECT * FROM users WHERE id=?", (user["id"],)).fetchone()
            if not row or not verify_password(password, row["password_hash"]):
                return self.err(403, "当前密码不正确")
            if new_email == row["email"]:
                return self.err(400, "新邮箱与当前绑定邮箱相同")
            with DB_LOCK, db() as conn:
                if conn.execute("SELECT 1 FROM users WHERE email=? AND id<>?", (new_email, user["id"])).fetchone():
                    return self.err(409, "该邮箱已被占用（其他账号已使用）")
            ok, msg = check_code(new_email, "change_email", code)
            if not ok:
                return self.err(400, msg)
            now = int(time.time())
            with DB_LOCK, db() as conn:
                conn.execute("UPDATE users SET email=?, email_updated_at=? WHERE id=?", (new_email, now, user["id"]))
            return self.json(200, {"ok": True, "message": "绑定邮箱已更换，下次登录请使用新邮箱（用户名仍可登录）", "email": new_email})

        if path == "/api/auth/change-password/send-code" and method == "POST":
            user, _ = self.require_user()
            if not user:
                return
            if not rate_allow("code:" + ip, 20, 600):
                return self.err(429, "请求过于频繁，请稍后再试")
            code, wait = issue_code(user["email"], "change_password", ip)
            if not code:
                return self.err(429, f"验证码发送过于频繁，请 {max(1, wait)} 秒后再试")
            try:
                res = send_mail(user["email"], "change_password", code)
            except RuntimeError as e:
                return self.err(503, str(e))
            out = {"ok": True, "message": "验证码已发送到当前绑定邮箱，请查收"}
            if res.get("dev"):
                out["message"] = "验证码已生成（开发调试模式：未发邮件，仅写入服务器日志）"
            return self.json(200, out)

        if path == "/api/auth/change-password" and method == "POST":
            user, cur_token = self.require_user()
            if not user:
                return
            body = self.read_json()
            code = body.get("code")
            new_password = body.get("newPassword")
            if not valid_password(new_password):
                return self.err(400, "新密码长度需为 8–72 位")
            ok, msg = check_code(user["email"], "change_password", code)
            if not ok:
                return self.err(400, msg)
            with DB_LOCK, db() as conn:
                conn.execute("UPDATE users SET password_hash=? WHERE id=?", (hash_password(new_password), user["id"]))
                conn.execute("DELETE FROM sessions WHERE user_id=? AND token_hash<>?", (user["id"], hash_token(cur_token or "")))
            return self.json(200, {"ok": True, "message": "密码已更换；其他设备上的登录已失效"})

        # ---- 钢铁战役在线数据（服务端 API） ----
        if path == "/api/game/online" and method == "GET":
            return self.json(200, game_online_public())

        if path == "/api/game/online" and method == "POST":
            if not self.game_key_ok():
                return self.err(401, "无效的服务器密钥 X-GZL-Key")
            body = self.read_json()
            try:
                return self.json(200, game_report_online(body))
            except ValueError as e:
                return self.err(400, str(e))

        if path == "/api/game/player" and method == "GET":
            if not self.legacy_game_api():
                return self.err(403, "旧版游戏接口已禁用：请使用 GZL 网关（/api/game/gateway/*）")
            if not self.game_key_ok():
                return self.err(401, "无效的服务器密钥 X-GZL-Key")
            ident = (qs.get("email") or qs.get("username") or [""])[0]
            if not str(ident).strip():
                return self.err(400, "email 或 username 参数不正确")
            with DB_LOCK, db() as conn:
                row = conn.execute("SELECT * FROM users WHERE email=? OR username=? COLLATE NOCASE", (norm_email(str(ident)), str(ident).strip())).fetchone()
                pres = conn.execute("SELECT * FROM player_presence WHERE account=?", (row["email"],)).fetchone() if row else None
                assets = get_assets(conn, row["id"]) if row else None
            if not row:
                return self.err(404, "账号不存在")
            now = int(time.time())
            online = bool(pres and pres["online"] and now - pres["updated_at"] <= STALE_ONLINE)
            return self.json(200, {"ok": True, "account": user_public({"id": row["id"], "username": row["username"], "email": row["email"], "createdAt": row["created_at"], "lastLoginAt": row["last_login_at"], "emailUpdatedAt": row["email_updated_at"]}),
                                   "assets": assets,
                                   "presence": {"online": online, "name": pres["name"] if pres else None, "server": pres["server_id"] if pres else None, "updatedAt": pres["updated_at"] if pres else None}})

        if path == "/api/game/assets" and method == "GET":
            if not self.legacy_game_api():
                return self.err(403, "旧版游戏接口已禁用：请使用 GZL 网关（/api/game/gateway/*）")
            if not self.game_key_ok():
                return self.err(401, "无效的服务器密钥 X-GZL-Key")
            ident = (qs.get("email") or qs.get("username") or [""])[0]
            if not str(ident).strip():
                return self.err(400, "email 或 username 参数不正确")
            with DB_LOCK, db() as conn:
                row = find_user_by_ident(conn, ident)
                if not row:
                    return self.err(404, "账号不存在")
                assets = get_assets(conn, row["id"])
            return self.json(200, {"ok": True, "account": {"id": row["id"], "username": row["username"], "email": row["email"]}, "assets": assets})

        if path == "/api/game/assets" and method == "POST":
            if not self.legacy_game_api():
                return self.err(403, "旧版游戏接口已禁用：请使用 GZL 网关（/api/game/gateway/*）")
            if not self.game_key_ok():
                return self.err(401, "无效的服务器密钥 X-GZL-Key")
            body = self.read_json()
            ident = body.get("email") if body.get("email") not in (None, "") else body.get("username")
            if not str(ident or "").strip():
                return self.err(400, "email 或 username 参数不正确")
            with DB_LOCK, db() as conn:
                row = find_user_by_ident(conn, ident)
                if not row:
                    return self.err(404, "账号不存在")
                assets = save_assets(conn, row["id"], body)
            return self.json(200, {"ok": True, "account": {"id": row["id"], "username": row["username"], "email": row["email"]}, "assets": assets})

        if path == "/api/game/auth" and method == "POST":
            if not self.legacy_game_api():
                return self.err(403, "旧版游戏接口已禁用：请使用 GZL 网关（/api/game/gateway/*）")
            if not self.game_key_ok():
                return self.err(401, "无效的服务器密钥 X-GZL-Key")
            body = self.read_json()
            raw_ident = body.get("email")
            if raw_ident is None or raw_ident == "":
                raw_ident = body.get("username")
            if raw_ident is None or raw_ident == "":
                raw_ident = body.get("account")
            ident = str(raw_ident or "").strip()
            password = body.get("password") or ""
            if not ident or not password:
                return self.err(400, "请输入邮箱/用户名和密码")
            with DB_LOCK, db() as conn:
                row = conn.execute("SELECT * FROM users WHERE email=? OR username=? COLLATE NOCASE", (norm_email(ident), ident)).fetchone()
                assets = get_assets(conn, row["id"]) if row else None
            if not row or not verify_password(password, row["password_hash"]):
                return self.err(401, "邮箱/用户名或密码错误")
            token, exp = create_session(row["id"], "game-server", "game-api")
            return self.json(200, {"ok": True, "token": token, "expiresAt": exp,
                                   "account": user_public({"id": row["id"], "username": row["username"], "email": row["email"], "createdAt": row["created_at"], "lastLoginAt": row["last_login_at"], "emailUpdatedAt": row["email_updated_at"]}),
                                   "assets": assets})

        if path == "/api/game/verify" and method == "POST":
            if not self.legacy_game_api():
                return self.err(403, "旧版游戏接口已禁用：请使用 GZL 网关（/api/game/gateway/*）")
            if not self.game_key_ok():
                return self.err(401, "无效的服务器密钥 X-GZL-Key")
            body = self.read_json()
            token = str(body.get("token") or "")
            if not token:
                return self.err(400, "缺少 token")
            now = int(time.time())
            with DB_LOCK, db() as conn:
                row = conn.execute(
                    "SELECT u.id,u.username,u.email,u.created_at,u.last_login_at,u.email_updated_at,s.expires_at "
                    "FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=?",
                    (hash_token(token),),
                ).fetchone()
            if not row or row["expires_at"] < now:
                return self.err(401, "token 无效或已过期")
            with DB_LOCK, db() as conn:
                assets = get_assets(conn, row["id"])
            return self.json(200, {"ok": True, "account": user_public({"id": row["id"], "username": row["username"], "email": row["email"], "createdAt": row["created_at"], "lastLoginAt": row["last_login_at"], "emailUpdatedAt": row["email_updated_at"]}),
                                   "assets": assets})

        return self.err(404, "接口不存在")

    # ---- 静态站点 ----
    def static(self, path):
        if path in ("", "/"):
            rel = "index.html"
        else:
            rel = urllib.parse.unquote(path.lstrip("/"))
        if rel.endswith("/"):
            rel += "index.html"
        # 安全：禁止通过静态站点访问 server/ 目录、隐藏文件与敏感文件（配置/数据库/frp 凭据/服务端代码）
        _rel_norm = rel.replace("\\", "/").lower()
        _parts = [x for x in _rel_norm.split("/") if x]
        if any(x == "server" or x.startswith(".") for x in _parts) or _rel_norm.endswith((".db", ".db-wal", ".db-shm", ".key", ".ini", ".log")):
            return self.err(403, "禁止访问")
        target = os.path.realpath(os.path.join(SITE_DIR, rel))
        if not (target == SITE_DIR or target.startswith(SITE_DIR + os.sep)):
            return self.err(403, "禁止访问")
        if os.path.isdir(target):
            target = os.path.join(target, "index.html")
        if not os.path.isfile(target):
            return self.err(404, "页面不存在")
        ext = os.path.splitext(target)[1].lower()
        ctype = mimetypes.guess_type(target)[0] or "application/octet-stream"
        if ctype.startswith("text/") or ctype in ("application/javascript", "application/json", "image/svg+xml"):
            ctype += "; charset=utf-8"
        # 大文件（如 downloads/ 下的游戏本体）流式发送，并支持 Range 断点续传，避免整文件读入内存
        try:
            size = os.path.getsize(target)
        except OSError:
            return self.err(404, "页面不存在")
        cache = "no-cache" if ext in (".html", ".js", ".css", ".json", ".webp", ".jpg", ".png") else "public, max-age=3600"
        rng = self.headers.get("Range") or ""
        start, end = None, None
        if rng.startswith("bytes="):
            try:
                spec = rng[6:].split(",")[0].strip()
                a, b = spec.split("-", 1)
                if a == "" and b != "":
                    start = max(0, size - int(b)); end = size - 1
                else:
                    start = int(a); end = int(b) if b else size - 1
                if start < 0 or start >= size:
                    self.send_response(416)
                    self.send_header("Content-Range", "bytes */%d" % size)
                    self.send_header("Content-Length", "0")
                    self.end_headers()
                    return
                end = min(end, size - 1)
                if end < start:
                    start, end = None, None
            except Exception:
                start, end = None, None
        def stream_file(f, nbytes):
            remain = nbytes
            try:
                while remain > 0:
                    chunk = f.read(min(1024 * 1024, remain))
                    if not chunk:
                        break
                    self.wfile.write(chunk)
                    remain -= len(chunk)
            except (BrokenPipeError, ConnectionResetError):
                pass
        try:
            f = open(target, "rb")
        except OSError:
            return self.err(404, "页面不存在")
        with f:
            if start is not None:
                self.send_response(206)
                self.send_header("Content-Type", ctype)
                self.send_header("Accept-Ranges", "bytes")
                self.send_header("Content-Range", "bytes %d-%d/%d" % (start, end, size))
                self.send_header("Content-Length", str(end - start + 1))
                self.send_header("Cache-Control", cache)
                self.send_header("X-Content-Type-Options", "nosniff")
                self.send_header("Referrer-Policy", "same-origin")
                self.end_headers()
                if self.command != "HEAD":
                    f.seek(start); stream_file(f, end - start + 1)
                return
            if size > 262144:
                self.send_response(200)
                self.send_header("Content-Type", ctype)
                self.send_header("Accept-Ranges", "bytes")
                self.send_header("Content-Length", str(size))
                self.send_header("Cache-Control", cache)
                self.send_header("X-Content-Type-Options", "nosniff")
                self.send_header("Referrer-Policy", "same-origin")
                self.end_headers()
                if self.command != "HEAD":
                    stream_file(f, size)
                return
            data = f.read()
        headers = [("Cache-Control", cache), ("Accept-Ranges", "bytes")]
        self._send(200, data, ctype, headers=headers)


def main():
    ap = argparse.ArgumentParser(description="GZL 官网 + 账号/在线数据服务")
    ap.add_argument("--config", default=os.path.join(SERVER_DIR, "config.json"), help="配置文件路径")
    ap.add_argument("--port", type=int, default=None, help="覆盖配置里的端口")
    args = ap.parse_args()
    cfg = load_config(args.config)
    init_db()
    port = args.port or int(cfg.get("port", 25565))
    bind = cfg.get("bind", "0.0.0.0")
    httpd = ThreadingHTTPServer((bind, port), Handler)
    httpd.daemon_threads = True
    log(f"GZL 服务已启动：http://{bind}:{port}/  （站点目录 {SITE_DIR}，数据目录 {DATA_DIR}）")
    gw = gw_config()
    log(f"GZL 网关：enabled={gw.get('enabled', True)}  allowed_build_hashes={len(gw.get('allowed_build_hashes') or [])}  legacy_game_api={gw.get('legacy_game_api', False)}")
    if str(gw.get("client_attest_secret", "")).startswith("CHANGE-ME") or not (gw.get("allowed_build_hashes") or []):
        log("警告：GZL 网关未配置 client_attest_secret / allowed_build_hashes，客户端将无法登录（见 config.example.json）")
    if gw.get("legacy_game_api", False):
        log("警告：legacy_game_api=true：旧版 key 接口可写资产，仅用于受信游戏服/调试")
    if str(cfg.get("game_api_key", "")).startswith("CHANGE-ME"):
        log("警告：game_api_key 仍是默认值，请修改 config.json 后再对外提供服务")
    if cfg.get("dev_mode", False):
        log("提示：dev_mode=true（仅本地离线调试：验证码只写服务器日志、不发邮件、不出现在接口/页面）；正式使用请配置 SMTP 并设 dev_mode=false")
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        log("服务已停止")
    finally:
        httpd.server_close()


if __name__ == "__main__":
    main()
