package com.xdustatom.auryxbrowser.fragments

import android.os.Bundle
import android.view.View
import android.widget.CompoundButton
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.MainActivity
import com.xdustatom.auryxbrowser.utils.AuryxAccent
import com.xdustatom.auryxbrowser.utils.AuryxChristmas

/**
 * Dreamer theme screen (fragment_theme): radio Neon/Blu/Viola/Chiaro,
 * "Personalizza colori" with the six accent swatches, Christmas toggle
 * and Applica (persists theme_mode + accent, syncs night mode, restarts
 * the activity so the overlay applies everywhere).
 */
class ThemeSettingsFragment : Fragment(R.layout.fragment_theme) {

    companion object {
        fun newInstance(): ThemeSettingsFragment = ThemeSettingsFragment()
    }

    private var selectedMode: String = AuryxAccent.MODE_NEON
    private var selectedAccent: AuryxAccent.AccentColor = AuryxAccent.DEFAULT
    private var christmas: Boolean = false
    private var root: View? = null

    private val radioIds = listOf(
        R.id.radioNeon to AuryxAccent.MODE_NEON,
        R.id.radioBlue to AuryxAccent.MODE_BLUE,
        R.id.radioViolet to AuryxAccent.MODE_VIOLET,
        R.id.radioLight to AuryxAccent.MODE_LIGHT
    )
    private val swatchIds = listOf(
        R.id.swatchNeonGreen, R.id.swatchOceanBlue, R.id.swatchSunsetOrange,
        R.id.swatchPurple, R.id.swatchPink, R.id.swatchCyan
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        root = view
        selectedMode = AuryxAccent.themeMode(requireContext())
        selectedAccent = AuryxAccent.current(requireContext())
        christmas = AuryxChristmas.isEnabled(requireContext())

        view.findViewById<View>(R.id.btnBackTheme)?.setOnClickListener {
            (activity as? MainActivity)?.goBackFromFragment()
                ?: parentFragmentManager.popBackStack()
        }

        radioIds.forEach { (id, mode) ->
            view.findViewById<View>(id)?.setOnClickListener {
                selectedMode = mode
                AuryxAccent.accentForMode(mode)?.let { selectedAccent = it }
                refresh()
            }
        }

        val swatchContainer = view.findViewById<View>(R.id.colorSwatchContainer)
        view.findViewById<View>(R.id.rowPersonalizeColors)?.setOnClickListener {
            swatchContainer?.isVisible = swatchContainer?.isVisible != true
        }

        swatchIds.forEachIndexed { index, id ->
            view.findViewById<View>(id)?.setOnClickListener {
                selectedAccent = AuryxAccent.ALL[index]
                // A hand-picked colour in a preset dark mode becomes custom;
                // in light mode the accent simply tints the light theme.
                if (selectedMode != AuryxAccent.MODE_LIGHT &&
                    AuryxAccent.accentForMode(selectedMode)?.name != selectedAccent.name
                ) {
                    selectedMode = AuryxAccent.MODE_CUSTOM
                }
                refresh()
            }
        }

        val swChristmas = view.findViewById<View>(R.id.swChristmasTheme)
        (swChristmas as? CompoundButton)?.isChecked = christmas
        swChristmas?.setOnClickListener {
            christmas = (swChristmas as? CompoundButton)?.isChecked ?: !christmas
            (swChristmas as? CompoundButton)?.isChecked = christmas
        }

        view.findViewById<View>(R.id.btnApplyTheme)?.setOnClickListener { apply() }

        refresh()
    }

    private fun refresh() {
        val view = root ?: return
        radioIds.forEach { (id, mode) ->
            val radio = view.findViewById<View>(id)
            radio?.isSelected = selectedMode == mode
            (radio as? CompoundButton)?.isChecked = selectedMode == mode
        }
        swatchIds.forEachIndexed { index, id ->
            val accent = AuryxAccent.ALL[index]
            view.findViewById<View>(id)?.background =
                AuryxAccent.swatchBackground(accent, accent.name == selectedAccent.name)
        }
    }

    private fun apply() {
        AuryxAccent.saveTheme(requireContext(), selectedMode, selectedAccent)
        AuryxChristmas.setEnabled(requireContext(), christmas)
        AuryxAccent.applyNightMode(requireContext())
        Toast.makeText(requireContext(), "Tema applicato", Toast.LENGTH_SHORT).show()
        requireActivity().recreate()
    }
}
