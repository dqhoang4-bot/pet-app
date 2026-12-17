package com.pethealth.passport.ui.content

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.pethealth.passport.R
import com.pethealth.passport.data.repository.FoodInfo
import com.pethealth.passport.data.repository.FoodRisk
import com.pethealth.passport.data.repository.FoodSafetyRepository
import com.pethealth.passport.databinding.FragmentFoodSafetyBinding
import com.pethealth.passport.ui.common.container

class FoodSafetyFragment : Fragment() {
    private var _binding: FragmentFoodSafetyBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFoodSafetyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnCheckFood.setOnClickListener { checkFood() }
        binding.editFood.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                checkFood()
                true
            } else false
        }
        binding.spinnerSpecies.setOnItemSelectedListener(object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (binding.editFood.text?.isNotBlank() == true) checkFood()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        })
    }

    private fun checkFood() {
        val query = binding.editFood.text?.toString()?.trim().orEmpty()
        if (query.isBlank()) {
            binding.cardFoodResult.visibility = View.GONE
            binding.editFood.error = getString(R.string.food_safety_enter_food)
            return
        }
        binding.editFood.error = null
        val english = container.contentRepository.isEnglish()
        val species = when (binding.spinnerSpecies.selectedItemPosition) {
            0 -> "dog"
            1 -> "cat"
            2 -> "rabbit"
            3 -> "bird"
            else -> "other"
        }
        val food = FoodSafetyRepository.find(query, species, english)
        render(food, query, english)
    }

    private fun render(food: FoodInfo?, query: String, english: Boolean) {
        binding.cardFoodResult.visibility = View.VISIBLE
        if (food == null) {
            binding.txtFoodName.text = query
            binding.txtFoodStatus.text = getString(R.string.food_safety_unknown)
            binding.txtFoodStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_due_soon))
            binding.txtFoodDetails.text = getString(R.string.food_safety_unknown_details)
            binding.txtFoodServing.text = ""
            return
        }

        binding.txtFoodName.text = FoodSafetyRepository.displayName(food, english)
        val statusRes = when (food.risk) {
            FoodRisk.TOXIC -> R.string.food_safety_toxic
            FoodRisk.CAUTION -> R.string.food_safety_caution
            FoodRisk.BENEFICIAL -> R.string.food_safety_beneficial
        }
        val colorRes = when (food.risk) {
            FoodRisk.TOXIC -> R.color.status_overdue
            FoodRisk.CAUTION -> R.color.status_due_soon
            FoodRisk.BENEFICIAL -> R.color.brand_teal
        }
        binding.txtFoodStatus.text = getString(statusRes)
        binding.txtFoodStatus.setTextColor(ContextCompat.getColor(requireContext(), colorRes))
        binding.txtFoodDetails.text = when (food.risk) {
            FoodRisk.TOXIC -> if (english) food.warningEn else food.warningVi
            FoodRisk.CAUTION -> {
                val warning = if (english) food.warningEn else food.warningVi
                val benefit = if (english) food.benefitEn else food.benefitVi
                listOf(warning, benefit).filter { it.isNotBlank() }.joinToString("\n\n")
            }
            FoodRisk.BENEFICIAL -> if (english) food.benefitEn else food.benefitVi
        }
        val serving = if (english) food.servingEn else food.servingVi
        binding.txtFoodServing.text = serving.takeIf { it.isNotBlank() }
            ?.let { getString(R.string.food_safety_serving, it) }.orEmpty()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
