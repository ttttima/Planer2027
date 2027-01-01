package com.tima.planer2027.update

import com.tima.planer2027.tr

/** What the updater says, with places for values as in String.format. */
enum class UpdateText(private val en: String, private val pl: String) {
    AUTO("Check automatically", "Sprawdzaj automatycznie"),
    AUTO_SUB("Look for a new version when the app starts, once a day", "Szukaj nowej wersji raz dziennie, przy uruchomieniu aplikacji"),
    CHECK("Check for updates", "Sprawdź aktualizacje"),
    INSTALLED("Installed: %1\$s", "Zainstalowana: %1\$s"),
    CHECKING("Checking…", "Sprawdzam…"),
    NONE_FOUND("No published version found yet.", "Nie ma jeszcze żadnej opublikowanej wersji."),
    LATEST("You have the latest version (%1\$s).", "Masz najnowszą wersję (%1\$s)."),
    NEW_VERSION("Version %1\$s is available", "Dostępna jest wersja %1\$s"),
    DOWNLOAD_SIZE("Download %1\$s", "Do pobrania: %1\$s"),
    NOW("Update now", "Aktualizuj"),
    DOWNLOADING("Downloading %1\$s…", "Pobieram %1\$s…"),
    PROGRESS("%1\$d%% of %2\$s", "%1\$d%% z %2\$s"),
    PROGRESS_UNKNOWN("The size is unknown, still downloading", "Rozmiar nieznany, pobieranie trwa"),
    CONFIRM("Show Android's screen again", "Pokaż ponownie ekran Androida"),
    INSTALLING("Installing %1\$s. Confirm on Android's screen; the app closes and is replaced by the new version.", "Instaluję %1\$s. Potwierdź na ekranie Androida; aplikacja się zamknie i zastąpi ją nowa wersja."),
    PERMISSION("Android needs your permission for %1\$s to install its own updates. Turn on \"Allow from this source\", then come back.", "Android potrzebuje Twojej zgody, aby %1\$s mógł instalować swoje aktualizacje. Włącz \"Zezwalaj na instalowanie z tego źródła\" i wróć tutaj."),
    ALLOW("Allow installs", "Zezwól na instalację"),
    RETRY("Try again", "Spróbuj ponownie"),
    CHECK_FAILED("Could not check for updates. Check your internet connection.", "Nie udało się sprawdzić aktualizacji. Sprawdź połączenie z internetem."),
    FAILED("Update failed: %1\$s", "Aktualizacja nie powiodła się: %1\$s"),
    INSTALL_FAILED("Install failed: %1\$s", "Instalacja nie powiodła się: %1\$s"),
    SIGNATURE_CONFLICT("Android refused the update: it is signed differently from the installed app. Export a backup in Settings, uninstall the app and install the new version, then import the backup.", "Android odrzucił aktualizację: jest podpisana inaczej niż zainstalowana aplikacja. Wyeksportuj kopię zapasową w Ustawieniach, odinstaluj aplikację, zainstaluj nową wersję i zaimportuj kopię."),
    ;

    fun text(vararg args: Any): String = if (args.isEmpty()) tr(en, pl) else tr(en, pl).format(*args)
}
