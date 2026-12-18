package com.example.data

import com.google.firebase.FirebaseApp
import com.google.firebase.database.FirebaseDatabase

/**
 * Central Realtime Database provider bound to the default [FirebaseApp] and the
 * asia-southeast1 RTDB instance URL.
 */
object TellmeDatabase {
    const val DATABASE_URL =
        "https://tellme-a51e3-default-rtdb.asia-southeast1.firebasedatabase.app"

    val db: FirebaseDatabase by lazy {
        FirebaseDatabase.getInstance(FirebaseApp.getInstance(), DATABASE_URL)
    }

    fun dbOrNull(): FirebaseDatabase? = runCatching { db }.getOrNull()

    fun requireDb(): FirebaseDatabase =
        dbOrNull() ?: throw IllegalStateException("Firebase Database belum siap.")
}

/**
 * Global Firebase Realtime Database instance pointing to asia-southeast1.
 */
val db: FirebaseDatabase
    get() = TellmeDatabase.db
