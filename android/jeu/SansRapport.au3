#include-once

; Prend la place de BugReportUi.au3, le signalement de bug du jeu, à la demande de TommyDDR (27 décembre 2026) : les
; rapports arriveraient dans son dépôt, alors qu'ils ne concernent que le portage. BugReport.au3,
; BugReportCapture.au3 et BugReportUpload.au3, inclus seulement par lui, ne sont donc ni traduits ni livrés.

; Bouton « Signaler un bug » et touche Select d'une manette : rien.
Func BugReportUi_Open()
    Return False
EndFunc

; Touche F12 : rien.
Func BugReportUi_HandleKeyboard()
    Return False
EndFunc
