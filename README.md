# WiFi Scanner by Paker — znajdzie każdą sieć

Skaner sieci Wi-Fi z rodziny Paker w trzech wersjach, ze wspólnym kodem analizy (`shared/`).

| Wersja | Folder | Co robi |
|---|---|---|
| Komputer (Windows, Linux) | `desktop/` | Skanuje sieci systemowo (`netsh` / `nmcli`), wykres w czasie rzeczywistym |
| Android | `android/` | Skanuje z telefonu, tryb „Szukaj routera” z dźwiękiem |
| Strona | `web/` | Analizuje wynik wklejony lub wczytany z aplikacji (przeglądarka nie potrafi skanować Wi-Fi) |

## Funkcje
- lista sieci: nazwa, BSSID, sygnał (dBm), kanał, pasmo 2.4/5/6 GHz, zabezpieczenia
- wykres zatłoczenia kanałów i rekomendacja najlepszego kanału
- ocena zabezpieczeń (otwarta / WEP / WPA / WPA2 / WPA3)
- wykres sygnału w czasie, filtry, sortowanie, eksport CSV i JSON
- „Szukaj routera”: duży licznik dBm, a na Androidzie piknięcia, które przyspieszają przy zbliżaniu
- brak wysyłania danych — wszystko lokalnie

## Uruchomienie
- Komputer: `cd desktop && npm install && npm run sync && npm start`
- Strona: `./sync.sh` i otwórz `web/index.html` (albo wdróż folder `web/` na GitHub Pages)
- Android: `cd android && gradle assembleDebug` (JDK 17 + Android SDK)
- Testy parserów: `node tests/test.js`

## Wydanie
Wypchnij tag `vX.Y.Z` — workflow `Release` zbuduje APK, instalator Windows i AppImage i dołączy je do wydania.

## Uwagi
- Windows 11 wymaga włączonej lokalizacji, żeby `netsh` zwracał sieci.
- Android wymaga zgody na lokalizację i włączonej lokalizacji; ogranicza też skany do ok. 4 na 2 minuty (można wyłączyć w opcjach programisty).
- macOS: nowsze wersje usunęły narzędzie skanowania; użyj strony z wklejonym wynikiem.

## Menedżer Paker
Gotowy wpis do katalogu: `wpis-do-apps.json` (kategoria „Narzędzia”). Dodaj go do `apps.json` na stronie
(i do kopii w repo Paker-Menedzer) **dopiero po pierwszym wydaniu**, bo Menedżer pobiera instalator z GitHub Releases.
Ikonę `desktop/icon.png` wgraj na stronę jako `img/wifi-scanner.png`.
