# Myleaner

Less clutter. Nothing lost.

Lokalna aplikacja do porównywania plików w pamięci współdzielonej Androida lub folderze wybranym w Windows. Wersję Windows x64 i testowy APK znajdziesz w Releases tego repozytorium. Windows korzysta z Microsoft Edge WebView2 Runtime. Android wymaga wersji 8 lub nowszej.

## Pierwsza wersja

- Katalogi są skanowane wyłącznie do odczytu. Grupowanie identycznych kopii wymaga porównania bajt po bajcie po wstępnej selekcji według rozmiaru i SHA-256.
- Wersje można porównać po nazwie lub ręcznie wskazać dwa pliki. Dostępne są podgląd tekstu, tekst główny DOCX oraz różnice wpisów ZIP. Identyczność tekstu nie oznacza identyczności dokumentu.
- Kwarantanna Windows obejmuje ograniczoną grupę luźnych pobrań w standardowym folderze Downloads. Kandydatem na kopię jest numerowany plik obok oryginału. Pliki z dodatkowymi strumieniami są wykluczone. Przeniesienie wymaga potwierdzenia.
- Dla ponumerowanych wersji krótkich dokumentów tekstowych w Downloads można po obejrzeniu treści jawnie przenieść wskazaną wersję do kwarantanny. Trwałe czyszczenie jest dostępne tylko dla duplikatów z ponownie zweryfikowaną zachowaną kopią. Przywracanie nigdy nie nadpisuje istniejącej ścieżki.
- Android skanuje zamontowaną pamięć współdzieloną i kartę SD po udzieleniu dostępu do plików. Pokazuje bieżącą ścieżkę, postęp i szacowany czas. Katalogi prywatne aplikacji są pomijane. Analiza odbywa się lokalnie w trybie odczytu.
- Kwarantanna mieści się na tym samym woluminie. Samo przeniesienie zwalnia 0 bajtów.

## Kompilacja

GitHub Actions buduje osobno klienta WinForms/WebView2 (.NET 8, win-x64) i natywny host Android WebView (Java 17, Gradle 8.9). Oba wyświetlają lokalny interfejs z app/index.html. Testy używają plików tymczasowych oraz uruchamiają gotowe aplikacje. Prywatne wydania zawierają EXE, testowy APK i sumy SHA-256. APK debug może wymagać odinstalowania poprzedniego testowego wydania z innym podpisem.
