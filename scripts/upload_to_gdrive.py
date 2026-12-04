#!/usr/bin/env python3
"""
Upload or update Basar-Malik.apk in a target Google Drive folder and ensure
anyone with the link can download and install it.

Supports either:
  1) OAuth2 user credentials: GDRIVE_CLIENT_ID, GDRIVE_CLIENT_SECRET, GDRIVE_REFRESH_TOKEN
  2) Service Account JSON:    GDRIVE_SERVICE_ACCOUNT_JSON (for Shared Drives)
Required:
  GDRIVE_FOLDER_ID
Optional:
  APK_PATH (default: dist/Basar-Malik.apk)
  APK_NAME (default: Basar-Malik.apk)
"""

import json
import os
import sys

from google.oauth2 import service_account
from google.oauth2.credentials import Credentials
from googleapiclient.discovery import build
from googleapiclient.http import MediaFileUpload

SCOPES = ["https://www.googleapis.com/auth/drive"]


def build_credentials():
    sa_json = os.getenv("GDRIVE_SERVICE_ACCOUNT_JSON", "").strip()
    if sa_json:
        info = json.loads(sa_json)
        return service_account.Credentials.from_service_account_info(info, scopes=SCOPES)

    client_id = os.getenv("GDRIVE_CLIENT_ID", "").strip()
    client_secret = os.getenv("GDRIVE_CLIENT_SECRET", "").strip()
    refresh_token = os.getenv("GDRIVE_REFRESH_TOKEN", "").strip()
    if client_id and client_secret and refresh_token:
        return Credentials(
            token=None,
            refresh_token=refresh_token,
            token_uri="https://oauth2.googleapis.com/token",
            client_id=client_id,
            client_secret=client_secret,
            scopes=SCOPES,
        )

    raise RuntimeError(
        "Missing Google Drive credentials. Set either GDRIVE_SERVICE_ACCOUNT_JSON "
        "or GDRIVE_CLIENT_ID + GDRIVE_CLIENT_SECRET + GDRIVE_REFRESH_TOKEN."
    )


def main():
    folder_id = os.getenv("GDRIVE_FOLDER_ID", "").strip()
    if not folder_id:
        raise RuntimeError("GDRIVE_FOLDER_ID is required")

    apk_path = os.getenv("APK_PATH", "dist/Basar-Malik.apk")
    apk_name = os.getenv("APK_NAME", "Basar-Malik.apk")
    if not os.path.isfile(apk_path):
        raise FileNotFoundError(f"APK not found at {apk_path}")

    creds = build_credentials()
    service = build("drive", "v3", credentials=creds)

    safe_name = apk_name.replace("'", "\\'")
    query = f"'{folder_id}' in parents and name = '{safe_name}' and trashed = false"
    existing = (
        service.files()
        .list(
            q=query,
            fields="files(id, name, webViewLink, webContentLink)",
            supportsAllDrives=True,
            includeItemsFromAllDrives=True,
        )
        .execute()
        .get("files", [])
    )

    media = MediaFileUpload(
        apk_path,
        mimetype="application/vnd.android.package-archive",
        resumable=True,
    )

    if existing:
        file_id = existing[0]["id"]
        updated = (
            service.files()
            .update(
                fileId=file_id,
                media_body=media,
                fields="id, webViewLink, webContentLink",
                supportsAllDrives=True,
            )
            .execute()
        )
        result = updated
        print(f"Updated existing Google Drive APK: {file_id}")
    else:
        metadata = {"name": apk_name, "parents": [folder_id]}
        created = (
            service.files()
            .create(
                body=metadata,
                media_body=media,
                fields="id, webViewLink, webContentLink",
                supportsAllDrives=True,
            )
            .execute()
        )
        file_id = created["id"]
        service.permissions().create(
            fileId=file_id,
            body={"type": "anyone", "role": "reader"},
            supportsAllDrives=True,
        ).execute()
        result = created
        print(f"Uploaded new Google Drive APK: {file_id}")

    print("Share link:", result.get("webViewLink", f"https://drive.google.com/file/d/{file_id}/view"))
    print("Direct download:", result.get("webContentLink", ""))


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"Google Drive upload failed: {exc}", file=sys.stderr)
        sys.exit(1)
