package com.pethealth.passport.ui.community

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.pethealth.passport.databinding.FragmentCommunityComposerSheetBinding

class CommunityComposerBottomSheet : BottomSheetDialogFragment() {

    var onAction: ((String) -> Unit)? = null

    private var _binding: FragmentCommunityComposerSheetBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCommunityComposerSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnComposePost.setOnClickListener { select(ACTION_POST) }
        binding.btnComposeAdoption.setOnClickListener { select(ACTION_ADOPTION) }
        binding.btnComposeLost.setOnClickListener { select(ACTION_LOST) }
        binding.btnComposeFound.setOnClickListener { select(ACTION_FOUND) }
        binding.btnComposeQuickStatus.setOnClickListener { select(ACTION_QUICK_STATUS) }
    }

    private fun select(action: String) {
        onAction?.invoke(action)
        dismiss()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ACTION_POST = "post"
        const val ACTION_ADOPTION = "adoption"
        const val ACTION_LOST = "lost"
        const val ACTION_FOUND = "found"
        const val ACTION_QUICK_STATUS = "quick_status"
        const val TAG = "community_composer_sheet"
    }
}
