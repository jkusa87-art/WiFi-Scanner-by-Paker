; Instalator „WiFi Scanner by Paker” – NSIS 3, kodowanie UTF-8
Unicode true
ManifestDPIAware true
!define APPNAME "WiFi Scanner by Paker"
!define EXE "WiFi Scanner by Paker.exe"
!ifndef VERSION
  !define VERSION "1.1.33"
!endif
!ifndef SRCDIR
  !define SRCDIR "dist\win-unpacked"
!endif
!define UNINSTKEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\PakerWiFiScanner"

Name "${APPNAME}"
!ifdef LEGACY ; 32 bity, Windows 7 i nowsze
OutFile "WiFiScanner-Windows7.exe"
InstallDir "$PROGRAMFILES32\WiFi Scanner by Paker"
!else
OutFile "WiFiScanner-Setup-${VERSION}.exe"
InstallDir "$PROGRAMFILES64\WiFi Scanner by Paker"
!endif
InstallDirRegKey HKLM "${UNINSTKEY}" "InstallLocation"
RequestExecutionLevel admin
SetCompressor /SOLID lzma
SetCompressorDictSize 64
BrandingText "${APPNAME} ${VERSION}"
VIProductVersion "${VERSION}.0"
VIAddVersionKey "ProductName" "${APPNAME}"
VIAddVersionKey "FileDescription" "Instalator ${APPNAME}"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"
VIAddVersionKey "LegalCopyright" "Copyright © 2026 PakerSoft (pakersoft.com) – licencja GPL v3"
VIAddVersionKey "CompanyName" "Paker"

!include "MUI2.nsh"
!include "x64.nsh"
!include "FileFunc.nsh"
!include "LogicLib.nsh"
!ifdef LEGACY
  !include "WinVer.nsh"
!endif
!include "nsDialogs.nsh"
!include "skroty.nsh"
!include "StrFunc.nsh"
${StrStr}
${UnStrStr}

!define MUI_ICON "icon.ico"
!define MUI_UNICON "icon.ico"
!define MUI_WELCOMEFINISHPAGE_BITMAP "welcome.bmp"
!define MUI_UNWELCOMEFINISHPAGE_BITMAP "welcome.bmp"
!define MUI_HEADERIMAGE
!define MUI_HEADERIMAGE_RIGHT
!define MUI_HEADERIMAGE_BITMAP "header.bmp"
!define MUI_ABORTWARNING
!define MUI_LANGDLL_REGISTRY_ROOT "HKLM"
!define MUI_LANGDLL_REGISTRY_KEY "Software\Paker\WiFiScanner"
!define MUI_LANGDLL_REGISTRY_VALUENAME "InstallerLanguage"

!define MUI_WELCOMEPAGE_TITLE "$(T_WELCOME)"
!ifdef LEGACY
  !define MUI_WELCOMEPAGE_TEXT "$(T_WELCOME_TEXT)$\r$\n$\r$\n$(T_WIN7)"
!else
  !define MUI_WELCOMEPAGE_TEXT "$(T_WELCOME_TEXT)"
!endif

!define MUI_PAGE_CUSTOMFUNCTION_SHOW WelcomeAnimShow
!define MUI_PAGE_CUSTOMFUNCTION_LEAVE WelcomeAnimLeave
!insertmacro MUI_PAGE_WELCOME
Page custom LangPageShow LangPageLeave

; ───── animowany ekran powitalny (4 klatki, kolejność tam i z powrotem) ─────
Var AnimIdx
Var AnimImg
Function WelcomeAnimShow
  InitPluginsDir
  File "/oname=$PLUGINSDIR\wa1.bmp" "welcome-1.bmp"
  File "/oname=$PLUGINSDIR\wa2.bmp" "welcome-2.bmp"
  File "/oname=$PLUGINSDIR\wa3.bmp" "welcome-3.bmp"
  File "/oname=$PLUGINSDIR\wa4.bmp" "welcome-4.bmp"
  StrCpy $AnimIdx 0
  StrCpy $AnimImg ""
  ${NSD_CreateTimer} WelcomeAnimTick 200
FunctionEnd
Function WelcomeAnimTick
  Push $0
  IntOp $AnimIdx $AnimIdx + 1
  ${If} $AnimIdx >= 6
    StrCpy $AnimIdx 0
  ${EndIf}
  ${If} $AnimIdx > 3
    IntOp $0 7 - $AnimIdx
  ${Else}
    IntOp $0 $AnimIdx + 1
  ${EndIf}
  ${If} $AnimImg != ""
    ${NSD_FreeImage} $AnimImg
  ${EndIf}
  ${NSD_SetStretchedImage} $mui.WelcomePage.Image "$PLUGINSDIR\wa$0.bmp" $AnimImg
  Pop $0
FunctionEnd
Function WelcomeAnimLeave
  ${NSD_KillTimer} WelcomeAnimTick
FunctionEnd

!insertmacro MUI_PAGE_LICENSE "license.txt"
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES

!define MUI_FINISHPAGE_TITLE "$(T_FINISH)"
!define MUI_FINISHPAGE_TEXT "$(T_FINISH_TEXT)"
!define MUI_FINISHPAGE_RUN ""
!define MUI_FINISHPAGE_RUN_TEXT "$(T_RUN)"
!define MUI_FINISHPAGE_RUN_FUNCTION RunAsUser
!define MUI_PAGE_CUSTOMFUNCTION_SHOW FinishImgShow
!insertmacro MUI_PAGE_FINISH

!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "Polish"
!insertmacro MUI_LANGUAGE "German"
!insertmacro MUI_LANGUAGE "French"
!insertmacro MUI_LANGUAGE "Spanish"
!insertmacro MUI_LANGUAGE "Italian"
!insertmacro MUI_LANGUAGE "PortugueseBR"
!insertmacro MUI_LANGUAGE "Dutch"
!insertmacro MUI_LANGUAGE "Czech"
!insertmacro MUI_LANGUAGE "Slovak"
!insertmacro MUI_LANGUAGE "Ukrainian"
!insertmacro MUI_LANGUAGE "Russian"
!insertmacro MUI_LANGUAGE "Turkish"
!insertmacro MUI_LANGUAGE "SimpChinese"
!include "langpage.nsh"
!ifdef LEGACY
  !include "win7.nsh"
!endif
!insertmacro MUI_RESERVEFILE_LANGDLL

LangString T_WELCOME ${LANG_POLISH} "WiFi Scanner by Paker"
LangString T_WELCOME ${LANG_ENGLISH} "WiFi Scanner by Paker"
LangString T_WELCOME_TEXT ${LANG_POLISH} "Darmowy skaner sieci Wi-Fi z rodziny programów Paker – bez konta.$\r$\n$\r$\nPokazuje sieci w pobliżu, siłę sygnału, kanały i zabezpieczenia, podpowiada najlepszy kanał dla routera i pomaga znaleźć router po sygnale.$\r$\n$\r$\nKliknij Dalej, aby kontynuować."
LangString T_WELCOME_TEXT ${LANG_ENGLISH} "A free Wi-Fi scanner from the Paker family of programs – no account needed.$\r$\n$\r$\nIt shows nearby networks, signal strength, channels and security, suggests the best channel for your router and helps you find the router by its signal.$\r$\n$\r$\nClick Next to continue."
LangString T_FINISH ${LANG_POLISH} "Gotowe"
LangString T_FINISH ${LANG_ENGLISH} "Done"
LangString T_FINISH_TEXT ${LANG_POLISH} "WiFi Scanner by Paker jest zainstalowany.$\r$\n$\r$\nProgram niczego nie wysyła z Twojego komputera. Aby skanować sieci, Windows 11 wymaga włączonej lokalizacji."
LangString T_FINISH_TEXT ${LANG_ENGLISH} "WiFi Scanner by Paker is installed.$\r$\n$\r$\nThe program sends nothing from your computer. To scan networks, Windows 11 needs location turned on."
LangString T_RUN ${LANG_POLISH} "Uruchom WiFi Scanner by Paker"
LangString T_RUN ${LANG_ENGLISH} "Run WiFi Scanner by Paker"
LangString M_X64 ${LANG_POLISH} "Ten program wymaga 64-bitowego Windows 10 lub 11."
LangString M_X64 ${LANG_ENGLISH} "This program requires 64-bit Windows 10 or 11."
LangString M_SHORTCUT ${LANG_POLISH} "Darmowy skaner sieci Wi-Fi"
LangString M_SHORTCUT ${LANG_ENGLISH} "Free Wi-Fi scanner"
LangString T_WELCOME ${LANG_GERMAN} "WLAN-Scanner by Paker"
LangString T_WELCOME_TEXT ${LANG_GERMAN} "WLAN-Scanner: Signal, Kanäle, Sicherheit, Kanalempfehlung und Router-Suche. Auch für Android und im Browser.$\r$\n$\r$\nKlicken Sie auf Weiter."
LangString T_FINISH ${LANG_GERMAN} "Fertig"
LangString T_FINISH_TEXT ${LANG_GERMAN} "WLAN-Scanner by Paker wurde installiert.$\r$\n$\r$\nDas Programm sendet nichts von Ihrem Computer. Zum Scannen von Netzwerken benötigt Windows 11 aktivierte Standortdienste."
LangString T_RUN ${LANG_GERMAN} "WLAN-Scanner by Paker starten"
LangString M_X64 ${LANG_GERMAN} "Dieses Programm benötigt Windows 10 oder 11 (64 Bit)."
LangString M_SHORTCUT ${LANG_GERMAN} "Findet jedes Netz"
LangString T_WELCOME ${LANG_FRENCH} "Scanner Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_FRENCH} "Scanner Wi-Fi : signal, canaux, sécurité, recommandation de canal et recherche du routeur. Aussi sur Android et dans le navigateur.$\r$\n$\r$\nCliquez sur Suivant pour continuer."
LangString T_FINISH ${LANG_FRENCH} "Terminé"
LangString T_FINISH_TEXT ${LANG_FRENCH} "Scanner Wi-Fi by Paker est installé.$\r$\n$\r$\nLe programme n’envoie rien depuis votre ordinateur. Pour analyser les réseaux, Windows 11 nécessite que la localisation soit activée."
LangString T_RUN ${LANG_FRENCH} "Lancer Scanner Wi-Fi by Paker"
LangString M_X64 ${LANG_FRENCH} "Ce programme nécessite Windows 10 ou 11 en 64 bits."
LangString M_SHORTCUT ${LANG_FRENCH} "Trouve tous les réseaux"
LangString T_WELCOME ${LANG_SPANISH} "Escáner Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_SPANISH} "Escáner Wi-Fi: señal, canales, seguridad, recomendación de canal y buscador de router. También en Android y en el navegador.$\r$\n$\r$\nHaz clic en Siguiente para continuar."
LangString T_FINISH ${LANG_SPANISH} "Listo"
LangString T_FINISH_TEXT ${LANG_SPANISH} "Escáner Wi-Fi by Paker está instalado.$\r$\n$\r$\nEl programa no envía nada desde tu equipo. Para escanear redes, Windows 11 necesita la ubicación activada."
LangString T_RUN ${LANG_SPANISH} "Ejecutar Escáner Wi-Fi by Paker"
LangString M_X64 ${LANG_SPANISH} "Este programa requiere Windows 10 u 11 de 64 bits."
LangString M_SHORTCUT ${LANG_SPANISH} "Encuentra cualquier red"
LangString T_WELCOME ${LANG_ITALIAN} "Scanner Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_ITALIAN} "Scanner Wi-Fi: segnale, canali, sicurezza, canale consigliato e ricerca del router. Anche su Android e nel browser.$\r$\n$\r$\nFai clic su Avanti per continuare."
LangString T_FINISH ${LANG_ITALIAN} "Fine"
LangString T_FINISH_TEXT ${LANG_ITALIAN} "Scanner Wi-Fi by Paker è installato.$\r$\n$\r$\nIl programma non invia nulla dal computer. Per cercare le reti, Windows 11 richiede la posizione attivata."
LangString T_RUN ${LANG_ITALIAN} "Avvia Scanner Wi-Fi by Paker"
LangString M_X64 ${LANG_ITALIAN} "Questo programma richiede Windows 10 o 11 a 64 bit."
LangString M_SHORTCUT ${LANG_ITALIAN} "Trova ogni rete"
LangString T_WELCOME ${LANG_PORTUGUESEBR} "Scanner de Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_PORTUGUESEBR} "Scanner de Wi-Fi: sinal, canais, segurança, recomendação de canal e localizador do roteador. Também no Android e no navegador.$\r$\n$\r$\nClique em Avançar para continuar."
LangString T_FINISH ${LANG_PORTUGUESEBR} "Concluído"
LangString T_FINISH_TEXT ${LANG_PORTUGUESEBR} "Scanner de Wi-Fi by Paker foi instalado.$\r$\n$\r$\nO programa não envia nada do seu computador. Para procurar redes, o Windows 11 precisa que a localização esteja ativada."
LangString T_RUN ${LANG_PORTUGUESEBR} "Executar Scanner de Wi-Fi by Paker"
LangString M_X64 ${LANG_PORTUGUESEBR} "Este programa requer Windows 10 ou 11 de 64 bits."
LangString M_SHORTCUT ${LANG_PORTUGUESEBR} "Encontra qualquer rede"
LangString T_WELCOME ${LANG_DUTCH} "Wifi-scanner by Paker"
LangString T_WELCOME_TEXT ${LANG_DUTCH} "Wifi-scanner: signaal, kanalen, beveiliging, kanaaladvies en router zoeken. Ook op Android en in de browser.$\r$\n$\r$\nKlik op Volgende om door te gaan."
LangString T_FINISH ${LANG_DUTCH} "Klaar"
LangString T_FINISH_TEXT ${LANG_DUTCH} "Wifi-scanner by Paker is geïnstalleerd.$\r$\n$\r$\nHet programma verzendt niets van uw computer. Om netwerken te scannen heeft Windows 11 een ingeschakelde locatie nodig."
LangString T_RUN ${LANG_DUTCH} "Wifi-scanner by Paker starten"
LangString M_X64 ${LANG_DUTCH} "Dit programma vereist 64-bits Windows 10 of 11."
LangString M_SHORTCUT ${LANG_DUTCH} "Vindt elk netwerk"
LangString T_WELCOME ${LANG_CZECH} "Skener Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_CZECH} "Skener Wi-Fi: signál, kanály, zabezpečení, doporučený kanál a hledání routeru. Také pro Android a v prohlížeči.$\r$\n$\r$\nPokračujte tlačítkem Další."
LangString T_FINISH ${LANG_CZECH} "Hotovo"
LangString T_FINISH_TEXT ${LANG_CZECH} "Skener Wi-Fi by Paker je nainstalován.$\r$\n$\r$\nProgram z vašeho počítače nic neodesílá. Ke skenování sítí vyžaduje Windows 11 zapnutou polohu."
LangString T_RUN ${LANG_CZECH} "Spustit Skener Wi-Fi by Paker"
LangString M_X64 ${LANG_CZECH} "Tento program vyžaduje 64bitový Windows 10 nebo 11."
LangString M_SHORTCUT ${LANG_CZECH} "Najde každou síť"
LangString T_WELCOME ${LANG_SLOVAK} "Skener Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_SLOVAK} "Skener Wi-Fi: signál, kanály, zabezpečenie, odporúčaný kanál a hľadanie routera. Aj pre Android a v prehliadači.$\r$\n$\r$\nPokračujte tlačidlom Ďalej."
LangString T_FINISH ${LANG_SLOVAK} "Hotovo"
LangString T_FINISH_TEXT ${LANG_SLOVAK} "Skener Wi-Fi by Paker je nainštalovaný.$\r$\n$\r$\nProgram z vášho počítača nič neodosiela. Na skenovanie sietí vyžaduje Windows 11 zapnutú polohu."
LangString T_RUN ${LANG_SLOVAK} "Spustiť Skener Wi-Fi by Paker"
LangString M_X64 ${LANG_SLOVAK} "Tento program vyžaduje 64-bitový Windows 10 alebo 11."
LangString M_SHORTCUT ${LANG_SLOVAK} "Nájde každú sieť"
LangString T_WELCOME ${LANG_UKRAINIAN} "Сканер Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_UKRAINIAN} "Сканер Wi-Fi: сигнал, канали, захист, рекомендований канал і пошук роутера. Також на Android і в браузері.$\r$\n$\r$\nНатисніть «Далі», щоб продовжити."
LangString T_FINISH ${LANG_UKRAINIAN} "Готово"
LangString T_FINISH_TEXT ${LANG_UKRAINIAN} "Сканер Wi-Fi by Paker встановлено.$\r$\n$\r$\nПрограма нічого не надсилає з вашого комп’ютера. Для сканування мереж Windows 11 потрібне ввімкнене визначення місцеположення."
LangString T_RUN ${LANG_UKRAINIAN} "Запустити Сканер Wi-Fi by Paker"
LangString M_X64 ${LANG_UKRAINIAN} "Для програми потрібна 64-бітна Windows 10 або 11."
LangString M_SHORTCUT ${LANG_UKRAINIAN} "Знайде будь-яку мережу"
LangString T_WELCOME ${LANG_RUSSIAN} "Сканер Wi-Fi by Paker"
LangString T_WELCOME_TEXT ${LANG_RUSSIAN} "Сканер Wi-Fi: сигнал, каналы, защита, рекомендуемый канал и поиск роутера. Также на Android и в браузере.$\r$\n$\r$\nНажмите «Далее», чтобы продолжить."
LangString T_FINISH ${LANG_RUSSIAN} "Готово"
LangString T_FINISH_TEXT ${LANG_RUSSIAN} "Сканер Wi-Fi by Paker установлен.$\r$\n$\r$\nПрограмма ничего не отправляет с вашего компьютера. Для сканирования сетей Windows 11 требуется включённая геолокация."
LangString T_RUN ${LANG_RUSSIAN} "Запустить Сканер Wi-Fi by Paker"
LangString M_X64 ${LANG_RUSSIAN} "Для программы нужна 64-разрядная Windows 10 или 11."
LangString M_SHORTCUT ${LANG_RUSSIAN} "Найдёт любую сеть"
LangString T_WELCOME ${LANG_TURKISH} "Wi-Fi Tarayıcı by Paker"
LangString T_WELCOME_TEXT ${LANG_TURKISH} "Wi-Fi tarayıcı: sinyal, kanallar, güvenlik, kanal önerisi ve modem bulucu. Android’de ve tarayıcıda da.$\r$\n$\r$\nDevam etmek için İleri’ye tıklayın."
LangString T_FINISH ${LANG_TURKISH} "Bitti"
LangString T_FINISH_TEXT ${LANG_TURKISH} "Wi-Fi Tarayıcı by Paker kuruldu.$\r$\n$\r$\nProgram bilgisayarınızdan hiçbir şey göndermez. Ağları taramak için Windows 11’de konumun açık olması gerekir."
LangString T_RUN ${LANG_TURKISH} "Wi-Fi Tarayıcı by Paker uygulamasını çalıştır"
LangString M_X64 ${LANG_TURKISH} "Bu program 64 bit Windows 10 veya 11 gerektirir."
LangString M_SHORTCUT ${LANG_TURKISH} "Her ağı bulur"
LangString T_WELCOME ${LANG_SIMPCHINESE} "Wi-Fi 扫描器 by Paker"
LangString T_WELCOME_TEXT ${LANG_SIMPCHINESE} "Wi-Fi 扫描器:信号、信道、加密方式、信道推荐和路由器查找。也支持 Android 和浏览器。$\r$\n$\r$\n点击“下一步”继续。"
LangString T_FINISH ${LANG_SIMPCHINESE} "完成"
LangString T_FINISH_TEXT ${LANG_SIMPCHINESE} "Wi-Fi 扫描器 by Paker 已安装。$\r$\n$\r$\n本程序不会从您的电脑发送任何内容。要扫描网络，Windows 11 需要开启定位。"
LangString T_RUN ${LANG_SIMPCHINESE} "运行 Wi-Fi 扫描器 by Paker"
LangString M_X64 ${LANG_SIMPCHINESE} "本程序需要 64 位 Windows 10 或 11。"
LangString M_SHORTCUT ${LANG_SIMPCHINESE} "找到每一个网络"

; Uruchomienie programu na koncie użytkownika (bez uprawnień administratora) – przez Eksploratora.
Function RunAsUser
  Exec '"$WINDIR\explorer.exe" "$INSTDIR\${EXE}"'
FunctionEnd

Var FinImg
Function FinishImgShow
  InitPluginsDir
  File "/oname=$PLUGINSDIR\fin.bmp" "welcome.bmp"
  ${NSD_SetStretchedImage} $mui.FinishPage.Image "$PLUGINSDIR\fin.bmp" $FinImg
FunctionEnd

Section "Program" SecMain
  SectionIn RO
  SetShellVarContext all
  ; zamknij działającą wersję (aktualizacja)
  nsExec::ExecToStack '"$SYSDIR\tasklist.exe" /FI "IMAGENAME eq ${EXE}" /FO CSV /NH'
  Pop $0
  Pop $1
  ${StrStr} $2 $1 "${EXE}"
  ${If} $0 != "0"
  ${OrIf} $2 != ""
    IfSilent +2
    MessageBox MB_ICONSTOP "Close WiFi Scanner / Zamknij WiFi Scanner."
    SetErrorLevel 2
    Quit
  ${EndIf}
  ; folder instalacji zawsze kończy się na „WiFi Scanner by Paker” – odinstalowanie nie usunie cudzych plików
  ${GetFileName} "$INSTDIR" $0
  ${If} $0 != "WiFi Scanner by Paker"
    StrCpy $INSTDIR "$INSTDIR\WiFi Scanner by Paker"
  ${EndIf}
!ifdef LEGACY
  !insertmacro PakerInnaKopia "${UNINSTKEY}"
!endif
  SetOutPath "$INSTDIR"
  ; stary interfejs usuwany, by nie zostały nieużywane pliki po aktualizacji
  Delete "$INSTDIR\Uninstall WiFi Scanner by Paker.exe"
  Delete "$DESKTOP\WiFi Scanner by Paker.lnk"
  File /r /x "*.pdb" "${SRCDIR}\*.*"
  File "license.txt"
  WriteUninstaller "$INSTDIR\Odinstaluj.exe"

  WriteRegStr HKLM "Software\Microsoft\Windows\CurrentVersion\App Paths\${EXE}" "" "$INSTDIR\${EXE}"
  CreateShortCut "$SMPROGRAMS\WiFi Scanner by Paker.lnk" "$INSTDIR\${EXE}" "" "$INSTDIR\${EXE}" 0 SW_SHOWNORMAL "" "$(M_SHORTCUT)"

  WriteRegStr HKLM "${UNINSTKEY}" "DisplayName" "${APPNAME}"
  WriteRegStr HKLM "${UNINSTKEY}" "DisplayIcon" "$INSTDIR\${EXE},0"
  WriteRegStr HKLM "${UNINSTKEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKLM "${UNINSTKEY}" "Publisher" "pakersoft.com"
  WriteRegStr HKLM "${UNINSTKEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKLM "${UNINSTKEY}" "UninstallString" '"$INSTDIR\Odinstaluj.exe"'
  WriteRegStr HKLM "${UNINSTKEY}" "QuietUninstallString" '"$INSTDIR\Odinstaluj.exe" /S'
  WriteRegDWORD HKLM "${UNINSTKEY}" "NoModify" 1
  WriteRegDWORD HKLM "${UNINSTKEY}" "NoRepair" 1
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  WriteRegDWORD HKLM "${UNINSTKEY}" "EstimatedSize" "$0"

  System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
SectionEnd

; po cichej aktualizacji z programu (/S /RUN) – uruchom nową wersję na koncie użytkownika
Function .onInstSuccess
  ${GetParameters} $R0
  ClearErrors
  ${GetOptions} $R0 "/RUN" $R1
  ${IfNot} ${Errors}
    Exec '"$WINDIR\explorer.exe" "$INSTDIR\${EXE}"'
  ${EndIf}
FunctionEnd

Function .onInit
  Call LangParse
!ifdef LEGACY
  ${IfNot} ${AtLeastWin7}
    MessageBox MB_ICONSTOP "$(M_WIN7)"
    Abort
  ${EndIf}
  ${If} ${RunningX64} ; ten sam wpis co wydanie 64-bitowe, żeby widział go Menedżer
    SetRegView 64
  ${EndIf}
!else
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "$(M_X64)"
    Abort
  ${EndIf}
  SetRegView 64
!endif
FunctionEnd

Function un.onInit
  !insertmacro MUI_UNGETLANGUAGE
  ${If} ${RunningX64}
    SetRegView 64
  ${EndIf}
FunctionEnd

Section "Uninstall"
  SetShellVarContext all
  nsExec::ExecToStack '"$SYSDIR\tasklist.exe" /FI "IMAGENAME eq ${EXE}" /FO CSV /NH'
  Pop $0
  Pop $1
  ${UnStrStr} $2 $1 "${EXE}"
  ${If} $0 != "0"
  ${OrIf} $2 != ""
    IfSilent +2
    MessageBox MB_ICONSTOP "Close WiFi Scanner / Zamknij WiFi Scanner."
    SetErrorLevel 2
    Quit
  ${EndIf}
  DeleteRegKey HKLM "Software\Microsoft\Windows\CurrentVersion\App Paths\${EXE}"
  DeleteRegKey HKLM "Software\Paker\WiFiScanner"
  !insertmacro PakerUsunSkroty "$INSTDIR\${EXE}" all
  Delete "$SMPROGRAMS\WiFi Scanner by Paker.lnk"
  !include "uninstall-files.nsh"
  Delete "$INSTDIR\license.txt"
  Delete "$INSTDIR\Odinstaluj.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKLM "${UNINSTKEY}"
  System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0, p 0, p 0)'
SectionEnd
