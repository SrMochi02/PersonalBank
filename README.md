<p align="right">
  <strong>🇺🇸 English</strong> | <a href="README.es.md">🇪🇸 Español</a>
</p>

# PersonalBank — Offline-First Personal Finance ERP (PC + Android)

![Release](https://img.shields.io/badge/release-v2.2.1-0071E3?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-248A3D?style=flat-square)
![Languages](https://img.shields.io/badge/languages-English%20%7C%20Espa%C3%B1ol-0071E3?style=flat-square)
![100%25%20AI](https://img.shields.io/badge/built-100%25%20with%20AI-5856D6?style=flat-square)
![Non--Profit](https://img.shields.io/badge/project-personal%20non--profit-1C1C1E?style=flat-square)
![Offline--First](https://img.shields.io/badge/privacy-100%25%20offline%20%7C%20zero%20cloud-248A3D?style=flat-square)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-Support%20Optional-FF5E5B?style=flat-square&logo=ko-fi&logoColor=white)](https://ko-fi.com/srmochi)

> **Personal Non-Profit Project · Built 100% with Artificial Intelligence (AI)**  
> **PersonalBank** is a free, open-source (MIT License), personal non-profit project — with no commercial goals, no ads, and no subscriptions. Every piece of the design, architecture, source code (**Java 21** & **Flutter/Dart**), automated test suite, and packaging was created **100% with AI**.  
> *(At runtime, the application is **100% deterministic and offline-first**: it uses zero AI/LLMs and never sends your financial data to the internet or external servers).*

---

## What Can You Use PersonalBank For?

Anyone can use **PersonalBank** on their Windows PC and Android phone to:

1. **Master your real pay cycle (monthly, semi-monthly, or bi-weekly):** track what you actually earn per paycheck (including unequal first/second half-month paychecks), what you have spent, and your safe daily spending limit.
2. **Expose and stop "small leak" expenses:** flag and isolate tiny recurring purchases (coffee, snacks, impulse buys) that silently drain your income.
3. **Separate accounts with banking rigor:** keep **Cash**, **Debit**, **Credit Card** (limit, debt, and available credit), and **Savings** strictly isolated so ATM withdrawals or card payments never distort your real spending.
4. **Track multiple savings goals inside one account:** create separate goals (Emergency Fund, Phone, Education, Travel) under a single savings account and watch each goal's independent progress percentage rise as you fund it.
5. **Diagnose your spending and see exactly what to cut:** run a deterministic on-demand analysis anytime (recommended at pay-cycle close or month-end) that audits all your expenses, tells you where you can cut back, and shows how much extra you could save.
6. **Compare local supermarket prices:** maintain your own manual product & price catalog across stores (with CSV backup/import) to see where your grocery basket is cheapest before shopping.
7. **Manage multiple people's finances on one Android phone:** create isolated user profiles (e.g., personal, partner, family, side business) with 100% separate SQLite databases.
8. **Switch between English and Spanish live:** change languages anytime on PC or Android without restarting and without ever splitting categories or breaking LAN sync.
9. **Enjoy Apple iOS & macOS Dark Mode + organized Settings:** switch live between Light, OLED True-Black Dark Mode, and Auto; customize your local profile photo, full name, age, and date of birth.
10. **Protect your profile and never miss logging an expense:** lock individual profiles with **biometrics (fingerprint/face), your phone's own PIN/password**, or an independent PersonalBank PIN (ideal when sharing your phone with family or kids), and enable periodic Android reminders (every 4h, 6h, 8h, or daily) summarizing your spending today.

---

## Key Benefits

- **100% free & non-profit:** no premium tiers, no paywalls, no ads, and zero telemetry.
- **Total privacy (zero cloud):** your ledger lives solely in local SQLite databases on your PC and phone. Nobody else has access to your balances, salary, or expenses.
- **Works completely offline:** log expenses anywhere without mobile data and without your PC turned on.
- **Private home Wi-Fi sync (LAN):** when you get home, sync Android and PC directly over your local Wi-Fi using a 6-digit PIN — zero duplicates and a human-readable conflict viewer if you edited the same record on both devices.
- **Real savings, never inflated numbers:** savings metrics measure money actually set aside in **Goals / Savings**, not naive "unspent income" assumptions.
- **Global multi-currency (160+ ISO 4217 currencies):** supports your local currency with an offline-cached exchange rate converter.
- **Bilingual (English & Spanish) and extensible:** auto-detects your system language on first run, toggles live in one click, and keeps canonical database keys language-independent so PC in English and Android in Spanish sync seamlessly.

---

## Architecture & Project Structure

```text
PersonalBank/
├── desktop-java/            # Native Windows/Desktop app (Java 21 LTS + Swing + SQLite + LAN HTTP/UDP)
│   ├── src/main/java/       # Financial core, SQLite WAL, LAN sync, i18n engine & Apple Soft-White UI
│   ├── src/main/resources/  # Bilingual i18n bundles (messages_es.properties, messages_en.properties)
│   ├── src/test/java/       # 14 deterministic automated acceptance tests
│   ├── lib/                 # SQLite JDBC + SLF4J
│   ├── build.bat            # Compiles and runs all 14 Java tests
│   ├── run-desktop.bat      # Runs the desktop app in development mode
│   └── package-exe.bat      # Packages native PersonalBank.exe (no console window) via jpackage
├── mobile-flutter/          # Native Android app (Flutter + Dart + SQLite sqflite)
│   ├── lib/                 # Models, multi-profile SQLite, offline-first services, i18n & iOS-style UI
│   └── test/                # Boot, navigation, multi-profile & live ES/EN switching widget tests
├── assets/branding/         # Vector & multi-resolution app icons (Windows, Android, iOS)
├── Abrir-PersonalBank.bat   # Local shortcut to launch release/PersonalBank/PersonalBank.exe
├── CHANGELOG.md             # Version history
├── LICENSE                  # MIT License
├── README.md                # Documentation (English)
└── README.es.md             # Documentation (Español)
```

---

## Quick Download (Official Release v2.1.0)

Want to use **PersonalBank** right away without compiling? Grab the pre-built installers from the [**Releases**](https://github.com/SrMochi02/PersonalBank/releases) tab:

- **Windows (PC):** download `PersonalBank-v2.1.0-Windows-x64.zip`, extract it, and run `PersonalBank.exe` *(no Java installation required and no console window)*.
- **Android:** download and install `PersonalBank-v2.1.0-Android.apk`.

---

## Build from Source

### 1. Desktop PC App (`desktop-java/`)
Requirements: **JDK 21 LTS**.

```powershell
# Compile and run all 14 automated tests
.\desktop-java\build.bat

# Run in development mode
.\desktop-java\run-desktop.bat

# Build native Windows executable (no console): release\PersonalBank\PersonalBank.exe
.\desktop-java\package-exe.bat
```

### 2. Android Mobile App (`mobile-flutter/`)
Requirements: **Flutter SDK** + **Android SDK**.

```powershell
cd mobile-flutter
flutter pub get
flutter test
flutter build apk --release
```

---

## Home Wi-Fi Sync (PC ↔ Android)

1. Open **PersonalBank** on your PC (automatically starts the embedded LAN server and UDP `8788` discovery).
2. In **PersonalBank Android** on the same Wi-Fi network, go to **Sync & Profile** → **Discover PC on my Wi-Fi** → enter the **6-digit PIN** shown on your PC → **Sync Now**.

---

## Roadmap

- Monthly report export to PDF / Excel.
- Recurring fixed expense templates (rent, utilities, transit).
- Additional languages (Portuguese, French, etc.) built on top of the v1.8.0 i18n architecture.
- Ongoing refinements to the deterministic savings-cut engine and desktop/mobile UX.

---

## Support the Project (100% Optional)

**PersonalBank is and will always remain 100% free, open-source (MIT), with zero ads and zero subscriptions.**  
If the app helped you organize your finances or save money and you'd like to buy me a coffee (or help cover the one-time $25 Google Play publishing fee), voluntary support is always appreciated — zero pressure:

[![Support on Ko-fi](https://img.shields.io/badge/Buy%20me%20a%20coffee%20on-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/srmochi)

---

## License

Distributed under the **MIT License** — see [LICENSE](LICENSE). Free, open-source, and non-profit.
