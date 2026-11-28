# BasketPlayBook

Aplikacja na Androida (Kotlin + Jetpack Compose) dla trenerów koszykówki: rysowanie animowanych zagrywek na połowie boiska i ich odtwarzanie. Działa offline i nie wymaga logowania.

## Etap 1 – core (gotowy)

- Połowa boiska FIBA (15 × 14 m) z marginesem na wybicia z autu.
- Do 10 zawodników (5 ataku – niebieskie, 5 obrony – białe z czerwoną obwódką) oraz piłka.
- Numery zawodników: `00` oraz `0–99` (przytrzymaj zawodnika → zmień numer / usuń).
- **Ustawienie początkowe** → **Nagrywaj ruchy**: każde przeciągnięcie zawodnika lub piłki jest zapisywane jako ścieżka.
  Wszystkie ruchy w jednym kroku odtwarzają się jednocześnie, kolejne kroki – po kolei (bez limitu kroków).
- Piłka jest zawsze u jednego z zawodników (nie można jej usunąć). Przeciągnięcie piłki do zawodnika = podanie
  (odbiorca podświetla się w trakcie przeciągania); upuszczona z dala od zawodników wraca do właściciela.
  Zawodnik z piłką prowadzi ją ze sobą (kozłowanie). Kilka podań w jednym kroku wykonuje się po kolei.
- Cofnij, usuń krok, podgląd, zmiana nazwy.
- Odtwarzacz: play/pauza, oś czasu, poprzedni/następny krok, prędkość 0.5x / 1x / 2x.
- Zapis zagrywek w lokalnej bazie (Room), lista z edycją i usuwaniem.

## Następne etapy

- Playbooki, drużyny i przypisywanie playbooków do drużyn.
- Eksport zagrywek do GIF i wysyłka e-mailem do zawodników (internet sprawdzany dopiero przy wysyłce).

## Budowanie i testy

Wymagane: JDK 17+ i Android SDK (API 36). Projekt otwiera się w Android Studio 2025+.

```powershell
.\gradlew.bat assembleDebug               # APK: app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest           # testy logiki (silnik, edytor, JSON)
.\gradlew.bat connectedDebugAndroidTest   # testy na emulatorze/urządzeniu (Room + UI)
```

## Struktura

| Pakiet | Zawartość |
| --- | --- |
| `model` | Dane zagrywki (`PlayData`, `Step`, `Move`), wymiary boiska, walidacja numerów |
| `engine` | `PlayEngine` – obliczanie pozycji w dowolnym momencie animacji (czysty Kotlin) |
| `editor` | `PlayEditor` – operacje edycji (dodawanie, przeciąganie, kroki) |
| `data` | Room + serializacja JSON |
| `ui` | Ekrany Compose: lista, edytor, odtwarzacz, rysowanie boiska |
