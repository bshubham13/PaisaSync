# PaisaSync — Local Start Guide

> **Kaam kya hai:** Laptop par PaisaSync poora chalana — Backend + Web + Android phone app.
> **Order hamesha yahi rakho:** Pehle MySQL → phir Backend → phir Web / Android.
> Backend band hai toh Web aur Android dono khaali/error dikhayenge. Data laptop ke MySQL mein hai, phone mein nahi.

---

## 0. Ek baar ki taiyaari (sirf pehli baar check karo)

Yeh cheezein laptop par honi chahiye:

| Cheez | Kyun |
|---|---|
| JDK 21 | Backend (Spring Boot) + Android build |
| MySQL 8 | Database |
| Node.js + npm | Web frontend |
| Android Studio + SDK | Android app build/run |
| Git | Code |

### Database ke 3 naam — confuse mat hona

| Database | Kaam | Rule |
|---|---|---|
| `paisasync_test` | Manual / device / demo testing | **Roz ka app chalane ke liye yahi** |
| `paisasync_junit` | Sirf automated backend tests | Test command khud use karta hai |
| `paisasync` | Production | **Kabhi connect / test mat karo** |

### Zaroori suraksha niyam

- `backend/src/main/resources/application.yml` ko **edit ya stage mat karo**. Yeh protected file hai.
- Database password / secret kisi file, screenshot ya chat mein mat daalo. Environment variable se do.
- Backend chalu karne se pehle confirm karo ki woh `paisasync_test` par ja raha hai, production par nahi. Agar sure nahi ho, **ruk jao**.

---

## 1. Roz ka quick start (sabse zyada yahi use hoga)

Teen alag PowerShell / terminal windows kholo. Har window ek kaam ke liye.

### Step 1 — MySQL chalu karo

- Windows Services mein **MySQL** service `Running` hai ya nahi, check karo.
- Band hai toh Start karo.
- MySQL band = backend start hi nahi hoga.

### Step 2 — Backend start karo (Window 1)

```powershell
cd C:\GitHub\PaisaSync\backend
.\mvnw.cmd spring-boot:run "-Dspring.profiles.active=mysql-local"
```

- Yeh window **band mat karo**. Backend isi mein chalta rahega.
- Pehli baar start hone mein 1–2 minute lag sakta hai.
- Jab log mein Spring Boot started / Tomcat port `8080` jaisa message aa jaye, backend taiyaar hai.
- Flyway migrations apne aap chalti hain, alag se kuch nahi karna.

**Check:** Browser mein `http://127.0.0.1:8080/` kholo. Kuch response / error page aaye toh matlab server zinda hai. "Site can't be reached" aaye toh backend abhi chalu nahi hua — Window 1 ke log padho.

### Step 3 — Web start karo (Window 2)

```powershell
cd C:\GitHub\PaisaSync\web
npm run dev
```

- Pehli baar ya `node_modules` na ho toh pehle ek baar `npm install` chalao, phir `npm run dev`.
- Terminal mein jo URL aaye (aam taur par `http://localhost:5173/`) wahi browser mein kholo. **Terminal wala URL hi sahi hai** — port badal sakta hai.
- Yeh window bhi chalu rakho.

### Step 4 — Android app phone par chalao

Do tareeke hain. **USB wala sabse bharosemand hai.**

#### Tareeka A — USB cable (recommended)

1. Phone USB se laptop se jodo. Phone par USB debugging allow karo.
2. Nayi PowerShell window (Window 3) mein phone ko backend se jodo:

```powershell
adb reverse tcp:8080 tcp:8080
```

3. App build + install karo:

```powershell
cd C:\GitHub\PaisaSync\android
.\gradlew.bat installDebug -PapiBaseUrl=http://127.0.0.1:8080/
```

4. Phone par PaisaSync app kholo. Data dikhna chahiye.

> **USB nikaala toh?** `adb reverse` wala connection toot jayega aur app backend se kat jayega. USB wapis lagakar Step 2 (`adb reverse...`) dobara chalao. App dobara install karne ki zaroorat nahi, sirf reverse dobara karo.

#### Tareeka B — Wi-Fi (bina cable)

Shart: **Phone aur laptop ek hi Wi-Fi par hon.** Internet ho ya na ho, farak nahi padta — dono ka aapas mein judna zaroori hai.

1. Phone: Settings → Developer options → **Wireless debugging** ON karo.
2. "Pair device with pairing code" par tap karo. IP, port aur code dikhega.
3. Laptop par:

```powershell
adb pair <phone-ka-IP>:<pairing-port>
```

Code maange toh phone wala code daalo.

4. Phir connect karo (Wireless debugging screen par dikhne wale IP:port se):

```powershell
adb connect <phone-ka-IP>:<port>
adb reverse tcp:8080 tcp:8080
```

5. Ab app kholo. Install karna ho toh Tareeka A wala `installDebug` command chalao.

> Wi-Fi badla, router restart hua, ya laptop sleep se jaaga — toh `adb connect` + `adb reverse` dobara karna pad sakta hai.

### Laptop sleep wala dhyaan

- Laptop **sleep** mein gaya toh backend, Wi-Fi, sab band. App error dikhayega.
- Lambe samay chalana hai toh: Settings → System → Power → plugged in par Sleep = **Never**. Screen band ho sakti hai, machine chalti rahegi.
- Laptop band = app band. Yeh local setup hai, server nahi.

---

## 2. Band kaise karein (sahi order)

1. Phone app band karo (ya bas chhod do, koi nuksan nahi).
2. Web window (Window 2) mein `Ctrl + C`.
3. Backend window (Window 1) mein `Ctrl + C`.
4. MySQL chalu rehne do, band karne ki zaroorat nahi.

Data MySQL mein safe rehta hai. Dobara start karne par wahi data milega.

---

## 3. Environment variables (jab zaroorat pade)

Backend yeh naam padhta hai. Values kabhi code ya README mein mat likho.

| Naam | Kaam | Zaroori? |
|---|---|---|
| `DB_URL` | Database connection URL | Haan |
| `DB_USERNAME` | Database user | Haan |
| `DB_PASSWORD` | Database password | Haan |
| `SERVER_PORT` | Backend port (default aam taur par 8080) | Nahi |
| `IMPORT_PREVIEW_TOKEN_SECRET` | CSV import preview token ka secret (kam se kam 32 bytes) | Haan, import ke liye |
| `VITE_API_MODE` | Web ka API mode | Web ke liye, jaisa project mein set hai |

PowerShell mein ek session ke liye set karna ho toh:

```powershell
$env:DB_USERNAME = "<apna-username>"
$env:DB_PASSWORD = "<apna-password>"
```

Phir usi window se backend start karo. Window band = variable khatm.

---

## 4. Tests chalana (jab code badla ho)

### Backend tests

```powershell
cd C:\GitHub\PaisaSync\backend
.\mvnw.cmd test "-Dspring.profiles.active=mysql-local"
```

- Tests `paisasync_junit` database par chalte hain, `TestDatabaseGuard` iski raksha karta hai.
- Production `paisasync` par test **kabhi** mat chalao.
- Kuch Docker/Testcontainers wale tests skip ho sakte hain — yeh normal hai, fail nahi.

### Android tests + APK

```powershell
cd C:\GitHub\PaisaSync\android
.\gradlew.bat testDebugUnitTest assembleDebug -PapiBaseUrl=http://127.0.0.1:8080/
```

### Web check

```powershell
cd C:\GitHub\PaisaSync\web
npm run lint
npm run build
```

- Web ke liye alag unit test suite nahi hai. Lint + build pass hona hi web ki jaanch hai.

---

## 5. Kuch gadbad ho toh (troubleshooting)

| Dikkat | Sabse pehle yeh check karo |
|---|---|
| Backend start nahi ho raha | MySQL chalu hai? Window 1 ke log ki **aakhri** lines padho, wahi asal wajah hoti hai |
| Port 8080 already in use | Backend pehle se chal raha hai, ya purani window band nahi hui. Purani window mein `Ctrl + C` karo |
| Web khul raha hai, data nahi | Backend (Window 1) chalu hai? `http://127.0.0.1:8080/` browser mein khul raha hai? |
| Phone app khaali / error | USB laga hai? `adb reverse tcp:8080 tcp:8080` dobara chalao. Backend chalu hai? |
| USB nikaalne ke baad app kata | Normal hai. USB lagao + `adb reverse` dobara, ya Wi-Fi tareeka use karo |
| Wi-Fi par phone nahi jud raha | Dono ek hi Wi-Fi par hain? Wireless debugging ON hai? IP/port badal gaya hoga — phone screen se naya dekho |
| Laptop sleep ke baad sab kata | Backend window check karo, `adb connect` + `adb reverse` dobara karo |
| `npm run dev` fail | `web` folder mein ho? Pehle `npm install` chalaya tha? |
| Gradle build fail | JDK 21 set hai? Android Studio mein ek baar Gradle sync karke dekho |
| Database galat lag raha hai | **Ruk jao.** Confirm karo `paisasync_test` hai. Production par kuch mat chalao |

### Sunehra niyam

Jab bhi confuse ho, is order mein check karo:

1. MySQL chalu hai?
2. Backend window chalu hai, error toh nahi?
3. `http://127.0.0.1:8080/` khul raha hai?
4. Phir Web / phone ki baari.

90% dikkat pehle 3 steps mein hi mil jati hai.

---

## 6. Ek nazar mein poora flow

```text
MySQL (paisasync_test)
   ↑
Backend  .\mvnw.cmd spring-boot:run "-Dspring.profiles.active=mysql-local"   →  http://127.0.0.1:8080/
   ↑                                    ↑
Web  npm run dev                 Android app
(browser, terminal wala URL)     adb reverse tcp:8080 tcp:8080
```

**Yaad rakho:** Data laptop par hai. Laptop band ya sleep = app band. Asli hamesha-chalne-wala setup Oracle Cloud server par hoga — woh alag guide hai, yeh sirf local chalane ke liye hai.
