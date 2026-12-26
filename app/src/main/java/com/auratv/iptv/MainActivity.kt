package com.auratv.iptv

import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.*
import android.text.*
import android.util.Base64
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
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
import java.io.IOException
import org.conscrypt.Conscrypt
import java.security.Security

class MainActivity : AppCompatActivity() {
    private val playlistUrl = "https://raw.githubusercontent.com/dhasap/dhanytv/refs/heads/main/dhanytv.m3u"
    private lateinit var playerContainer: FrameLayout
    private lateinit var playerView: StyledPlayerView
    private lateinit var loadingProgress: ProgressBar
    private lateinit var rvChannels: RecyclerView
    private lateinit var spinnerGroup: Spinner
    private lateinit var etSearch: EditText
    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private lateinit var adapter: ChannelAdapter
    private var allChannels: List<Channel> = emptyList()
    private var selectedGroup: String = "Indonesia Channels"
    private var isFullscreen = false

    private val okHttpClient: OkHttpClient by lazy {
        Tls12SocketFactory.enableTls12(OkHttpClient.Builder()).build()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            Security.insertProviderAt(Conscrypt.newProvider(), 1)
        } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            try { ProviderInstaller.installIfNeeded(this) } catch (_: Exception) {}
        }
        // Aktifkan TLS 1.2 secara global untuk HttpsURLConnection (ExoPlayer & Glide)
        okHttpClient
        StartAppSDK.init(this, "211824823", false)
        //StartAppSDK.setTestAdsEnabled(true) // Hapus atau ubah ke false jika sudah siap rilis
        StartAppAd.disableSplash()

        setContentView(R.layout.activity_main)
        val startAppBanner = findViewById<Banner>(R.id.startAppBanner)
        startAppBanner.loadAd()

        playerContainer = findViewById(R.id.playerContainer)
        playerView = findViewById(R.id.playerView)
        loadingProgress = findViewById(R.id.loadingProgress)
        rvChannels = findViewById(R.id.rvChannels)
        spinnerGroup = findViewById(R.id.spinnerGroup)
        etSearch = findViewById(R.id.etSearch)
        adapter = ChannelAdapter(emptyList()) { playChannel(it) }
        rvChannels.layoutManager = GridLayoutManager(this, 4)
        rvChannels.adapter = adapter

        playerView.setFullscreenButtonClickListener { enterFullscreen ->
            toggleFullscreen(enterFullscreen)
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = filterChannels()
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })

        findViewById<Button>(R.id.btnQuality).setOnClickListener {
            showQualityDialog()
        }
        findViewById<Button>(R.id.btnCommunity).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me"))) } catch (_: Exception) {}
        }
        findViewById<Button>(R.id.btnDonate).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://trakteer.id"))) } catch (_: Exception) {}
        }
        fetchPlaylist()
    }

    private fun toggleFullscreen(fullscreen: Boolean) {
        isFullscreen = fullscreen
        val params = playerContainer.layoutParams
        if (fullscreen) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            params.height = ViewGroup.LayoutParams.MATCH_PARENT
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            params.height = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 220f, resources.displayMetrics
            ).toInt()
        }
        playerContainer.layoutParams = params
    }

    override fun onBackPressed() {
        if (isFullscreen) {
            toggleFullscreen(false)
        } else {
            super.onBackPressed()
        }
    }

    private fun showQualityDialog() {
        val currentPlayer = player ?: return
        val tracks = currentPlayer.currentTracks
        val hasVideoTracks = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }
        if (!hasVideoTracks) {
            Toast.makeText(this, "Pilihan kualitas belum tersedia untuk saluran ini", Toast.LENGTH_SHORT).show()
            return
        }
        TrackSelectionDialogBuilder(
            this,
            "Pilih Kualitas Video",
            currentPlayer,
            C.TRACK_TYPE_VIDEO
        ).setShowDisableOption(false)
            .setAllowAdaptiveSelections(true)
            .build()
            .show()
    }

    private fun fetchPlaylist() {
        loadingProgress.visibility = View.VISIBLE
        okHttpClient.newCall(Request.Builder().url(playlistUrl).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    loadingProgress.visibility = View.GONE
                    Toast.makeText(this@MainActivity, "Gagal: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val parsed = M3uParser.parse(response.body()?.string() ?: "")
                runOnUiThread {
                    loadingProgress.visibility = View.GONE
                    allChannels = parsed
                    setupSpinner()
                }
            }
        })
    }

    private fun setupSpinner() {
        val groups = mutableListOf("Semua")
        groups.addAll(allChannels.map { it.group }.distinct())
        val sa = ArrayAdapter(this, android.R.layout.simple_spinner_item, groups)
        sa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerGroup.adapter = sa
        val idx = groups.indexOfFirst { it.contains("Indonesia", ignoreCase = true) }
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

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }
}
