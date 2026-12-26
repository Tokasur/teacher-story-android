#include-once
; Scenario : « image action parametres », separes par des barres.
Global Const $REPLAY_SEED = 2026
Global Const $REPLAY_SCENARIO = "10 call Save_AcceptMissionOffer 0|11 call Scene_SetActiveScene 0" & _
        "|900 call Scene_SetActiveScene 1|1100 call Scene_SetActiveScene 2|1300 quit"
Global Const $REPLAY_SHOTS = " 1 5 9 12 20 40 80 150 250 400 600 800 890 905 950 1000 1090 1105 1150 1200 1290 "
