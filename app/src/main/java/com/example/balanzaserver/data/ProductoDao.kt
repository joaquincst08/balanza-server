package com.example.balanzaserver.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductoDao {
    @Query("SELECT * FROM productos ORDER BY nombre ASC")
    fun getAllProductosFlow(): Flow<List<Producto>>

    @Query("SELECT * FROM productos ORDER BY nombre ASC")
    suspend fun getAllProductos(): List<Producto>

    @Query("SELECT * FROM productos WHERE codigoBarras = :codigo LIMIT 1")
    suspend fun getProductoByCodigo(codigo: String): Producto?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(producto: Producto): Long

    @Delete
    suspend fun delete(producto: Producto)

    @Query("DELETE FROM productos WHERE codigoBarras = :codigo")
    suspend fun deleteByCodigo(codigo: String): Int
}
