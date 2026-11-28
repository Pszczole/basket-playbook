package com.basketplaybook.model

/** Numery zawodników: "00" oraz 0–99 (bez zer wiodących poza "00"). */
object PlayerLabel {
    private val regex = Regex("^(00|[0-9]|[1-9][0-9])$")
    fun isValid(label: String): Boolean = regex.matches(label)
}
