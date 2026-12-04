# Świąteczna Skrzynka (Paper 1.21.4+, Java 21)

## Jak zbudować plugin (GitHub)
1. Utwórz repozytorium i wrzuć CAŁĄ zawartość tego folderu (pom.xml, src, .github, .gitignore).
2. Zakładka **Actions** -> **Build** -> po zakończeniu pobierz artefakt **SwiatecznaSkrzynka** (jar w środku).
3. Jar wrzuć do `plugins/`, resource pack z osobnego zipa dołącz do paczki serwera (lub scal folder `assets/`).

## Komendy (alias: /sskrzynka, /skrzynkaswiateczna)
Gracze: `podglad`, `otworz`

Postawiona skrzynka co kilka sekund skacze, obraca się i sypie iskrami (sekcja `idle-animation` w config.yml).
Admin (`swiatecznaskrzynka.admin`): `klucz <gracz> [ilość]`, `otworz <gracz>`, `dajpodglad [gracz]`, `ustaw`, `usun`,
`edytuj`, `dodaj [waga]`, `lista`, `waga <slot> <waga>`, `usunitem <slot>`, `wyczysc potwierdz`, `skala <liczba>`, `reload`

## Paczka z teksturami (WAŻNE)
1. Wrzuć `FIRESTAR_swiateczna_skrzynka_pack.zip` do tego samego repozytorium (Add file -> Upload files) - repo musi być publiczne.
2. W `plugins/SwiatecznaSkrzynka/config.yml` wpisz w `resource-pack.url` link:
   `https://github.com/NICK/REPO/raw/main/FIRESTAR_swiateczna_skrzynka_pack.zip`
3. `/sskrzynka reload`, potem `/sskrzynka pack` wysyła paczkę Tobie. Reszta dostaje ją przy wejściu na serwer.
Plugin dodaje paczkę obok paczki serwera, więc nic nie scalasz.
