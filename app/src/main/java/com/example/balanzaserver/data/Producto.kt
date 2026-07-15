package com.example.balanzaserver.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "productos",
    indices = [Index(value = ["codigoBarras"], unique = true)]
)
data class Producto(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val codigoBarras: String,
    val nombre: String,
    val precioKilo: Double
)
