![Brave Browser](./docs/images/brave.svg)

# Brave Android Custom (`com.tech.brave`)

Кастомная сборка **Brave для Android (`arm64`)** на базе `brave-core` (`v1.100.59` / Chromium `158.0.8127.92`), унифицированная с [Brave Desktop Custom](https://github.com/darakcheeff/brave-desktop/tree/custom-desktop) и очищенная от Google Mobile Services (GMS), телеметрии, навязчивого онбординга и лишних модулей (Wallet, Rewards, Ads, VPN, Brave Origin).

> **Визуальное отличие:** иконка приложения перекрашена из оранжевого в **изумрудно-зелёный**, чтобы легко отличать кастомную сборку от официального Brave.

---

## Основные возможности

### 1. Работа без Google Mobile Services (GMS-free)
- Удалена зависимость от Google Play Services / SafetyNet (`SafetyNet` не вызывается, отсутствуют системные уведомления GMS).
- Полностью совместимо с устройствами **Huawei (без GMS)** и чистыми AOSP/LineageOS-прошивками.

### 2. Встроенный Tor (`.onion`)
- Встроенный бинарник `libtor.so` (`extractNativeLibs="true"`), без необходимости ставить Orbot.
- Отдельный пункт меню **New Tor Tab** и настройки **Tor (.onion) Integration** (SOCKS5 `127.0.0.1:9050`, Control `127.0.0.1:9051`, авто-маршрутизация `.onion`, мосты).
- Стартовая страница Tor в стиле десктопного Brave с живым отображением прогресса подключения (`0% → 100%`).
- Трафик обычных вкладок идёт напрямую, трафик Tor-вкладок — через сеть Tor.

### 3. Brave Leo AI: без баннеров, с синхронизацией и массовым удалением
- Модель `Automatic` работает без предварительного принятия соглашений; удалены opt-in, предупреждения о хранении истории и премиум-баннеры (`BuildState()` унифицирован с Desktop).
- **Полная двусторонняя синхронизация (`AI_CHAT_CONVERSATION`)** через Brave Sync между Android и Desktop — включается тумблером **«Разговоры с Лео AI»** в *Настройки → Синхронизация → Настройки синхронизации*.
- **Массовое удаление диалогов** в истории `brave://leo-ai` (кнопка **Select** → выбор нужных чатов / **All** → **Delete**).

### 4. Поддержка расширений Chrome Web Store и контроль обновлений
- Работает страница `brave://extensions/` и раздел настроек **Extensions**.
- Автообновление расширений отключено по умолчанию; поддерживается закрепление версий (**Version Pinning**) и ручная проверка обновлений.
- Для `chromewebstore.google.com` и `chrome.google.com` автоматически включается десктопный User-Agent (кнопка **«Установить»** доступна сразу).

### 5. Встроенный Stealth MCP Server (`AI Automation & Stealth MCP`)
- Локальный HTTP/JSON-RPC 2.0 сервер на `http://127.0.0.1:8765` с авторизацией по `Authorization: Bearer <token>` (просмотр/копирование токена и JSON-конфига в настройках).
- Работает нативно внутри процесса браузера **без CDP/DevTools, без Playwright/WebDriver и без флагов автоматизации** (`navigator.webdriver = false`, подавление инфобаров).
- Эндпоинты: `GET /health`, `GET /status`, `POST /mcp`.
- Методы: `initialize`, `notifications/initialized`, `tools/list`, `tools/call`.
- Поддерживаемые инструменты:
  - `browser_navigate` (`url`, `new_tab`) — переход по URL в активной или новой вкладке;
  - `browser_get_dom` (`mode`: `markdown | text | dom`, `selector`) — извлечение содержимого страницы;
  - `browser_click` (`selector`, `x`, `y`) — клик по CSS-селектору или координатам;
  - `browser_type` (`text`, `selector`) — ввод текста с синтетическими событиями;
  - `browser_screenshot` (`quality`) — скриншот страницы в base64 JPEG;
  - `browser_tab_management` (`action`: `list | switch | new | close`, `tab_id`, `url`) — управление вкладками;
  - `browser_evaluate_script` (`script`) — выполнение JavaScript в контексте страницы.

### 6. Синхронизация Brave Shields (`ShieldsSyncBridge`)
- Реализован унифицированный с Desktop мост `ShieldsSyncBridge` (`components/brave_shields/content/browser/shields_sync_bridge.*`), синхронизирующий через **Brave Sync**:
  - пользовательские фильтры (`custom_filters`);
  - подписки на списки фильтров (`subscriptions`);
  - посайтовые настройки Shields (`site_settings` ↔ `HostContentSettingsMap`).
- Слияние правил выполняется детерминированно (`MergeRules`) без потери локальных и удалённых правил.

### 7. Изолированные профили и Backup & Restore (`.bravebak`)
- Раздел **Profiles**: создание изолированных профилей с раздельной историей, закладками и cookies, поддержка multi-window / split-screen.
- Раздел **Backup & Restore**: экспорт и импорт зашифрованных архивов `.bravebak` (AES-256-GCM + PBKDF2) с профилями, закладками, расширениями и правилами Shields.

### 8. Чистые настройки по умолчанию
- Поисковая система по умолчанию: **Google** (для обычных и приватных вкладок), **Brave Search** (для вкладок Tor).
- Удалён пункт **Brave Origin**.
- Отключены по умолчанию: нижняя панель инструментов, отчёты аналитики/конфиденциальности, автосохранение паролей, адресов и банковских карт.

---

## Подключение к MCP через ADB

```bash
adb forward tcp:8765 tcp:8765
curl -X POST http://127.0.0.1:8765/mcp \
  -H "Authorization: Bearer <ТОКЕН_ИЗ_НАСТРОЕК_MCP>" \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list","params":{}}'
```

---

## Сборка (CI)

Сборка `arm64` APK выполняется через GitHub Actions ([`.github/workflows/build-android.yml`](.github/workflows/build-android.yml)) на ветке `custom-android` (запуск вручную через `workflow_dispatch`, с инкрементальными чекпоинтами).
