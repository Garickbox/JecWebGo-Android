package com.garickbox.jecwebgo.ui.theme

import androidx.compose.ui.graphics.Color

/** Тёмная «cinema»-палитра экранов загрузок (имена полей Win95 сохранены — их используют компоненты). */
object Win95Colors {
    val Teal       = Color(0xFF07080D)  // фон рабочего стола = TvCinema.Bg
    val Face       = Color(0xFF141824)  // face окон/кнопок = TvCinema.Surface
    val FaceDark   = Color(0xFF1C2133)  // pressed / active = TvCinema.SurfaceRaised
    val FaceLight  = Color(0xFF0E1019)  // folder files фон = TvCinema.BgElev
    val White      = Color(0xFF55608A)  // highlight (top-left bevel), приглушён под тёмную тему
    val Black      = Color(0xFF000000)  // shadow (bottom-right bevel)
    val Gray       = Color(0xFF0A0C14)  // dark shadow
    val GrayLight  = Color(0xFF39415F)  // light shadow
    val Navy       = Color(0xFF7C5CFF)  // title bar, selection, progress = TvCinema.Accent
    val NavyLight  = Color(0xFF9D8BFF)  // title gradient конец
    val NavyDark   = Color(0xFF5B43D6)  // selection panel border
    val Red        = Color(0xFFFF5CA8)  // danger (удалить) = TvCinema.AccentRose
    val Green      = Color(0xFF7CFFB0)  // speed = TvCinema.Mint
    val Olive      = Color(0xFFF6C453)  // paused = TvCinema.Gold
    val Text       = Color(0xFFEDEFF5)  // text on Face = TvCinema.Text
    val TextLight  = Color(0xFFFFFFFF)  // text on Navy
    val TextDim    = Color(0xFFA3A9BF)  // dim text (meta) = TvCinema.Muted
    val TextDisabled = Color(0xFF6B7280) // disabled
    val Yellow     = Color(0xFF2A3049)  // balloon фон (тёмный)
    val Orange     = Color(0xFFF6C453)  // NEW badge = TvCinema.Gold
}
