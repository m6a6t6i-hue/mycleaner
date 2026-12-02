# Stały podpis Mylean (Android)

Pipeline kompiluje niedebugowalne APK Release bez klucza, podpisuje je osobnym krokiem wyłącznie na zaufanych gałęziach i testuje podpisany pakiet w emulatorze. Bez klucza uruchamia lokalny test debug, ale nie publikuje APK.
Publikacja z main wymaga stałego podpisu.

## Jednorazowe przygotowanie przez właściciela repozytorium

Na zaufanym komputerze z zainstalowanym JDK:

```powershell
keytool -genkeypair -storetype PKCS12 -keystore mylean-signing.p12 -alias mylean -keyalg RSA -keysize 3072 -validity 10000
keytool -list -v -keystore mylean-signing.p12 -alias mylean
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path .\mylean-signing.p12))) | Set-Clipboard
```

Nie umieszczaj klucza, hasła ani zawartości schowka w repozytorium, logach lub czacie.
W GitHub Settings → Secrets and variables → Actions dodaj repository secrets:

- MYLEAN_SIGNING_STORE_B64: zawartość schowka (base64 keystore)
- MYLEAN_SIGNING_PASSWORD: hasło magazynu
- MYLEAN_SIGNING_ALIAS: mylean
- MYLEAN_SIGNING_KEY_PASSWORD: hasło klucza (dla PKCS12 takie samo jak magazynu)

W zakładce Variables dodaj MYLEAN_SIGNING_CERT_SHA256: odcisk SHA-256 certyfikatu
z keytool (64 znaki hex, bez dwukropków). Pipeline porówna odcisk podpisanego APK
z tym odciskiem i przerwie build przy różnicy. Klucz po buildzie jest usuwany z runnera.
Zachowaj offline zaszyfrowaną kopię klucza i hasła; utrata klucza uniemożliwia
podpisywanie zgodnych aktualizacji. Nigdy nie zmieniaj klucza pomiędzy wydaniami.

Pierwsza instalacja podpisana nowym kluczem będzie wymagała odinstalowania wersji
podpisanej innym certyfikatem (chyba że odzyskano ten sam poprzedni klucz).
Przed tym zachowaj ważne dane. Kolejne aktualizacje wymagają tego samego
applicationId i certyfikatu oraz rosnącego versionCode.
Publiczny artefakt jest odrzucany, jeśli manifest dopuszcza debugowanie albo certyfikat nie pasuje.
