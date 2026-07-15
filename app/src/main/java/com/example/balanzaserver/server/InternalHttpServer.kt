package com.example.balanzaserver.server

import android.content.Context
import com.example.balanzaserver.data.Producto
import com.example.balanzaserver.repository.ProductoRepository
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

class InternalHttpServer(
    port: Int,
    private val repository: ProductoRepository
) : NanoHTTPD(port) {

    companion object {
        const val DEFAULT_PORT = 8080

        /**
         * Obtiene la dirección IP local IPv4 del dispositivo en la red WiFi/móvil.
         * Evita usar APIs deprecadas y no requiere permisos de ubicación.
         */
        fun getLocalIpAddress(): String {
            try {
                val interfaces = NetworkInterface.getNetworkInterfaces()
                while (interfaces.hasMoreElements()) {
                    val networkInterface = interfaces.nextElement()
                    // Ignorar interfaces inactivas, virtuales o loopback
                    if (networkInterface.isLoopback || !networkInterface.isUp) continue
                    
                    val addresses = networkInterface.inetAddresses
                    while (addresses.hasMoreElements()) {
                        val address = addresses.nextElement()
                        if (!address.isLoopbackAddress && address is Inet4Address) {
                            val ip = address.hostAddress ?: ""
                            if (ip.isNotEmpty() && ip != "127.0.0.1") {
                                return ip
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return "127.0.0.1"
        }
    }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri
        val method = session.method

        return try {
            when {
                // Servir página web principal
                method == Method.GET && (uri == "/configuraciones" || uri == "/") -> {
                    newFixedLengthResponse(Response.Status.OK, "text/html; charset=UTF-8", getHtmlPage())
                }
                
                // Servir lista de productos en JSON
                method == Method.GET && uri == "/api/productos" -> {
                    val json = runBlocking {
                        val productos = repository.getAllProductos()
                        val array = JSONArray()
                        for (p in productos) {
                            val obj = JSONObject()
                            obj.put("id", p.id)
                            obj.put("codigoBarras", p.codigoBarras)
                            obj.put("nombre", p.nombre)
                            obj.put("precioKilo", p.precioKilo)
                            array.put(obj)
                        }
                        array.toString()
                    }
                    newFixedLengthResponse(Response.Status.OK, "application/json", json)
                }

                // Insertar un producto
                method == Method.POST && uri == "/producto" -> {
                    val files = HashMap<String, String>()
                    session.parseBody(files)
                    
                    var codigoBarras = session.parameters["codigoBarras"]?.firstOrNull()?.trim() ?: ""
                    var nombre = session.parameters["nombre"]?.firstOrNull()?.trim() ?: ""
                    var precioKiloStr = session.parameters["precioKilo"]?.firstOrNull()?.trim() ?: ""

                    // Si viene como JSON, procesar postData
                    if (codigoBarras.isEmpty() && nombre.isEmpty() && precioKiloStr.isEmpty()) {
                        val postData = files["postData"]
                        if (!postData.isNullOrEmpty()) {
                            try {
                                val json = JSONObject(postData)
                                codigoBarras = json.optString("codigoBarras").trim()
                                nombre = json.optString("nombre").trim()
                                precioKiloStr = json.optDouble("precioKilo", -1.0).toString()
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }

                    if (codigoBarras.isEmpty() || nombre.isEmpty() || precioKiloStr.isEmpty()) {
                        return jsonResponse(false, "Todos los campos son obligatorios")
                    }

                    val precioKilo = precioKiloStr.toDoubleOrNull()
                    if (precioKilo == null || precioKilo <= 0) {
                        return jsonResponse(false, "El precio por kilo debe ser un número válido mayor a 0")
                    }

                    runBlocking {
                        val existing = repository.getProductoByCodigo(codigoBarras)
                        if (existing != null) {
                            jsonResponse(false, "El código de barras ya existe")
                        } else {
                            val nuevo = Producto(
                                codigoBarras = codigoBarras,
                                nombre = nombre,
                                precioKilo = precioKilo
                            )
                            repository.insert(nuevo)
                            jsonResponse(true, "Producto guardado con éxito")
                        }
                    }
                }

                // Eliminar un producto
                method == Method.POST && uri == "/producto/eliminar" -> {
                    val files = HashMap<String, String>()
                    session.parseBody(files)

                    var codigoBarras = session.parameters["codigoBarras"]?.firstOrNull()?.trim() ?: ""
                    if (codigoBarras.isEmpty()) {
                        val postData = files["postData"]
                        if (!postData.isNullOrEmpty()) {
                            try {
                                val json = JSONObject(postData)
                                codigoBarras = json.optString("codigoBarras").trim()
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }

                    if (codigoBarras.isEmpty()) {
                        return jsonResponse(false, "Código de barras no especificado")
                    }

                    runBlocking {
                        val rowsDeleted = repository.deleteByCodigo(codigoBarras)
                        if (rowsDeleted > 0) {
                            jsonResponse(true, "Producto eliminado con éxito")
                        } else {
                            jsonResponse(false, "El producto no existe o ya fue eliminado")
                        }
                    }
                }

                else -> {
                    newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Recurso no encontrado (404)")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Error interno del servidor: ${e.message}")
        }
    }

    private fun jsonResponse(success: Boolean, message: String): Response {
        val obj = JSONObject()
        obj.put("success", success)
        obj.put("message", message)
        return newFixedLengthResponse(Response.Status.OK, "application/json", obj.toString())
    }

    private fun getHtmlPage(): String {
        return """
        <!DOCTYPE html>
        <html lang="es">
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <title>Configuración de Balanza - Servidor Interno</title>
            <link href="https://fonts.googleapis.com/css2?family=Outfit:wght@300;400;500;600;700&display=swap" rel="stylesheet">
            <style>
                :root {
                    --bg-gradient-start: #f3f4f6;
                    --bg-gradient-end: #e5e7eb;
                    --primary: #4F46E5;
                    --primary-hover: #4338CA;
                    --surface: #ffffff;
                    --text-main: #111827;
                    --text-muted: #6b7280;
                    --border: #e5e7eb;
                    --success: #10b981;
                    --danger: #ef4444;
                    --danger-hover: #dc2626;
                    --shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.05), 0 2px 4px -1px rgba(0, 0, 0, 0.03);
                    --shadow-lg: 0 10px 15px -3px rgba(0, 0, 0, 0.08), 0 4px 6px -2px rgba(0, 0, 0, 0.04);
                }
                
                * {
                    box-sizing: border-box;
                    margin: 0;
                    padding: 0;
                }
                
                body {
                    font-family: 'Outfit', sans-serif;
                    background: linear-gradient(135deg, var(--bg-gradient-start), var(--bg-gradient-end));
                    color: var(--text-main);
                    min-height: 100vh;
                    padding: 2rem 1.5rem;
                }
                
                .container {
                    max-width: 1100px;
                    margin: 0 auto;
                }
                
                header {
                    text-align: center;
                    margin-bottom: 3rem;
                }
                
                header h1 {
                    font-size: 2.5rem;
                    font-weight: 700;
                    color: var(--primary);
                    letter-spacing: -0.025em;
                    margin-bottom: 0.5rem;
                    background: linear-gradient(to right, #4F46E5, #8B5CF6);
                    -webkit-background-clip: text;
                    -webkit-text-fill-color: transparent;
                }
                
                header p {
                    color: var(--text-muted);
                    font-size: 1.1rem;
                    font-weight: 400;
                }
                
                .grid {
                    display: grid;
                    grid-template-columns: 1fr;
                    gap: 2rem;
                }
                
                @media (min-width: 768px) {
                    .grid {
                        grid-template-columns: 1fr 1.6fr;
                    }
                }
                
                .card {
                    background-color: var(--surface);
                    border-radius: 20px;
                    padding: 2rem;
                    box-shadow: var(--shadow);
                    border: 1px solid rgba(229, 231, 235, 0.5);
                    transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
                }
                
                .card:hover {
                    box-shadow: var(--shadow-lg);
                    transform: translateY(-2px);
                }
                
                .card-title {
                    font-size: 1.35rem;
                    font-weight: 600;
                    margin-bottom: 1.5rem;
                    color: var(--text-main);
                    display: flex;
                    align-items: center;
                    justify-content: space-between;
                }
                
                .card-title::after {
                    content: '';
                    display: block;
                    width: 40px;
                    height: 4px;
                    background: var(--primary);
                    border-radius: 2px;
                    margin-left: 1rem;
                }
                
                .form-group {
                    margin-bottom: 1.25rem;
                }
                
                label {
                    display: block;
                    font-size: 0.9rem;
                    font-weight: 500;
                    margin-bottom: 0.5rem;
                    color: var(--text-main);
                }
                
                input {
                    width: 100%;
                    padding: 0.85rem 1.1rem;
                    border: 1px solid var(--border);
                    border-radius: 10px;
                    font-size: 1rem;
                    font-family: inherit;
                    color: var(--text-main);
                    background-color: #f9fafb;
                    transition: all 0.2s;
                }
                
                input:focus {
                    outline: none;
                    border-color: var(--primary);
                    background-color: #ffffff;
                    box-shadow: 0 0 0 4px rgba(79, 70, 229, 0.15);
                }
                
                button {
                    cursor: pointer;
                    font-family: inherit;
                    font-weight: 600;
                    transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
                }
                
                .btn-primary {
                    width: 100%;
                    background-color: var(--primary);
                    color: white;
                    border: none;
                    padding: 0.9rem 1.5rem;
                    border-radius: 10px;
                    font-size: 1rem;
                    box-shadow: 0 4px 6px -1px rgba(79, 70, 229, 0.2);
                }
                
                .btn-primary:hover {
                    background-color: var(--primary-hover);
                    box-shadow: 0 10px 15px -3px rgba(79, 70, 229, 0.3);
                }
                
                .btn-danger {
                    background-color: #fee2e2;
                    color: var(--danger);
                    border: 1px solid #fecaca;
                    padding: 0.5rem 1rem;
                    border-radius: 8px;
                    font-size: 0.875rem;
                }
                
                .btn-danger:hover {
                    background-color: var(--danger);
                    color: white;
                    border-color: var(--danger);
                }
                
                .table-container {
                    overflow-x: auto;
                    border-radius: 12px;
                    border: 1px solid var(--border);
                }
                
                table {
                    width: 100%;
                    border-collapse: collapse;
                    text-align: left;
                    background-color: #ffffff;
                }
                
                th {
                    background-color: #f9fafb;
                    color: var(--text-muted);
                    font-weight: 600;
                    font-size: 0.875rem;
                    padding: 1rem 1.25rem;
                    border-bottom: 1px solid var(--border);
                    text-transform: uppercase;
                    letter-spacing: 0.05em;
                }
                
                td {
                    padding: 1rem 1.25rem;
                    border-bottom: 1px solid var(--border);
                    font-size: 0.975rem;
                }
                
                tr:last-child td {
                    border-bottom: none;
                }
                
                tr:hover {
                    background-color: #f9fafb;
                }
                
                .empty-state {
                    text-align: center;
                    padding: 3rem 1rem;
                    color: var(--text-muted);
                    font-style: italic;
                    font-size: 1rem;
                }
                
                /* Toast Notifications */
                .toast {
                    position: fixed;
                    bottom: 2rem;
                    right: 2rem;
                    padding: 1rem 1.75rem;
                    border-radius: 12px;
                    color: white;
                    font-weight: 500;
                    box-shadow: 0 10px 25px -5px rgba(0, 0, 0, 0.1), 0 10px 10px -5px rgba(0, 0, 0, 0.04);
                    display: none;
                    animation: slideIn 0.3s cubic-bezier(0.16, 1, 0.3, 1);
                    z-index: 1000;
                    font-size: 0.95rem;
                }
                .toast-success { background-color: var(--success); }
                .toast-error { background-color: var(--danger); }
                
                @keyframes slideIn {
                    from { transform: translateY(1.5rem); opacity: 0; }
                    to { transform: translateY(0); opacity: 1; }
                }
            </style>
        </head>
        <body>
            <div class="container">
                <header>
                    <h1>Balanza Server</h1>
                    <p>Administración centralizada de productos en red local</p>
                </header>
                
                <div class="grid">
                    <!-- Formulario -->
                    <div class="card">
                        <div class="card-title">Registrar Producto</div>
                        <form id="productForm" onsubmit="saveProduct(event)">
                            <div class="form-group">
                                <label for="codigoBarras">Código de Barras</label>
                                <input type="text" id="codigoBarras" required placeholder="Ingrese o escanee el código" autocomplete="off">
                            </div>
                            <div class="form-group">
                                <label for="nombre">Nombre del Producto</label>
                                <input type="text" id="nombre" required placeholder="Ej: Plátano Cavendish" autocomplete="off">
                            </div>
                            <div class="form-group">
                                <label for="precioKilo">Precio por Kilo ($)</label>
                                <input type="number" id="precioKilo" step="0.01" min="0.01" required placeholder="Ej: 1990">
                            </div>
                            <button type="submit" class="btn-primary">Guardar Producto</button>
                        </form>
                    </div>
                    
                    <!-- Tabla -->
                    <div class="card">
                        <div class="card-title">Listado de Inventario</div>
                        <div class="table-container">
                            <table id="productsTable">
                               <thead>
                                   <tr>
                                       <th>Código</th>
                                       <th>Nombre</th>
                                       <th>Precio / Kg</th>
                                       <th>Acciones</th>
                                   </tr>
                               </thead>
                               <tbody id="productsBody">
                                   <!-- Cargado dinámicamente -->
                               </tbody>
                            </table>
                            <div id="emptyMessage" class="empty-state" style="display: none;">
                                No hay productos registrados en el sistema.
                            </div>
                        </div>
                    </div>
                </div>
            </div>
            
            <div id="toast" class="toast"></div>

            <script>
                document.addEventListener('DOMContentLoaded', loadProducts);
                
                let isSubmitting = false;

                function showToast(message, isError = false) {
                    const toast = document.getElementById('toast');
                    toast.textContent = message;
                    toast.className = 'toast ' + (isError ? 'toast-error' : 'toast-success');
                    toast.style.display = 'block';
                    setTimeout(() => {
                        toast.style.display = 'none';
                    }, 3500);
                }
                
                async function loadProducts() {
                    try {
                        const response = await fetch('/api/productos');
                        if (!response.ok) throw new Error('Error al consultar servidor');
                        const products = await response.json();
                        
                        const body = document.getElementById('productsBody');
                        const emptyMessage = document.getElementById('emptyMessage');
                        const table = document.getElementById('productsTable');
                        
                        body.innerHTML = '';
                        
                        if (products.length === 0) {
                            emptyMessage.style.display = 'block';
                            table.style.display = 'none';
                        } else {
                            emptyMessage.style.display = 'none';
                            table.style.display = 'table';
                            
                            products.forEach(p => {
                                const tr = document.createElement('tr');
                                
                                // Usamos concatenación simple en JS para evitar problemas de interpolación de variables en Kotlin
                                tr.innerHTML = '<td><strong>' + escapeHtml(p.codigoBarras) + '</strong></td>' +
                                               '<td>' + escapeHtml(p.nombre) + '</td>' +
                                               '<td>$' + Number(p.precioKilo).toLocaleString('es-CL') + '</td>' +
                                               '<td>' +
                                                   '<button class="btn-danger" onclick="deleteProduct(\'' + escapeHtml(p.codigoBarras) + '\')">Eliminar</button>' +
                                               '</td>';
                                body.appendChild(tr);
                            });
                        }
                    } catch (error) {
                        console.error('Error cargando productos:', error);
                        showToast('Error al conectar con la base de datos de la balanza.', true);
                    }
                }
                
                async function saveProduct(event) {
                    event.preventDefault();
                    if (isSubmitting) return;

                    const codigoBarras = document.getElementById('codigoBarras').value.trim();
                    const nombre = document.getElementById('nombre').value.trim();
                    const precioKilo = document.getElementById('precioKilo').value.trim();
                    
                    if (!codigoBarras || !nombre || !precioKilo) {
                        showToast('Por favor complete todos los campos', true);
                        return;
                    }
                    
                    isSubmitting = true;
                    const btn = event.target.querySelector('button');
                    const origBtnText = btn.textContent;
                    btn.textContent = 'Guardando...';
                    btn.disabled = true;

                    const params = new URLSearchParams();
                    params.append('codigoBarras', codigoBarras);
                    params.append('nombre', nombre);
                    params.append('precioKilo', precioKilo);
                    
                    try {
                        const response = await fetch('/producto', {
                            method: 'POST',
                            headers: {
                                'Content-Type': 'application/x-www-form-urlencoded'
                            },
                            body: params
                        });
                        
                        const result = await response.json();
                        if (result.success) {
                            showToast(result.message);
                            document.getElementById('productForm').reset();
                            document.getElementById('codigoBarras').focus();
                            await loadProducts();
                        } else {
                            showToast(result.message, true);
                        }
                    } catch (error) {
                        console.error('Error al guardar:', error);
                        showToast('Error de conexión al guardar el producto', true);
                    } finally {
                        isSubmitting = false;
                        btn.textContent = origBtnText;
                        btn.disabled = false;
                    }
                }
                
                async function deleteProduct(codigoBarras) {
                    if (!confirm('¿Está seguro de que desea eliminar el producto con código: ' + codigoBarras + '?')) {
                        return;
                    }
                    
                    const params = new URLSearchParams();
                    params.append('codigoBarras', codigoBarras);
                    
                    try {
                        const response = await fetch('/producto/eliminar', {
                            method: 'POST',
                            headers: {
                                'Content-Type': 'application/x-www-form-urlencoded'
                            },
                            body: params
                        });
                        
                        const result = await response.json();
                        if (result.success) {
                            showToast(result.message);
                            await loadProducts();
                        } else {
                            showToast(result.message, true);
                        }
                    } catch (error) {
                        console.error('Error al eliminar:', error);
                        showToast('Error de red al eliminar el producto', true);
                    }
                }
                
                function escapeHtml(text) {
                    if (!text) return '';
                    const map = {
                        '&': '&amp;',
                        '<': '&lt;',
                        '>': '&gt;',
                        '"': '&quot;',
                        "'": '&#039;'
                    };
                    return text.toString().replace(/[&<>"']/g, m => map[m]);
                }
            </script>
        </body>
        </html>
        """.trimIndent()
    }
}
