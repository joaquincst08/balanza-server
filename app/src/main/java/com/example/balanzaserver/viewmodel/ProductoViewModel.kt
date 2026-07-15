package com.example.balanzaserver.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.balanzaserver.data.Producto
import com.example.balanzaserver.repository.ProductoRepository
import kotlinx.coroutines.launch

class ProductoViewModel(private val repository: ProductoRepository) : ViewModel() {

    sealed class SearchResult {
        object Idle : SearchResult()
        data class Found(val producto: Producto) : SearchResult()
        object NotFound : SearchResult()
        data class Error(val message: String) : SearchResult()
    }

    private val _searchResult = MutableLiveData<SearchResult>(SearchResult.Idle)
    val searchResult: LiveData<SearchResult> = _searchResult

    fun buscarProducto(codigo: String) {
        val query = codigo.trim()
        if (query.isEmpty()) {
            _searchResult.value = SearchResult.Idle
            return
        }
        viewModelScope.launch {
            try {
                val prod = repository.getProductoByCodigo(query)
                if (prod != null) {
                    _searchResult.value = SearchResult.Found(prod)
                } else {
                    _searchResult.value = SearchResult.NotFound
                }
            } catch (e: Exception) {
                _searchResult.value = SearchResult.Error(e.message ?: "Error desconocido")
            }
        }
    }
}

class ProductoViewModelFactory(private val repository: ProductoRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ProductoViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ProductoViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
