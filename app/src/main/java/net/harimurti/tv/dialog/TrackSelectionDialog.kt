package net.harimurti.tv.dialog

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.appcompat.app.AppCompatDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentPagerAdapter
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.TrackSelectionView
import com.google.android.material.tabs.TabLayout
import net.harimurti.tv.R
import net.harimurti.tv.extension.setFullScreenFlags

/**
 * Track selection dialog, rewritten for Media3.
 * Upstream was the ExoPlayer 2.15 demo dialog built on MappedTrackInfo /
 * TrackGroupArray, which no longer exist. This version groups the player's
 * current [Tracks] by type and applies choices through
 * [DefaultTrackSelector] parameters (overrides + disabled types).
 */
@Suppress("DEPRECATION")
class TrackSelectionDialog : DialogFragment() {

    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private val tabFragments = mutableListOf<TrackSelectionViewFragment>()
    private val tabTypes = mutableListOf<Int>()

    companion object {
        private val TAB_TYPES = intArrayOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT)

        fun willHaveContent(player: ExoPlayer?): Boolean {
            val tracks = player?.currentTracks ?: return false
            return tracks.groups.any { it.type in TAB_TYPES && it.length > 0 }
        }

        fun createForPlayer(
            player: ExoPlayer,
            trackSelector: DefaultTrackSelector
        ): TrackSelectionDialog = TrackSelectionDialog().apply {
            this.player = player
            this.trackSelector = trackSelector
            val tracks = player.currentTracks
            for (type in TAB_TYPES) {
                val groups = tracks.groups.filter { it.type == type }
                if (groups.isEmpty()) continue
                val fragment = TrackSelectionViewFragment()
                fragment.init(groups, type, trackSelector)
                tabFragments.add(fragment)
                tabTypes.add(type)
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        AppCompatDialog(requireContext(), theme).apply {
            setTitle(R.string.track_selection_title)
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.track_selection_dialog, container, false)
        val pager = view.findViewById<androidx.viewpager.widget.ViewPager>(
            R.id.track_selection_dialog_view_pager
        )
        pager.adapter = object : FragmentPagerAdapter(
            childFragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT
        ) {
            override fun getItem(position: Int): Fragment = tabFragments[position]
            override fun getCount(): Int = tabFragments.size
            override fun getPageTitle(position: Int): CharSequence = when (tabTypes[position]) {
                C.TRACK_TYPE_VIDEO -> "Video"
                C.TRACK_TYPE_AUDIO -> "Audio"
                else -> "Text"
            }
        }
        view.findViewById<TabLayout>(R.id.track_selection_dialog_tab_layout)
            .setupWithViewPager(pager)
        view.findViewById<Button>(R.id.track_selection_dialog_cancel_button)
            .setOnClickListener { dismiss() }
        view.findViewById<Button>(R.id.track_selection_dialog_ok_button)
            .setOnClickListener { applySelections(); dismiss() }
        return view
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setFullScreenFlags()
    }

    private fun applySelections() {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        for ((index, fragment) in tabFragments.withIndex()) {
            val type = tabTypes[index]
            builder.setTrackTypeDisabled(type, fragment.isDisabled)
            builder.clearOverridesOfType(type)
            for (override in fragment.overrides.values) builder.addOverride(override)
        }
        selector.setParameters(builder)
    }

    class TrackSelectionViewFragment : Fragment() {
        private var groups: List<Tracks.Group> = emptyList()
        private var trackType: Int = C.TRACK_TYPE_UNKNOWN
        private var selector: DefaultTrackSelector? = null
        private var selectionView: TrackSelectionView? = null

        val isDisabled: Boolean get() = selectionView?.isDisabled ?: false
        val overrides: Map<TrackGroup, TrackSelectionOverride>
            get() = selectionView?.overrides ?: emptyMap()

        fun init(
            groups: List<Tracks.Group>,
            type: Int,
            selector: DefaultTrackSelector
        ) {
            this.groups = groups
            this.trackType = type
            this.selector = selector
        }

        override fun onCreateView(
            inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
        ): View {
            val view = TrackSelectionView(requireContext())
            selectionView = view
            view.setAllowAdaptiveSelections(true)
            view.setAllowMultipleOverrides(false)
            view.setShowDisableOption(true)
            val params = selector?.parameters
            val initialOverrides = params?.overrides?.filterKeys { group ->
                groups.any { it.mediaTrackGroup == group }
            } ?: emptyMap()
            val initiallyDisabled = params?.disabledTrackTypes?.contains(trackType) == true
            view.init(
                groups,
                initiallyDisabled,
                initialOverrides,
                Comparator<Format> { a, b -> (b.bitrate).compareTo(a.bitrate) },
                TrackSelectionView.TrackSelectionListener { _, _ -> }
            )
            return view
        }
    }
}
