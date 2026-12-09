package io.github.wael3rd.arabemaison.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ping")
data class PingEntity(
    @PrimaryKey val id: String,
    val value: String,
)
