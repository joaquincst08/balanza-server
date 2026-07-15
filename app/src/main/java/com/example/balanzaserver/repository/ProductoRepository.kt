package com.example.balanzaserver.repository

import com.example.balanzaserver.data.Producto
import com.example.balanzaserver.data.ProductoDao
import kotlinx.coroutines.flow.Flow

class ProductoRepository(private val productoDao: ProductoDao) {
    val allProductosFlow: Flow<List<Producto>> = productoDao.getAllProductosFlow()

    suspend fun getAllProductos(): List<Producto> = productoDao.getAllProductos()

    suspend fun getProductoByCodigo(codigo: String): Producto? = productoDao.getProductoByCodigo(codigo)

    suspend fun insert(producto: Producto): Long = productoDao.insert(producto)

    suspend fun delete(producto: Producto) = productoDao.delete(producto)

    suspend fun deleteByCodigo(codigo: String): Int = productoDao.deleteByCodigo(codigo)
}
