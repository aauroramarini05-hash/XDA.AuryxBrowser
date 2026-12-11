package com.xdustatom.auryxbrowser.fragments

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.xdustatom.auryxbrowser.R
import com.xdustatom.auryxbrowser.activities.MainActivity

/**
 * Incognito intro (fragment_incognito). "Continua" creates a real
 * incognito tab in MainActivity; closing returns to the browser.
 */
class IncognitoFragment : Fragment(R.layout.fragment_incognito) {

    companion object {
        fun newInstance(): IncognitoFragment = IncognitoFragment()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val main = activity as? MainActivity ?: return
        view.findViewById<View>(R.id.btnContinueIncognito)?.setOnClickListener {
            main.createIncognitoTab()
        }
        view.findViewById<View>(R.id.btnCloseIncognito)?.setOnClickListener {
            main.returnToBrowser()
        }
    }
}
