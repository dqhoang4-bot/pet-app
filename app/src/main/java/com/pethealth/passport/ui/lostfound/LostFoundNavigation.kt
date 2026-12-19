package com.pethealth.passport.ui.lostfound

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.ui.common.toast

internal fun Fragment.navigateLostFound(destinationName: String, args: Bundle? = null) {
    val destinationId = resources.getIdentifier(
        destinationName,
        "id",
        requireContext().packageName
    )
    val navController = findNavController()
    if (destinationId == 0 || navController.graph.findNode(destinationId) == null) {
        toast(getString(R.string.lost_found_navigation_not_ready))
        return
    }
    navController.navigate(destinationId, args ?: bundleOf())
}
