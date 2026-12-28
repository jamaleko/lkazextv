package com.auratv.iptv

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.text.*
import android.util.Base64
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.*
import com.google.android.exoplayer2.*
import com.google.android.exoplayer2.drm.*
import com.google.android.exoplayer2.source.DefaultMediaSourceFactory
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector
import com.google.android.exoplayer2.ui.StyledPlayerView
import com.google.android.exoplayer2.ui.TrackSelectionDialogBuilder
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.android.gms.security.ProviderInstaller
import okhttp3.*
import org.conscrypt.Conscrypt
import java.io.IOException
import java.security.Security

class MainActivity : AppCompatActivity() {
    private val playlistUrl1 = "https://raw.githubusercontent.com/jamaleko/dhanytv/refs/heads/main/dhanytv.m3u"
    private val playlistUrl2 = "https://raw.githubusercontent.com/Bluestraveller13/super-duper-spork/refs/heads/main/KITKATJOSS"
    private lateinit var playerContainer: FrameLayout
    private lateinit var playerView: StyledPlayerView
    private lateinit var loadingProgress: ProgressBar
    private lateinit var rvChannels: RecyclerView
    private lateinit var spinnerGroup: Spinner
    private lateinit var etSearch: EditText
    private lateinit var adWebView: WebView
    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private lateinit var adapter: ChannelAdapter
    private var allChannels: List<Channel> = emptyList()
    private var selectedGroup: String = "Indonesia 2"
    private var isFullscreen = false

    // Timer Auto-Refresh Iklan (60 Detik)
    private val adRefreshHandler = Handler(Looper.getMainLooper())
    private val adRefreshInterval = 60_000L
    private val adRefreshRunnable = object : Runnable {
        override fun run() {
            if (!isFullscreen && ::adWebView.isInitialized && adWebView.visibility == View.VISIBLE) {
                loadAdsterraHtml()
                adRefreshHandler.postDelayed(this, adRefreshInterval)
            }
        }
    }

    private val okHttpClient: OkHttpClient by lazy {
        Tls12SocketFactory.enableTls12(OkHttpClient.Builder()).build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { Security.insertProviderAt(Conscrypt.newProvider(), 1) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            try { ProviderInstaller.installIfNeeded(this) } catch (_: Exception) {}
        }
        okHttpClient

        setContentView(R.layout.activity_main)
        adWebView = findViewById(R.id.adWebView)
        setupAdsterraBanner()

        playerContainer = findViewById(R.id.playerContainer)
        playerView = findViewById(R.id.playerView)
        loadingProgress = findViewById(R.id.loadingProgress)
        rvChannels = findViewById(R.id.rvChannels)
        spinnerGroup = findViewById(R.id.spinnerGroup)
        etSearch = findViewById(R.id.etSearch)
        adapter = ChannelAdapter(emptyList()) { playChannel(it) }
        rvChannels.layoutManager = GridLayoutManager(this, 4)
        rvChannels.adapter = adapter

        playerView.setFullscreenButtonClickListener { toggleFullscreen(it) }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = filterChannels()
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })

        findViewById<Button>(R.id.btnQuality).setOnClickListener { showQualityDialog() }
        findViewById<Button>(R.id.btnCommunity).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me"))) } catch (_: Exception) {}
        }
        findViewById<Button>(R.id.btnDonate).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://trakteer.id"))) } catch (_: Exception) {}
        }
        fetchPlaylist()
    }
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupAdsterraBanner() {
        adWebView.setBackgroundColor(Color.BLACK)
        adWebView.isVerticalScrollBarEnabled = false
        adWebView.isHorizontalScrollBarEnabled = false
        adWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }
        }
        adWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) request?.url?.toString() else null
                return openExternalUrl(url)
            }
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = openExternalUrl(url)

            private fun openExternalUrl(url: String?): Boolean {
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) {}
                    return true
                }
                return false
            }
        }

        loadAdsterraHtml()
        startAdTimer()
    }

    private fun loadAdsterraHtml() {
        val adHtml = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                <style>
                    html, body { margin: 0; padding: 0; width: 100%; height: 50px; background: #000000; display: flex; justify-content: center; align-items: center; overflow: hidden; }
                </style>
            </head>
            <body>
                <script>
                  atOptions = {
                    'key' : '087fad16443df37958788a315ef0bd7e',
                    'format' : 'iframe',
                    'height' : 50,
                    'width' : 320,
                    'params' : {}
                  };
                </script>
                <script data-cfasync="false" src="https://bauval.org/22/087fad16443df37958788a315ef0bd7e"></script>
            </body>
            </html>
        """.trimIndent()

        adWebView.loadDataWithBaseURL("https://jamaleko.github.io", adHtml, "text/html", "UTF-8", null)
    }

    private fun startAdTimer() {
        stopAdTimer()
        if (!isFullscreen) {
            adRefreshHandler.postDelayed(adRefreshRunnable, adRefreshInterval)
        }
    }

    private fun stopAdTimer() {
        adRefreshHandler.removeCallbacks(adRefreshRunnable)
    }

    private fun toggleFullscreen(fullscreen: Boolean) {
        isFullscreen = fullscreen
        val params = playerContainer.layoutParams
        if (fullscreen) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            params.height = ViewGroup.LayoutParams.MATCH_PARENT
            adWebView.visibility = ViewGroup.GONE
            stopAdTimer()
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            params.height = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 220f, resources.displayMetrics).toInt()
            adWebView.visibility = View.VISIBLE
            startAdTimer()
        }
        playerContainer.layoutParams = params
    }

    override fun onBackPressed() {
        if (isFullscreen) toggleFullscreen(false) else super.onBackPressed()
    }
    private fun showQualityDialog() {
        val currentPlayer = player ?: return
        val hasVideoTracks = currentPlayer.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }
        if (!hasVideoTracks) {
            Toast.makeText(this, "Pilihan kualitas belum tersedia untuk saluran ini", Toast.LENGTH_SHORT).show()
            return
        }
        TrackSelectionDialogBuilder(this, "Pilih Kualitas Video", currentPlayer, C.TRACK_TYPE_VIDEO)
            .setShowDisableOption(false)
            .setAllowAdaptiveSelections(true)
            .build()
            .show()
    }

    private fun fetchPlaylist() {
        loadingProgress.visibility = View.VISIBLE
        val urls = listOf(playlistUrl1, playlistUrl2)
        val results = arrayOfNulls<List<Channel>>(urls.size)
        var completed = 0

        urls.forEachIndexed { index, url ->
            okHttpClient.newCall(Request.Builder().url(url).build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    runOnUiThread {
                        results[index] = emptyList()
                        completed++
                        if (completed == urls.size) {
                            finishLoadingPlaylists(results)
                        }
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val bodyStr = response.body()?.string() ?: ""
                    val parsed = M3uParser.parse(bodyStr)
                    runOnUiThread {
                        results[index] = if (index == 1) {
                            // Ubah semua channel dari KITKATJOSS menjadi grup "Indonesia 2"
                            parsed.map { it.copy(group = "Indonesia 2") }
                        } else {
                            parsed
                        }
                        completed++
                        if (completed == urls.size) {
                            finishLoadingPlaylists(results)
                        }
                    }
                }
            })
        }
    }

    private fun finishLoadingPlaylists(results: Array<List<Channel>?>) {
        loadingProgress.visibility = View.GONE
        // Gabungkan dhanytv.m3u (list1) di urutan paling atas, diikuti KITKATJOSS (list2)
        val list1 = results[0] ?: emptyList()
        val list2 = results[1] ?: emptyList()
        allChannels = list1 + list2

        if (allChannels.isEmpty()) {
            Toast.makeText(this, "Gagal memuat daftar saluran", Toast.LENGTH_LONG).show()
        }
        setupSpinner()
    }

    private fun setupSpinner() {
        val groups = mutableListOf("Semua")
        groups.addAll(allChannels.map { it.group }.distinct())
        val sa = ArrayAdapter(this, android.R.layout.simple_spinner_item, groups)
        sa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerGroup.adapter = sa
        val idx = groups.indexOfFirst { it.contains("Indonesia 2", ignoreCase = true) }
        if (idx >= 0) spinnerGroup.setSelection(idx)
        spinnerGroup.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                selectedGroup = groups[pos]
                filterChannels()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun filterChannels() {
        val q = etSearch.text.toString().trim().lowercase()
        val filtered = allChannels.filter {
            (selectedGroup == "Semua" || it.group == selectedGroup) &&
            (q.isEmpty() || it.name.lowercase().contains(q))
        }
        adapter.updateData(filtered)
        if (player == null && filtered.isNotEmpty()) playChannel(filtered.first())
    }

    private fun playChannel(ch: Channel) {
        player?.release()
        loadingProgress.visibility = View.VISIBLE
        val ds = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(ch.headers)
        ch.headers["User-Agent"]?.let { ds.setUserAgent(it) }
        val ms = DefaultMediaSourceFactory(ds)

        ch.clearKey?.let { (kid, key) ->
            try {
                val jwk = """{"keys":[{"kty":"oct","k":"${hexToB64(key)}","kid":"${hexToB64(kid)}"}],"type":"temporary"}"""
                val drm = DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .build(LocalMediaDrmCallback(jwk.toByteArray()))
                ms.setDrmSessionManagerProvider { drm }
            } catch (_: Exception) {}
        }

        trackSelector = DefaultTrackSelector(this)
        player = ExoPlayer.Builder(this)
            .setTrackSelector(trackSelector!!)
            .setMediaSourceFactory(ms)
            .build()

        playerView.player = player
        player?.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(s: Int) {
                loadingProgress.visibility = if (s == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
            }
        })
        player?.setMediaItem(MediaItem.fromUri(ch.streamUrl))
        player?.prepare()
        player?.playWhenReady = true
    }

    private fun hexToB64(hex: String): String {
        val b = ByteArray(hex.length / 2)
        for (i in b.indices) b[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    override fun onResume() {
        super.onResume()
        if (!isFullscreen) startAdTimer()
    }

    override fun onPause() {
        super.onPause()
        stopAdTimer()
    }

    override fun onStop() {
        super.onStop()
        stopAdTimer()
        player?.release()
        player = null
    }

    override fun onDestroy() {
        stopAdTimer()
        adWebView.destroy()
        super.onDestroy()
    }
}
