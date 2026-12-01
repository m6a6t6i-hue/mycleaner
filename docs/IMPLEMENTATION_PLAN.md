# Mylean — plan wdrożenia (2026-12-01)

## Cel
Wspólny lokalny frontend HTML/CSS/JS dla Android WebView (Java 17) i Windows WebView2 (.NET 8). Zachować istniejące silniki, klasy, identyfikację aplikacji oraz zabezpieczenia operacji plikowych. Wydanie APK i EXE z GitHub Actions po przejściu testów.

## UI i dostępność
- Menu 2×2: Sprzątanie, Czyszczenie dysku, Odzyskiwanie plików, Stan dysku.
- Kolorystyka: niebieski #1255A2, aktywny #1478E8, akcje destrukcyjne #DA3832, sukces #258044, istniejący znak M #08666A. Nie zastępować go wymyślonym logo.
- Motywy: System (domyślny), Jasny, Ciemny; zapamiętanie wyboru, reakcja na zmianę systemu, kontrast i czytelność wszystkich dialogów. PL/EN, responsywność, dotyk min. 48 dp, klawiatura i fokus na PC.
- Każde narzędzie ma przygotowanie, postęp, wynik, obsługę błędu i anulowania. Procent tylko przy znanym mianowniku; dane wynikowe wyłącznie z silnika.

## Sprzątanie
Jedna lista grup wersji, identycznych kopii, bezpiecznych plików tymczasowych i innych kandydatów. Najwyższa pewnie rozpoznana wersja jako rekomendacja; niepewne grupy zachować. Przy zachowywanym pliku pełna nazwa, ścieżka, rozmiar, data. Zmiana rekomendacji, sortowanie, podgląd, porównanie dwóch plików, możliwość zachowania wielu wersji. Podsumowanie aktualizowane po każdej decyzji. Przycisk Wykonaj sprzątanie i jawne potwierdzenie.
Identyczność wyłącznie po porównaniu zawartości. Chronić projekty, kopie zapasowe, system i podobne zdjęcia. Nie rozszerzać uprawnień destrukcyjnych bez walidacji natywnej. Ponowna walidacja przed zmianą, brak podwójnego liczenia. Kwarantanna na tym samym woluminie nie zwalnia miejsca; raport rozróżnia potencjalne i faktyczne oszczędności.

## Nadpisywanie wolnego miejsca
Wybór woluminu, rozmiaru, rezerwy miejsca, Zero (00), One (FF), Random, Alternating, własna sekwencja 1–35 przebiegów. Opcjonalne historyczne presety DoD 3/7, Schneier 7, Gutmann 35, wyłącznie z dokładnie zdefiniowaną sekwencją i testami; nie sugerować certyfikacji. Weryfikacja odczytem opcjonalna. Pokazać sumę zapisu, postęp całkowity i bieżącego przebiegu, prędkość, czas, wynik weryfikacji. Wyłącznie własne pliki robocze, bez surowego zapisu na dysk i modyfikacji istniejących danych. Dynamiczna rezerwa, kontrola wolnego miejsca, anulowanie, sprzątanie po błędzie i awarii. Android flash/SSD: brak gwarancji fizycznego nadpisania; wielokrotne zapisy zużywają pamięć. Raportować faktycznie zapisane bajty.

## Odzyskiwanie
Najpierw istniejąca kwarantanna oraz dostępne źródła systemowe, wybór plików, podgląd, miejsce docelowe, brak nadpisywania. Android bez roota nie ma dostępu do surowych bloków pamięci; nie symulować głębokiego odzyskiwania. Windows: głębokie odzyskiwanie jako osobny etap po testach, tylko odczyt źródła i zapis na innym woluminie.

## Stan dysku
Pojemność, wolne/zajęte, kategorie danych, największe pliki i katalogi, sortowanie, mapa zajętości, historia lokalna. Wspólny indeks ze sprzątaniem; rozróżnić zakres skanu od całego woluminu i nieznane dane. Parametry/SMART/temperatura/zużycie tylko jeśli rzeczywiście dostępne. Benchmark opcjonalny, na własnym pliku roboczym z rezerwą i sprzątaniem.

## Etapy i kryteria
1. Wspólne motywy, menu i nawigacja; zachowanie istniejących widoków.
2. Ujednolicenie rekomendacji, podglądu i selekcji; walidacja i raport sprzątania.
3. Silnik nadpisywania, metody, anulowanie, weryfikacja i testy na małych plikach.
4. Odzyskiwanie z realnych źródeł i bezpieczny zapis.
5. Analiza zajętości, historia, parametry i benchmark.
6. Lokalizacja, testy UI i regresji, testy natywne Android/Windows, build APK/EXE.
7. Publikacja po sukcesie CI, zachowanie historii Git i stabilnej identyfikacji pakietu.

## Testy obowiązkowe
Brak utraty danych poza jawnie potwierdzonymi operacjami, zmiana pliku po skanie, brak miejsca, odmowa dostępu, anulowanie, awaria, konflikt ścieżek, brak danych SMART, zmiana motywu systemowego, oba motywy i rozmiary ekranów. Stany niedostępne oznaczać jasno, bez fikcyjnych danych. Nie publikować jako kompletnego wydania funkcji, które nie przeszły testów.

## Etap wdrożeniowy: Android — usuwanie identycznych kopii
Gałąź feature/android-cleanup: jawne potwierdzenie listy, ponowna walidacja natywna identyfikatorów, lokalizacji, SHA-256 ze skanu, zawartości bajt po bajcie i metadanych. Żaden zachowywany plik nie może być równocześnie celem usunięcia. Trwałe usuwanie wyłącznie w publicznych katalogach pamięci głównej; wersje, chronione ścieżki, kosz i karta SD poza tym etapem. Raportuje rozmiary usuniętych plików (nie pomiar przyrostu wolnych bloków). Anulowanie zatrzymuje kolejne operacje, nie cofa wykonanych. Kwarantanna, odzyskiwanie i sprzątanie wersji pozostają do osobnego wdrożenia. Testy gałęzi bez publikowania release.

## Wersje i przywracanie — etap testowy
Na gałęzi feature/version-vault starsze dokumenty i instalatory wymagają jawnego wyboru pojedynczej wersji. Natywny silnik sprawdza dopuszczalny typ i lokalizację, zapisuje hash obu plików przy wyborze, ponownie sprawdza go przed przeniesieniem, zapisuje metadane oryginału, a następnie używa atomowego przeniesienia do .myleaner-quarantine. Nie usuwa trwale różnych wersji. Przywracanie do pierwotnej ścieżki bez nadpisywania, z weryfikacją i wymuszeniem zapisu przed usunięciem pliku roboczego z kwarantanny. Przerwane przywrócenie może pozostawić częściową kopię docelową; oryginał zachowuje się w kwarantannie. Zysk z samego przeniesienia wynosi 0 B. Usuwanie kwarantanny i kosza systemowego pozostaje odrębnym etapem. Test emulatora obejmuje przeniesienie i przywrócenie pliku o innej zawartości niż zachowywana wersja.
