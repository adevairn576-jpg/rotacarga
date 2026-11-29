package com.example.ui.components

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ptBrLocale = Locale("pt", "BR")

fun formatBrl(value: Double): String {
    val formatter = NumberFormat.getCurrencyInstance(ptBrLocale)
    return formatter.format(value)
}

fun formatKm(km: Int): String {
    val formatter = NumberFormat.getIntegerInstance(ptBrLocale)
    return "${formatter.format(km)} km"
}

fun formatDateShort(millis: Long): String {
    val sdf = SimpleDateFormat("dd/MM HH:mm", ptBrLocale)
    return sdf.format(Date(millis))
}

fun formatDateDay(millis: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy", ptBrLocale)
    return sdf.format(Date(millis))
}
