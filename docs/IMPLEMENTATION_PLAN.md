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

## 0.2.26 — stan dysku i historia
Wspólna mapa zajętości pozwala przechodzić przez podkatalogi i przeglądać pliki, pokazując sumy rekurencyjne wyłącznie w zakresie skanu. Historia lokalna przechowuje do 50 zagregowanych wyników analizy, usuwania kopii Android i nadpisywania, bez nazw plików. Historia nie jest dziennikiem audytowym i może być wyczyszczona. SMART i benchmark pozostają do wdrożenia.

## 0.2.27 — integracja kwarantanny Android
Przeniesienie wyłącznie jawnie wybranych wersji; zachowuje 0 B zysku, blokuje jednoczesne usunięcie pliku lub jego zachowywanej wersji przez plan kopii. Natywna walidacja ścieżek, katalogów projektów, SHA-256, token jednorazowy i przywracanie bez nadpisywania. Przy błędzie przywrócenia źródło pozostaje w kwarantannie; może pozostać częściowy plik docelowy. Historia zawiera przeniesienia i przywrócenia. Testy emulatora i UI przed publikacją.

## 0.2.29 – zbiorcze sprzątanie Android
Domyślnie plan obejmuje usuwanie zweryfikowanych identycznych kopii, rozpoznanych starszych wersji z dopuszczonych lokalizacji i plików dostępnego kosza pamięci głównej. Decyzje można zmienić przed jednym zbiorczym potwierdzeniem. Kwarantanna jest opcjonalna i nie zwiększa zysku. Brak jednoznacznego wyboru wersji, chronione ścieżki i brak dostępu oznaczają pozostawienie plików. Natywny silnik ponownie sprawdza każdą operację; starsze wersje są weryfikowane i zatwierdzane tokenem przed usunięciem, kosz MediaStore ma warunek is_trashed na DELETE. Android/.Trash obejmuje wyłącznie dostępne zwykłe pliki w pamięci głównej. Po zakończeniu raport pokazuje rozmiary usuniętych danych, pomiar wolnego miejsca, pominięte operacje i resetuje skan. Windows pozostaje na dotychczasowym etapie kwarantanny. Test emulatora obejmuje wspólne usunięcie kopii, starszej wersji i kosza oraz zachowanie najnowszej wersji.

## 0.2.30 – Android: natywna praca w tle
Skan, zbiorcze sprzątanie oraz nadpisywanie wykonywane przez jedną usługę foreground dataSync, niezależną od WebView i cyklu życia Activity. Jedno powiadomienie z postępem, zatrzymaniem i otwieraniem aplikacji; końcowe powiadomienie zastępuje postęp. Wynik i bieżący postęp pozostają w procesie do odczytu po ponownym otwarciu, historia zapisywana natywnie. Usługa nie uruchamia ponownie destrukcyjnych operacji po zabiciu procesu; force stop, restart telefonu i limity systemowe mogą je przerwać. Uprawnienie powiadomień Android 13+ jest opcjonalne dla działania foreground service, ale wymagane do widoczności w szufladzie. Windows bez zmian.

## 0.2.31 – odzyskiwanie Windows, etap 1
Szybki skan metadanych przez The Sleuth Kit fls/icat. Silnik instalowany osobno z oficjalnej paczki; wybór fls.exe, dysku lub obrazu RAW, offset sektora, selekcja wyników, odczyt do nowego katalogu na innym woluminie logicznym. Nie gwarantuje integralności i nie rozpoznaje jeszcze fizycznej tożsamości dysków. Brak automatycznej eskalacji administratora, głębokiego skanu i analizy Androida. Test parsera w self-test. QPhotoRec/PhotoRec planowany osobno.

Zapis odzyskanych plików wymaga potwierdzenia innego fizycznego nośnika przez IOCTL_VOLUME_GET_VOLUME_DISK_EXTENTS; odmawia w razie braku danych. Obraz RAW jest sprawdzany pod kątem zmiany rozmiaru/czasu. Nie gwarantuje to integralności danych z aktywnego woluminu.

## 0.2.32 – głębokie odzyskiwanie Windows
PhotoRec z osobno pobranej oficjalnej paczki, uruchamiany bez powłoki z jawnie wybranymi typami plików. Tryb całej fizycznej pamięci albo obrazu RAW (bez wybierania partycji), zapis na innym fizycznym nośniku, własny nowy katalog, postęp oparty o liczbę i rozmiar odnalezionych plików bez sztucznego procentu, anulowanie, rezerwa miejsca 256 MiB. Wyniki mogą obejmować istniejące i usunięte dane; integralność niepotwierdzona. Nie dołączamy jeszcze binariów ani nie deklarujemy pełnej walidacji na rzeczywistych nośnikach. Test poleceń i odrzucenia nieobsługiwanych typów w Windows self-test.

## 0.2.33 – odzyskiwanie Android bez roota
Osobny skan dostępnych plików kosza MediaStore i Android/.Trash, miniatur w znanych publicznych katalogach oraz jawnych archiwów/kopii w katalogach Backup/Backups. Wyniki nie potwierdzają trwałego usunięcia oryginału. Odczyt z ponowną kontrolą tożsamości, rozmiaru, daty i SHA-256, kopie w nowym katalogu w Pobranych, bez usuwania źródeł i bez nadpisywania. Skan i kopiowanie w usłudze foreground z możliwością zatrzymania między plikami. Brak surowego dostępu, prywatnych katalogów i głębokiego skanu. Kwarantanna dostępna z narzędzia Sprzątanie. Zapis do pamięci telefonu może utrudnić inne metody odzyskiwania; użytkownik jest ostrzegany. Test emulatora obejmuje niezależne wykrycie i skopiowanie pliku kosza.

## 0.2.34 – obrazy nośników Android
Bez roota: odczyt losowy obrazu przez systemowy selektor dokumentów, w usłudze foreground. Carving ciągłych JPEG, PNG (CRC chunków) i WAV (struktura RIFF), ograniczenia 256 MiB na plik i 2000 wyników; nie rozpoznaje fragmentacji ani stanu usunięcia. Zapis wybranych wyników na odrębnym lokalnym woluminie przez SAF, SHA-256 przed i po zapisie, bez nadpisywania. Weryfikacja strukturalna nie oznacza poprawnego dekodowania. Windows zachowuje istniejące fls/icat/PhotoRec. Root usunięty z planu. Test JVM obejmuje przekroczenie granicy bufora, uszkodzony CRC, WAV i anulowanie. Integracja SAF wymaga testów na fizycznych nośnikach.

## 0.2.35 – niedokończone pobrania Android
Osobna kategoria w sprzątaniu, wyłącznie jawnie zaznaczone .crdownload/.part/.download w głównym publicznym Download, starsze niż 30 dni i do 256 MiB. Domyślnie pozostają na dysku: mogą być potrzebne do wznowienia. Wyłączone z automatycznych grup kopii/wersji, nawet gdy świeże. Walidacja ścieżki, projektu, regularnego pliku bez dowiązań i metadanych tożsamości oraz SHA-256 przed usunięciem. Wspólny plan, postęp, wynik i historia. Nie czyścimy ogólnych .tmp, kopii zapasowych ani cache innych aplikacji. Windows – bez zmian w tej wersji.

## 0.2.36 – zbiorcze sprzątanie Windows
Wspólny przepływ z Androidem: kopie, jednoznaczne wersje, dostępny kosz skanowanego woluminu, opcjonalne stare niedokończone pobrania. Trwałe usuwanie wyłącznie w znanych folderach użytkownika, poza projektami i chronionymi lokalizacjami. Windows wersje ograniczone do tego samego katalogu, formatu, jawnej rodziny numerycznej i wariantu. Identyczność kopii ponownie weryfikowana na uchwytach; tożsamość pliku, brak dodatkowych strumieni i dowiązań oraz SHA-256 sprawdzane przed usunięciem. Kosz przez SHQueryRecycleBin/SHEmptyRecycleBin na jednym woluminie, agregat całego kosza, ponowna kontrola rozmiaru/liczby, zmiana rozmiaru raportowana osobno od usuniętych danych. Nie jest to atomowa migawka kosza. Kwarantanna historyczna oddzielna. Anulowanie pomiędzy plikami, reset skanu i raport. Test rzeczywistego usuwania wyłącznie w izolowanym katalogu testowym Pobrane; brak automatycznego testu opróżnienia realnego kosza użytkownika.

## 0.2.37 – benchmark
Windows: wybór lokalnego katalogu/dysku, Android: pamięć wewnętrzna aplikacji. Test 64/256/512 MiB, zapis sekwencyjny z synchronizacją (Flush(true)/fsync), odczyt sekwencyjny z cache systemowym, rzeczywiste MB/s, anulowanie, rezerwa minimum 1 GiB lub 5% pojemności. Wyłącznie własny unikatowy plik; Windows DeleteOnClose, Android usuwa w finally. Bez deklaracji surowej szybkości, IOPS ani wyniku sprzętowego. Ostrzeżenie przed zapisem na nośniku przeznaczonym do odzyskiwania. Android usługa foreground, powiadomienia i historia. Test Windows zapis/odczyt i anulowanie, test emulatora i interfejsu. Poprawka testu plików tymczasowych: etykieta dostępności sekcji nie zawiera licznika.

## 0.2.38 – kondycja nośników
Windows: jawne odświeżenie lokalnych, tylko odczytowych Get-PhysicalDisk / Get-StorageReliabilityCounter z wbudowanego PowerShell bez profilu, bez interpolacji parametrów UI, z limitem czasu 25 s. Model, typ, magistrala, stan, temperatura, zużycie, godziny pracy i nieskorygowane błędy, jeśli dostawca je raportuje; brak danych nie jest zerem. Nie jest to pełna tabela SMART, wartości domyślne sterownika nie są dowodem zdrowia. Woluminy logiczne osobno, bez niepotwierdzonego przypisania fizycznego. Android: publiczny StorageManager/StatFs, stan montowania, pojemność, wolne miejsce, wymienność/emulacja; bez roota i bez danych SMART. Test parsera Windows, widoku obydwu platform i odczytu woluminu Android. Brak automatycznej eskalacji administratora, brak cyklicznego monitoringu i brak modyfikacji nośników.

## 0.2.39 – rozszerzone nadpisywanie
Presety 1 losowy / 3 (00, FF, losowy) / 7 (00, FF, 55, AA, 00, FF, losowy), wzory 55/AA także w sekwencji własnej 1–35 przebiegów, maksymalny zakres z zachowaniem rezerwy. Weryfikacja SHA-256 każdego przebiegu domyślnie aktywna, postęp obejmuje zapis i odczyt oraz sygnalizuje synchronizację. Raport osobno zapisane i odczytane bajty, ukończone i zweryfikowane przebiegi. Nadal wyłącznie wolne miejsce na woluminie danych aplikacji; żadna deklaracja zgodności z normą ani fizycznego wymazania SSD/flash, odczyt może korzystać z cache. Wiele przebiegów zwiększa zużycie pamięci. Test Windows izolowany 1 MiB × 4, test anulowania i presetów UI. Android native smoke całego nadpisywania pozostaje do potwierdzenia.

## 0.2.40 – lokalizacja PL/EN
Przełącznik języka w nagłówku, niezależny od motywu, zapis w rejestrze Windows i SharedPreferences Android. Katalog tłumaczeń tekstów UI, bez tłumaczenia nazw plików, zawartości i kluczy nawigacji. Lokalny format liczb i dat; najczęstsze błędy, komunikaty postępu, dialogi i powiadomienia z katalogu. Nieznane komunikaty systemowe zachowują oryginalną treść; audyt pozostałych tekstów i pełna walidacja angielskiego nadal wymagane. Test zmiany języka obu platform i powrotu do polskiego. Naprawa scenariusza emulatora: powrót do początku ekranu przed uruchomieniem benchmarku.

## 0.2.41 – pierwszy etap UX i poprawka odzyskiwania
Nowy pulpit z animowanym wskaźnikiem pojemności i dominującym sprzątaniem; ustawienia języka i motywu w rozwijanym menu. Koła zębate i wskaźnik postępu oparty na raportowanych danych, animacje sekcji i przycisków, odznaka i efekt ukończenia tylko po pełnym powodzeniu, wykres rozkładu planu i kategorii zeskanowanych danych, wykresy rzeczywistych wyników benchmarku, opcje zaawansowane nadpisywania. Redukcja ruchu respektuje ustawienie systemowe. Nie zmieniono algorytmów sprzątania ani zasad potwierdzeń. Android: wyłączono skanowanie zwykłych cache miniatur; ścieżki .thumbnails/thumbnails/.thumbs/hlthumbs odrzucane także w koszu/kopiach. Nie ma wiarygodnego publicznego powiązania miniatury z usuniętym oryginałem; nie zgadujemy. Test emulatora z istniejącym zdjęciem i miniaturami, UI i wykresy w testach layout. Stałe podpisywanie APK nie jest jeszcze skonfigurowane (wymaga klucza i GitHub Secrets).

Dodatkowo: niezależny przełącznik kategorii w wynikach zmienia rzeczywisty plan (bez ingerowania w decyzje per plik), tymczasowe domyślnie odznaczone; zaznaczenie ich kategorii to jawny wybór wszystkich kwalifikujących się pobrań. Zysk kopii obejmuje także kopie pokazane w szczegółach wersji, bez podwójnego sumowania. Wizualne rozróżnienie zachowywanych i usuwanych plików. Test UI przełącza kopie i kosz i sprawdza realne plany.

## 0.2.42 – ostrzeżenie i dopracowanie wyników
Obowiązkowa akceptacja ostrzeżenia o ryzyku trwałej utraty danych przed dostępem do narzędzi, dokładny tekst PL i wersja EN, osobny wybór języka, niezaznaczony checkbox, brak możliwości zamknięcia przez Escape/Back, zapisana wersja ostrzeżenia data-loss-v1 w SharedPreferences/rejestrze, natywna blokada RPC do czasu akceptacji. Powiadomienia Androida proszą o zgodę dopiero po akceptacji. Akceptacja nie zastępuje indywidualnych potwierdzeń usuwania. Podsumowania grup kopii/wersji, oznaczenia decyzji, podsumowanie bajtów w potwierdzeniu, leniwe tworzenie pełnej listy operacji, płynny pierścień postępu także dla nadpisywania Windows. Testy startu, blokady, akceptacji i ponownego uruchomienia. Bez zmiany algorytmów sprzątania. Stały podpis APK nadal nie skonfigurowany.

## 0.2.43 – odzyskiwanie i diagnostyka UX
Wspólna lista wyników odzyskiwania dla kosza/kopii Android, obrazów RAW i rekordów Windows: liczba i rozmiar wyników, wybrane pliki i rozmiar, wyszukiwanie, filtrowanie, sortowanie, zaznaczenie widocznej strony, czyszczenie wyboru, 100 wyników na stronę. Wybór utrzymany przy zmianie filtra. Dodatkowa filtracja ścieżek miniatur po stronie UI, niezależnie od silnika; bez generowania miniatur z cache. Animacja zębatek także w Windows recovery, szybki skok do diagnostyki, statusy sprzętowe i pierścienie zajętości woluminów. Bez zmian mechanizmu odzyskiwania, niepotwierdzone wyniki nadal opisane jako takie. Test UI selekcji i ukrywania miniatur. Nie skonfigurowano stałego podpisu APK.

Poprawka testu natywnego WebView2: sprawdza widoczne ostrzeżenie, zablokowany przycisk akceptacji, wykonuje kliknięcie checkboxa i akceptacji, czeka na ekran główny. Akceptacja testowa przechowywana w pamięci, nie zapisuje zgody użytkownika do rejestru. Liczenie typów odzyskiwania w jednym przebiegu zamiast wielokrotnego filtrowania.

## 0.2.44 – historia i ustawienia
Dedykowany ekran historii z ustawień, filtry rodzaju i statusu, ikony wyników i podsumowanie ostatnich operacji, skrót z analizy pamięci, data ostatniego skanu na pulpicie. Ostrzeżenie dostępne ponownie w ustawieniach bez zmiany zapisanej zgody. Animowane liczniki wyników operacji, respektujące ograniczenie ruchu. Podpis APK wymaga osobnej konfiguracji.

Podpis APK: konfiguracja Gradle/CI dla stałego magazynu PKCS12 w GitHub Secrets, kontrola odcisku certyfikatu, bez zapisywania kluczy w repozytorium. Dopóki właściciel nie skonfiguruje sekretów, APK testowe używają klucza debug i nie gwarantują aktualizacji; publikacja main jest wstrzymana bez stałego klucza. Szczegóły w docs/ANDROID_SIGNING.md.

## 0.2.46 – poprawki UX z telefonu
Największe pliki i pliki katalogu: kompaktowe wiersze z ikoną typu, rozmiarem, proporcjonalnym paskiem, krótką ścieżką, wyszukiwaniem i filtrem. Szczegóły, podgląd i porównanie dostępne po kliknięciu; brak automatycznego usuwania z analizy. Porównanie: dwa wyraźne pliki A/B, status zgodności, czytelne różnice, jawne decyzje grupy wersji (tylko plan). Nadpisywanie: domyślnie cała dostępna przestrzeń z rezerwą, opcjonalna ilość w GB, informacja o ryzyku i braku odzyskiwania miejsca, wykres zakresu, techniczne metody i sekwencje schowane w zaawansowanych, rzeczywiste wartości potwierdzenia, dotychczasowe ograniczenia silnika bez zmian. Testy UI.

0.2.46 desktop: stała nawigacja, większy obszar roboczy, kompaktowy pulpit z historią, listy grup obok szczegółów, tabela największych plików z panelem inspektora, większe okno porównania, odrębny responsywny układ. Mobilny układ bez panelu nawigacji. Zmiana głównej wersji w porównaniu jawnie przelicza plan całej grupy; zachowanie obu wyklucza oba z planów wersji/kopii. Nie zmieniono natywnego silnika usuwania.

## 0.2.47 – animacje operacji
Skanowanie: animowany skaner i rzeczywiste liczniki; sprzątanie: przepływ ikon plików do kosza, licznik przetworzonych elementów i bajtów; odzyskiwanie: składanie pliku z fragmentów, rzeczywiste liczniki, bez udawania wyniku; benchmark: animowana ilustracja pomiaru. Nadpisywanie: mapa 288 (Android) lub 576 (Windows) bloków logicznego pliku roboczego w stylu defragmentatora. Native Android/Windows raportuje rozmiar, liczbę przebiegów, zapisane i odczytane bajty, zakończone i zweryfikowane przebiegi. Zielony wyłącznie po sprawdzeniu SHA-256 całego przebiegu, nie po samym odczycie; brak mapowania fizycznych sektorów. Ograniczony ruch wg preferencji systemu. Testy stanów i renderowania oraz poprawka smoke testu wyboru pliku po skróceniu ścieżek w 0.2.46. Bez zmian mechanizmów usuwania.

## 0.2.48 – wskaźniki i zrzuty ekranu
Pusty kosz jest odznaczony, nieaktywny i zwinięty. Ustawienia: sprawdzanie wersji w publicznym https://myappz.kanik.dev/versions.json, otwieranie oficjalnej strony pobierania, brak informacji gdy manifest nie zawiera Mylean (bez automatycznej instalacji). Pulpit: animowane wskaźniki rzeczywistych CPU/GPU/RAM i woluminów; Windows GPU najbardziej obciążony silnik PDH, Android RAM i pamięć wewnętrzna, CPU/GPU niedostępne bez uprawnień systemowych. Odświeżanie co 2 s tylko gdy pulpit widoczny. Android 11+: osobna sekcja screenshotów z domyślną datą 3 miesiące wstecz, tylko MediaStore Pictures/Screenshots i DCIM/Screenshots, jawny wybór i systemowe createTrashRequest, bez trwałego usuwania i bez doliczania do odzyskiwanego miejsca. Zrzuty z rozpoznanych katalogów wyłączone z automatycznego planu kopii na Androidzie. Windows: screenshoty do kosza jeszcze niewdrożone, wymaga bezpiecznej weryfikacji mechanizmu kosza. Powiadomienia z procentem tylko przy znanym mianowniku.

0.2.48 poprawka CI: log emulatora potwierdził przycisk Stan dysku poza viewportem po dodaniu telemetrycznego panelu przed menu. Narzędzia wracają przed wskaźniki, mobilne kafelki są kompaktowe, test przewija menu z dokładnym dopasowaniem i obsługuje brak węzła poza ekranem. Test layout sprawdza kolejność. Nie wyłączono żadnego testu.

## 0.2.49 — pierwszy etap audytu bezpieczeństwa
Android: snapshot lstat urządzenie/inode/ctime/mtime/rozmiar i jeden link, natywna ochrona projektów również dla kopii, niezależna weryfikacja rodziny wersji (ten sam folder, format, jawny numer; APK wymaga zgodnych identyfikatora, ABI, podpisu i różnych versionCode). Szersze heurystyki pozostają do podglądu, nie autoryzują usuwania. Preflight wszystkich par przed pierwszą operacją. UI korzysta z natywnej eligibility. Windows: dodatkowa nieodznaczona zgoda na opróżnienie całego kosza. Screenshoty: zachowanie odznaczeń przy rerenderze tej samej daty. Testy parsera i planu. Ograniczenia: Android nie zapewnia atomowego unlink według deskryptora, nadal pozostaje wąskie okno wyścigu; dalsza blokada operacji i walidacja to kolejny krok. Nie zmieniono podpisu APK.

0.2.49 uzupełnienie: wspólna natywna blokada krótkich operacji Activity (przywracanie kwarantanny, odczyt kosza, stronicowanie, porównanie) oraz startu usługi w tle. Dodatkowe zabezpieczenie przed nakładającymi się pickerami. Systemowy dialog przenoszenia screenshotów pozostaje oddzielną operacją Activity (pełna odporność na odtworzenie Activity wymaga dalszej pracy). Identyfikator screenshotu zawiera generation_modified, co uniemożliwia zachowanie zaznaczenia po zmianie rekordu. Anulowanie nie kasuje wyboru. UI wyjaśnia wersje poza planem na obu platformach, test sprawdza dodatkową zgodę kosza Windows.


## 0.2.50 — stabilizacja przepływów i odczytów
- Kosz: osobny stan błędu i ponowienia odczytu, bez deklarowania pustego kosza przy odmowie dostępu; plan innych kategorii pozostaje dostępny po błędzie, kosz jest wykluczony. Identyfikator epoki skanu odrzuca spóźnione odpowiedzi.
- Windows: anulowanie wyboru katalogu nie resetuje poprzedniego kontekstu kosza. Błąd skanu unieważnia stary plan w UI. Telemetria ma niezależną blokadę odczytu i nie blokuje akcji plikowych; nie uruchamia się podczas aktywnej operacji.
- Android: poprawna maksymalna data screenshotów w lokalnym kalendarzu i ograniczenie przekazywanych identyfikatorów do aktualnie dostępnych rekordów. Zabezpieczenie mapy oczekujących RPC przed synchronicznym błędem wysyłania.
- Test regresji opóźnionej odpowiedzi kosza, błędu odczytu i ponowienia na obu układach. Bez rozszerzania uprawnień destrukcyjnych; pełna weryfikacja pozostaje w CI.


## 0.2.51 — tożsamość skanu i skalowanie grup
Android: token konkretnego skanu wymagany przy stronicowaniu i rozpoczęciu sprzątania (również sprawdzany w silniku). Wyniki są publikowane jako lista niemodyfikowalna. Koniec lub błąd rozpoczętej operacji sprzątania unieważnia kontekst skanu. UI odrzuca brakujące, obce i niepełne strony; przy zakończeniu skanowania nie pozwala anulować już ukończonej operacji. Wspólny frontend: pojedyncze parsowanie nazwy na element grupy, indeks nazw i liniowy wybór zachowywanej kopii zamiast powtarzanych przeszukań w sortowaniu. Usunięcie nieużywanego kwadratowego przeszukiwania grup w widoku. Testy: 12 000 kopii, ręczny wybór, stronicowanie 257 plików i odrzucanie niepoprawnej strony. Kryteria identyczności i natywne ograniczenia usuwania bez zmian. Token nie zastępuje walidacji zawartości ani nie zamyka wyścigów z innymi procesami.


## 0.2.52 — główne menu i stabilne wskaźniki
Aktualizacja istniejących węzłów pasków pamięci zamiast ponownego tworzenia przy każdej zmianie wolnych bajtów. Usunięcie animacji wejścia ze wskaźników pojemności. Główna akcja Sprzątanie jako duży centralny okrąg na PC i Androidzie; zielona przez 7 dni od udanego sprzątania, czerwona przy braku, przekroczeniu terminu, anulowaniu lub częściowym wyniku. Kolor oparty na agregacie historii sprzątania (nowy zapis natywny Android), nie na skanowaniu ani szacowanym odzysku. Nie oznacza braku wszystkich zbędnych plików. Stare wpisy bez agregatu nie potwierdzają pełnej operacji. PL/EN i testy aktualizacji paska, okręgu oraz historii.


## 0.2.53 — Android: szybsze skanowanie
Jedno lstat na wpis katalogu zamiast oddzielnych sprawdzeń typu, rozmiaru i symlinka; cache bezpieczeństwa katalogu na czas jego enumeracji, bez cache przy operacjach destrukcyjnych. Usunięcie powtórnej walidacji wersji podczas skanu. Dla grup jednakowego rozmiaru >=512 KiB trzy próbki 16 KiB (początek, środek, koniec); rozbieżne próbki eliminują odczyt całości, zgodne zawsze przechodzą pełny SHA-256 i porównanie bajtowe. Odróżnianie wersji o tej samej wielkości także po próbce. Pomiar faz i faktycznie odczytanych bajtów w wyniku i logcat MyleanScan. Testy rozbieżności próbek, zmiany poza próbką i rozmiaru. Brak pomiaru na telefonie; bez deklarowanego mnożnika przyspieszenia. Windows bez zmian w silniku skanu w tej iteracji.


## 0.2.54 — skan przyrostowy Android i UI
Cache prywatny, atomowy, do 50 000 rekordów / 32 MiB, rozmiar, ścieżka, dev/inode, ctime/mtime i data modyfikacji. Ponowna enumeracja zawsze; cache tylko próbek i hashy, nie zatwierdzeń usunięcia. Porównanie bajtowe nadal obowiązuje. Pełny skan omija cache i odbudowuje go. UI: przyciski szybkiego i pełnego skanu, statystyki cache, stan pomarańczowy po 3 dniach, wykres usuniętych danych, oś wersji, galeria zrzutów ze stronicowaniem i podglądem MediaStore. Domyślna selekcja zrzutów pusta. Android tylko cache; Windows nadal pełny skan. Dalsze UI: minimalizacja skanu, wykluczenia, gesty, menu kontekstowe i natywne ikony wymagają osobnych zmian.


## 0.2.55 — skan przyrostowy Windows i mapa danych
Windows: cache pełnych SHA-256 z identyfikatorem woluminu/pliku, rozmiarem, czasami utworzenia, zapisu i zmiany metadanych. Pełny skan omija cache. Ponowna enumeracja zawsze; usuwanie nadal otwiera uchwyty i sprawdza pełne hashe oraz tożsamość. Zapamiętanie ostatnio wybranego katalogu w dialogu. Mapa danych jako proporcjonalny treemap z przełączaniem katalogi/typy plików; pełny podgląd zrzutu zachowuje proporcje. Testy UI: aktualizacja starego selektora prostokątnego przycisku, nowy opis skanu, test miniatury/podglądu/niezależnej selekcji.


## 0.2.56 — ochrona i obsługa skanowania
Trwałe wykluczenia plików/katalogów, zapis po stronie natywnej i unieważnienie aktualnego skanu przy zmianie reguły. Oba skanery pomijają ścieżki, Android także galeria zrzutów i jej plan. Ochrona/wykluczenie z widoku szczegółów pliku, zarządzanie w ustawieniach, menu kontekstowe na PC, Ctrl+Alt+1–4. Etapy skanu, liczba potwierdzonych identycznych kopii i ich rozmiar (nie gwarantowany zysk), minimalizacja skanu Android do widoku tylko do odczytu pojemności i historii. Destrukcyjne akcje pozostają zablokowane podczas skanu. Wibracje, gesty, natywne ikony instalatorów i pełna animacja przepływu pozostają do dopracowania.


## 0.2.57 — uczciwy wybór trybu skanowania
Bez poprawnych rekordów cache jeden przycisk skanu, nie obietnica szybkiego działania. Dostępny cache odblokowuje skan przyrostowy i pełny. Windows sprawdza ostatni katalog, silnik ponownie sprawdza wybrany katalog. Android i Windows zgłaszają tryb pełny przy braku użytecznego cache. Zmiany plików nadal mogą wymagać pełnego odczytu. Testy obu stanów UI i smoke pierwszego uruchomienia.


## 0.2.58 — język i ergonomia
UI PL/EN: Skanuj / Skanuj od nowa (druga opcja tylko po potwierdzeniu cache), mniej powtarzanych danych na ekranie postępu, ścieżka i szczegóły etapów pod rozwijanym panelem, prosty wynik planu, szczegóły czasu skanu schowane. Galeria: wybór wieku (1/3/6/12 miesięcy lub data), wyraźna data graniczna, wybór do kosza również w podglądzie, liczba zaznaczonych na przycisku, ostrzeżenie o koszu w potwierdzeniu. Skrócone komunikaty wersji, stanu dysku, odzyskiwania i nadpisywania. Zachowane potwierdzenia i zasady bezpieczeństwa. Testy obu stanów cache i filtra galerii.
