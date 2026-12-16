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
- producent sprzętu z adresu BSSID (tabela IEEE MA-L w `shared/oui.txt`), standard Wi-Fi (4/5/6/6E/7) i szerokość kanału tam, gdzie system je podaje
- karta „Połączono z…”: sieć, pasmo, kanał, sygnał, prędkość łącza; połączona sieć jest zaznaczona na liście
- obciążenie każdego kanału w % z oceną (wolny / zajęty / przeciążony); rekomendacja pomija kanały DFS w 5 GHz
- ukryte sieci: jeśli ten sam router nadaje też widoczną sieć (prawie ten sam BSSID), program podaje domysł nazwy
- przybliżona odległość od routera (szacunek, ściany tłumią sygnał) i przycisk „Pauza”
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
- Producenta, standardu i szerokości nie zawsze da się ustalić: `netsh` nie podaje szerokości, a `nmcli` standardu; Android podaje oba (od API 30).
- Odległość liczona jest ze wzoru dla swobodnej propagacji, więc to tylko orientacyjny szacunek.
- Tabela producentów pochodzi z publicznego rejestru IEEE (skrócone nazwy); odświeżysz ją skryptem opisanym w `shared/oui.txt` (format `AABBCC;Nazwa`) i `node desktop/sync.js`.
- Windows 11 wymaga włączonej lokalizacji, żeby `netsh` zwracał sieci.
- Android wymaga zgody na lokalizację i włączonej lokalizacji; ogranicza też skany do ok. 4 na 2 minuty (można wyłączyć w opcjach programisty).
- macOS: nowsze wersje usunęły narzędzie skanowania; użyj strony z wklejonym wynikiem.

## Menedżer Paker
Gotowy wpis do katalogu: `wpis-do-apps.json` (kategoria „Narzędzia”). Dodaj go do `apps.json` na stronie
(i do kopii w repo Paker-Menedzer) **dopiero po pierwszym wydaniu**, bo Menedżer pobiera instalator z GitHub Releases.
Ikonę `shared/icon.png` wgraj na stronę jako `img/wifi-scanner.png`.

## Standard

Program trzyma się [standardu programów Paker](https://jkusa87-art.github.io/STANDARD.md): instalator, ikona i animacja, 14 języków, motyw, pasek banerowy.
