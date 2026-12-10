package io.github.wael3rd.arabemaison.di

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.wael3rd.arabemaison.data.ProgressRepository
import io.github.wael3rd.arabemaison.domain.AppClock

/** Les récepteurs de rappels ne passent pas par Hilt : ils lisent le dépôt par ce point d'entrée. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface RemindersEntryPoint {
    fun repo(): ProgressRepository
    fun clock(): AppClock
}
