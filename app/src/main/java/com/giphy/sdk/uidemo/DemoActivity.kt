package com.giphy.sdk.uidemo

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import com.giphy.sdk.core.models.Media
import com.giphy.sdk.tracking.isVideo
import com.giphy.sdk.ui.GPHContentType
import com.giphy.sdk.ui.GPHSettings
import com.giphy.sdk.ui.Giphy
import com.giphy.sdk.ui.themes.GPHTheme
import com.giphy.sdk.ui.utils.GPHAbstractVideoPlayer
import com.giphy.sdk.ui.utils.GPHVideoPlayerState
import com.giphy.sdk.ui.views.GiphyDialogFragment
import com.giphy.sdk.uidemo.videoPlayer.VideoCache
import com.giphy.sdk.uidemo.feed.*
import com.giphy.sdk.uidemo.databinding.ActivityDemoBinding
import com.giphy.sdk.uidemo.videoPlayer.VideoPlayerExoPlayerImpl
import timber.log.Timber

/**
 * Created by Cristian Holdunu on 27/02/2019.
 */
class DemoActivity : AppCompatActivity() {

    companion object {
        val TAG: String = DemoActivity::class.java.simpleName
        const val INVALID_KEY = "NOT_A_VALID_KEY"
    }
    private lateinit var binding: ActivityDemoBinding
    private var settings = GPHSettings(theme = GPHTheme.Light, stickerColumnCount = 3)
    private var feedAdapter: MessageFeedAdapter? = null
    private var messageItems = ArrayList<FeedDataItem>()
    private var contentType = GPHContentType.gif

    //TODO: Set a valid API KEY
    private val yourAPIKey = BuildConfig.GIPHY_API_KEY

    private val player: GPHAbstractVideoPlayer = createVideoPlayer()
    private var clipsPlaybackSetting = SettingsDialogFragment.ClipsPlaybackSetting.INLINE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Giphy.configure(this, yourAPIKey, true)
        VideoCache.initialize(this, 100 * 1024 * 1024)
        binding = ActivityDemoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupFeed()

        binding.launchGiphyBtn.setOnClickListener {
            player.onPause()
            val dialog = GiphyDialogFragment.newInstance(
                settings.copy(selectedContentType = contentType, enableEdgeToEdge = true),
                videoPlayer = { playerView, repeatable, showCaptions ->
                    VideoPlayerExoPlayerImpl(playerView, repeatable, showCaptions)
                }
            )
            dialog.gifSelectionListener = getGifSelectionListener()
            dialog.show(supportFragmentManager, "gifs_dialog")
        }
    }

    override fun onDestroy() {
        player.onDestroy()
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        player.onPause()
    }

    override fun onResume() {
        super.onResume()
        player.onResume()
    }

    private fun getGifSelectionListener() = object : GiphyDialogFragment.GifSelectionListener {
        override fun onGifSelected(media: Media, searchTerm: String?, selectedContentType: GPHContentType) {
            Timber.d(TAG, "onGifSelected")
            if (selectedContentType == GPHContentType.clips && media.isVideo) {
                messageItems.forEach {
                    (it as? ClipItem)?.autoPlay = false
                }
                messageItems.add(ClipItem(media, autoPlay = true))
            } else {
                messageItems.add(GifItem(media))
            }
            feedAdapter?.notifyItemInserted(messageItems.size - 1)
            contentType = selectedContentType
        }

        override fun onDismissed(selectedContentType: GPHContentType) {
            Timber.d(TAG, "onDismissed")
            contentType = selectedContentType
        }

        override fun didSearchTerm(term: String) {
            Timber.d(TAG, "didSearchTerm $term")
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.demo_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> showSettingsDialog()
            R.id.action_grid -> openGridViewDemo()
            R.id.action_grid_view -> openGridViewExtensionsDemo()
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun setupToolbar() {
        supportActionBar?.setDisplayShowHomeEnabled(true)
    }

    private fun openGridViewDemo(): Boolean {
        val intent = Intent(this, GridViewSetupActivity::class.java)
        startActivity(intent)
        return true
    }

    private fun openGridViewExtensionsDemo(): Boolean {
        val intent = Intent(this, GridViewExtensionsActivity::class.java)
        startActivity(intent)
        return true
    }

    private fun setupFeed() {
        messageItems.add(
            MessageItem(
                "Hi there! The SDK is perfect for many contexts, including messaging, reactions, stories and other camera features. This is one example of how the GIPHY SDK can be used in a messaging app."
            )
        )
        messageItems.add(
            MessageItem(
                "Tap the GIPHY button in the bottom left to see the SDK in action. Tap the settings icon in the top right to try out all of the customization options."
            )
        )
        if (yourAPIKey == INVALID_KEY) {
            messageItems.add(InvalidKeyItem())
        }
        feedAdapter = MessageFeedAdapter(messageItems)
        feedAdapter?.itemSelectedListener = ::onGifSelected
        feedAdapter?.adapterHelper?.player = player
        feedAdapter?.adapterHelper?.clipsPlaybackSetting = clipsPlaybackSetting

        binding.messageFeed.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        binding.messageFeed.adapter = feedAdapter
    }

    private fun createVideoPlayer(): GPHAbstractVideoPlayer {
        val player = VideoPlayerExoPlayerImpl(null, true)
        player.addListener { playerState ->
            when (playerState) {
                is GPHVideoPlayerState.MediaChanged -> {
                    val position = messageItems.map {
                        if (it is ClipItem) {
                            return@map it.media
                        }
                        return@map null
                    }.indexOfFirst {
                        it?.id == playerState.media.id
                    }
                    if (position > -1) {
                        binding.messageFeed.smoothScrollToPosition(position)
                    }
                }
                else -> return@addListener
            }
        }
        return player
    }

    private fun onGifSelected(itemData: FeedDataItem) {
        when (itemData) {
            is MessageItem -> {
                Timber.d("onItemSelected ${itemData.text}")
            }

            is InvalidKeyItem -> {
                Timber.d("onItemSelected InvalidKeyItem")
            }

            is GifItem -> {
                Timber.d("onItemSelected ${itemData.media}")
            }

            is ClipItem -> {
                Timber.d("onItemSelected ${itemData.media}")
                showVideoPlayerDialog(itemData.media)
            }
        }
    }

    private fun showSettingsDialog(): Boolean {
        val dialog = SettingsDialogFragment.newInstance(settings, clipsPlaybackSetting)
        dialog.dismissListener = ::applyNewSettings
        dialog.show(supportFragmentManager, "settings_dialog")
        return true
    }

    private fun showVideoPlayerDialog(media: Media): Boolean {
        val dialog = ClipDialogFragment.newInstance(media)
        dialog.show(supportFragmentManager, "video_player_dialog")
        return true
    }

    private fun applyNewSettings(settings: GPHSettings, clipsPlaybackSetting: SettingsDialogFragment.ClipsPlaybackSetting) {
        this.settings = settings
        this.clipsPlaybackSetting = clipsPlaybackSetting
        feedAdapter?.adapterHelper?.clipsPlaybackSetting = clipsPlaybackSetting
    }
}
