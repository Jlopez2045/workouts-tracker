package dev.xrob0t.base.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The calendar date [utcMillis] falls on in [zone].
 *
 * Not `LocalDate.ofInstant`: that is Java 9, which Android has only from API 34,
 * and this module compiles against the full JDK, so nothing flags the call until
 * it throws on an older phone.
 */
fun localDateOf(utcMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(zone).toLocalDate()
