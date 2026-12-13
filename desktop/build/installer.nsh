; Ekran powitalny i zakończenia w stylu instalatorów rodziny Paker (animowany obrazek z boku).
!include "nsDialogs.nsh"
!include "LogicLib.nsh"

LangString T_WELCOME 1045 "WiFi Scanner by Paker"
LangString T_WELCOME 1033 "WiFi Scanner by Paker"
LangString T_WELCOME_TEXT 1045 "Darmowy skaner sieci Wi-Fi z rodziny programów Paker – bez reklam i bez konta.$\r$\nPokazuje sieci w pobliżu, siłę sygnału, kanały i zabezpieczenia, podpowiada najlepszy kanał dla routera i pomaga znaleźć router po sygnale.$\r$\n$\r$\nKliknij Dalej, aby kontynuować."
LangString T_WELCOME_TEXT 1033 "A free Wi-Fi scanner from the Paker family of programs – no ads and no account.$\r$\nIt shows nearby networks, signal strength, channels and security, suggests the best channel for your router and helps you find the router by its signal.$\r$\n$\r$\nClick Next to continue."
LangString T_FINISH 1045 "Gotowe"
LangString T_FINISH 1033 "Done"
LangString T_FINISH_TEXT 1045 "WiFi Scanner by Paker jest zainstalowany.$\r$\n$\r$\nProgram niczego nie wysyła z Twojego komputera. Aby skanować sieci, Windows 11 wymaga włączonej lokalizacji."
LangString T_FINISH_TEXT 1033 "WiFi Scanner by Paker is installed.$\r$\n$\r$\nThe program sends nothing from your computer. To scan networks, Windows 11 needs location turned on."

!macro customWelcomePage
  Var AnimIdx
  Var AnimImg
  !define MUI_WELCOMEPAGE_TITLE "$(T_WELCOME)"
  !define MUI_WELCOMEPAGE_TEXT "$(T_WELCOME_TEXT)"
  !define MUI_FINISHPAGE_TITLE "$(T_FINISH)"
  !define MUI_FINISHPAGE_TEXT "$(T_FINISH_TEXT)"
  !define MUI_PAGE_CUSTOMFUNCTION_SHOW WelcomeAnimShow
  !define MUI_PAGE_CUSTOMFUNCTION_LEAVE WelcomeAnimLeave
  !insertmacro MUI_PAGE_WELCOME

; animacja: 4 klatki, kolejność tam i z powrotem (1 2 3 4 3 2)
Function WelcomeAnimShow
  InitPluginsDir
  File "/oname=$PLUGINSDIR\wa1.bmp" "${BUILD_RESOURCES_DIR}\welcome-1.bmp"
  File "/oname=$PLUGINSDIR\wa2.bmp" "${BUILD_RESOURCES_DIR}\welcome-2.bmp"
  File "/oname=$PLUGINSDIR\wa3.bmp" "${BUILD_RESOURCES_DIR}\welcome-3.bmp"
  File "/oname=$PLUGINSDIR\wa4.bmp" "${BUILD_RESOURCES_DIR}\welcome-4.bmp"
  StrCpy $AnimIdx 0
  StrCpy $AnimImg ""
  ${NSD_CreateTimer} WelcomeAnimTick 250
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
  ${NSD_SetImage} $mui.WelcomePage.Image "$PLUGINSDIR\wa$0.bmp" $AnimImg
  Pop $0
FunctionEnd

Function WelcomeAnimLeave
  ${NSD_KillTimer} WelcomeAnimTick
FunctionEnd
!macroend

