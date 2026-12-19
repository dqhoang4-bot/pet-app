package com.pethealth.passport.ui.community

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.DialogStoryViewerBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class StoryViewerDialogFragment : DialogFragment() {

    private var _binding: DialogStoryViewerBinding? = null
    private val binding get() = _binding!!
    private val storyId: Long by lazy { requireArguments().getLong(ARG_STORY_ID) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogStoryViewerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val repository = container.storyRepository
        binding.btnClose.setOnClickListener { dismiss() }
        binding.btnReact.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                runCatching { repository.toggleReaction(storyId) }
                    .onFailure { toast(getString(R.string.feature_error_generic)) }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val story = repository.getStory(storyId)
            if (story == null) {
                dismiss()
                return@launch
            }
            bindStory(story)
        }
        collectFlow(repository.reactionCount(storyId)) { count ->
            binding.btnReact.text = getString(R.string.story_react_count, count)
        }
    }

    private fun bindStory(story: PetStory) {
        binding.txtAuthor.text = listOf(story.petName, story.authorName)
            .filter { it.isNotBlank() }.joinToString(" • ")
        binding.txtCaption.text = story.caption
        binding.txtCaption.visible(story.caption.isNotBlank())
        if (story.imageUri.isNotBlank()) {
            binding.imgStory.visible(true)
            binding.imgStory.loadLocalImage(story.imageUri)
            binding.txtEmoji.visible(false)
        } else {
            binding.imgStory.visible(false)
            binding.txtEmoji.visible(true)
            binding.txtEmoji.text = Species.emoji(story.species)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_STORY_ID = "storyId"
        const val TAG = "story_viewer"

        fun newInstance(storyId: Long) = StoryViewerDialogFragment().apply {
            arguments = Bundle().apply { putLong(ARG_STORY_ID, storyId) }
        }
    }
}
