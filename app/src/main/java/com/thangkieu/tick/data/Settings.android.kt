package com.thangkieu.tick.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

actual val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
