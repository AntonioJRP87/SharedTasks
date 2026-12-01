package com.antonio.sharedtasks.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * Color tokens from design/tokens/colors.json. Property names are the English counterparts of the
 * kit's Spanish token names: background = fondo, surface = superficie, sheet = superficie-hoja,
 * border = borde, controlBorder = borde-control, text = texto, textSecondary = texto-secundario,
 * primary = primario, primaryPressed = primario-pulsado, primarySoft = primario-suave,
 * onPrimary = sobre-primario, destructive = destructivo, switchOff = interruptor-apagado,
 * pending/postponed/overdue/done = estado Pendiente/Pospuesta/Vencida/Hecha.
 */

@Immutable
data class StatusColors(val text: Color, val container: Color)

@Immutable
data class PersonColors(val container: Color, val content: Color)

@Immutable
data class AppColors(
    val background: Color,
    val surface: Color,
    val sheet: Color,
    val border: Color,
    val controlBorder: Color,
    val text: Color,
    val textSecondary: Color,
    val primary: Color,
    val primaryPressed: Color,
    val primarySoft: Color,
    val onPrimary: Color,
    val destructive: Color,
    val switchOff: Color,
    val pending: StatusColors,
    val postponed: StatusColors,
    val overdue: StatusColors,
    val done: StatusColors,
    val doneButtonBorder: Color,
    val notificationsOff: StatusColors,
    val offlineBanner: StatusColors,
    val snackbar: StatusColors,
    val snackbarAction: Color,
    val personPurple: PersonColors,
    val personTile: PersonColors,
    val personTeal: PersonColors,
    val personGraphite: PersonColors,
    val personBoth: PersonColors,
    val isDark: Boolean,
)

val LightColors = AppColors(
    background = Color(0xFFF7F5F1),
    surface = Color(0xFFFFFFFF),
    sheet = Color(0xFFFFFFFF),
    border = Color(0xFFDDD8CF),
    controlBorder = Color(0xFF8E8A93),
    text = Color(0xFF1C1B1F),
    textSecondary = Color(0xFF4A4850),
    primary = Color(0xFF1F4E9C),
    primaryPressed = Color(0xFF163A75),
    primarySoft = Color(0xFFE6EDF8),
    onPrimary = Color(0xFFFFFFFF),
    destructive = Color(0xFFB3261E),
    switchOff = Color(0xFF6E6B72),
    pending = StatusColors(Color(0xFF2B3A55), Color(0xFFEEF1F6)),
    postponed = StatusColors(Color(0xFF5C4300), Color(0xFFFCE8B2)),
    overdue = StatusColors(Color(0xFF8C1D18), Color(0xFFFBE9E7)),
    done = StatusColors(Color(0xFF145C33), Color(0xFFE3F2E8)),
    doneButtonBorder = Color(0xFF1B7A43),
    notificationsOff = StatusColors(Color(0xFF3D2C00), Color(0xFFFFF4D6)),
    offlineBanner = StatusColors(Color(0xFFFFFFFF), Color(0xFF3A3840)),
    snackbar = StatusColors(Color(0xFFFFFFFF), Color(0xFF2B2930)),
    snackbarAction = Color(0xFFB9CEF2),
    personPurple = PersonColors(Color(0xFF5B3FA8), Color(0xFFFFFFFF)),
    personTile = PersonColors(Color(0xFFA84B0C), Color(0xFFFFFFFF)),
    personTeal = PersonColors(Color(0xFF0B6E79), Color(0xFFFFFFFF)),
    personGraphite = PersonColors(Color(0xFF3F4A5A), Color(0xFFFFFFFF)),
    personBoth = PersonColors(Color(0xFF4A4850), Color(0xFFFFFFFF)),
    isDark = false,
)

val DarkColors = AppColors(
    background = Color(0xFF121216),
    surface = Color(0xFF1E1E24),
    sheet = Color(0xFF26262D),
    border = Color(0xFF34333B),
    controlBorder = Color(0xFF8A8792),
    text = Color(0xFFECEAF0),
    textSecondary = Color(0xFFB9B6C0),
    primary = Color(0xFFA9C4F5),
    primaryPressed = Color(0xFFD3E1FA),
    primarySoft = Color(0xFF24324D),
    onPrimary = Color(0xFF0B1F45),
    destructive = Color(0xFFF2B8B5),
    switchOff = Color(0xFF8A8792),
    pending = StatusColors(Color(0xFFC8D4EA), Color(0xFF262F40)),
    postponed = StatusColors(Color(0xFFF4D88A), Color(0xFF3D3218)),
    overdue = StatusColors(Color(0xFFF2B8B5), Color(0xFF3D1F1D)),
    done = StatusColors(Color(0xFF7FD4A2), Color(0xFF17301F)),
    doneButtonBorder = Color(0xFF7FD4A2),
    notificationsOff = StatusColors(Color(0xFFECE3C8), Color(0xFF3D3218)),
    offlineBanner = StatusColors(Color(0xFFECEAF0), Color(0xFF34333B)),
    snackbar = StatusColors(Color(0xFFFFFFFF), Color(0xFF2B2930)),
    snackbarAction = Color(0xFFB9CEF2),
    personPurple = PersonColors(Color(0xFFB9A6F0), Color(0xFF20123F)),
    personTile = PersonColors(Color(0xFFF0B48A), Color(0xFF3B1A04)),
    personTeal = PersonColors(Color(0xFF7FCFD8), Color(0xFF0B2E33)),
    personGraphite = PersonColors(Color(0xFFA9B4C4), Color(0xFF1C1B1F)),
    personBoth = PersonColors(Color(0xFFB9B6C0), Color(0xFF1C1B1F)),
    isDark = true,
)

/**
 * High contrast variant: secondary text matches the main text and control borders get darker
 * (lighter in dark mode), as defined by the "alto-contraste" tokens of the design kit.
 */
fun AppColors.highContrast(): AppColors = copy(
    textSecondary = text,
    controlBorder = if (isDark) Color(0xFFECEAF0) else Color(0xFF4A4850),
)
