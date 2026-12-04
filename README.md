# Basar Malik (বাসার মালিক)

Smart Landlord & Tenant Management Android App + FastAPI/PostgreSQL Backend.

- **Pre-configured Backend Server:** `https://basar-malik.onrender.com` (অ্যাপের ভেতর আগে থেকেই সেট করা আছে — Admin বা Member কাউকেই আলাদা করে সার্ভার লিংক লিখতে হবে না)।

---

## 1. ফোনে অ্যাপ ইনস্টল করুন (GitHub Direct APK)
1. এই রিপোজিটরির **Releases** -> **`Basar Malik App (Latest APK)`** ওপেন করুন।
2. **`Basar-Malik.apk`** ফাইলে ট্যাপ করে ডাউনলোড ও ইনস্টল করুন।
3. যদি *"App not installed / package conflicts"* দেখায়, তাহলে আগে USB বা অন্য কোনো উৎস থেকে ইনস্টল করা পুরনো অ্যাপটি একবার **Uninstall** করে এই APK ইনস্টল করুন। এরপর থেকে প্রতিবার নতুন আপডেট সরাসরি ইনস্টল হবে।

---

## 2. Telegram, Google Drive ও Firebase App Distribution-এ অটো-পোস্ট সেটআপ
GitHub-এ কোড push করলে (বা Actions -> **Run workflow** চাপলে) অটোমেটিক `Basar-Malik.apk` তৈরি হয়ে নিচের প্ল্যাটফর্মগুলোতে পোস্ট হবে—শুধু আপনার GitHub Repo -> **Settings -> Secrets and variables -> Actions -> New repository secret**-এ নিচের তথ্যগুলো একবার যোগ করুন:

### A. Telegram Channel / Group-এ অটো-পোস্ট
1. Telegram-এ `@BotFather`-কে `/newbot` মেসেজ দিয়ে একটি বট বানান এবং **Bot Token** নিন।
2. ওই বটটিকে আপনার Telegram Group বা Channel-এ **Admin** হিসেবে যোগ করুন।
3. GitHub Secrets-এ যোগ করুন:
   - `TELEGRAM_BOT_TOKEN` = আপনার বট টোকেন
   - `TELEGRAM_CHAT_ID` = চ্যানেলের `@username` (যেমন `@basarmalikapp`) অথবা গ্রুপের Chat ID (যেমন `-100xxxxxxxxxx`)

### B. Google Drive-এ অটো-আপলোড (একই লিংকে সবসময় নতুন APK থাকবে)
1. Google Drive-এ একটি ফোল্ডার তৈরি করে **Share -> Anyone with the link (Viewer)** করুন এবং ফোল্ডারের URL-এর শেষের ID টি নিন (`GDRIVE_FOLDER_ID`)।
2. GitHub Secrets-এ যোগ করুন:
   - `GDRIVE_FOLDER_ID` = ফোল্ডার ID
   - এবং যেকোনো একটি অথেনটিকেশন পদ্ধতি:
     - **OAuth (পার্সোনাল Google Drive-এর জন্য):** `GDRIVE_CLIENT_ID`, `GDRIVE_CLIENT_SECRET`, `GDRIVE_REFRESH_TOKEN`
     - **অথবা Service Account (Shared Drive-এর জন্য):** `GDRIVE_SERVICE_ACCOUNT_JSON` (অবশ্যই Service Account ইমেইলকে ফোল্ডারের *Editor* করবেন)
3. *(সবচেয়ে সহজ ম্যানুয়াল উপায়)* চাইলে GitHub Releases থেকে `Basar-Malik.apk` একবার ডাউনলোড করে সরাসরি আপনার Google Drive বা Telegram-এ আপলোড করেও লিংক শেয়ার করতে পারেন।

### C. Firebase App Distribution-এ অটো-রিলিজ
1. Firebase Console -> **Project Settings -> Add Android App** (Package name: `com.aistudio.basarmalik.v2dhk`) থেকে `FIREBASE_APP_ID` নিন (যেমন `1:123456:android:abc...`)।
2. Firebase Console -> **App Distribution -> Testers & Groups**-এ `members` নামে একটি গ্রুপ তৈরি করুন।
3. Google Cloud Console / Firebase -> **Service Accounts** থেকে একটি JSON কী তৈরি করুন (`Firebase App Distribution Admin` রোল সহ)।
4. GitHub Secrets-এ যোগ করুন:
   - `FIREBASE_APP_ID` = আপনার Firebase Android App ID
   - `FIREBASE_SERVICE_ACCOUNT` = ডাউনলোড করা JSON ফাইলের সম্পূর্ণ টেক্সট
   - `FIREBASE_TESTER_GROUP` = `members` (ঐচ্ছিক; ডিফল্ট `members`)

---

## 3. Backend (Render + Neon PostgreSQL)
- Backend entry point: `backend/main.py`
- Start command on Render: `uvicorn main:app --host 0.0.0.0 --port $PORT` (Root Directory: `backend`)
- Required environment variables: `DATABASE_URL` (Neon Postgres URI) and `JWT_SECRET`.
