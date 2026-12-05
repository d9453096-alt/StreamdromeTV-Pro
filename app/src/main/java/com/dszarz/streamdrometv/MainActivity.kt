package com.dszarz.streamdrometv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class MainActivity : Activity() {

    private val URL_CATALOGO_VOD = "https://www.streamdrome.site/catalogo.txt"
    private val REFERER_VOD = "https://www.streamdrome.site/"
    private val URL_LISTA_VIVO = "https://www.listasxuperlatino.store/curada_app.dat"
    private val URL_DIRECT_LINK = "https://asiafilm.org/4/ad274f72f958fc48eca868de0ae512b1"
    private val URL_CONFIG_PROMO = "https://www.listasxuperlatino.store/promo_app.txt"

    private lateinit var pantallaSelectorInicial: LinearLayout
    private lateinit var contenedorPrincipal: LinearLayout
    private lateinit var scrollGrilla: ScrollView
    private lateinit var grillaContenedor: LinearLayout
    private lateinit var barraCategorias: LinearLayout
    private lateinit var inputBuscador: EditText
    private lateinit var txtEstado: TextView
    private lateinit var tituloApp: TextView
    private lateinit var btnTabPeliculas: Button
    private lateinit var btnTabSeries: Button
    private lateinit var btnCambiarModo: Button

    private lateinit var webViewPlayer: WebView
    private var exoPlayer: ExoPlayer? = null
    private lateinit var layoutExoPlayer: FrameLayout
    private lateinit var playerView: PlayerView
    private lateinit var txtCanalActual: TextView

    private data class ItemVOD(val titulo: String, val url: String, val logo: String, val categoria: String)
    private data class SeriePack(val nombre: String, val logo: String, val categoria: String, val episodios: MutableList<ItemVOD> = mutableListOf())
    private data class CanalVivo(val nombre: String, val url: String, val grupo: String)

    private val todasPeliculas = mutableListOf<ItemVOD>()
    private val mapaSeries = linkedMapOf<String, SeriePack>()
    private val todosCanalesVivo = mutableListOf<CanalVivo>()
    private var canalesFiltradosActual = listOf<CanalVivo>()
    private var indiceCanalActual = 0

    private var modoApp = "SELECTOR" // SELECTOR, VOD, LIVE
    private var pestanaActiva = "MOVIES"
    private var categoriaActiva = "TODOS"
    private var grupoVivoActivo = "TODOS"
    private var textoBusqueda = ""
    private var vistaActual = "SELECTOR" // SELECTOR, HOME, EPISODES, PLAYER_VOD, PLAYER_LIVE, AD_VIEW
    private var paginaActual = 1
    private val ITEMS_POR_PAGINA = 20

    private lateinit var cacheImagenes: LruCache<String, Bitmap>
    private val poolImagenes = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        cacheImagenes = object : LruCache<String, Bitmap>(maxMemory / 8) {
            override fun sizeOf(key: String, bitmap: Bitmap): Int = bitmap.byteCount / 1024
        }

        construirPantallaSelectorInicial()
        construirInterfazPrincipal()
        configurarReproductorBlindado()
        configurarExoPlayerVivo()

        setContentView(pantallaSelectorInicial)
        vistaActual = "SELECTOR"

        descargarCatalogoVOD()
        descargarListaVivo()
        verificarAvisoApoyo()
    }

    private fun construirPantallaSelectorInicial() {
        pantallaSelectorInicial = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(40, 30, 40, 30)
        }

        val logoTxt = TextView(this).apply {
            text = "🛸 STREAMDROME TV"
            setTextColor(Color.parseColor("#00FF66"))
            textSize = 28f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }
        pantallaSelectorInicial.addView(logoTxt)

        val subTxt = TextView(this).apply {
            text = "SELECCIONÁ QUÉ QUERÉS VER HOY"
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 14f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 36)
        }
        pantallaSelectorInicial.addView(subTxt)

        val filaOpciones = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            weightSum = 2f
        }

        val btnEntrarVOD = crearBotonTarjetaInicio(
            "🎬 PELÍCULAS Y SERIES",
            "Estrenos, cine de culto y series completas"
        )
        btnEntrarVOD.setOnClickListener {
            modoApp = "VOD"
            pestanaActiva = "MOVIES"
            categoriaActiva = "TODOS"
            textoBusqueda = ""
            inputBuscador.setText("")
            tituloApp.text = "🛸 CINE Y SERIES"
            btnTabPeliculas.visibility = View.VISIBLE
            btnTabSeries.visibility = View.VISIBLE
            generarBotonesCategoriasVOD()
            setContentView(contenedorPrincipal)
            vistaActual = "HOME"
            if (todasPeliculas.isEmpty()) {
                txtEstado.visibility = View.VISIBLE
                txtEstado.text = "⏳ Cargando películas y series..."
            } else {
                txtEstado.visibility = View.GONE
                renderizarGrilla()
            }
        }

        val btnEntrarVivo = crearBotonTarjetaInicio(
            "📡 CANALES EN VIVO",
            "⭐ Lista Curada • Deportes, Noticias y TV"
        )
        btnEntrarVivo.setOnClickListener {
            modoApp = "LIVE"
            grupoVivoActivo = "TODOS"
            textoBusqueda = ""
            inputBuscador.setText("")
            tituloApp.text = "📡 TV EN VIVO"
            btnTabPeliculas.visibility = View.GONE
            btnTabSeries.visibility = View.GONE
            generarBotonesCategoriasVivo()
            setContentView(contenedorPrincipal)
            vistaActual = "HOME"
            if (todosCanalesVivo.isEmpty()) {
                txtEstado.visibility = View.VISIBLE
                txtEstado.text = "⏳ Conectando señal en vivo..."
            } else {
                txtEstado.visibility = View.GONE
                renderizarGrilla()
            }
        }

        val paramsCard = LinearLayout.LayoutParams(0, 260, 1f).apply {
            setMargins(16, 0, 16, 0)
        }
        filaOpciones.addView(btnEntrarVOD, paramsCard)
        filaOpciones.addView(btnEntrarVivo, paramsCard)
        pantallaSelectorInicial.addView(filaOpciones, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        btnEntrarVivo.requestFocus()
    }
    private fun crearBotonTarjetaInicio(titulo: String, subtitulo: String): Button {
        return Button(this).apply {
            text = "$titulo\n\n$subtitulo"
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            isFocusable = true
            isFocusableInTouchMode = false

            val normal = GradientDrawable().apply {
                setColor(Color.parseColor("#080808"))
                setStroke(3, Color.parseColor("#00FF66"))
                cornerRadius = 14f
            }
            val enfocado = GradientDrawable().apply {
                setColor(Color.parseColor("#00FF66"))
                setStroke(4, Color.WHITE)
                cornerRadius = 14f
            }
            val estados = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), enfocado)
                addState(intArrayOf(android.R.attr.state_pressed), enfocado)
                addState(intArrayOf(), normal)
            }
            background = estados
            setTextColor(Color.WHITE)
            setOnFocusChangeListener { _, hasFocus ->
                setTextColor(if (hasFocus) Color.BLACK else Color.WHITE)
            }
        }
    }

    private fun construirInterfazPrincipal() {
        contenedorPrincipal = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(25, 15, 25, 15)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 12)
        }

        btnCambiarModo = crearBotonTab("⬅ INICIO").apply {
            textSize = 12f
            setPadding(18, 10, 18, 10)
            setOnClickListener {
                setContentView(pantallaSelectorInicial)
                vistaActual = "SELECTOR"
                modoApp = "SELECTOR"
            }
        }
        topBar.addView(btnCambiarModo, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 0, 14, 0) })

        tituloApp = TextView(this).apply {
            text = "🛸 STREAMDROME"
            setTextColor(Color.parseColor("#00FF66"))
            textSize = 18f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, 0, 16, 0)
        }
        topBar.addView(tituloApp)

        inputBuscador = EditText(this).apply {
            hint = "Buscar canal o título..."
            setHintTextColor(Color.parseColor("#008833"))
            setTextColor(Color.parseColor("#00FF66"))
            typeface = Typeface.MONOSPACE
            textSize = 14f
            isSingleLine = true
            setPadding(18, 10, 18, 10)
            isFocusable = true
            isFocusableInTouchMode = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#080808"))
                setStroke(2, Color.parseColor("#00FF66"))
                cornerRadius = 6f
            }
            setOnClickListener {
                requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            }
        }

        topBar.addView(inputBuscador, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f).apply {
            setMargins(0, 0, 12, 0)
        })

        btnTabPeliculas = crearBotonTab("🎬 PELÍCULAS")
        btnTabSeries = crearBotonTab("🍿 SERIES")
        val paramsTab = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(5, 0, 5, 0)
        }
        topBar.addView(btnTabPeliculas, paramsTab)
        topBar.addView(btnTabSeries, paramsTab)
        contenedorPrincipal.addView(topBar)

        val scrollCategorias = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        barraCategorias = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scrollCategorias.addView(barraCategorias)
        contenedorPrincipal.addView(scrollCategorias)

        txtEstado = TextView(this).apply {
            text = "Conectando con el búnker..."
            setTextColor(Color.parseColor("#00FF66"))
            typeface = Typeface.MONOSPACE
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 40)
        }
        contenedorPrincipal.addView(txtEstado)

        scrollGrilla = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        grillaContenedor = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollGrilla.addView(grillaContenedor)
        contenedorPrincipal.addView(scrollGrilla)

        btnTabPeliculas.setOnClickListener {
            pestanaActiva = "MOVIES"
            vistaActual = "HOME"
            paginaActual = 1
            renderizarGrilla()
        }
        btnTabSeries.setOnClickListener {
            pestanaActiva = "SERIES"
            vistaActual = "HOME"
            paginaActual = 1
            renderizarGrilla()
        }
        inputBuscador.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                textoBusqueda = s.toString().lowercase().trim()
                paginaActual = 1
                if (vistaActual == "HOME") renderizarGrilla()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun configurarExoPlayerVivo() {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()

        layoutExoPlayer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        playerView = PlayerView(this).apply {
            player = exoPlayer
            useController = true
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        layoutExoPlayer.addView(playerView)

        val barraSuperiorVivo = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#B3000000"))
            setPadding(16, 10, 16, 10)
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnAnt = crearBotonTab("⏮ ANT").apply {
            textSize = 11f
            setPadding(16, 8, 16, 8)
            setOnClickListener { cambiarCanalVivo(-1) }
        }
        val btnSig = crearBotonTab("SIG ⏭").apply {
            textSize = 11f
            setPadding(16, 8, 16, 8)
            setOnClickListener { cambiarCanalVivo(1) }
        }
        val btnSalirVivo = crearBotonTab("✖ SALIR").apply {
            textSize = 11f
            setPadding(16, 8, 16, 8)
            setOnClickListener { cerrarPlayerVivo() }
        }

        txtCanalActual = TextView(this).apply {
            setTextColor(Color.parseColor("#00FF66"))
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 13f
            maxLines = 1
            setPadding(14, 0, 14, 0)
        }

        barraSuperiorVivo.addView(btnAnt)
        barraSuperiorVivo.addView(btnSig, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(8, 0, 8, 0) })
        barraSuperiorVivo.addView(txtCanalActual, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        barraSuperiorVivo.addView(btnSalirVivo)

        layoutExoPlayer.addView(barraSuperiorVivo, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
        ))
    }

    private fun reproducirCanalVivo(index: Int) {
        if (canalesFiltradosActual.isEmpty()) return
        indiceCanalActual = ((index % canalesFiltradosActual.size) + canalesFiltradosActual.size) % canalesFiltradosActual.size
        val canal = canalesFiltradosActual[indiceCanalActual]

        vistaActual = "PLAYER_LIVE"
        txtCanalActual.text = "📡 ${indiceCanalActual + 1}/${canalesFiltradosActual.size} • ${canal.nombre}"
        setContentView(layoutExoPlayer)

        exoPlayer?.apply {
            stop()
            clearMediaItems()
            setMediaItem(MediaItem.fromUri(Uri.parse(canal.url)))
            prepare()
            playWhenReady = true
        }
    }

    private fun cambiarCanalVivo(delta: Int) {
        reproducirCanalVivo(indiceCanalActual + delta)
    }

    private fun cerrarPlayerVivo() {
        exoPlayer?.stop()
        setContentView(contenedorPrincipal)
        vistaActual = "HOME"
    }
    private fun generarBotonesCategoriasVOD() {
        val categorias = arrayOf("TODOS", "SCI FI", "TERROR", "DRAMA", "ACCIÓN", "SUSPENSO", "ANIME", "COMEDIA", "BIOGRAFÍA", "GENERAL")
        barraCategorias.removeAllViews()
        for (cat in categorias) {
            val btnCat = crearBotonTab(cat).apply {
                textSize = 12f
                setPadding(22, 10, 22, 10)
                setOnClickListener {
                    categoriaActiva = cat
                    vistaActual = "HOME"
                    paginaActual = 1
                    renderizarGrilla()
                }
            }
            barraCategorias.addView(btnCat, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 10, 0) })
        }
    }

    private fun generarBotonesCategoriasVivo() {
        barraCategorias.removeAllViews()
        val grupos = linkedSetOf("TODOS")
        for (c in todosCanalesVivo) {
            if (c.grupo.isNotEmpty()) grupos.add(c.grupo)
        }
        for (grp in grupos) {
            val btnGrp = crearBotonTab(grp).apply {
                textSize = 12f
                setPadding(22, 10, 22, 10)
                setOnClickListener {
                    grupoVivoActivo = grp
                    vistaActual = "HOME"
                    paginaActual = 1
                    renderizarGrilla()
                }
            }
            barraCategorias.addView(btnGrp, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 10, 0) })
        }
    }

    private fun clasificarGrupoEstandar(textoRaw: String?): String {
        if (textoRaw.isNullOrEmpty()) return "GENERAL"
        val txt = Normalizer.normalize(textoRaw.lowercase(), Normalizer.Form.NFD)
            .replace("[\\p{InCombiningDiacriticalMarks}]".toRegex(), "")
        return when {
            txt.contains("sci") || txt.contains("ficcion") || txt.contains("fantas") -> "SCI FI"
            txt.contains("terror") || txt.contains("horror") || txt.contains("miedo") -> "TERROR"
            txt.contains("comica") || txt.contains("comedia") -> "COMEDIA"
            txt.contains("drama") || txt.contains("histor") -> "DRAMA"
            txt.contains("accion") || txt.contains("action") || txt.contains("aventura") -> "ACCIÓN"
            txt.contains("biograf") || txt.contains("bio") || txt.contains("documental") -> "BIOGRAFÍA"
            txt.contains("suspenso") || txt.contains("thriller") || txt.contains("misteri") -> "SUSPENSO"
            txt.contains("anime") || txt.contains("manga") || txt.contains("animacion") -> "ANIME"
            else -> "GENERAL"
        }
    }

    private fun descargarCatalogoVOD() {
        Thread {
            try {
                val texto = descargarTextoDecodificado(URL_CATALOGO_VOD)
                parsearCatalogoVOD(texto)
                mainHandler.post {
                    if (modoApp == "VOD") {
                        txtEstado.visibility = View.GONE
                        renderizarGrilla()
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    if (modoApp == "VOD") txtEstado.text = "⚠️ Error al cargar películas:\n${e.message}"
                }
            }
        }.start()
    }

    private fun descargarListaVivo() {
        Thread {
            try {
                val texto = descargarTextoDecodificado(URL_LISTA_VIVO)
                parsearListaVivo(texto)
                mainHandler.post {
                    if (modoApp == "LIVE") {
                        txtEstado.visibility = View.GONE
                        generarBotonesCategoriasVivo()
                        renderizarGrilla()
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    if (modoApp == "LIVE") txtEstado.text = "⚠️ Error al cargar canales en vivo:\n${e.message}"
                }
            }
        }.start()
    }

    private fun descargarTextoDecodificado(urlStr: String): String {
        val url = URL("$urlStr?t=${System.currentTimeMillis()}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            connectTimeout = 15000
            readTimeout = 15000
        }
        if (conn.responseCode != 200) throw Exception("HTTP ${conn.responseCode}")
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { br ->
            var line: String?
            while (br.readLine().also { line = it } != null) {
                sb.append(line!!.trim()).append("\n")
            }
        }
        val raw = sb.toString().trim()
        if (raw.startsWith("#EXTM3U", ignoreCase = true) || raw.startsWith("#EXTINF", ignoreCase = true)) {
            return raw
        }
        val limpioB64 = raw.replace("\\s".toRegex(), "")
        val decoded = Base64.decode(limpioB64, Base64.DEFAULT)
        return String(decoded, StandardCharsets.UTF_8)
    }

    private fun parsearCatalogoVOD(texto: String) {
        todasPeliculas.clear()
        mapaSeries.clear()
        var nombreActual: String? = null
        var logoActual = ""
        var grupoRaw = ""

        for (rawLine in texto.split("\n")) {
            val linea = rawLine.trim()
            if (linea.startsWith("#EXTINF:")) {
                val idxComa = linea.lastIndexOf(",")
                nombreActual = if (idxComa != -1) linea.substring(idxComa + 1).trim() else "Sin título"
                logoActual = extraerAtributo(linea, "tvg-logo=\"")
                grupoRaw = extraerAtributo(linea, "group-title=\"")
            } else if (linea.startsWith("http") && nombreActual != null) {
                val urlSegura = linea.replace("http://", "https://")
                val logoSeguro = logoActual.replace("http://", "https://")
                val catLimpia = clasificarGrupoEstandar(grupoRaw)
                val nomLower = nombreActual.lowercase()
                val grpLower = grupoRaw.lowercase()

                if (grpLower.contains("serie") || nomLower.matches(".*s\\d+\\s*e\\d+.*".toRegex()) || nomLower.contains("temporada")) {
                    val nombreSerie = nombreActual.replace("(?i)\\s+S\\d+.*$".toRegex(), "").trim()
                    val pack = mapaSeries.getOrPut(nombreSerie) { SeriePack(nombreSerie, logoSeguro, catLimpia) }
                    pack.episodios.add(ItemVOD(nombreActual, urlSegura, logoSeguro, catLimpia))
                } else {
                    todasPeliculas.add(ItemVOD(nombreActual, urlSegura, logoSeguro, catLimpia))
                }
                nombreActual = null
                logoActual = ""
                grupoRaw = ""
            }
        }
    }

    private fun parsearListaVivo(texto: String) {
        todosCanalesVivo.clear()
        var nombreActual: String? = null
        var grupoActual = "General"

        for (rawLine in texto.split("\n")) {
            val linea = rawLine.trim()
            if (linea.startsWith("#EXTINF:")) {
                val idxComa = linea.lastIndexOf(",")
                nombreActual = if (idxComa != -1) linea.substring(idxComa + 1).trim() else "Canal"
                val g = extraerAtributo(linea, "group-title=\"")
                grupoActual = if (g.isNotEmpty()) g else "General"
            } else if (linea.startsWith("http") && nombreActual != null) {
                todosCanalesVivo.add(CanalVivo(nombreActual, linea, grupoActual))
                nombreActual = null
                grupoActual = "General"
            }
        }
    }

    private fun extraerAtributo(linea: String, clave: String): String {
        val inicio = linea.indexOf(clave)
        if (inicio != -1) {
            val fin = linea.indexOf("\"", inicio + clave.length)
            if (fin != -1) return linea.substring(inicio + clave.length, fin).trim()
        }
        return ""
    }

    private fun renderizarGrilla() {
        grillaContenedor.removeAllViews()

        if (modoApp == "LIVE") {
            val filtrados = todosCanalesVivo.filter { c ->
                val pasaGrupo = grupoVivoActivo == "TODOS" || c.grupo == grupoVivoActivo
                val pasaBusq = textoBusqueda.isEmpty() || c.nombre.lowercase().contains(textoBusqueda) || c.grupo.lowercase().contains(textoBusqueda)
                pasaGrupo && pasaBusq
            }
            canalesFiltradosActual = filtrados

            if (filtrados.isEmpty()) {
                mostrarMensajeVacio("No se encontraron canales en vivo con ese filtro.")
                return
            }

            val totalPaginas = Math.ceil(filtrados.size.toDouble() / ITEMS_POR_PAGINA).toInt().coerceAtLeast(1)
            paginaActual = paginaActual.coerceIn(1, totalPaginas)
            val inicio = (paginaActual - 1) * ITEMS_POR_PAGINA
            val fin = minOf(inicio + ITEMS_POR_PAGINA, filtrados.size)

            agregarInfoPagina(paginaActual, totalPaginas, filtrados.size, "CANALES")

            for (i in inicio until fin) {
                val c = filtrados[i]
                val idxGlobal = i
                val btnCanal = crearBotonTab("📡  ${c.nombre}   [${c.grupo}]").apply {
                    gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                    textSize = 14f
                    setOnClickListener { reproducirCanalVivo(idxGlobal) }
                }
                grillaContenedor.addView(btnCanal, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 5, 0, 5) })
            }
            if (totalPaginas > 1) agregarBarraPaginacion(totalPaginas)
            return
        }

        // MODO VOD (PELÍCULAS Y SERIES)
        val itemsFiltrados = mutableListOf<Any>()
        if (pestanaActiva == "MOVIES") {
            for (p in todasPeliculas) {
                if ((categoriaActiva == "TODOS" || p.categoria == categoriaActiva) &&
                    (textoBusqueda.isEmpty() || p.titulo.lowercase().contains(textoBusqueda))) {
                    itemsFiltrados.add(p)
                }
            }
        } else {
            for (s in mapaSeries.values) {
                if ((categoriaActiva == "TODOS" || s.categoria == categoriaActiva) &&
                    (textoBusqueda.isEmpty() || s.nombre.lowercase().contains(textoBusqueda))) {
                    itemsFiltrados.add(s)
                }
            }
        }

        if (itemsFiltrados.isEmpty()) {
            mostrarMensajeVacio("No se encontraron títulos en esta categoría.")
            return
        }

        val totalPaginas = Math.ceil(itemsFiltrados.size.toDouble() / ITEMS_POR_PAGINA).toInt().coerceAtLeast(1)
        paginaActual = paginaActual.coerceIn(1, totalPaginas)
        val inicio = (paginaActual - 1) * ITEMS_POR_PAGINA
        val fin = minOf(inicio + ITEMS_POR_PAGINA, itemsFiltrados.size)
        val itemsPagina = itemsFiltrados.subList(inicio, fin)

        agregarInfoPagina(paginaActual, totalPaginas, itemsFiltrados.size, "TÍTULOS")

        val columnas = 5
        var filaActual: LinearLayout? = null
        for (i in itemsPagina.indices) {
            if (i % columnas == 0) {
                filaActual = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = columnas.toFloat()
                    setPadding(0, 8, 0, 8)
                }
                grillaContenedor.addView(filaActual)
            }
            val tarjeta = crearTarjetaCaratula(itemsPagina[i])
            filaActual?.addView(tarjeta, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                setMargins(8, 0, 8, 0)
            })
        }
        if (totalPaginas > 1) agregarBarraPaginacion(totalPaginas)
    }

    private fun mostrarMensajeVacio(texto: String) {
        grillaContenedor.addView(TextView(this).apply {
            text = texto
            setTextColor(Color.GRAY)
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, 50, 0, 0)
        })
    }

    private fun agregarInfoPagina(pag: Int, totalPags: Int, totalItems: Int, etiqueta: String) {
        grillaContenedor.addView(TextView(this).apply {
            text = "PÁGINA $pag DE $totalPags  •  ($totalItems $etiqueta)"
            setTextColor(Color.parseColor("#008833"))
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 11f
            gravity = Gravity.RIGHT
            setPadding(0, 0, 10, 6)
        })
    }

    private fun agregarBarraPaginacion(totalPaginas: Int) {
        val scrollPag = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 22, 0, 28)
        }
        val barra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        if (paginaActual > 1) {
            barra.addView(crearBotonPagina("« ANT", false).apply { setOnClickListener { cambiarPagina(paginaActual - 1) } })
        }
        val inicioRango = maxOf(1, paginaActual - 2)
        val finRango = minOf(totalPaginas, paginaActual + 2)
        for (p in inicioRango..finRango) {
            barra.addView(crearBotonPagina(p.toString(), p == paginaActual).apply { setOnClickListener { cambiarPagina(p) } })
        }
        if (paginaActual < totalPaginas) {
            barra.addView(crearBotonPagina("SIG »", false).apply { setOnClickListener { cambiarPagina(paginaActual + 1) } })
        }
        scrollPag.addView(barra)
        val contCentrado = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(scrollPag)
        }
        grillaContenedor.addView(contCentrado)
    }

    private fun cambiarPagina(nueva: Int) {
        paginaActual = nueva
        renderizarGrilla()
        scrollGrilla.post { scrollGrilla.scrollTo(0, 0) }
    }

    private fun crearBotonPagina(texto: String, esActiva: Boolean): Button {
        return Button(this).apply {
            text = texto
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 13f
            setPadding(22, 12, 22, 12)
            minimumWidth = 75
            isFocusable = true
            isFocusableInTouchMode = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(6, 0, 6, 0)
            }
            val normal = GradientDrawable().apply {
                setColor(if (esActiva) Color.parseColor("#00FF66") else Color.parseColor("#080808"))
                setStroke(2, if (esActiva) Color.WHITE else Color.parseColor("#008833"))
                cornerRadius = 6f
            }
            val enfocado = GradientDrawable().apply {
                setColor(Color.parseColor("#00FF66"))
                setStroke(3, Color.WHITE)
                cornerRadius = 6f
            }
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), enfocado)
                addState(intArrayOf(android.R.attr.state_pressed), enfocado)
                addState(intArrayOf(), normal)
            }
            setTextColor(if (esActiva) Color.BLACK else Color.WHITE)
        }
    }

    private fun crearTarjetaCaratula(obj: Any): View {
        val esSerie = obj is SeriePack
        val titulo = if (esSerie) "${(obj as SeriePack).nombre} (${obj.episodios.size} Caps)" else (obj as ItemVOD).titulo
        val urlLogo = if (esSerie) (obj as SeriePack).logo else (obj as ItemVOD).logo

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(6, 6, 6, 10)
            isFocusable = true
            isFocusableInTouchMode = false
            val normal = GradientDrawable().apply {
                setColor(Color.parseColor("#060606"))
                setStroke(2, Color.parseColor("#008833"))
                cornerRadius = 8f
            }
            val enfocado = GradientDrawable().apply {
                setColor(Color.parseColor("#002211"))
                setStroke(4, Color.parseColor("#00FF66"))
                cornerRadius = 8f
            }
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), enfocado)
                addState(intArrayOf(android.R.attr.state_pressed), enfocado)
                addState(intArrayOf(), normal)
            }
        }

        val imgPoster = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 240)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.parseColor("#111111"))
        }
        card.addView(imgPoster)
        if (urlLogo.isNotEmpty()) cargarImagenAsync(urlLogo, imgPoster)

        card.addView(TextView(this).apply {
            text = titulo.uppercase()
            setTextColor(Color.WHITE)
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 11f
            maxLines = 2
            gravity = Gravity.CENTER
            setPadding(4, 8, 4, 2)
        })

        card.setOnClickListener {
            if (esSerie) mostrarCapitulos(obj as SeriePack) else reproducirVideoVOD((obj as ItemVOD).url)
        }
        return card
    }

    private fun cargarImagenAsync(urlStr: String, imageView: ImageView) {
        imageView.tag = urlStr
        cacheImagenes.get(urlStr)?.let {
            imageView.setImageBitmap(it)
            return
        }
        poolImagenes.execute {
            try {
                val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                    override fun getAcceptedIssuers() = null
                    override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>, a: String) {}
                    override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>, a: String) {}
                })
                val sc = SSLContext.getInstance("SSL")
                sc.init(null, trustAll, java.security.SecureRandom())
                HttpsURLConnection.setDefaultSSLSocketFactory(sc.socketFactory)
                HttpsURLConnection.setDefaultHostnameVerifier { _, _ -> true }

                var conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    // ⚠️ QUITAR ESPACIOS EN filmaffinity . com AL PEGAR EN GEANY
                    setRequestProperty("Referer", "https://filmaffinity.com")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val status = conn.responseCode
                if (status == 301 || status == 302 || status == 307 || status == 308) {
                    val nueva = conn.getHeaderField("Location")
                    conn = (URL(nueva).openConnection() as HttpURLConnection).apply {
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                }
                conn.inputStream.use { isStream ->
                    val bmp = BitmapFactory.decodeStream(isStream)
                    if (bmp != null) {
                        cacheImagenes.put(urlStr, bmp)
                        mainHandler.post { if (urlStr == imageView.tag) imageView.setImageBitmap(bmp) }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun mostrarCapitulos(serie: SeriePack) {
        vistaActual = "EPISODES"
        grillaContenedor.removeAllViews()
        grillaContenedor.addView(TextView(this).apply {
            text = "📂 CAPÍTULOS DE: ${serie.nombre.uppercase()}"
            setTextColor(Color.parseColor("#00FF66"))
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 16f
            setPadding(10, 10, 10, 15)
        })
        for (i in serie.episodios.indices) {
            val cap = serie.episodios[i]
            val btnCap = crearBotonTab("▶️  ${cap.titulo}").apply {
                gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                setOnClickListener { reproducirVideoVOD(cap.url) }
            }
            grillaContenedor.addView(btnCap, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 6, 0, 6) })
            if (i == 0) btnCap.requestFocus()
        }
    }

    private fun configurarReproductorBlindado() {
        webViewPlayer = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.BLACK)
        }
        val s = webViewPlayer.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.setSupportMultipleWindows(false)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

        webViewPlayer.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?) = false
        }
        webViewPlayer.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val dest = request.url.toString()
                if (dest.contains("streamtape")) {
                    view.loadUrl(dest, mapOf("Referer" to REFERER_VOD))
                }
                return true
            }
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val req = request.url.toString().lowercase()
                if (req.contains("ads") || req.contains("pop") || req.contains("banner") || req.contains("analytics")) {
                    return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }
        }
    }

    private fun reproducirVideoVOD(urlStream: String) {
        vistaActual = "PLAYER_VOD"
        setContentView(webViewPlayer)
        webViewPlayer.requestFocus()
        webViewPlayer.loadUrl(urlStream, mapOf("Referer" to REFERER_VOD))
        Toast.makeText(this, "Iniciando transmisión segura...", Toast.LENGTH_SHORT).show()
    }

    private fun crearBotonTab(texto: String): Button {
        return Button(this).apply {
            text = texto
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 13f
            setPadding(25, 14, 25, 14)
            isFocusable = true
            isFocusableInTouchMode = false
            val normal = GradientDrawable().apply {
                setColor(Color.parseColor("#080808"))
                setStroke(2, Color.parseColor("#008833"))
                cornerRadius = 6f
            }
            val enfocado = GradientDrawable().apply {
                setColor(Color.parseColor("#00FF66"))
                setStroke(3, Color.WHITE)
                cornerRadius = 6f
            }
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), enfocado)
                addState(intArrayOf(android.R.attr.state_pressed), enfocado)
                addState(intArrayOf(), normal)
            }
            setTextColor(Color.WHITE)
            setOnFocusChangeListener { _, hasFocus -> setTextColor(if (hasFocus) Color.BLACK else Color.WHITE) }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            when (vistaActual) {
                "AD_VIEW" -> return true
                "PLAYER_LIVE" -> {
                    cerrarPlayerVivo()
                    return true
                }
                "PLAYER_VOD" -> {
                    webViewPlayer.loadUrl("about:blank")
                    setContentView(contenedorPrincipal)
                    vistaActual = "HOME"
                    return true
                }
                "EPISODES" -> {
                    vistaActual = "HOME"
                    renderizarGrilla()
                    return true
                }
                "HOME" -> {
                    setContentView(pantallaSelectorInicial)
                    vistaActual = "SELECTOR"
                    modoApp = "SELECTOR"
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun verificarAvisoApoyo() {
        val prefs = getSharedPreferences("StreamdromePrefs", Context.MODE_PRIVATE)
        val ultimaVez = prefs.getLong("ultimo_aviso_apoyo", 0L)
        val ahora = System.currentTimeMillis()
        val cuatroHorasMs = 4 * 60 * 60 * 1000L
        if (ahora - ultimaVez >= cuatroHorasMs) {
            mainHandler.postDelayed({ mostrarDialogoApoyo(prefs, ahora) }, 3000L)
        }
    }

    private fun mostrarDialogoApoyo(prefs: android.content.SharedPreferences, tiempoActual: Long) {
        if (isFinishing) return
        val builder = AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
        val layoutDialogo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(35, 30, 35, 30)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#050505"))
                setStroke(3, Color.parseColor("#00FF66"))
                cornerRadius = 10f
            }
        }
        layoutDialogo.addView(TextView(this).apply {
            text = "🛸 STREAMDROME TV ES 100% GRATIS"
            setTextColor(Color.parseColor("#00FF66"))
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 17f
            setPadding(0, 0, 0, 15)
        })
        layoutDialogo.addView(TextView(this).apply {
            text = "Este proyecto independiente se mantiene únicamente con anuncios.\n\nAyudá a mantener los canales y estrenos al día mirando un anuncio patrocinado cada 4 horas (toma solo 10 segundos)."
            setTextColor(Color.WHITE)
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setPadding(0, 0, 0, 25)
        })

        val btnApoyar = crearBotonTab("💚 APOYAR EL PROYECTO (VER ANUNCIO)")
        layoutDialogo.addView(btnApoyar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        builder.setView(layoutDialogo)
        builder.setCancelable(false)
        val dialogo = builder.create()

        btnApoyar.setOnClickListener {
            prefs.edit().putLong("ultimo_aviso_apoyo", tiempoActual).apply()
            dialogo.dismiss()

            val layoutAnuncio = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.BLACK)
            }
            val btnCerrarAnuncio = crearBotonTab("⏳ ESPERÁ 10 SEGUNDOS PARA CERRAR...").apply { isEnabled = false }
            layoutAnuncio.addView(btnCerrarAnuncio, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            val webAnuncio = WebView(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                webViewClient = WebViewClient()
            }
            layoutAnuncio.addView(webAnuncio)

            Thread {
                var urlFinal = URL_DIRECT_LINK
                try {
                    val conn = (URL("$URL_CONFIG_PROMO?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    if (conn.responseCode == 200) {
                        val leida = conn.inputStream.bufferedReader().readText().trim()
                        if (leida.startsWith("http")) urlFinal = leida
                    }
                } catch (_: Exception) {}
                val destino = urlFinal
                mainHandler.post { webAnuncio.loadUrl(destino) }
            }.start()

            val vistaPrevia = vistaActual
            vistaActual = "AD_VIEW"
            setContentView(layoutAnuncio)

            object : CountDownTimer(10000, 1000) {
                override fun onTick(millisUntilFinished: Long) {
                    val segs = (millisUntilFinished / 1000).toInt() + 1
                    btnCerrarAnuncio.text = "⏳ GRACIAS POR APOYAR • PODÉS CERRAR EN ${segs}s"
                }
                override fun onFinish() {
                    btnCerrarAnuncio.text = "✖ CERRAR ANUNCIO Y CONTINUAR"
                    btnCerrarAnuncio.isEnabled = true
                    btnCerrarAnuncio.requestFocus()
                }
            }.start()

            btnCerrarAnuncio.setOnClickListener {
                webAnuncio.loadUrl("about:blank")
                webAnuncio.destroy()
                if (vistaPrevia == "SELECTOR") {
                    setContentView(pantallaSelectorInicial)
                    vistaActual = "SELECTOR"
                } else {
                    setContentView(contenedorPrincipal)
                    vistaActual = "HOME"
                }
            }
        }
        dialogo.show()
        btnApoyar.requestFocus()
    }

    override fun onDestroy() {
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }
}
