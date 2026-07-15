package com.example.balanzaserver.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.balanzaserver.data.AppDatabase
import com.example.balanzaserver.databinding.ActivityMainBinding
import com.example.balanzaserver.repository.ProductoRepository
import com.example.balanzaserver.server.InternalHttpServer
import com.example.balanzaserver.viewmodel.ProductoViewModel
import com.example.balanzaserver.viewmodel.ProductoViewModelFactory
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var httpServer: InternalHttpServer? = null

    // Inyección manual del repositorio y ViewModel
    private val database by lazy { AppDatabase.getDatabase(this) }
    private val repository by lazy { ProductoRepository(database.productoDao()) }
    private val viewModel: ProductoViewModel by viewModels {
        ProductoViewModelFactory(repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Inicializar ViewBinding
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Iniciar el servidor HTTP interno
        startInternalServer()

        // Configurar UI de búsqueda
        setupSearch()

        // Observar resultados del ViewModel
        observeViewModel()
    }

    private fun startInternalServer() {
        try {
            val port = InternalHttpServer.DEFAULT_PORT
            httpServer = InternalHttpServer(port, repository)
            httpServer?.start()

            // Obtener IP local para mostrarla
            val localIp = InternalHttpServer.getLocalIpAddress()
            val serverUrl = "http://$localIp:$port/configuraciones"

            binding.txtServerUrl.text = serverUrl
            binding.txtServerState.text = "Servidor Activo"
            binding.statusIndicator.setBackgroundColor(android.graphics.Color.parseColor("#10B981"))
        } catch (e: Exception) {
            e.printStackTrace()
            binding.txtServerState.text = "Error al iniciar Servidor"
            binding.statusIndicator.setBackgroundColor(android.graphics.Color.parseColor("#EF4444"))
            binding.txtServerUrl.text = e.message ?: "Error de puerto o permisos"
            Toast.makeText(this, "No se pudo iniciar el servidor web interno", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupSearch() {
        binding.btnBuscar.setOnClickListener {
            val codigo = binding.edtCodigo.text?.toString() ?: ""
            if (codigo.isBlank()) {
                binding.inputLayoutCodigo.error = "Ingrese un código de barras"
            } else {
                binding.inputLayoutCodigo.error = null
                viewModel.buscarProducto(codigo)
            }
        }
    }

    private fun observeViewModel() {
        viewModel.searchResult.observe(this) { result ->
            when (result) {
                is ProductoViewModel.SearchResult.Idle -> {
                    binding.txtIdleMessage.visibility = View.VISIBLE
                    binding.layoutNotFound.visibility = View.GONE
                    binding.layoutProductDetails.visibility = View.GONE
                }
                is ProductoViewModel.SearchResult.Found -> {
                    binding.txtIdleMessage.visibility = View.GONE
                    binding.layoutNotFound.visibility = View.GONE
                    binding.layoutProductDetails.visibility = View.VISIBLE

                    val prod = result.producto
                    binding.txtResultNombre.text = prod.nombre
                    binding.txtResultPrecio.text = String.format(Locale.getDefault(), "$%,.0f", prod.precioKilo)
                    binding.txtResultCodigo.text = prod.codigoBarras
                }
                is ProductoViewModel.SearchResult.NotFound -> {
                    binding.txtIdleMessage.visibility = View.GONE
                    binding.layoutNotFound.visibility = View.VISIBLE
                    binding.layoutProductDetails.visibility = View.GONE
                }
                is ProductoViewModel.SearchResult.Error -> {
                    binding.txtIdleMessage.visibility = View.GONE
                    binding.layoutNotFound.visibility = View.VISIBLE
                    binding.layoutProductDetails.visibility = View.GONE
                    Toast.makeText(this, "Error: ${result.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Apagar el servidor HTTP limpiamente al cerrar la aplicación
        try {
            httpServer?.stop()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
