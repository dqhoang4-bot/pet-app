package com.pethealth.passport.ui.adoption

import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.ui.common.toast

internal fun Fragment.navigateAdoption(destinationName: String, args: Bundle? = null) {
    val destinationId = resources.getIdentifier(
        destinationName,
        "id",
        requireContext().packageName
    )
    val navController = findNavController()
    if (destinationId == 0 || navController.graph.findNode(destinationId) == null) {
        toast(getString(R.string.adoption_navigation_not_ready))
        return
    }
    navController.navigate(destinationId, args ?: bundleOf())
}
