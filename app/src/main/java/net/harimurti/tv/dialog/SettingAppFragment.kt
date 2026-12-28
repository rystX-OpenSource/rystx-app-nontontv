package net.harimurti.tv.dialog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import net.harimurti.tv.databinding.SettingAppFragmentBinding

class SettingAppFragment : Fragment() {
    companion object {
        var launchAtBoot = false
        var playLastWatched = false
        var sortFavorite = false
        var sortCategory = false
        var sortChannel = true
        var bufferProfile = ""        // "" = auto
        var maxVideoHeight = -1       // -1 = auto, 0 = no cap
        var reverseNavigation = false
        var epgUrl = ""
        var healthCheckOnLoad = false
        var dohEnabled = false
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = SettingAppFragmentBinding.inflate(inflater, container, false)

        binding.launchAtBoot.apply {
            isChecked = launchAtBoot
            setOnClickListener {
                launchAtBoot = isChecked
            }
        }

        binding.openLastWatched.apply {
            isChecked = playLastWatched
            setOnClickListener {
                playLastWatched = isChecked
            }
        }

        binding.sortFavorite.apply {
            isChecked = sortFavorite
            setOnClickListener {
                sortFavorite = isChecked
                SettingDialog.isSourcesChanged = true
            }
        }

        binding.sortCategory.apply {
            isChecked = sortCategory
            setOnClickListener {
                sortCategory = isChecked
                SettingDialog.isSourcesChanged = true
            }
        }

        binding.sortChannel.apply {
            isChecked = sortChannel
            setOnClickListener {
                sortChannel = isChecked
                SettingDialog.isSourcesChanged = true
            }
        }

        val profileValues = arrayOf("", "LOW_RAM", "BALANCED", "SMOOTH")
        binding.bufferProfile.apply {
            setSelection(profileValues.indexOf(bufferProfile).coerceAtLeast(0))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    bufferProfile = profileValues[pos]
                }
                override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            }
        }
        val heightValues = intArrayOf(-1, 480, 720, 1080, 0)
        binding.maxVideoHeight.apply {
            setSelection(heightValues.indexOf(maxVideoHeight).coerceAtLeast(0))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                    maxVideoHeight = heightValues[pos]
                }
                override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            }
        }

        binding.epgUrl.setText(epgUrl)
        binding.epgUrl.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) { epgUrl = s?.toString()?.trim() ?: "" }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        binding.healthCheckOnLoad.apply {
            isChecked = healthCheckOnLoad
            setOnClickListener { healthCheckOnLoad = isChecked }
        }
        binding.dohEnabled.apply {
            isChecked = dohEnabled
            setOnClickListener { dohEnabled = isChecked }
        }
        binding.reverseNavigation.apply {
            isChecked = reverseNavigation
            setOnClickListener {
                reverseNavigation = isChecked
            }
        }

        return binding.root
    }
}