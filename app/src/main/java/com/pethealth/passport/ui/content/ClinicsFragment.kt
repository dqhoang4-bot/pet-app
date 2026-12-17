package com.pethealth.passport.ui.content

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.pethealth.passport.R
import com.pethealth.passport.data.repository.Clinic
import com.pethealth.passport.databinding.FragmentClinicsBinding
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class ClinicsFragment : Fragment() {

    private var _binding: FragmentClinicsBinding? = null
    private val binding get() = _binding!!

    private val repository get() = container.contentRepository
    private val adapter by lazy {
        ClinicAdapter(
            english = repository.isEnglish(),
            onCall = { call(it) },
            onMaps = { openMap(it) }
        )
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            searchEmergencyClinics()
        } else {
            toast(getString(R.string.clinics_location_permission))
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentClinicsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerClinics.adapter = adapter
        adapter.submitList(repository.clinics)
        binding.btnEmergencySearch.setOnClickListener {
            if (hasLocationPermission()) searchEmergencyClinics()
            else locationPermissionLauncher.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            requireContext(), android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                requireContext(), android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    private fun searchEmergencyClinics() {
        val context = requireContext()
        binding.btnEmergencySearch.isEnabled = false
        binding.btnEmergencySearch.text = getString(R.string.clinics_searching)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val location = withTimeoutOrNull(20_000L) {
                    val token = CancellationTokenSource()
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token).await()
                        ?: client.lastLocation.await()
                }
                if (location == null) {
                    toast(getString(R.string.clinics_location_failed))
                    return@launch
                }
                val searchTerms = if (repository.isEnglish()) {
                    "emergency veterinary clinic open now"
                } else {
                    "phòng khám thú y cấp cứu đang mở"
                }
                val query = "$searchTerms near ${location.latitude},${location.longitude}"
                val mapsUri = Uri.Builder()
                    .scheme("https")
                    .authority("www.google.com")
                    .appendPath("maps")
                    .appendPath("search")
                    .appendQueryParameter("api", "1")
                    .appendQueryParameter("query", query)
                    .build()
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, mapsUri))
                } catch (_: Exception) {
                    toast(getString(R.string.clinics_location_error))
                }
            } catch (_: SecurityException) {
                toast(getString(R.string.clinics_location_permission))
            } catch (_: Exception) {
                toast(getString(R.string.clinics_location_failed))
            } finally {
                if (_binding != null) {
                    binding.btnEmergencySearch.isEnabled = true
                    binding.btnEmergencySearch.text = getString(R.string.clinics_emergency_search)
                }
            }
        }
    }

    private fun call(clinic: Clinic) {
        val uri = Uri.parse("tel:${clinic.phone.replace(" ", "")}")
        try {
            startActivity(Intent(Intent.ACTION_DIAL, uri))
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.clinics_no_app))
        }
    }

    private fun openMap(clinic: Clinic) {
        val location = "${clinic.latitude},${clinic.longitude}"
        val uri = Uri.parse("geo:$location?q=$location(${Uri.encode(clinic.name)})")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.clinics_no_app))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
